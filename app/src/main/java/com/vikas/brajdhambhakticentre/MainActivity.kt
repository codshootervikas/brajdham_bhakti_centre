package com.vikas.brajdhambhakticentre

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.vikas.brajdhambhakticentre.ui.auth.AuthRoute
import com.vikas.brajdhambhakticentre.ui.auth.AuthViewModel
import com.vikas.brajdhambhakticentre.ui.auth.DevoteeProfile
import com.vikas.brajdhambhakticentre.ui.auth.LoginScreen
import com.vikas.brajdhambhakticentre.ui.auth.RegisterScreen
import com.vikas.brajdhambhakticentre.ui.auth.SplashScreen
import com.vikas.brajdhambhakticentre.ui.home.MainAppShell
import com.vikas.brajdhambhakticentre.ui.theme.BrajdhamBhaktiCentreTheme
import com.vikas.brajdhambhakticentre.util.NetworkMonitor
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val authViewModel: AuthViewModel by viewModels {
        AuthViewModel.factory(applicationContext as Application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BrajdhamBhaktiCentreTheme {
                BrajdhamAuthApp(viewModel = authViewModel)
            }
        }
    }
}

@Composable
fun BrajdhamAuthApp(viewModel: AuthViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val networkMonitor = remember(context) { NetworkMonitor(context.applicationContext) }
    LaunchedEffect(networkMonitor) {
        networkMonitor.isOnlineFlow.collect { isOnline ->
            viewModel.updateConnectivity(isOnline)
        }
    }

    LaunchedEffect(uiState.infoMessage) {
        val message = uiState.infoMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearInfoMessage()
    }

    BackHandler(enabled = uiState.canNavigateBack && uiState.currentRoute != AuthRoute.WELCOME) {
        viewModel.navigateBack()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedContent(
                targetState = uiState.currentRoute,
                transitionSpec = {
                    val isForward = targetState.ordinal >= initialState.ordinal
                    if (initialState == AuthRoute.SPLASH) {
                        fadeIn(animationSpec = tween(350)) togetherWith
                            fadeOut(animationSpec = tween(250))
                    } else if (isForward) {
                        (slideInHorizontally(animationSpec = tween(300)) { it / 3 } +
                            fadeIn(animationSpec = tween(300))) togetherWith
                            (slideOutHorizontally(animationSpec = tween(300)) { -it / 4 } +
                                fadeOut(animationSpec = tween(200)))
                    } else {
                        (slideInHorizontally(animationSpec = tween(300)) { -it / 3 } +
                            fadeIn(animationSpec = tween(300))) togetherWith
                            (slideOutHorizontally(animationSpec = tween(300)) { it / 4 } +
                                fadeOut(animationSpec = tween(200)))
                    }
                },
                label = "brajdham_route_transition"
            ) { route ->
                when (route) {
                    AuthRoute.SPLASH -> {
                        SplashScreen()
                    }

                    AuthRoute.LOGIN -> {
                        LoginScreen(
                            onSignIn = { mobileOrEmail, password ->
                                viewModel.signIn(mobileOrEmail, password)
                            },
                            onContinueWithGoogle = {
                                viewModel.continueWithGoogle()
                            },
                            onNavigateToRegister = {
                                viewModel.navigateTo(AuthRoute.REGISTER)
                            },
                            isLoading = uiState.isLoading,
                            isOnline = uiState.isOnline,
                            networkError = uiState.networkError,
                            onRetry = { viewModel.retryLastAction() },
                            onDismissError = { viewModel.dismissNetworkError() },
                            onForgotPassword = { email -> viewModel.sendPasswordReset(email) },
                            onSendOtp = { id -> viewModel.sendOtp(id) },
                            onVerifyOtp = { id, code -> viewModel.verifyOtp(id, code) }
                        )
                    }

                    AuthRoute.REGISTER -> {
                        RegisterScreen(
                            onRegisterSubmit = { profile ->
                                viewModel.register(profile)
                            },
                            onContinueWithGoogle = {
                                viewModel.continueWithGoogle()
                            },
                            onNavigateToLogin = {
                                viewModel.navigateBack()
                            },
                            isLoading = uiState.isLoading,
                            isOnline = uiState.isOnline,
                            networkError = uiState.networkError,
                            onRetry = { viewModel.retryLastAction() },
                            onDismissError = { viewModel.dismissNetworkError() }
                        )
                    }

                    AuthRoute.WELCOME -> {
                        MainAppShell(
                            devotee = uiState.devotee ?: DevoteeProfile(),
                            onSignOut = { viewModel.signOut() },
                            onDeleteAccount = { viewModel.deleteAccount() },
                            onShowSnackbar = { msg ->
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(msg)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
