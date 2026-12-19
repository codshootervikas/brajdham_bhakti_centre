package com.vikas.brajdhambhakticentre.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.vikas.brajdhambhakticentre.ui.theme.BrajdhamBhaktiCentreTheme

@Composable
fun DevoteeWelcomeScreen(
    devotee: DevoteeProfile,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    onDeleteAccount: (() -> Unit)? = null
) {
    var showDeleteConfirm by remember {
        mutableStateOf(false)
    }

    if (showDeleteConfirm && onDeleteAccount != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Account?") },
            text = {
                Text("This will permanently remove your devotee profile and sadhana records. Are you sure?")
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
    val displayName = devotee.spiritualName.ifBlank {
        devotee.fullName.ifBlank { "Devotee" }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
        ) {
            DeityHeroBanner(
                title = "Hare Krishna, $displayName \uD83D\uDE4F",
                subtitle = "Welcome to Brajdham Bhakti Centre",
                height = 240.dp
            )

            ResponsiveFormContainer {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Devotee Profile",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                            if (devotee.fullName.isNotBlank()) {
                                ProfileRow(label = "Full Name", value = devotee.fullName)
                            }
                            if (devotee.mobileNumber.isNotBlank()) {
                                ProfileRow(label = "Mobile Number", value = devotee.mobileNumber)
                            }
                            if (devotee.spiritualName.isNotBlank()) {
                                ProfileRow(label = "Spiritual Name", value = devotee.spiritualName)
                            }
                            if (devotee.city.isNotBlank()) {
                                ProfileRow(label = "City", value = devotee.city)
                            }
                            devotee.spiritualJourney?.let {
                                ProfileRow(label = "Spiritual Journey", value = it.label)
                            }
                            if (devotee.dailyJapaRounds.isNotBlank()) {
                                ProfileRow(label = "Daily Japa Rounds", value = devotee.dailyJapaRounds)
                            }
                            if (devotee.preferredLanguage.isNotBlank()) {
                                ProfileRow(label = "Preferred Language", value = devotee.preferredLanguage)
                            }
                            if (devotee.signedInWithGoogle) {
                                ProfileRow(label = "Auth Provider", value = "Google Sign-In")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text(
                            text = "Sign Out",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }

                    if (onDeleteAccount != null) {
                        androidx.compose.material3.TextButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Delete Account",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Preview(name = "Devotee Welcome Preview", showSystemUi = true)
@Composable
private fun DevoteeWelcomeScreenPreview() {
    BrajdhamBhaktiCentreTheme {
        DevoteeWelcomeScreen(
            devotee = DevoteeProfile(
                fullName = "Vikas Sharma",
                mobileNumber = "9876543210",
                spiritualName = "Vrindavan Das",
                city = "Vrindavan",
                spiritualJourney = SpiritualJourneyStage.PRACTISING_DEVOTEE,
                dailyJapaRounds = "16 rounds",
                preferredLanguage = "Hindi (हिन्दी)",
                agreedToTerms = true
            ),
            onSignOut = {}
        )
    }
}
