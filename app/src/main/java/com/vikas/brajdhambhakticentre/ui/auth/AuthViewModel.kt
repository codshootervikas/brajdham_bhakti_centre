package com.vikas.brajdhambhakticentre.ui.auth

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vikas.brajdhambhakticentre.data.GoogleAuthHelper
import com.vikas.brajdhambhakticentre.data.GoogleSignInCancelledException
import com.vikas.brajdhambhakticentre.data.RemoteSyncClient
import com.vikas.brajdhambhakticentre.data.SessionManager
import com.vikas.brajdhambhakticentre.data.SupabaseClient
import com.vikas.brajdhambhakticentre.util.NetworkMonitor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

interface SessionStore {
    fun saveSession(
        profile: DevoteeProfile,
        userId: String = profile.userId,
        accessToken: String = "",
        refreshToken: String = ""
    )
    fun loadSession(): DevoteeProfile?
    fun getAccessToken(): String = ""
    fun getRefreshToken(): String = ""
    fun clearSession()
}

interface ConnectivityChecker {
    fun isOnline(): Boolean
}

data class AuthUiState(
    val backStack: List<AuthRoute> = listOf(AuthRoute.SPLASH),
    val devotee: DevoteeProfile? = null,
    val isLoading: Boolean = false,
    val isOnline: Boolean = true,
    val networkError: String? = null,
    val infoMessage: String? = null,
    val recoveryToken: String = "",
    val recoveryError: String? = null
) {
    val currentRoute: AuthRoute
        get() = backStack.lastOrNull() ?: AuthRoute.LOGIN

    val canNavigateBack: Boolean
        get() = backStack.size > 1 &&
            currentRoute != AuthRoute.SPLASH &&
            currentRoute != AuthRoute.COMPLETE_REGISTRATION &&
            currentRoute != AuthRoute.WELCOME
}

class AuthViewModel(
    private val sessionStore: SessionStore,
    private val connectivityChecker: ConnectivityChecker,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val splashDurationMs: Long = 900L,
    private val authOperationDelayMs: Long = 650L,
    private val onSyncDevotee: suspend (DevoteeProfile) -> Unit = {
        RemoteSyncClient.syncRegisteredDevotee(it)
    }
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AuthUiState(isOnline = connectivityChecker.isOnline())
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var pendingRetryAction: (() -> Unit)? = null
    private var failedLoginAttempts = 0
    private var lockoutUntilMs = 0L

    init {
        initializeSession()
    }

    private fun initializeSession() {
        viewModelScope.launch {
            var savedProfile = withContext(ioDispatcher) {
                sessionStore.loadSession()
            }
            val refreshToken = withContext(ioDispatcher) {
                sessionStore.getRefreshToken()
            }
            if (savedProfile != null && refreshToken.isNotBlank() && SupabaseClient.isConfigured && connectivityChecker.isOnline()) {
                val refreshed = SupabaseClient.refreshSession(refreshToken).getOrNull()
                if (refreshed != null) {
                    savedProfile = refreshed.profile
                    withContext(ioDispatcher) {
                        sessionStore.saveSession(
                            profile = refreshed.profile,
                            userId = refreshed.userId,
                            accessToken = refreshed.accessToken,
                            refreshToken = refreshed.refreshToken
                        )
                    }
                }
            }
            if (savedProfile?.accountStatus == "suspended") {
                withContext(ioDispatcher) { sessionStore.clearSession() }
                savedProfile = null
            }
            if (savedProfile != null && !savedProfile.registrationCompleted) {
                withContext(ioDispatcher) { sessionStore.clearSession() }
                savedProfile = null
            }
            if (splashDurationMs > 0L) {
                delay(splashDurationMs)
            }
            _uiState.update { state ->
                if (state.currentRoute == AuthRoute.RESET_PASSWORD) {
                    return@update state.copy(isOnline = connectivityChecker.isOnline())
                }
                val initialRoute = if (savedProfile != null) AuthRoute.WELCOME else AuthRoute.LOGIN
                state.copy(
                    backStack = listOf(initialRoute),
                    devotee = savedProfile,
                    isOnline = connectivityChecker.isOnline()
                )
            }
        }
    }

    fun handleDeepLinkUri(uriString: String) {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return
        if (uri.scheme != "brajdham" || uri.host != "auth") return

        val params = mutableMapOf<String, String>()
        listOfNotNull(uri.fragment, uri.query).forEach { part ->
            part.split("&").forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    val k = Uri.decode(pair.substring(0, idx))
                    val v = Uri.decode(pair.substring(idx + 1))
                    params[k] = v
                }
            }
        }

        val errorDesc = params["error_description"] ?: params["error"]
        val accessToken = params["access_token"].orEmpty()
        val type = params["type"].orEmpty()

        if (!errorDesc.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    recoveryToken = "",
                    recoveryError = "Your password recovery link is invalid or has expired. Please request a new link below.",
                    backStack = listOf(AuthRoute.LOGIN, AuthRoute.RESET_PASSWORD),
                    networkError = null
                )
            }
            return
        }

        if (type == "recovery" && accessToken.isNotBlank()) {
            _uiState.update {
                it.copy(
                    recoveryToken = accessToken,
                    recoveryError = null,
                    backStack = listOf(AuthRoute.LOGIN, AuthRoute.RESET_PASSWORD),
                    networkError = null
                )
            }
        }
    }

    fun updateConnectivity(isOnline: Boolean) {
        _uiState.update { state ->
            state.copy(
                isOnline = isOnline,
                networkError = if (isOnline) null else state.networkError
            )
        }
    }

    fun navigateTo(route: AuthRoute) {
        if (route == AuthRoute.WELCOME && _uiState.value.devotee?.registrationCompleted != true) {
            return
        }
        _uiState.update { state ->
            if (state.currentRoute == route) {
                state
            } else {
                state.copy(
                    backStack = state.backStack + route,
                    networkError = null
                )
            }
        }
    }

    fun navigateBack(): Boolean {
        val state = _uiState.value
        if (!state.canNavigateBack) return false
        _uiState.update {
            it.copy(
                backStack = it.backStack.dropLast(1),
                networkError = null,
                recoveryError = null
            )
        }
        return true
    }

    fun signInWithGoogle(activityContext: Context) {
        if (_uiState.value.isLoading) return
        executeWithConnectivity(
            action = {
                val googleCred = GoogleAuthHelper.requestGoogleIdToken(activityContext).getOrElse { err ->
                    if (err is GoogleSignInCancelledException) {
                        _uiState.update { it.copy(isLoading = false) }
                        return@executeWithConnectivity
                    }
                    throw err
                }

                if (SupabaseClient.isConfigured) {
                    val authResult = SupabaseClient.signInWithGoogleIdToken(
                        idToken = googleCred.idToken,
                        rawNonce = googleCred.rawNonce,
                        fallbackName = googleCred.fullName,
                        fallbackEmail = googleCred.email,
                        fallbackPicture = googleCred.profilePictureUrl
                    ).getOrThrow()

                    if (authResult.profile.accountStatus == "suspended") {
                        SupabaseClient.signOut(authResult.accessToken)
                        throw IllegalStateException("Your account has been suspended. Please contact temple admin.")
                    }

                    withContext(ioDispatcher) {
                        sessionStore.saveSession(
                            profile = authResult.profile,
                            userId = authResult.userId,
                            accessToken = authResult.accessToken,
                            refreshToken = authResult.refreshToken
                        )
                    }
                    val targetRoute = if (authResult.profile.registrationCompleted) {
                        AuthRoute.WELCOME
                    } else {
                        AuthRoute.COMPLETE_REGISTRATION
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            devotee = authResult.profile,
                            backStack = listOf(targetRoute),
                            networkError = null,
                            infoMessage = if (targetRoute == AuthRoute.WELCOME) {
                                "Hare Krishna, ${authResult.profile.fullName}!"
                            } else {
                                "Google account verified. Please complete registration."
                            }
                        )
                    }
                } else {
                    val profile = DevoteeProfile(
                        fullName = googleCred.fullName.ifBlank { "Devotee" },
                        email = googleCred.email,
                        profilePictureUrl = googleCred.profilePictureUrl,
                        signedInWithGoogle = true,
                        registrationCompleted = false
                    )
                    withContext(ioDispatcher) {
                        sessionStore.saveSession(profile)
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            devotee = profile,
                            backStack = listOf(AuthRoute.COMPLETE_REGISTRATION),
                            networkError = null
                        )
                    }
                }
            },
            retryBlock = { signInWithGoogle(activityContext) }
        )
    }

    fun signIn(mobileOrEmail: String, password: String) {
        if (_uiState.value.isLoading) return
        val identifier = mobileOrEmail.trim()
        val isEmail = identifier.contains("@")
        val digits = identifier.filter { it.isDigit() }
        val isValidPhone = !isEmail && (digits.length == 10 || (digits.length == 12 && digits.startsWith("91")) || (digits.length == 11 && digits.startsWith("0")))

        if (identifier.isBlank() || (!isEmail && !isValidPhone)) {
            _uiState.update {
                it.copy(networkError = "Please enter a valid mobile number.")
            }
            return
        }
        if (password.isBlank()) {
            _uiState.update {
                it.copy(networkError = "Please enter your password.")
            }
            return
        }

        val now = System.currentTimeMillis()
        if (now < lockoutUntilMs) {
            val remainingSec = ((lockoutUntilMs - now) / 1000L).coerceAtLeast(1L)
            _uiState.update {
                it.copy(networkError = "Too many failed login attempts. Try again in ${remainingSec}s.")
            }
            return
        }

        executeWithConnectivity(
            action = {
                if (SupabaseClient.isConfigured) {
                    val result = if (isEmail) {
                        RemoteSyncClient.loginWithIdentifier(identifier, password).getOrElse { err ->
                            val msg = err.message.orEmpty()
                            if (msg.contains("No account found", ignoreCase = true) ||
                                msg.contains("Incorrect password", ignoreCase = true) ||
                                msg.contains("suspended", ignoreCase = true)
                            ) {
                                failedLoginAttempts += 1
                                if (failedLoginAttempts >= 5) {
                                    lockoutUntilMs = System.currentTimeMillis() + 30_000L
                                    failedLoginAttempts = 0
                                }
                                throw err
                            }
                            SupabaseClient.signInWithEmail(identifier, password).getOrElse { sbErr ->
                                failedLoginAttempts += 1
                                if (failedLoginAttempts >= 5) {
                                    lockoutUntilMs = System.currentTimeMillis() + 30_000L
                                    failedLoginAttempts = 0
                                }
                                throw sbErr
                            }
                        }
                    } else {
                        val rpcLookup = SupabaseClient.lookupEmailByMobile(identifier)
                        val resolvedEmail = rpcLookup.getOrNull()
                        if (resolvedEmail != null) {
                            SupabaseClient.signInWithEmail(resolvedEmail, password).getOrElse { err ->
                                failedLoginAttempts += 1
                                if (failedLoginAttempts >= 5) {
                                    lockoutUntilMs = System.currentTimeMillis() + 30_000L
                                    failedLoginAttempts = 0
                                }
                                throw err
                            }
                        } else {
                            RemoteSyncClient.loginWithMobile(identifier, password).getOrElse { err ->
                                failedLoginAttempts += 1
                                if (failedLoginAttempts >= 5) {
                                    lockoutUntilMs = System.currentTimeMillis() + 30_000L
                                    failedLoginAttempts = 0
                                }
                                throw err
                            }
                        }
                    }
                    failedLoginAttempts = 0

                    if (result.profile.accountStatus == "suspended") {
                        SupabaseClient.signOut(result.accessToken)
                        throw IllegalStateException("Your account has been suspended. Please contact temple admin.")
                    }

                    val resolvedProfile = if (!result.profile.registrationCompleted) {
                        result.profile.copy(registrationCompleted = true)
                    } else {
                        result.profile
                    }
                    withContext(ioDispatcher) {
                        sessionStore.saveSession(
                            profile = resolvedProfile,
                            userId = result.userId,
                            accessToken = result.accessToken,
                            refreshToken = result.refreshToken
                        )
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            devotee = resolvedProfile,
                            backStack = listOf(AuthRoute.WELCOME),
                            networkError = null,
                            infoMessage = "Hare Krishna! Signed in successfully."
                        )
                    }
                    return@executeWithConnectivity
                }
                if (authOperationDelayMs > 0L) delay(authOperationDelayMs)
                val profile = DevoteeProfile(
                    fullName = if (isEmail) {
                        identifier.substringBefore("@").replaceFirstChar { it.uppercase() }
                    } else {
                        "Devotee"
                    },
                    email = if (isEmail) identifier else "",
                    mobileNumber = if (!isEmail) identifier else "",
                    agreedToTerms = true,
                    acceptedPrivacyPolicy = true,
                    registrationCompleted = true
                )
                withContext(ioDispatcher) {
                    sessionStore.saveSession(profile)
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        devotee = profile,
                        backStack = listOf(AuthRoute.WELCOME),
                        networkError = null,
                        infoMessage = "Hare Krishna! Signed in successfully."
                    )
                }
            },
            retryBlock = { signIn(mobileOrEmail, password) }
        )
    }

    fun completeRegistration(profile: DevoteeProfile, password: String = "") {
        if (_uiState.value.isLoading) return
        val completedProfile = profile.copy(registrationCompleted = true)
        executeWithConnectivity(
            action = {
                val token = withContext(ioDispatcher) { sessionStore.getAccessToken() }
                val userId = completedProfile.userId.ifBlank {
                    _uiState.value.devotee?.userId.orEmpty()
                }
                if (SupabaseClient.isConfigured && token.isNotBlank() && userId.isNotBlank()) {
                    if (completedProfile.mobileNumber.isNotBlank()) {
                        val available = RemoteSyncClient.checkMobileAvailable(
                            mobileNumber = completedProfile.mobileNumber,
                            excludeUserId = userId
                        ).getOrNull()
                        if (available == false) {
                            throw IllegalStateException(
                                "This mobile number is already registered with another account. Please sign in or use a different number."
                            )
                        }
                    }
                    if (password.isNotBlank()) {
                        SupabaseClient.updatePassword(token, password).getOrThrow()
                    }
                    SupabaseClient.upsertUserProfile(token, userId, completedProfile).getOrThrow()
                } else {
                    if (authOperationDelayMs > 0L) delay(authOperationDelayMs)
                    withContext(ioDispatcher) {
                        runCatching { onSyncDevotee(completedProfile) }
                    }
                }
                withContext(ioDispatcher) {
                    sessionStore.saveSession(completedProfile, userId = userId)
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        devotee = completedProfile,
                        backStack = listOf(AuthRoute.WELCOME),
                        networkError = null,
                        infoMessage = "Hare Krishna! Registration complete."
                    )
                }
            },
            retryBlock = { completeRegistration(profile, password) }
        )
    }

    fun updateProfile(profile: DevoteeProfile) {
        completeRegistration(profile, password = "")
    }

    fun register(profile: DevoteeProfile) {
        completeRegistration(profile, password = "")
    }

    fun registerWithEmail(profile: DevoteeProfile, password: String) {
        if (_uiState.value.isLoading) return
        executeWithConnectivity(
            action = {
                val result = RemoteSyncClient.registerAccount(profile, password).getOrThrow()
                withContext(ioDispatcher) {
                    sessionStore.saveSession(
                        profile = result.profile,
                        userId = result.userId,
                        accessToken = result.accessToken,
                        refreshToken = result.refreshToken
                    )
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        devotee = result.profile,
                        backStack = listOf(AuthRoute.WELCOME),
                        networkError = null,
                        infoMessage = "Hare Krishna, ${result.profile.fullName}! Registration complete."
                    )
                }
            },
            retryBlock = { registerWithEmail(profile, password) }
        )
    }

    fun sendPasswordReset(email: String) {
        executeWithConnectivity(
            action = {
                if (SupabaseClient.isConfigured) {
                    SupabaseClient.sendPasswordReset(email).getOrThrow()
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        infoMessage = "Password recovery link sent to $email. Check your inbox."
                    )
                }
            },
            retryBlock = { sendPasswordReset(email) }
        )
    }

    fun submitPasswordReset(newPassword: String) {
        val token = _uiState.value.recoveryToken
        if (token.isBlank()) {
            _uiState.update {
                it.copy(recoveryError = "Recovery session missing or expired. Please request a new link.")
            }
            return
        }
        executeWithConnectivity(
            action = {
                if (SupabaseClient.isConfigured) {
                    SupabaseClient.updatePassword(token, newPassword).getOrThrow()
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        recoveryToken = "",
                        recoveryError = null,
                        backStack = listOf(AuthRoute.LOGIN),
                        infoMessage = "Password updated! Please sign in with your new password."
                    )
                }
            },
            retryBlock = { submitPasswordReset(newPassword) }
        )
    }

    fun changePassword(oldPassword: String, newPassword: String) {
        val currentEmail = _uiState.value.devotee?.email.orEmpty()
        executeWithConnectivity(
            action = {
                if (SupabaseClient.isConfigured) {
                    val verified = SupabaseClient.verifyOldPasswordAndChange(
                        email = currentEmail,
                        oldPassword = oldPassword,
                        newPassword = newPassword
                    ).getOrThrow()
                    withContext(ioDispatcher) {
                        sessionStore.saveSession(
                            profile = _uiState.value.devotee ?: verified.profile,
                            userId = verified.userId,
                            accessToken = verified.accessToken,
                            refreshToken = verified.refreshToken
                        )
                    }
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        infoMessage = "Password changed successfully."
                    )
                }
            },
            retryBlock = { changePassword(oldPassword, newPassword) }
        )
    }

    fun retryLastAction() {
        val action = pendingRetryAction ?: return
        _uiState.update { it.copy(networkError = null) }
        action()
    }

    fun dismissNetworkError() {
        pendingRetryAction = null
        _uiState.update { it.copy(networkError = null) }
    }

    fun clearInfoMessage() {
        _uiState.update { it.copy(infoMessage = null) }
    }

    fun signOut(context: Context? = null) {
        pendingRetryAction = null
        viewModelScope.launch {
            val token = withContext(ioDispatcher) { sessionStore.getAccessToken() }
            if (token.isNotBlank()) {
                SupabaseClient.signOut(token)
            }
            if (context != null) {
                GoogleAuthHelper.clearCredentialState(context)
            }
            withContext(ioDispatcher) {
                sessionStore.clearSession()
            }
            _uiState.update {
                it.copy(
                    devotee = null,
                    isLoading = false,
                    networkError = null,
                    recoveryToken = "",
                    recoveryError = null,
                    backStack = listOf(AuthRoute.LOGIN),
                    infoMessage = "Signed out."
                )
            }
        }
    }

    fun deleteAccount(context: Context? = null, password: String = "") {
        val currentEmail = _uiState.value.devotee?.email.orEmpty()
        if (SupabaseClient.isConfigured && currentEmail.isNotBlank() && password.isBlank()) {
            _uiState.update { it.copy(networkError = "Please enter your account password to delete your account.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, networkError = null) }
            var activeToken = withContext(ioDispatcher) { sessionStore.getAccessToken() }
            if (SupabaseClient.isConfigured && currentEmail.isNotBlank()) {
                val verified = SupabaseClient.signInWithEmail(currentEmail, password)
                if (verified.isFailure) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            networkError = "Wrong password! Your account was NOT deleted. Please enter the correct password and try again."
                        )
                    }
                    return@launch
                }
                val freshToken = verified.getOrNull()?.accessToken.orEmpty()
                if (freshToken.isNotBlank()) {
                    activeToken = freshToken
                }
            }
            val deletedOnServer = if (SupabaseClient.isConfigured && activeToken.isNotBlank()) {
                withContext(ioDispatcher) { RemoteSyncClient.deleteAccount(activeToken) }
            } else {
                true
            }
            if (!deletedOnServer) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        networkError = "Could not permanently delete account from server. Please check your internet connection and try again."
                    )
                }
                return@launch
            }
            withContext(ioDispatcher) {
                sessionStore.clearSession()
            }
            if (context != null) {
                GoogleAuthHelper.clearCredentialState(context)
            }
            _uiState.update {
                it.copy(
                    devotee = null,
                    isLoading = false,
                    networkError = null,
                    backStack = listOf(AuthRoute.LOGIN),
                    infoMessage = "Your account has been permanently deleted."
                )
            }
        }
    }

    private fun executeWithConnectivity(
        action: suspend () -> Unit,
        retryBlock: () -> Unit
    ) {
        if (!connectivityChecker.isOnline()) {
            pendingRetryAction = retryBlock
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isOnline = false,
                    networkError = "Please check your internet connection."
                )
            }
            return
        }

        pendingRetryAction = null
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, isOnline = true, networkError = null) }
            runCatching {
                action()
            }.onFailure { error ->
                pendingRetryAction = retryBlock
                val friendlyMessage = if (error is java.net.UnknownHostException) {
                    "Please check your internet connection."
                } else {
                    error.message ?: "Something went wrong. Please try again."
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        networkError = friendlyMessage
                    )
                }
            }
        }
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val sessionManager = SessionManager(application)
                    val networkMonitor = NetworkMonitor(application)
                    val store = object : SessionStore {
                        override fun saveSession(
                            profile: DevoteeProfile,
                            userId: String,
                            accessToken: String,
                            refreshToken: String
                        ) = sessionManager.saveSession(profile, userId, accessToken, refreshToken)

                        override fun loadSession(): DevoteeProfile? = sessionManager.loadSession()
                        override fun getAccessToken(): String = sessionManager.getAccessToken()
                        override fun getRefreshToken(): String = sessionManager.getRefreshToken()
                        override fun clearSession() = sessionManager.clearSession()
                    }
                    val checker = object : ConnectivityChecker {
                        override fun isOnline(): Boolean = networkMonitor.isOnlineNow()
                    }
                    return AuthViewModel(store, checker) as T
                }
            }
    }
}
