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
        userId: String = "",
        accessToken: String = "",
        refreshToken: String = ""
    ) {
        prefs.edit()
            .putBoolean(KEY_IS_LOGGED_IN, true)
            .putString(KEY_USER_ID, userId)
            .putString(KEY_ACCESS_TOKEN, accessToken)
            .putString(KEY_REFRESH_TOKEN, refreshToken)
            .putString(KEY_FULL_NAME, profile.fullName)
            .putString(KEY_MOBILE_NUMBER, profile.mobileNumber)
            .putString(KEY_SPIRITUAL_NAME, profile.spiritualName)
            .putString(KEY_CITY, profile.city)
            .putString(KEY_SPIRITUAL_JOURNEY, profile.spiritualJourney?.name)
            .putString(KEY_DAILY_JAPA_ROUNDS, profile.dailyJapaRounds)
            .putString(KEY_PREFERRED_LANGUAGE, profile.preferredLanguage)
            .putBoolean(KEY_AGREED_TO_TERMS, profile.agreedToTerms)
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
            fullName = prefs.getString(KEY_FULL_NAME, "").orEmpty(),
            mobileNumber = prefs.getString(KEY_MOBILE_NUMBER, "").orEmpty(),
            spiritualName = prefs.getString(KEY_SPIRITUAL_NAME, "").orEmpty(),
            city = prefs.getString(KEY_CITY, "").orEmpty(),
            spiritualJourney = journey,
            dailyJapaRounds = prefs.getString(KEY_DAILY_JAPA_ROUNDS, "").orEmpty(),
            preferredLanguage = prefs.getString(KEY_PREFERRED_LANGUAGE, "").orEmpty(),
            agreedToTerms = prefs.getBoolean(KEY_AGREED_TO_TERMS, false),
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
        const val KEY_MOBILE_NUMBER = "mobile_number"
        const val KEY_SPIRITUAL_NAME = "spiritual_name"
        const val KEY_CITY = "city"
        const val KEY_SPIRITUAL_JOURNEY = "spiritual_journey"
        const val KEY_DAILY_JAPA_ROUNDS = "daily_japa_rounds"
        const val KEY_PREFERRED_LANGUAGE = "preferred_language"
        const val KEY_AGREED_TO_TERMS = "agreed_to_terms"
        const val KEY_GOOGLE_SIGN_IN = "google_sign_in"
    }
}
