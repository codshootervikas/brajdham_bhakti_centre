package com.vikas.brajdhambhakticentre.ui.auth

enum class SpiritualJourneyStage(val label: String) {
    NEW_TO_SPIRITUALITY("New to spirituality"),
    INTERESTED_IN_KRISHNA("Interested in Krishna consciousness"),
    PRACTISING_DEVOTEE("Practising devotee"),
    INITIATED_DEVOTEE("Initiated devotee")
}

data class DevoteeProfile(
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val mobileNumber: String = "",
    val dateOfBirth: String = "",
    val gender: String = "",
    val city: String = "",
    val state: String = "",
    val country: String = "India",
    val preferredLanguage: String = "",
    val profilePictureUrl: String = "",
    val spiritualName: String = "",
    val associatedTemple: String = "",
    val dailyJapaRounds: String = "",
    val mentorName: String = "",
    val spiritualInterests: String = "",
    val spiritualJourney: SpiritualJourneyStage? = null,
    val agreedToTerms: Boolean = false,
    val acceptedPrivacyPolicy: Boolean = false,
    val registrationCompleted: Boolean = false,
    val accountStatus: String = "active",
    val signedInWithGoogle: Boolean = false
)

val dailyJapaRoundOptions = listOf(
    "Not chanting yet",
    "1 – 2 rounds",
    "4 rounds",
    "8 rounds",
    "12 rounds",
    "16 rounds",
    "16+ rounds"
)

val preferredLanguageOptions = listOf(
    "English",
    "Hindi (हिन्दी)",
    "Bengali (বাংলা)",
    "Marathi (मराठी)",
    "Gujarati (ગુજરાતી)",
    "Tamil (தமிழ்)",
    "Telugu (తెలుగు)",
    "Kannada (ಕನ್ನಡ)",
    "Odia (ଓଡ଼ିଆ)"
)

val genderOptions = listOf(
    "Prefer not to say",
    "Male",
    "Female"
)

enum class AuthRoute {
    SPLASH,
    LOGIN,
    REGISTER,
    COMPLETE_REGISTRATION,
    RESET_PASSWORD,
    WELCOME
}
