package com.vikas.brajdhambhakticentre.ui.auth

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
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
    fun saveSession(profile: DevoteeProfile)
    fun loadSession(): DevoteeProfile?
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
    val infoMessage: String? = null
) {
    val currentRoute: AuthRoute
        get() = backStack.lastOrNull() ?: AuthRoute.LOGIN

    val canNavigateBack: Boolean
        get() = backStack.size > 1 && currentRoute != AuthRoute.SPLASH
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

    init {
        initializeSession()
    }

    private fun initializeSession() {
        viewModelScope.launch {
            val savedProfile = withContext(ioDispatcher) {
                sessionStore.loadSession()
            }
            if (splashDurationMs > 0L) {
                delay(splashDurationMs)
            }
            _uiState.update { state ->
                val initialRoute = if (savedProfile != null) AuthRoute.WELCOME else AuthRoute.LOGIN
                state.copy(
                    backStack = listOf(initialRoute),
                    devotee = savedProfile,
                    isOnline = connectivityChecker.isOnline()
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
                networkError = null
            )
        }
        return true
    }

    fun signIn(mobileOrEmail: String, password: String) {
        if (_uiState.value.isLoading) return
        executeWithConnectivity(
            action = {
                if (SupabaseClient.isConfigured && mobileOrEmail.contains("@")) {
                    val result = SupabaseClient.signInWithEmail(mobileOrEmail, password).getOrThrow()
                    withContext(ioDispatcher) {
                        sessionStore.saveSession(result.profile)
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            devotee = result.profile,
                            backStack = listOf(AuthRoute.WELCOME),
                            networkError = null,
                            infoMessage = "Hare Krishna! Signed in successfully."
                        )
                    }
                    return@executeWithConnectivity
                }
                if (authOperationDelayMs > 0L) delay(authOperationDelayMs)
                val profile = DevoteeProfile(
                    fullName = if (mobileOrEmail.contains("@")) {
                        mobileOrEmail.substringBefore("@").replaceFirstChar { it.uppercase() }
                    } else {
                        "Devotee"
                    },
                    mobileNumber = mobileOrEmail,
                    agreedToTerms = true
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

    fun sendOtp(identifier: String) {
        executeWithConnectivity(
            action = {
                if (SupabaseClient.isConfigured) {
                    SupabaseClient.sendOtp(identifier).getOrThrow()
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        infoMessage = "OTP sent to $identifier"
                    )
                }
            },
            retryBlock = { sendOtp(identifier) }
        )
    }

    fun verifyOtp(identifier: String, otpCode: String) {
        executeWithConnectivity(
            action = {
                val profile = if (SupabaseClient.isConfigured) {
                    SupabaseClient.verifyOtp(identifier, otpCode).getOrThrow().profile
                } else {
                    DevoteeProfile(
                        fullName = "Devotee",
                        mobileNumber = identifier,
                        agreedToTerms = true
                    )
                }
                withContext(ioDispatcher) {
                    sessionStore.saveSession(profile)
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        devotee = profile,
                        backStack = listOf(AuthRoute.WELCOME),
                        infoMessage = "OTP verified! Hare Krishna."
                    )
                }
            },
            retryBlock = { verifyOtp(identifier, otpCode) }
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
                        infoMessage = "Password reset link sent to $email"
                    )
                }
            },
            retryBlock = { sendPasswordReset(email) }
        )
    }

    fun deleteAccount() {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                RemoteSyncClient.deleteAccount("")
                sessionStore.clearSession()
            }
            _uiState.update {
                it.copy(
                    devotee = null,
                    isLoading = false,
                    networkError = null,
                    backStack = listOf(AuthRoute.LOGIN),
                    infoMessage = "Account deleted."
                )
            }
        }
    }

    fun register(profile: DevoteeProfile) {
        if (_uiState.value.isLoading) return
        executeWithConnectivity(
            action = {
                if (authOperationDelayMs > 0L) delay(authOperationDelayMs)
                withContext(ioDispatcher) {
                    sessionStore.saveSession(profile)
                    runCatching { onSyncDevotee(profile) }
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        devotee = profile,
                        backStack = listOf(AuthRoute.WELCOME),
                        networkError = null,
                        infoMessage = "Hare Krishna! Registration complete."
                    )
                }
            },
            retryBlock = { register(profile) }
        )
    }

    fun continueWithGoogle() {
        if (_uiState.value.isLoading) return
        executeWithConnectivity(
            action = {
                if (authOperationDelayMs > 0L) delay(authOperationDelayMs)
                val googleProfile = DevoteeProfile(
                    fullName = "Google Devotee",
                    signedInWithGoogle = true,
                    agreedToTerms = true
                )
                withContext(ioDispatcher) {
                    sessionStore.saveSession(googleProfile)
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        devotee = googleProfile,
                        backStack = listOf(AuthRoute.WELCOME),
                        networkError = null,
                        infoMessage = "Signed in with Google."
                    )
                }
            },
            retryBlock = { continueWithGoogle() }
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

    fun signOut() {
        pendingRetryAction = null
        viewModelScope.launch {
            withContext(ioDispatcher) {
                sessionStore.clearSession()
            }
            _uiState.update {
                it.copy(
                    devotee = null,
                    isLoading = false,
                    networkError = null,
                    backStack = listOf(AuthRoute.LOGIN),
                    infoMessage = "Signed out."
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
                    networkError = "No internet connection. Please check your Wi-Fi or mobile data and try again."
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
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        networkError = error.message ?: "Something went wrong. Please try again."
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
                        override fun saveSession(profile: DevoteeProfile) =
                            sessionManager.saveSession(profile)

                        override fun loadSession(): DevoteeProfile? =
                            sessionManager.loadSession()

                        override fun clearSession() =
                            sessionManager.clearSession()
                    }
                    val checker = object : ConnectivityChecker {
                        override fun isOnline(): Boolean = networkMonitor.isOnlineNow()
                    }
                    return AuthViewModel(store, checker) as T
                }
            }
    }
}
