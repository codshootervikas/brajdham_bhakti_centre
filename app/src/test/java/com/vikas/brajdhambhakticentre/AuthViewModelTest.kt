package com.vikas.brajdhambhakticentre

import com.vikas.brajdhambhakticentre.ui.auth.AuthRoute
import com.vikas.brajdhambhakticentre.ui.auth.AuthViewModel
import com.vikas.brajdhambhakticentre.ui.auth.ConnectivityChecker
import com.vikas.brajdhambhakticentre.ui.auth.DevoteeProfile
import com.vikas.brajdhambhakticentre.ui.auth.SessionStore
import com.vikas.brajdhambhakticentre.ui.auth.SpiritualJourneyStage
import com.vikas.brajdhambhakticentre.ui.auth.isStrongPassword
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private class FakeSessionStore(initial: DevoteeProfile? = null) : SessionStore {
        var stored: DevoteeProfile? = initial
        override fun saveSession(
            profile: DevoteeProfile,
            userId: String,
            accessToken: String,
            refreshToken: String
        ) {
            stored = profile
        }
        override fun loadSession(): DevoteeProfile? = stored
        override fun clearSession() {
            stored = null
        }
    }

    private class FakeConnectivity(var online: Boolean = true) : ConnectivityChecker {
        override fun isOnline(): Boolean = online
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun startupWithNoSessionRoutesToLogin() {
        val vm = AuthViewModel(
            sessionStore = FakeSessionStore(null),
            connectivityChecker = FakeConnectivity(true),
            ioDispatcher = testDispatcher,
            splashDurationMs = 0L,
            authOperationDelayMs = 0L
        )
        assertEquals(AuthRoute.LOGIN, vm.uiState.value.currentRoute)
        assertNull(vm.uiState.value.devotee)
    }

    @Test
    fun startupWithCompletedSessionRoutesToWelcome() {
        val saved = DevoteeProfile(
            fullName = "Radha Das",
            mobileNumber = "9876543210",
            registrationCompleted = true
        )
        val vm = AuthViewModel(
            sessionStore = FakeSessionStore(saved),
            connectivityChecker = FakeConnectivity(true),
            ioDispatcher = testDispatcher,
            splashDurationMs = 0L,
            authOperationDelayMs = 0L
        )
        assertEquals(AuthRoute.WELCOME, vm.uiState.value.currentRoute)
        assertEquals("Radha Das", vm.uiState.value.devotee?.fullName)
    }

    @Test
    fun startupWithIncompleteSessionClearsAndRoutesToLogin() {
        val incomplete = DevoteeProfile(
            fullName = "Radha Das",
            email = "radha@example.com",
            registrationCompleted = false
        )
        val store = FakeSessionStore(incomplete)
        val vm = AuthViewModel(
            sessionStore = store,
            connectivityChecker = FakeConnectivity(true),
            ioDispatcher = testDispatcher,
            splashDurationMs = 0L,
            authOperationDelayMs = 0L
        )
        assertEquals(AuthRoute.LOGIN, vm.uiState.value.currentRoute)
        assertNull(store.stored)
    }

    @Test
    fun navigateToRegisterAndBackPopsBackStack() {
        val vm = AuthViewModel(
            sessionStore = FakeSessionStore(null),
            connectivityChecker = FakeConnectivity(true),
            ioDispatcher = testDispatcher,
            splashDurationMs = 0L,
            authOperationDelayMs = 0L
        )
        vm.navigateTo(AuthRoute.REGISTER)
        assertEquals(AuthRoute.REGISTER, vm.uiState.value.currentRoute)
        assertTrue(vm.uiState.value.canNavigateBack)

        val handled = vm.navigateBack()
        assertTrue(handled)
        assertEquals(AuthRoute.LOGIN, vm.uiState.value.currentRoute)
        assertFalse(vm.uiState.value.canNavigateBack)
    }

    @Test
    fun offlineRegisterShowsErrorAndRetrySucceedsWhenBackOnline() {
        val store = FakeSessionStore(null)
        val connectivity = FakeConnectivity(online = false)
        val vm = AuthViewModel(
            sessionStore = store,
            connectivityChecker = connectivity,
            ioDispatcher = testDispatcher,
            splashDurationMs = 0L,
            authOperationDelayMs = 0L,
            onSyncDevotee = {}
        )
        val profile = DevoteeProfile(
            fullName = "Vikas Sharma",
            mobileNumber = "9876543210",
            city = "Vrindavan",
            spiritualJourney = SpiritualJourneyStage.PRACTISING_DEVOTEE,
            dailyJapaRounds = "16 rounds",
            preferredLanguage = "Hindi (हिन्दी)",
            agreedToTerms = true
        )

        vm.register(profile)
        assertNotNull(vm.uiState.value.networkError)
        assertNull(store.stored)

        connectivity.online = true
        vm.retryLastAction()

        assertNull(vm.uiState.value.networkError)
        assertEquals(AuthRoute.WELCOME, vm.uiState.value.currentRoute)
        assertTrue(store.stored?.registrationCompleted == true)
    }

    @Test
    fun signOutClearsSessionAndReturnsToLogin() {
        val store = FakeSessionStore(
            DevoteeProfile(fullName = "Devotee", agreedToTerms = true, registrationCompleted = true)
        )
        val vm = AuthViewModel(
            sessionStore = store,
            connectivityChecker = FakeConnectivity(true),
            ioDispatcher = testDispatcher,
            splashDurationMs = 0L,
            authOperationDelayMs = 0L
        )
        assertEquals(AuthRoute.WELCOME, vm.uiState.value.currentRoute)

        vm.signOut()
        assertNull(store.stored)
        assertNull(vm.uiState.value.devotee)
        assertEquals(AuthRoute.LOGIN, vm.uiState.value.currentRoute)
    }

    @Test
    fun incompleteRegistrationCannotBypassToWelcome() {
        val vm = AuthViewModel(
            sessionStore = FakeSessionStore(null),
            connectivityChecker = FakeConnectivity(true),
            ioDispatcher = testDispatcher,
            splashDurationMs = 0L,
            authOperationDelayMs = 0L
        )
        vm.navigateTo(AuthRoute.COMPLETE_REGISTRATION)
        assertEquals(AuthRoute.COMPLETE_REGISTRATION, vm.uiState.value.currentRoute)
        vm.navigateTo(AuthRoute.WELCOME)
        assertEquals(AuthRoute.COMPLETE_REGISTRATION, vm.uiState.value.currentRoute)
    }

    @Test
    fun suspendedAccountIsBlockedOnStartup() {
        val suspended = DevoteeProfile(
            fullName = "Suspended Devotee",
            registrationCompleted = true,
            accountStatus = "suspended"
        )
        val store = FakeSessionStore(suspended)
        val vm = AuthViewModel(
            sessionStore = store,
            connectivityChecker = FakeConnectivity(true),
            ioDispatcher = testDispatcher,
            splashDurationMs = 0L,
            authOperationDelayMs = 0L
        )
        assertEquals(AuthRoute.LOGIN, vm.uiState.value.currentRoute)
        assertNull(store.stored)
    }

    @Test
    fun strongPasswordRequiresEightCharsLettersAndDigits() {
        assertFalse(isStrongPassword("short1"))
        assertFalse(isStrongPassword("onlyletters"))
        assertFalse(isStrongPassword("12345678"))
        assertTrue(isStrongPassword("Krishna108"))
    }

    @Test
    fun signInRejectsNameWithoutEmailOrMobile() {
        val vm = AuthViewModel(
            sessionStore = FakeSessionStore(null),
            connectivityChecker = FakeConnectivity(true),
            ioDispatcher = testDispatcher,
            splashDurationMs = 0L,
            authOperationDelayMs = 0L
        )
        vm.signIn("Vikas Sharma", "Krishna108")
        assertEquals(AuthRoute.LOGIN, vm.uiState.value.currentRoute)
        assertEquals("Please enter a valid mobile number.", vm.uiState.value.networkError)
    }

    @Test
    fun signInRejectsEmptyPasswordWithFriendlyMessage() {
        val vm = AuthViewModel(
            sessionStore = FakeSessionStore(null),
            connectivityChecker = FakeConnectivity(true),
            ioDispatcher = testDispatcher,
            splashDurationMs = 0L,
            authOperationDelayMs = 0L
        )
        vm.signIn("+919876543210", "")
        assertEquals(AuthRoute.LOGIN, vm.uiState.value.currentRoute)
        assertEquals("Please enter your password.", vm.uiState.value.networkError)
    }
}
