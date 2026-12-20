package com.vikas.brajdhambhakticentre.data

import android.content.Context
import android.content.SharedPreferences
import com.vikas.brajdhambhakticentre.ui.auth.DevoteeProfile
import com.vikas.brajdhambhakticentre.ui.auth.SpiritualJourneyStage

/**
 * Persists the devotee's login session, Supabase tokens, and profile locally until sign-out.
 */
class SessionManager(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun saveSession(
        profile: DevoteeProfile,
        userId: String = profile.userId,
        accessToken: String = getAccessToken(),
        refreshToken: String = getRefreshToken()
    ) {
        prefs.edit()
            .putBoolean(KEY_IS_LOGGED_IN, true)
            .putString(KEY_USER_ID, userId)
            .putString(KEY_ACCESS_TOKEN, accessToken)
            .putString(KEY_REFRESH_TOKEN, refreshToken)
            .putString(KEY_FULL_NAME, profile.fullName)
            .putString(KEY_EMAIL, profile.email)
            .putString(KEY_MOBILE_NUMBER, profile.mobileNumber)
            .putString(KEY_DOB, profile.dateOfBirth)
            .putString(KEY_GENDER, profile.gender)
            .putString(KEY_CITY, profile.city)
            .putString(KEY_STATE, profile.state)
            .putString(KEY_COUNTRY, profile.country)
            .putString(KEY_PREFERRED_LANGUAGE, profile.preferredLanguage)
            .putString(KEY_PROFILE_PIC, profile.profilePictureUrl)
            .putString(KEY_SPIRITUAL_NAME, profile.spiritualName)
            .putString(KEY_ASSOCIATED_TEMPLE, profile.associatedTemple)
            .putString(KEY_DAILY_JAPA_ROUNDS, profile.dailyJapaRounds)
            .putString(KEY_MENTOR_NAME, profile.mentorName)
            .putString(KEY_SPIRITUAL_INTERESTS, profile.spiritualInterests)
            .putString(KEY_SPIRITUAL_JOURNEY, profile.spiritualJourney?.name)
            .putBoolean(KEY_AGREED_TO_TERMS, profile.agreedToTerms)
            .putBoolean(KEY_ACCEPTED_PRIVACY, profile.acceptedPrivacyPolicy)
            .putBoolean(KEY_REG_COMPLETED, profile.registrationCompleted)
            .putBoolean(KEY_GOOGLE_SIGN_IN, profile.signedInWithGoogle)
            .apply()
    }

    fun getAccessToken(): String = prefs.getString(KEY_ACCESS_TOKEN, "").orEmpty()
    fun getRefreshToken(): String = prefs.getString(KEY_REFRESH_TOKEN, "").orEmpty()
    fun getUserId(): String = prefs.getString(KEY_USER_ID, "").orEmpty()

    fun loadSession(): DevoteeProfile? {
        if (!prefs.getBoolean(KEY_IS_LOGGED_IN, false)) {
            return null
        }
        val journeyName = prefs.getString(KEY_SPIRITUAL_JOURNEY, null)
        val journey = journeyName?.let { name ->
            SpiritualJourneyStage.entries.firstOrNull { it.name == name }
        }
        return DevoteeProfile(
            userId = prefs.getString(KEY_USER_ID, "").orEmpty(),
            fullName = prefs.getString(KEY_FULL_NAME, "").orEmpty(),
            email = prefs.getString(KEY_EMAIL, "").orEmpty(),
            mobileNumber = prefs.getString(KEY_MOBILE_NUMBER, "").orEmpty(),
            dateOfBirth = prefs.getString(KEY_DOB, "").orEmpty(),
            gender = prefs.getString(KEY_GENDER, "").orEmpty(),
            city = prefs.getString(KEY_CITY, "").orEmpty(),
            state = prefs.getString(KEY_STATE, "").orEmpty(),
            country = prefs.getString(KEY_COUNTRY, "India").orEmpty().ifBlank { "India" },
            preferredLanguage = prefs.getString(KEY_PREFERRED_LANGUAGE, "").orEmpty(),
            profilePictureUrl = prefs.getString(KEY_PROFILE_PIC, "").orEmpty(),
            spiritualName = prefs.getString(KEY_SPIRITUAL_NAME, "").orEmpty(),
            associatedTemple = prefs.getString(KEY_ASSOCIATED_TEMPLE, "").orEmpty(),
            dailyJapaRounds = prefs.getString(KEY_DAILY_JAPA_ROUNDS, "").orEmpty(),
            mentorName = prefs.getString(KEY_MENTOR_NAME, "").orEmpty(),
            spiritualInterests = prefs.getString(KEY_SPIRITUAL_INTERESTS, "").orEmpty(),
            spiritualJourney = journey,
            agreedToTerms = prefs.getBoolean(KEY_AGREED_TO_TERMS, false),
            acceptedPrivacyPolicy = prefs.getBoolean(KEY_ACCEPTED_PRIVACY, false),
            registrationCompleted = prefs.getBoolean(KEY_REG_COMPLETED, false),
            signedInWithGoogle = prefs.getBoolean(KEY_GOOGLE_SIGN_IN, false)
        )
    }

    fun clearSession() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val PREFS_NAME = "brajdham_devotee_session"
        const val KEY_IS_LOGGED_IN = "is_logged_in"
        const val KEY_USER_ID = "supabase_user_id"
        const val KEY_ACCESS_TOKEN = "supabase_access_token"
        const val KEY_REFRESH_TOKEN = "supabase_refresh_token"
        const val KEY_FULL_NAME = "full_name"
        const val KEY_EMAIL = "email"
        const val KEY_MOBILE_NUMBER = "mobile_number"
        const val KEY_DOB = "date_of_birth"
        const val KEY_GENDER = "gender"
        const val KEY_CITY = "city"
        const val KEY_STATE = "state"
        const val KEY_COUNTRY = "country"
        const val KEY_PREFERRED_LANGUAGE = "preferred_language"
        const val KEY_PROFILE_PIC = "profile_picture_url"
        const val KEY_SPIRITUAL_NAME = "spiritual_name"
        const val KEY_ASSOCIATED_TEMPLE = "associated_temple"
        const val KEY_DAILY_JAPA_ROUNDS = "daily_japa_rounds"
        const val KEY_MENTOR_NAME = "mentor_name"
        const val KEY_SPIRITUAL_INTERESTS = "spiritual_interests"
        const val KEY_SPIRITUAL_JOURNEY = "spiritual_journey"
        const val KEY_AGREED_TO_TERMS = "agreed_to_terms"
        const val KEY_ACCEPTED_PRIVACY = "accepted_privacy_policy"
        const val KEY_REG_COMPLETED = "registration_completed"
        const val KEY_GOOGLE_SIGN_IN = "google_sign_in"
    }
}
