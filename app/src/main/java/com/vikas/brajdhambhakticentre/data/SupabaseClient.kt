package com.vikas.brajdhambhakticentre.data

import com.vikas.brajdhambhakticentre.BuildConfig
import com.vikas.brajdhambhakticentre.ui.auth.DevoteeProfile
import com.vikas.brajdhambhakticentre.ui.auth.SpiritualJourneyStage
import com.vikas.brajdhambhakticentre.ui.home.AnnouncementItem
import com.vikas.brajdhambhakticentre.ui.home.DarshanSlide
import com.vikas.brajdhambhakticentre.ui.home.FestivalItem
import com.vikas.brajdhambhakticentre.ui.home.GitaVerse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class SupabaseAuthResult(
    val userId: String,
    val accessToken: String,
    val refreshToken: String,
    val profile: DevoteeProfile
)

/**
 * Lightweight Supabase Auth + PostgREST client using only the public Anon Key.
 * Never embeds the Service Role Key in the mobile application.
 */
object SupabaseClient {

    private val baseUrl: String
        get() = BuildConfig.SUPABASE_URL.trimEnd('/')

    private val anonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY

    val isConfigured: Boolean
        get() = baseUrl.startsWith("http") && anonKey.isNotBlank()

    suspend fun signInWithEmail(email: String, password: String): Result<SupabaseAuthResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().apply {
                    put("email", email)
                    put("password", password)
                }
                val resp = postJson("$baseUrl/auth/v1/token?grant_type=password", payload)
                parseAuthResponse(resp)
            }
        }

    suspend fun signUpWithEmail(
        email: String,
        password: String,
        profile: DevoteeProfile
    ): Result<SupabaseAuthResult> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                put("email", email)
                put("password", password)
                put(
                    "data",
                    JSONObject().apply {
                        put("full_name", profile.fullName)
                        put("mobile_number", profile.mobileNumber)
                    }
                )
            }
            val resp = postJson("$baseUrl/auth/v1/signup", payload)
            val authResult = parseAuthResponse(resp, fallbackProfile = profile)
            if (authResult.accessToken.isNotBlank() && authResult.userId.isNotBlank()) {
                upsertUserProfile(authResult.accessToken, authResult.userId, profile, email)
            }
            authResult
        }
    }

    suspend fun sendOtp(identifier: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                if (identifier.contains("@")) {
                    put("email", identifier.trim())
                } else {
                    put("phone", identifier.trim())
                }
            }
            postJson("$baseUrl/auth/v1/otp", payload)
            Unit
        }
    }

    suspend fun verifyOtp(identifier: String, otpCode: String): Result<SupabaseAuthResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val isEmail = identifier.contains("@")
                val payload = JSONObject().apply {
                    if (isEmail) {
                        put("email", identifier.trim())
                        put("type", "email")
                    } else {
                        put("phone", identifier.trim())
                        put("type", "sms")
                    }
                    put("token", otpCode.trim())
                }
                val resp = postJson("$baseUrl/auth/v1/verify", payload)
                parseAuthResponse(resp)
            }
        }

    suspend fun sendPasswordReset(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                put("email", email.trim())
            }
            postJson("$baseUrl/auth/v1/recover", payload)
            Unit
        }
    }

    suspend fun signOut(accessToken: String) = withContext(Dispatchers.IO) {
        if (!isConfigured || accessToken.isBlank()) return@withContext
        runCatching {
            val conn = (URL("$baseUrl/auth/v1/logout").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            conn.responseCode
        }
    }

    suspend fun upsertUserProfile(
        accessToken: String,
        userId: String,
        profile: DevoteeProfile,
        email: String = ""
    ) = withContext(Dispatchers.IO) {
        if (!isConfigured || accessToken.isBlank()) return@withContext
        val payload = JSONObject().apply {
            put("id", userId)
            put("full_name", profile.fullName)
            put("email", email)
            put("mobile_number", profile.mobileNumber)
            put("spiritual_name", profile.spiritualName)
            put("city", profile.city)
            put("spiritual_journey", profile.spiritualJourney?.label ?: "New to spirituality")
            put("daily_japa_rounds", profile.dailyJapaRounds.ifBlank { "4 rounds" })
            put("preferred_language", profile.preferredLanguage.ifBlank { "English" })
            put("agreed_to_terms", profile.agreedToTerms)
        }
        val conn = (URL("$baseUrl/rest/v1/user_profiles").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 4000
            readTimeout = 4000
            doOutput = true
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Prefer", "resolution=merge-duplicates")
        }
        conn.outputStream.bufferedWriter().use { it.write(payload.toString()) }
        conn.responseCode
    }

    suspend fun fetchLiveContent(): SyncedMobileContent? = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext null
        runCatching {
            val bannersJson = getJsonArray("$baseUrl/rest/v1/home_banners?is_active=eq.true&order=position.asc")
            val slides = buildList {
                for (i in 0 until bannersJson.length()) {
                    val b = bannersJson.getJSONObject(i)
                    add(
                        DarshanSlide(
                            id = b.optInt("id").toString(),
                            title = b.optString("title"),
                            templeName = b.optString("subtitle"),
                            aratiTime = b.optString("arati_time")
                        )
                    )
                }
            }

            val versesJson = getJsonArray("$baseUrl/rest/v1/scripture_verses?is_verse_of_the_day=eq.true&limit=1")
            val verse = if (versesJson.length() > 0) {
                val v = versesJson.getJSONObject(0)
                GitaVerse(
                    reference = v.optString("reference"),
                    sanskrit = v.optString("sanskrit"),
                    transliteration = v.optString("transliteration"),
                    translation = v.optString("translation"),
                    purport = v.optString("purport")
                )
            } else null

            val eventsJson = getJsonArray("$baseUrl/rest/v1/events?is_published=eq.true&order=event_date.asc")
            val festivals = mutableListOf<FestivalItem>()
            val announcements = mutableListOf<AnnouncementItem>()
            for (i in 0 until eventsJson.length()) {
                val ev = eventsJson.getJSONObject(i)
                val evType = ev.optString("event_type")
                val id = ev.optInt("id").toString()
                val title = ev.optString("title")
                val dateLabel = "${ev.optString("event_date")} • ${ev.optString("event_time")}"
                val location = ev.optString("location")
                val desc = ev.optString("description")
                if (evType.equals("Ekadashi", true) || evType.equals("Festival", true)) {
                    festivals.add(FestivalItem("ev_$id", title, dateLabel, evType, desc, evType.equals("Ekadashi", true)))
                } else {
                    announcements.add(AnnouncementItem("ev_$id", title, dateLabel, location, desc, evType))
                }
            }

            SyncedMobileContent(
                verseOfTheDay = verse,
                darshanSlides = slides,
                festivals = festivals,
                announcements = announcements
            )
        }.getOrNull()
    }

    private fun parseAuthResponse(
        json: JSONObject,
        fallbackProfile: DevoteeProfile? = null
    ): SupabaseAuthResult {
        val accessToken = json.optString("access_token", "")
        val refreshToken = json.optString("refresh_token", "")
        val userObj = json.optJSONObject("user")
        val userId = userObj?.optString("id", "").orEmpty()
        val meta = userObj?.optJSONObject("user_metadata")
        val profile = fallbackProfile ?: DevoteeProfile(
            fullName = meta?.optString("full_name", "Devotee").orEmpty().ifBlank { "Devotee" },
            mobileNumber = meta?.optString("mobile_number", "").orEmpty(),
            spiritualJourney = SpiritualJourneyStage.NEW_TO_SPIRITUALITY,
            agreedToTerms = true
        )
        return SupabaseAuthResult(userId, accessToken, refreshToken, profile)
    }

    private fun postJson(url: String, body: JSONObject): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 5000
            readTimeout = 5000
            doOutput = true
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Content-Type", "application/json")
        }
        conn.outputStream.bufferedWriter().use { it.write(body.toString()) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val text = stream.bufferedReader().use { it.readText() }
        val json = if (text.isBlank()) JSONObject() else JSONObject(text)
        if (conn.responseCode !in 200..299) {
            val msg = json.optString("msg", json.optString("error_description", "Authentication failed"))
            throw IllegalStateException(msg)
        }
        return json
    }

    private fun getJsonArray(url: String): JSONArray {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 3500
            readTimeout = 3500
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Authorization", "Bearer $anonKey")
        }
        if (conn.responseCode !in 200..299) return JSONArray()
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        return JSONArray(text)
    }
}
