package com.vikas.brajdhambhakticentre.ui.auth

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Email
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompleteProfileScreen(
    initialProfile: DevoteeProfile,
    onSubmitProfile: (DevoteeProfile, String) -> Unit,
    onSwitchAccountOrSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    isEditing: Boolean = false,
    isManualRegistration: Boolean = false,
    isLoading: Boolean = false,
    isOnline: Boolean = true,
    networkError: String? = null,
    onRetry: () -> Unit = {},
    onDismissError: () -> Unit = {}
) {
    var fullName by rememberSaveable(initialProfile.fullName) { mutableStateOf(initialProfile.fullName) }
    var email by rememberSaveable(initialProfile.email) { mutableStateOf(initialProfile.email) }
    var mobileNumber by rememberSaveable(initialProfile.mobileNumber) { mutableStateOf(initialProfile.mobileNumber) }
    var dateOfBirth by rememberSaveable(initialProfile.dateOfBirth) { mutableStateOf(initialProfile.dateOfBirth) }
    var gender by rememberSaveable(initialProfile.gender) { mutableStateOf(initialProfile.gender) }
    var city by rememberSaveable(initialProfile.city) { mutableStateOf(initialProfile.city) }
    var state by rememberSaveable(initialProfile.state) { mutableStateOf(initialProfile.state) }
    var country by rememberSaveable(initialProfile.country) {
        mutableStateOf(initialProfile.country.ifBlank { "India" })
    }
    var preferredLanguage by rememberSaveable(initialProfile.preferredLanguage) {
        mutableStateOf(initialProfile.preferredLanguage)
    }

    var spiritualName by rememberSaveable(initialProfile.spiritualName) { mutableStateOf(initialProfile.spiritualName) }
    var associatedTemple by rememberSaveable(initialProfile.associatedTemple) {
        mutableStateOf(initialProfile.associatedTemple)
    }
    var dailyJapaRounds by rememberSaveable(initialProfile.dailyJapaRounds) {
        mutableStateOf(initialProfile.dailyJapaRounds)
    }
    var mentorName by rememberSaveable(initialProfile.mentorName) { mutableStateOf(initialProfile.mentorName) }
    var spiritualInterests by rememberSaveable(initialProfile.spiritualInterests) {
        mutableStateOf(initialProfile.spiritualInterests)
    }
    var selectedJourney by rememberSaveable { mutableStateOf(initialProfile.spiritualJourney) }

    var agreedToTerms by rememberSaveable { mutableStateOf(initialProfile.agreedToTerms) }
    var acceptedPrivacy by rememberSaveable { mutableStateOf(initialProfile.acceptedPrivacyPolicy) }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }

    var genderExpanded by rememberSaveable { mutableStateOf(false) }
    var languageExpanded by rememberSaveable { mutableStateOf(false) }
    var japaExpanded by rememberSaveable { mutableStateOf(false) }
    var showTermsDialog by rememberSaveable { mutableStateOf(false) }
    var showErrors by rememberSaveable { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current

    val isFullNameValid = fullName.trim().length >= 2
    val isEmailValid = !isManualRegistration || (email.trim().contains("@") && email.trim().contains("."))
    val digits = mobileNumber.filter { it.isDigit() }
    val isMobileValid = digits.length in 10..15
    val isCityValid = city.trim().isNotEmpty()
    val isStateValid = state.trim().isNotEmpty()
    val isLanguageValid = preferredLanguage.isNotBlank()
    val isPasswordValid = isEditing || (isStrongPassword(password) && password == confirmPassword)
    val isConsentValid = isEditing || (agreedToTerms && acceptedPrivacy)
    val isFormValid = isFullNameValid && isEmailValid && isMobileValid && isCityValid && isStateValid &&
        isLanguageValid && isPasswordValid && isConsentValid

    if (!isEditing) {
        BackHandler(enabled = !isLoading) {
            onSwitchAccountOrSignOut()
        }
    }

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
                title = if (isEditing) "Edit Devotee Profile" else "Complete Your Profile \uD83D\uDE4F",
                subtitle = if (isEditing) {
                    "Update your personal and spiritual details"
                } else {
                    "Hare Krishna! Please complete your details to continue"
                },
                height = 185.dp,
                onBackClick = if (!isLoading) onSwitchAccountOrSignOut else null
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

                    Text(
                        text = "Personal Details",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        enabled = !isLoading,
                        label = { Text("Full Name *") },
                        leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                        isError = showErrors && !isFullNameValid,
                        supportingText = if (showErrors && !isFullNameValid) {
                            { Text("Full Name is required (min 2 characters)") }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (isManualRegistration || email.isNotBlank()) {
                        OutlinedTextField(
                            value = email,
                            onValueChange = { if (isManualRegistration) email = it },
                            readOnly = !isManualRegistration,
                            enabled = if (isManualRegistration) !isLoading else false,
                            label = {
                                Text(
                                    if (isManualRegistration) "Email Address *"
                                    else "Email Address (Verified via Google)"
                                )
                            },
                            placeholder = if (isManualRegistration) { { Text("you@gmail.com") } } else null,
                            leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
                            isError = isManualRegistration && showErrors && !isEmailValid,
                            supportingText = if (isManualRegistration && showErrors && !isEmailValid) {
                                { Text("Enter a valid email address") }
                            } else null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = mobileNumber,
                        onValueChange = { mobileNumber = it },
                        enabled = !isLoading,
                        label = { Text("Mobile Number *") },
                        placeholder = { Text("10-digit mobile number") },
                        leadingIcon = { Icon(Icons.Outlined.Phone, contentDescription = null) },
                        isError = showErrors && !isMobileValid,
                        supportingText = if (showErrors && !isMobileValid) {
                            { Text("Enter a valid 10–15 digit mobile number") }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Phone,
                            imeAction = ImeAction.Next
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val context = androidx.compose.ui.platform.LocalContext.current
                        val openDobPicker = {
                            if (!isLoading) {
                                val cal = java.util.Calendar.getInstance()
                                val parts = dateOfBirth.split("/")
                                val initDay = parts.getOrNull(0)?.toIntOrNull() ?: cal.get(java.util.Calendar.DAY_OF_MONTH)
                                val initMonth = (parts.getOrNull(1)?.toIntOrNull()?.minus(1)) ?: cal.get(java.util.Calendar.MONTH)
                                val initYear = parts.getOrNull(2)?.toIntOrNull() ?: (cal.get(java.util.Calendar.YEAR) - 20)
                                android.app.DatePickerDialog(
                                    context,
                                    { _, year, month0, dayOfMonth ->
                                        dateOfBirth = String.format(
                                            java.util.Locale.US,
                                            "%02d/%02d/%04d",
                                            dayOfMonth,
                                            month0 + 1,
                                            year
                                        )
                                    },
                                    initYear,
                                    initMonth,
                                    initDay
                                ).apply {
                                    datePicker.maxDate = System.currentTimeMillis()
                                    show()
                                }
                            }
                        }

                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier
                                .weight(1f)
                                .clickable(enabled = !isLoading) { openDobPicker() }
                        ) {
                            OutlinedTextField(
                                value = dateOfBirth,
                                onValueChange = {},
                                readOnly = true,
                                enabled = !isLoading,
                                label = { Text("Date of Birth") },
                                placeholder = { Text("DD/MM/YYYY") },
                                trailingIcon = {
                                    androidx.compose.material3.IconButton(
                                        onClick = openDobPicker,
                                        enabled = !isLoading
                                    ) {
                                        Icon(
                                            imageVector = androidx.compose.material.icons.Icons.Outlined.DateRange,
                                            contentDescription = "Select Date of Birth"
                                        )
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        ExposedDropdownMenuBox(
                            expanded = genderExpanded && !isLoading,
                            onExpandedChange = { if (!isLoading) genderExpanded = !genderExpanded },
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = gender,
                                onValueChange = {},
                                readOnly = true,
                                enabled = !isLoading,
                                label = { Text("Gender") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = genderExpanded)
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = genderExpanded && !isLoading,
                                onDismissRequest = { genderExpanded = false }
                            ) {
                                genderOptions.forEach { opt ->
                                    DropdownMenuItem(
                                        text = { Text(opt) },
                                        onClick = {
                                            gender = opt
                                            genderExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = city,
                            onValueChange = { city = it },
                            enabled = !isLoading,
                            label = { Text("City *") },
                            leadingIcon = { Icon(Icons.Outlined.LocationOn, contentDescription = null) },
                            isError = showErrors && !isCityValid,
                            supportingText = if (showErrors && !isCityValid) {
                                { Text("City is required") }
                            } else null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )

                        OutlinedTextField(
                            value = state,
                            onValueChange = { state = it },
                            enabled = !isLoading,
                            label = { Text("State *") },
                            isError = showErrors && !isStateValid,
                            supportingText = if (showErrors && !isStateValid) {
                                { Text("State is required") }
                            } else null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = country,
                        onValueChange = { country = it },
                        enabled = !isLoading,
                        label = { Text("Country") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    ExposedDropdownMenuBox(
                        expanded = languageExpanded && !isLoading,
                        onExpandedChange = { if (!isLoading) languageExpanded = !languageExpanded }
                    ) {
                        OutlinedTextField(
                            value = preferredLanguage,
                            onValueChange = {},
                            readOnly = true,
                            enabled = !isLoading,
                            label = { Text("Preferred Language *") },
                            placeholder = { Text("Select language") },
                            isError = showErrors && !isLanguageValid,
                            supportingText = if (showErrors && !isLanguageValid) {
                                { Text("Please select your preferred language") }
                            } else null,
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = languageExpanded)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = languageExpanded && !isLoading,
                            onDismissRequest = { languageExpanded = false }
                        ) {
                            preferredLanguageOptions.forEach { lang ->
                                DropdownMenuItem(
                                    text = { Text(lang) },
                                    onClick = {
                                        preferredLanguage = lang
                                        languageExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Spiritual Details (Optional)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )

                    OutlinedTextField(
                        value = spiritualName,
                        onValueChange = { spiritualName = it },
                        enabled = !isLoading,
                        label = { Text("Spiritual Name") },
                        leadingIcon = { Icon(Icons.Outlined.Star, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = associatedTemple,
                        onValueChange = { associatedTemple = it },
                        enabled = !isLoading,
                        label = { Text("Associated Temple or Bhakti Centre") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    ExposedDropdownMenuBox(
                        expanded = japaExpanded && !isLoading,
                        onExpandedChange = { if (!isLoading) japaExpanded = !japaExpanded }
                    ) {
                        OutlinedTextField(
                            value = dailyJapaRounds,
                            onValueChange = {},
                            readOnly = true,
                            enabled = !isLoading,
                            label = { Text("Daily Japa Rounds") },
                            placeholder = { Text("Select rounds") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = japaExpanded)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = japaExpanded && !isLoading,
                            onDismissRequest = { japaExpanded = false }
                        ) {
                            dailyJapaRoundOptions.forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text(opt) },
                                    onClick = {
                                        dailyJapaRounds = opt
                                        japaExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = mentorName,
                        onValueChange = { mentorName = it },
                        enabled = !isLoading,
                        label = { Text("Spiritual Mentor Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = spiritualInterests,
                        onValueChange = { spiritualInterests = it },
                        enabled = !isLoading,
                        label = { Text("Spiritual Interests") },
                        placeholder = { Text("e.g., Bhagavad Gita, Kirtan, Prasadam Seva") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Spiritual Experience Level",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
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
                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = !isLoading) { selectedJourney = stage }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { if (!isLoading) selectedJourney = stage }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stage.label, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    if (!isEditing) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Account Security",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        PasswordCreationSection(
                            password = password,
                            onPasswordChange = { password = it },
                            confirmPassword = confirmPassword,
                            onConfirmPasswordChange = { confirmPassword = it },
                            showErrors = showErrors,
                            enabled = !isLoading
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isLoading) { agreedToTerms = !agreedToTerms },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = agreedToTerms,
                                    onCheckedChange = { agreedToTerms = it },
                                    enabled = !isLoading
                                )
                                Text(
                                    text = "I accept the Terms & Conditions",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.clickable { showTermsDialog = true }
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isLoading) { acceptedPrivacy = !acceptedPrivacy },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = acceptedPrivacy,
                                    onCheckedChange = { acceptedPrivacy = it },
                                    enabled = !isLoading
                                )
                                Text(
                                    text = "I accept the Privacy Policy",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.clickable { showTermsDialog = true }
                                )
                            }
                            if (showErrors && !isConsentValid) {
                                Text(
                                    text = "Please accept both Terms & Conditions and Privacy Policy",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(start = 12.dp)
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            showErrors = true
                            if (isFormValid) {
                                onSubmitProfile(
                                    initialProfile.copy(
                                        fullName = fullName.trim(),
                                        email = email.trim(),
                                        mobileNumber = mobileNumber.trim(),
                                        dateOfBirth = dateOfBirth.trim(),
                                        gender = gender.trim(),
                                        city = city.trim(),
                                        state = state.trim(),
                                        country = country.trim().ifBlank { "India" },
                                        preferredLanguage = preferredLanguage,
                                        spiritualName = spiritualName.trim(),
                                        associatedTemple = associatedTemple.trim(),
                                        dailyJapaRounds = dailyJapaRounds,
                                        mentorName = mentorName.trim(),
                                        spiritualInterests = spiritualInterests.trim(),
                                        spiritualJourney = selectedJourney,
                                        agreedToTerms = agreedToTerms || isEditing,
                                        acceptedPrivacyPolicy = acceptedPrivacy || isEditing,
                                        registrationCompleted = true
                                    ),
                                    password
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
                            Text("Saving Profile...")
                        } else {
                            Text(
                                text = if (isEditing) "Save Profile Changes" else "Complete Registration",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }

                    if (!isEditing) {
                        TextButton(
                            onClick = onSwitchAccountOrSignOut,
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Use a different Google account")
                        }
                    }
                }
            }
        }
    }
}
