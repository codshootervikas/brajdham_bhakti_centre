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
import java.time.Instant

data class SupabaseAuthResult(
    val userId: String,
    val accessToken: String,
    val refreshToken: String,
    val profile: DevoteeProfile
)

/**
 * Lightweight Supabase Auth + PostgREST client using only the public Anon/Publishable Key.
 * Never embeds the Service Role / Secret Key in the mobile application.
 */
object SupabaseClient {

    private val baseUrl: String
        get() = BuildConfig.SUPABASE_URL.trimEnd('/')

    private val anonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY

    val isConfigured: Boolean
        get() = baseUrl.startsWith("http") && anonKey.isNotBlank()

    suspend fun signInWithGoogleIdToken(
        idToken: String,
        rawNonce: String,
        fallbackName: String = "",
        fallbackEmail: String = "",
        fallbackPicture: String = ""
    ): Result<SupabaseAuthResult> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                put("provider", "google")
                put("id_token", idToken)
                put("nonce", rawNonce)
            }
            val resp = postJson("$baseUrl/auth/v1/token?grant_type=id_token", payload)
            val baseAuth = parseAuthResponse(resp)

            val existingProfile = if (baseAuth.userId.isNotBlank() && baseAuth.accessToken.isNotBlank()) {
                fetchUserProfile(baseAuth.accessToken, baseAuth.userId)
            } else null

            val mergedProfile = existingProfile?.copy(
                signedInWithGoogle = true,
                email = existingProfile.email.ifBlank { baseAuth.profile.email.ifBlank { fallbackEmail } },
                fullName = existingProfile.fullName.ifBlank { baseAuth.profile.fullName.ifBlank { fallbackName } },
                profilePictureUrl = existingProfile.profilePictureUrl.ifBlank {
                    baseAuth.profile.profilePictureUrl.ifBlank { fallbackPicture }
                }
            ) ?: baseAuth.profile.copy(
                userId = baseAuth.userId,
                fullName = baseAuth.profile.fullName.ifBlank { fallbackName },
                email = baseAuth.profile.email.ifBlank { fallbackEmail },
                profilePictureUrl = baseAuth.profile.profilePictureUrl.ifBlank { fallbackPicture },
                signedInWithGoogle = true,
                registrationCompleted = false
            )

            baseAuth.copy(profile = mergedProfile)
        }
    }

    suspend fun lookupEmailByMobile(mobile: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val digits = mobile.filter { it.isDigit() }
            val normalized = if (digits.length >= 10) digits.takeLast(10) else digits
            val conn = (URL("$baseUrl/rest/v1/rpc/lookup_email_by_mobile").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5000
                readTimeout = 5000
                doOutput = true
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Authorization", "Bearer $anonKey")
                setRequestProperty("Content-Type", "application/json")
            }
            val payload = JSONObject().apply { put("p_mobile", normalized) }
            conn.outputStream.bufferedWriter().use { it.write(payload.toString()) }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() }?.trim().orEmpty()
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("RPC_UNAVAILABLE")
            }
            val email = raw.trim('"')
            if (email.isBlank() || email == "null") {
                throw IllegalStateException("Invalid mobile number or password.")
            }
            email
        }
    }

    suspend fun verifyOldPasswordAndChange(
        email: String,
        oldPassword: String,
        newPassword: String
    ): Result<SupabaseAuthResult> = withContext(Dispatchers.IO) {
        runCatching {
            if (email.isBlank()) {
                throw IllegalStateException("Registered email is required to verify your current password.")
            }
            val verified = signInWithEmail(email, oldPassword).getOrElse {
                throw IllegalStateException("Current password is incorrect.")
            }
            updatePassword(verified.accessToken, newPassword).getOrThrow()
            verified
        }
    }

    suspend fun signInWithEmail(email: String, password: String): Result<SupabaseAuthResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().apply {
                    put("email", email)
                    put("password", password)
                }
                val resp = postJson("$baseUrl/auth/v1/token?grant_type=password", payload)
                val baseAuth = parseAuthResponse(resp)
                val existing = if (baseAuth.userId.isNotBlank() && baseAuth.accessToken.isNotBlank()) {
                    fetchUserProfile(baseAuth.accessToken, baseAuth.userId)
                } else null
                if (existing != null) baseAuth.copy(profile = existing) else baseAuth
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
                upsertUserProfile(
                    accessToken = authResult.accessToken,
                    userId = authResult.userId,
                    profile = profile.copy(userId = authResult.userId, email = email, registrationCompleted = true)
                )
            }
            authResult
        }
    }

    suspend fun refreshSession(refreshToken: String): Result<SupabaseAuthResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().apply {
                    put("refresh_token", refreshToken)
                }
                val resp = postJson("$baseUrl/auth/v1/token?grant_type=refresh_token", payload)
                val baseAuth = parseAuthResponse(resp)
                val existing = if (baseAuth.userId.isNotBlank() && baseAuth.accessToken.isNotBlank()) {
                    fetchUserProfile(baseAuth.accessToken, baseAuth.userId)
                } else null
                if (existing != null) baseAuth.copy(profile = existing) else baseAuth
            }
        }

    suspend fun sendPasswordReset(
        email: String,
        redirectTo: String = "https://brajdhambhakticentre.vercel.app/"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedRedirect = java.net.URLEncoder.encode(redirectTo, "UTF-8")
            val payload = JSONObject().apply {
                put("email", email.trim())
            }
            postJson("$baseUrl/auth/v1/recover?redirect_to=$encodedRedirect", payload)
            Unit
        }
    }

    suspend fun updatePassword(accessToken: String, newPassword: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!isConfigured || accessToken.isBlank()) {
                    throw IllegalStateException("Missing authenticated session.")
                }
                val payload = JSONObject().apply {
                    put("password", newPassword)
                }
                putJson("$baseUrl/auth/v1/user", payload, accessToken)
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

    suspend fun fetchUserProfile(accessToken: String, userId: String): DevoteeProfile? =
        withContext(Dispatchers.IO) {
            if (!isConfigured || accessToken.isBlank() || userId.isBlank()) return@withContext null
            runCatching {
                val arr = getJsonArray(
                    url = "$baseUrl/rest/v1/user_profiles?id=eq.$userId&select=*&limit=1",
                    bearerToken = accessToken
                )
                if (arr.length() == 0) return@runCatching null
                val row = arr.getJSONObject(0)
                val journeyLabel = row.optString("spiritual_journey", "")
                val journey = SpiritualJourneyStage.entries.firstOrNull {
                    it.label.equals(journeyLabel, ignoreCase = true) || it.name == journeyLabel
                }
                val mobileDigits = row.optString("mobile_number", "").filter { it.isDigit() }
                val isRegistered = row.optBoolean("registration_completed", false) || mobileDigits.length >= 10
                DevoteeProfile(
                    userId = row.optString("id", userId),
                    fullName = row.optString("full_name", ""),
                    email = row.optString("email", ""),
                    mobileNumber = row.optString("mobile_number", ""),
                    dateOfBirth = row.optString("date_of_birth", ""),
                    gender = row.optString("gender", ""),
                    city = row.optString("city", ""),
                    state = row.optString("state", ""),
                    country = row.optString("country", "India").ifBlank { "India" },
                    preferredLanguage = row.optString("preferred_language", ""),
                    profilePictureUrl = row.optString("profile_picture_url", ""),
                    spiritualName = row.optString("spiritual_name", ""),
                    associatedTemple = row.optString("associated_temple", ""),
                    dailyJapaRounds = row.optString("daily_japa_rounds", ""),
                    mentorName = row.optString("mentor_name", ""),
                    spiritualInterests = row.optString("spiritual_interests", ""),
                    spiritualJourney = journey,
                    agreedToTerms = row.optBoolean("agreed_to_terms", false),
                    acceptedPrivacyPolicy = row.optBoolean("accepted_privacy_policy", false),
                    registrationCompleted = isRegistered,
                    accountStatus = row.optString("status", "active"),
                    signedInWithGoogle = true
                )
            }.getOrNull()
        }

    suspend fun upsertUserProfile(
        accessToken: String,
        userId: String,
        profile: DevoteeProfile
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!isConfigured || accessToken.isBlank() || userId.isBlank()) {
                return@runCatching
            }
            val payload = JSONObject().apply {
                put("id", userId)
                put("full_name", profile.fullName)
                put("email", profile.email)
                put("mobile_number", profile.mobileNumber)
                put("date_of_birth", profile.dateOfBirth)
                put("gender", profile.gender)
                put("city", profile.city)
                put("state", profile.state)
                put("country", profile.country.ifBlank { "India" })
                put("preferred_language", profile.preferredLanguage.ifBlank { "English" })
                put("profile_picture_url", profile.profilePictureUrl)
                put("spiritual_name", profile.spiritualName)
                put("associated_temple", profile.associatedTemple)
                put("daily_japa_rounds", profile.dailyJapaRounds.ifBlank { "4 rounds" })
                put("mentor_name", profile.mentorName)
                put("spiritual_interests", profile.spiritualInterests)
                put("spiritual_journey", profile.spiritualJourney?.label ?: "New to spirituality")
                put("agreed_to_terms", profile.agreedToTerms)
                put("accepted_privacy_policy", profile.acceptedPrivacyPolicy)
                put("registration_completed", profile.registrationCompleted)
                put("last_login_at", Instant.now().toString())
            }
            val conn = (URL("$baseUrl/rest/v1/user_profiles").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5000
                readTimeout = 5000
                doOutput = true
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Prefer", "resolution=merge-duplicates")
            }
            conn.outputStream.bufferedWriter().use { it.write(payload.toString()) }
            if (conn.responseCode !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IllegalStateException("Failed to save profile (${conn.responseCode}): $err")
            }
        }
    }

    suspend fun fetchLiveContent(): SyncedMobileContent? = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext null
        runCatching {
            val settingsJson = getJsonArray("$baseUrl/rest/v1/application_settings?select=key,value")
            val settingsMap = mutableMapOf<String, String>()
            for (i in 0 until settingsJson.length()) {
                val s = settingsJson.getJSONObject(i)
                settingsMap[s.optString("key")] = s.optString("value")
            }

            val sectionsJson = getJsonArray("$baseUrl/rest/v1/home_sections?is_visible=eq.true&order=position.asc")
            val homeSections = buildList {
                for (i in 0 until sectionsJson.length()) {
                    val s = sectionsJson.getJSONObject(i)
                    add(
                        HomeSectionConfig(
                            sectionKey = s.optString("section_key"),
                            title = s.optString("title"),
                            subtitle = s.optString("subtitle"),
                            isVisible = s.optBoolean("is_visible", true),
                            position = s.optInt("position", i)
                        )
                    )
                }
            }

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

            val scripturesJson = getJsonArray(
                "$baseUrl/rest/v1/scripture_verses?select=*&order=is_verse_of_the_day.desc,id.desc"
            )
            var votd: GitaVerse? = null
            val scriptures = buildList {
                for (i in 0 until scripturesJson.length()) {
                    val v = scripturesJson.getJSONObject(i)
                    val item = GitaVerse(
                        reference = v.optString("reference"),
                        sanskrit = v.optString("sanskrit"),
                        transliteration = v.optString("transliteration"),
                        translation = v.optString("translation"),
                        purport = v.optString("purport")
                    )
                    if (v.optBoolean("is_verse_of_the_day", false) && votd == null) {
                        votd = item
                    }
                    add(item)
                }
            }
            if (votd == null && scriptures.isNotEmpty()) {
                votd = scriptures.first()
            }

            val coursesJson = getJsonArray("$baseUrl/rest/v1/courses?status=eq.Published&order=id.desc")
            val lessonsJson = getJsonArray("$baseUrl/rest/v1/course_lessons?order=position.asc")
            val lessonsByCourse = mutableMapOf<Int, MutableList<LessonItem>>()
            for (i in 0 until lessonsJson.length()) {
                val l = lessonsJson.getJSONObject(i)
                val cid = l.optInt("course_id")
                lessonsByCourse.getOrPut(cid) { mutableListOf() }.add(
                    LessonItem(
                        id = l.optInt("id"),
                        courseId = cid,
                        title = l.optString("title"),
                        description = l.optString("description"),
                        mediaType = l.optString("media_type", "Video"),
                        mediaUrl = l.optString("media_url"),
                        durationMinutes = l.optInt("duration_minutes", 15)
                    )
                )
            }
            val courses = buildList {
                for (i in 0 until coursesJson.length()) {
                    val c = coursesJson.getJSONObject(i)
                    val cid = c.optInt("id")
                    add(
                        CourseItem(
                            id = cid,
                            title = c.optString("title"),
                            level = c.optString("level", "Beginner"),
                            accessType = c.optString("access_type", "Free"),
                            description = c.optString("description"),
                            lessons = lessonsByCourse[cid].orEmpty()
                        )
                    )
                }
            }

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

            val annJson = getJsonArray("$baseUrl/rest/v1/announcements?is_published=eq.true&order=id.desc")
            for (i in 0 until annJson.length()) {
                val a = annJson.getJSONObject(i)
                announcements.add(
                    AnnouncementItem(
                        id = "ann_${a.optInt("id")}",
                        title = a.optString("title"),
                        schedule = a.optString("schedule"),
                        location = a.optString("location"),
                        description = a.optString("description"),
                        tag = a.optString("tag", "General")
                    )
                )
            }

            SyncedMobileContent(
                appName = settingsMap["app_name"] ?: "Brajdham Bhakti Centre",
                dailyMessage = settingsMap["daily_message"].orEmpty(),
                maintenanceMode = settingsMap["maintenance_mode"] == "true",
                homeSections = homeSections,
                verseOfTheDay = votd,
                scriptures = scriptures,
                courses = courses,
                darshanSlides = slides,
                festivals = festivals,
                announcements = announcements,
                fromCache = false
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
        val email = userObj?.optString("email", "").orEmpty()
        val meta = userObj?.optJSONObject("user_metadata")
        val metaName = meta?.optString("full_name", "")
            ?.ifBlank { meta.optString("name", "") }
            .orEmpty()
        val metaPic = meta?.optString("avatar_url", "")
            ?.ifBlank { meta.optString("picture", "") }
            .orEmpty()
        val profile = fallbackProfile ?: DevoteeProfile(
            userId = userId,
            fullName = metaName.ifBlank { "Devotee" },
            email = email,
            mobileNumber = meta?.optString("mobile_number", "").orEmpty(),
            profilePictureUrl = metaPic,
            spiritualJourney = SpiritualJourneyStage.NEW_TO_SPIRITUALITY,
            agreedToTerms = true
        )
        return SupabaseAuthResult(userId, accessToken, refreshToken, profile)
    }

    private fun postJson(url: String, body: JSONObject): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6000
            readTimeout = 6000
            doOutput = true
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Content-Type", "application/json")
        }
        conn.outputStream.bufferedWriter().use { it.write(body.toString()) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        val json = if (text.isBlank()) JSONObject() else JSONObject(text)
        if (conn.responseCode == 429) {
            throw IllegalStateException("Too many attempts. Please wait a moment before trying again.")
        }
        if (conn.responseCode !in 200..299) {
            val rawMsg = json.optString("msg", json.optString("error_description", json.optString("message", "Authentication failed")))
            val friendly = when {
                rawMsg.contains("Invalid login credentials", ignoreCase = true) ||
                    rawMsg.contains("invalid_grant", ignoreCase = true) ->
                    "Incorrect password. Please try again."
                else -> rawMsg
            }
            throw IllegalStateException(friendly)
        }
        return json
    }

    private fun putJson(url: String, body: JSONObject, bearerToken: String): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            connectTimeout = 6000
            readTimeout = 6000
            doOutput = true
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Authorization", "Bearer $bearerToken")
            setRequestProperty("Content-Type", "application/json")
        }
        conn.outputStream.bufferedWriter().use { it.write(body.toString()) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        val json = if (text.isBlank()) JSONObject() else JSONObject(text)
        if (conn.responseCode == 429) {
            throw IllegalStateException("Too many attempts. Please wait a moment before trying again.")
        }
        if (conn.responseCode !in 200..299) {
            val msg = json.optString("msg", json.optString("error_description", json.optString("message", "Password update failed")))
            throw IllegalStateException(msg)
        }
        return json
    }

    private fun getJsonArray(url: String, bearerToken: String = anonKey): JSONArray {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 4000
            readTimeout = 4000
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Authorization", "Bearer $bearerToken")
        }
        if (conn.responseCode !in 200..299) return JSONArray()
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        return JSONArray(text)
    }
}
