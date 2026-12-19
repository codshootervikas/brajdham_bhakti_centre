package com.vikas.brajdhambhakticentre.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.vikas.brajdhambhakticentre.ui.theme.BrajdhamBhaktiCentreTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(
    onRegisterSubmit: (DevoteeProfile) -> Unit,
    onContinueWithGoogle: () -> Unit,
    onNavigateToLogin: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    isOnline: Boolean = true,
    networkError: String? = null,
    onRetry: () -> Unit = {},
    onDismissError: () -> Unit = {}
) {
    var fullName by rememberSaveable { mutableStateOf("") }
    var mobileNumber by rememberSaveable { mutableStateOf("") }
    var spiritualName by rememberSaveable { mutableStateOf("") }
    var city by rememberSaveable { mutableStateOf("") }
    var selectedJourney by rememberSaveable { mutableStateOf<SpiritualJourneyStage?>(null) }
    var dailyJapaRounds by rememberSaveable { mutableStateOf("") }
    var preferredLanguage by rememberSaveable { mutableStateOf("") }
    var agreedToTerms by rememberSaveable { mutableStateOf(false) }

    var japaMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var languageMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var showTermsDialog by rememberSaveable { mutableStateOf(false) }
    var showErrors by rememberSaveable { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current

    val isFullNameValid = fullName.trim().length >= 2
    val cleanedDigits = mobileNumber.filter { it.isDigit() }
    val isMobileValid = cleanedDigits.length in 10..15
    val isJourneySelected = selectedJourney != null
    val isFormValid = isFullNameValid && isMobileValid && agreedToTerms

    if (showTermsDialog) {
        TermsAndPrivacyDialog(onDismiss = { showTermsDialog = false })
    }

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
                subtitle = "Begin your spiritual journey",
                height = 195.dp,
                onBackClick = if (!isLoading) onNavigateToLogin else null
            )

            ResponsiveFormContainer {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OfflineStatusStrip(isOnline = isOnline)

                    NetworkErrorBanner(
                        errorMessage = networkError,
                        onRetry = onRetry,
                        onDismiss = onDismissError
                    )

                    ContinueWithGoogleButton(
                        onClick = {
                            focusManager.clearFocus()
                            onContinueWithGoogle()
                        },
                        text = "Continue with Google",
                        enabled = !isLoading,
                        isLoading = isLoading
                    )

                    OrDivider(
                        label = "or fill devotee details",
                        modifier = Modifier.padding(vertical = 2.dp)
                    )

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        enabled = !isLoading,
                        label = { Text("Full Name *") },
                        placeholder = { Text("Enter your full name") },
                        leadingIcon = {
                            Icon(imageVector = Icons.Outlined.Person, contentDescription = null)
                        },
                        isError = showErrors && !isFullNameValid,
                        supportingText = if (showErrors && !isFullNameValid) {
                            { Text("Full Name must be at least 2 characters") }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = mobileNumber,
                        onValueChange = { mobileNumber = it },
                        enabled = !isLoading,
                        label = { Text("Mobile Number *") },
                        placeholder = { Text("Enter 10-digit mobile number") },
                        leadingIcon = {
                            Icon(imageVector = Icons.Outlined.Phone, contentDescription = null)
                        },
                        isError = showErrors && !isMobileValid,
                        supportingText = if (showErrors && !isMobileValid) {
                            { Text("Enter a valid 10–15 digit mobile number") }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Phone,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = spiritualName,
                        onValueChange = { spiritualName = it },
                        enabled = !isLoading,
                        label = { Text("Spiritual Name (Optional)") },
                        placeholder = { Text("e.g., Krishna Das / Radha Devi Dasi") },
                        leadingIcon = {
                            Icon(imageVector = Icons.Outlined.Star, contentDescription = null)
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = city,
                        onValueChange = { city = it },
                        enabled = !isLoading,
                        label = { Text("City") },
                        placeholder = { Text("Enter your city") },
                        leadingIcon = {
                            Icon(imageVector = Icons.Outlined.LocationOn, contentDescription = null)
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { focusManager.clearFocus() }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Spiritual Journey Section
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Text(
                            text = "Spiritual Journey",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        SpiritualJourneyStage.entries.forEach { stage ->
                            val isSelected = selectedJourney == stage
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(enabled = !isLoading) { selectedJourney = stage }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { if (!isLoading) selectedJourney = stage },
                                        enabled = !isLoading
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stage.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        if (showErrors && !isJourneySelected) {
                            Text(
                                text = "Tip: Select your current stage to personalize guidance",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Daily Japa Rounds Dropdown
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Daily Japa Rounds",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        ExposedDropdownMenuBox(
                            expanded = japaMenuExpanded && !isLoading,
                            onExpandedChange = { if (!isLoading) japaMenuExpanded = !japaMenuExpanded }
                        ) {
                            OutlinedTextField(
                                value = dailyJapaRounds,
                                onValueChange = {},
                                readOnly = true,
                                enabled = !isLoading,
                                placeholder = { Text("Select rounds") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(
                                        expanded = japaMenuExpanded && !isLoading
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = japaMenuExpanded && !isLoading,
                                onDismissRequest = { japaMenuExpanded = false }
                            ) {
                                dailyJapaRoundOptions.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option) },
                                        onClick = {
                                            dailyJapaRounds = option
                                            japaMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Preferred Language Dropdown
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Preferred Language",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        ExposedDropdownMenuBox(
                            expanded = languageMenuExpanded && !isLoading,
                            onExpandedChange = {
                                if (!isLoading) languageMenuExpanded = !languageMenuExpanded
                            }
                        ) {
                            OutlinedTextField(
                                value = preferredLanguage,
                                onValueChange = {},
                                readOnly = true,
                                enabled = !isLoading,
                                placeholder = { Text("Select language") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(
                                        expanded = languageMenuExpanded && !isLoading
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = languageMenuExpanded && !isLoading,
                                onDismissRequest = { languageMenuExpanded = false }
                            ) {
                                preferredLanguageOptions.forEach { language ->
                                    DropdownMenuItem(
                                        text = { Text(language) },
                                        onClick = {
                                            preferredLanguage = language
                                            languageMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Terms & Privacy Policy Checkbox
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !isLoading) { agreedToTerms = !agreedToTerms }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = agreedToTerms,
                                onCheckedChange = { if (!isLoading) agreedToTerms = it },
                                enabled = !isLoading
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            val termsText = buildAnnotatedString {
                                append("I agree to the ")
                                withStyle(
                                    SpanStyle(
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        textDecoration = TextDecoration.Underline
                                    )
                                ) {
                                    append("Terms & Privacy Policy")
                                }
                            }
                            Text(
                                text = termsText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.clickable(enabled = !isLoading) {
                                    showTermsDialog = true
                                }
                            )
                        }
                        if (showErrors && !agreedToTerms) {
                            Text(
                                text = "Please agree to the Terms & Privacy Policy to continue",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            showErrors = true
                            if (isFormValid) {
                                onRegisterSubmit(
                                    DevoteeProfile(
                                        fullName = fullName.trim(),
                                        mobileNumber = mobileNumber.trim(),
                                        spiritualName = spiritualName.trim(),
                                        city = city.trim(),
                                        spiritualJourney = selectedJourney,
                                        dailyJapaRounds = dailyJapaRounds,
                                        preferredLanguage = preferredLanguage,
                                        agreedToTerms = agreedToTerms
                                    )
                                )
                            }
                        },
                        enabled = !isLoading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Creating Profile...",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                        } else {
                            Text(
                                text = "Register & Begin Journey",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Already registered?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = onNavigateToLogin,
                            enabled = !isLoading
                        ) {
                            Text(
                                text = "Sign In",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Register Screen Light", showSystemUi = true)
@Composable
private fun RegisterScreenPreview() {
    BrajdhamBhaktiCentreTheme(darkTheme = false) {
        RegisterScreen(
            onRegisterSubmit = {},
            onContinueWithGoogle = {},
            onNavigateToLogin = {}
        )
    }
}
