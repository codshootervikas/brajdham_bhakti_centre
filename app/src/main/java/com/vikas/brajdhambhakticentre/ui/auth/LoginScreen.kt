package com.vikas.brajdhambhakticentre.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.vikas.brajdhambhakticentre.ui.theme.BrajdhamBhaktiCentreTheme

@Composable
fun LoginScreen(
    onSignIn: (mobileOrEmail: String, password: String) -> Unit,
    onContinueWithGoogle: () -> Unit,
    onNavigateToRegister: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    isOnline: Boolean = true,
    networkError: String? = null,
    onRetry: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onForgotPassword: (String) -> Unit = {}
) {
    var mobileOrEmail by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    var showForgotDialog by rememberSaveable { mutableStateOf(false) }
    var activeAction by rememberSaveable { mutableStateOf("") }

    androidx.compose.runtime.LaunchedEffect(isLoading) {
        if (!isLoading) activeAction = ""
    }

    if (showForgotDialog) {
        var resetEmail by rememberSaveable { mutableStateOf(mobileOrEmail) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showForgotDialog = false },
            title = { Text("Reset Password") },
            text = {
                OutlinedTextField(
                    value = resetEmail,
                    onValueChange = { resetEmail = it },
                    label = { Text("Registered Email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (resetEmail.trim().isNotEmpty()) {
                            onForgotPassword(resetEmail.trim())
                            showForgotDialog = false
                        }
                    }
                ) { Text("Send Reset Link") }
            },
            dismissButton = {
                TextButton(onClick = { showForgotDialog = false }) { Text("Cancel") }
            }
        )
    }

    val focusManager = LocalFocusManager.current
    val trimmedIdentifier = mobileOrEmail.trim()
    val isEmail = trimmedIdentifier.contains("@")
    val digits = trimmedIdentifier.filter { it.isDigit() }
    val isMobileOrEmailValid = if (isEmail) {
        android.util.Patterns.EMAIL_ADDRESS.matcher(trimmedIdentifier).matches()
    } else {
        digits.length == 10 || (digits.length == 12 && digits.startsWith("91")) || (digits.length == 11 && digits.startsWith("0"))
    }
    val isPasswordNotEmpty = password.isNotBlank()

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
        ) {
            DeityHeroBanner(
                title = "Hare Krishna \uD83D\uDE4F",
                subtitle = "Welcome back to Brajdham Bhakti Centre",
                height = 230.dp
            )

            ResponsiveFormContainer {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OfflineStatusStrip(isOnline = isOnline)

                    NetworkErrorBanner(
                        errorMessage = networkError,
                        onRetry = onRetry,
                        onDismiss = onDismissError
                    )

                    Text(
                        text = "Sign in to continue your sadhana & satsang",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    OutlinedTextField(
                        value = mobileOrEmail,
                        onValueChange = { mobileOrEmail = it },
                        enabled = !isLoading,
                        label = { Text("Email Address or Mobile Number") },
                        placeholder = { Text("Enter email or mobile (+91 optional)") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Phone,
                                contentDescription = null
                            )
                        },
                        isError = showErrors && !isMobileOrEmailValid,
                        supportingText = if (showErrors && !isMobileOrEmailValid) {
                            {
                                Text(
                                    if (isEmail) "Please enter a valid email address."
                                    else "Please enter a valid mobile number."
                                )
                            }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        enabled = !isLoading,
                        label = { Text("Password *") },
                        placeholder = { Text("Enter password") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null
                            )
                        },
                        trailingIcon = {
                            TextButton(
                                onClick = { passwordVisible = !passwordVisible },
                                enabled = !isLoading
                            ) {
                                Text(
                                    text = if (passwordVisible) "Hide" else "Show",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        isError = showErrors && !isPasswordNotEmpty,
                        supportingText = if (showErrors && !isPasswordNotEmpty) {
                            { Text("Please enter your password.") }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                                showErrors = true
                                if (isMobileOrEmailValid && isPasswordNotEmpty) {
                                    onSignIn(trimmedIdentifier, password)
                                }
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { showForgotDialog = true },
                            enabled = !isLoading
                        ) {
                            Text("Forgot Password?")
                        }
                    }

                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            showErrors = true
                            if (isMobileOrEmailValid && isPasswordNotEmpty) {
                                activeAction = "login"
                                onSignIn(trimmedIdentifier, password)
                            }
                        },
                        enabled = !isLoading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        if (isLoading && activeAction == "login") {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Logging in...",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                        } else {
                            Text(
                                text = "Login",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }

                    OrDivider(
                        label = "or",
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    ContinueWithGoogleButton(
                        onClick = {
                            focusManager.clearFocus()
                            activeAction = "google"
                            onContinueWithGoogle()
                        },
                        enabled = !isLoading,
                        isLoading = isLoading && activeAction == "google"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "New to Brajdham Bhakti Centre?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = onNavigateToRegister,
                            enabled = !isLoading
                        ) {
                            Text(
                                text = "Register Now",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Login Screen Light", showSystemUi = true)
@Composable
private fun LoginScreenPreview() {
    BrajdhamBhaktiCentreTheme(darkTheme = false) {
        LoginScreen(
            onSignIn = { _, _ -> },
            onContinueWithGoogle = {},
            onNavigateToRegister = {}
        )
    }
}
