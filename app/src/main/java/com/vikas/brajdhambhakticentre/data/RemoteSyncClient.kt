package com.vikas.brajdhambhakticentre.data

import android.content.Context
import com.vikas.brajdhambhakticentre.BuildConfig
import com.vikas.brajdhambhakticentre.ui.auth.DevoteeProfile
import com.vikas.brajdhambhakticentre.ui.auth.SpiritualJourneyStage
import com.vikas.brajdhambhakticentre.ui.home.AnnouncementItem
import com.vikas.brajdhambhakticentre.ui.home.DarshanSlide
import com.vikas.brajdhambhakticentre.ui.home.FestivalItem
import com.vikas.brajdhambhakticentre.ui.home.GitaVerse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object RemoteSyncClient {
    private val baseUrl: String
        get() = BuildConfig.BACKEND_URL.trimEnd('/')

    suspend fun fetchMobileSync(context: Context? = null): SyncedMobileContent? = withContext(Dispatchers.IO) {
        val cache = context?.let { ContentCacheManager(it) }

        if (SupabaseClient.isConfigured) {
            val sbContent = SupabaseClient.fetchLiveContent()
            if (sbContent != null) {
                cache?.save(sbContent)
                return@withContext sbContent
            }
        }

        val backendContent = runCatching {
            val conn = (URL("$baseUrl/api/mobile/sync").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 2500
                readTimeout = 2500
            }
            if (conn.responseCode !in 200..299) return@runCatching null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)

            val settings = json.optJSONObject("app_settings")
            val dailyMessage = settings?.optString("daily_message", "").orEmpty()
            val appName = settings?.optString("app_name", "Brajdham Bhakti Centre") ?: "Brajdham Bhakti Centre"
            val maintenanceMode = settings?.optString("maintenance_mode", "false") == "true"

            val secArr = json.optJSONArray("home_sections")
            val homeSections = buildList {
                if (secArr != null) {
                    for (i in 0 until secArr.length()) {
                        val s = secArr.getJSONObject(i)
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
            }

            val verseObj = json.optJSONObject("verse_of_the_day")
            val verse = verseObj?.let {
                GitaVerse(
                    reference = it.optString("reference"),
                    sanskrit = it.optString("sanskrit"),
                    transliteration = it.optString("transliteration"),
                    translation = it.optString("translation"),
                    purport = it.optString("purport")
                )
            }

            val scrArr = json.optJSONArray("scriptures")
            val scriptures = buildList {
                if (scrArr != null) {
                    for (i in 0 until scrArr.length()) {
                        val v = scrArr.getJSONObject(i)
                        add(
                            GitaVerse(
                                reference = v.optString("reference"),
                                sanskrit = v.optString("sanskrit"),
                                transliteration = v.optString("transliteration"),
                                translation = v.optString("translation"),
                                purport = v.optString("purport")
                            )
                        )
                    }
                }
            }

            val crsArr = json.optJSONArray("courses")
            val courses = buildList {
                if (crsArr != null) {
                    for (i in 0 until crsArr.length()) {
                        val c = crsArr.getJSONObject(i)
                        val lArr = c.optJSONArray("lessons")
                        val lessons = buildList {
                            if (lArr != null) {
                                for (j in 0 until lArr.length()) {
                                    val l = lArr.getJSONObject(j)
                                    add(
                                        LessonItem(
                                            id = l.optInt("id"),
                                            courseId = l.optInt("course_id"),
                                            title = l.optString("title"),
                                            description = l.optString("description"),
                                            mediaType = l.optString("media_type", "Video"),
                                            mediaUrl = l.optString("media_url"),
                                            durationMinutes = l.optInt("duration_minutes", 15)
                                        )
                                    )
                                }
                            }
                        }
                        add(
                            CourseItem(
                                id = c.optInt("id"),
                                title = c.optString("title"),
                                level = c.optString("level", "Beginner"),
                                accessType = c.optString("access_type", "Free"),
                                description = c.optString("description"),
                                lessons = lessons
                            )
                        )
                    }
                }
            }

            val bannersArr = json.optJSONArray("banners")
            val slides = buildList {
                if (bannersArr != null) {
                    for (i in 0 until bannersArr.length()) {
                        val b = bannersArr.getJSONObject(i)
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
            }

            val eventsArr = json.optJSONArray("events")
            val festivals = mutableListOf<FestivalItem>()
            val announcements = mutableListOf<AnnouncementItem>()
            if (eventsArr != null) {
                for (i in 0 until eventsArr.length()) {
                    val ev = eventsArr.getJSONObject(i)
                    val evType = ev.optString("event_type")
                    val id = ev.optInt("id").toString()
                    val title = ev.optString("title")
                    val dateLabel = "${ev.optString("event_date")} • ${ev.optString("event_time")}"
                    val location = ev.optString("location")
                    val desc = ev.optString("description")

                    if (evType.equals("Ekadashi", true) || evType.equals("Festival", true)) {
                        festivals.add(
                            FestivalItem(
                                id = "ev_$id",
                                title = title,
                                dateLabel = dateLabel,
                                type = evType,
                                details = desc,
                                isEkadashi = evType.equals("Ekadashi", true)
                            )
                        )
                    } else {
                        announcements.add(
                            AnnouncementItem(
                                id = "ev_$id",
                                title = title,
                                schedule = dateLabel,
                                location = location,
                                description = desc,
                                tag = evType
                            )
                        )
                    }
                }
            }

            SyncedMobileContent(
                appName = appName,
                dailyMessage = dailyMessage,
                maintenanceMode = maintenanceMode,
                homeSections = homeSections,
                verseOfTheDay = verse,
                scriptures = scriptures,
                courses = courses,
                darshanSlides = slides,
                festivals = festivals,
                announcements = announcements,
                fromCache = false
            )
        }.getOrNull()

        if (backendContent != null) {
            cache?.save(backendContent)
            return@withContext backendContent
        }

        cache?.load()
    }

    suspend fun syncRegisteredDevotee(profile: DevoteeProfile) = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("$baseUrl/api/mobile/register-devotee").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 2500
                readTimeout = 2500
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val payload = JSONObject().apply {
                put("full_name", profile.fullName)
                put("mobile_number", profile.mobileNumber)
                put("spiritual_name", profile.spiritualName)
                put("city", profile.city)
                put("spiritual_journey", profile.spiritualJourney?.label ?: "New to spirituality")
                put("daily_japa_rounds", profile.dailyJapaRounds.ifBlank { "4 rounds" })
                put("preferred_language", profile.preferredLanguage.ifBlank { "English" })
                put("sadhana_consent", true)
            }
            conn.outputStream.bufferedWriter().use { it.write(payload.toString()) }
            conn.responseCode
        }
    }

    suspend fun registerAccount(
        profile: DevoteeProfile,
        password: String
    ): Result<SupabaseAuthResult> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("$baseUrl/api/web/auth/register").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val payload = JSONObject().apply {
                put("full_name", profile.fullName.trim())
                put("email", profile.email.trim().lowercase())
                put("mobile_number", profile.mobileNumber.trim())
                put("password", password)
                put("confirm_password", password)
                put("city", profile.city.trim())
                put("spiritual_name", profile.spiritualName.trim())
                put("spiritual_journey", profile.spiritualJourney?.label ?: "New to spirituality")
                put("daily_japa_rounds", profile.dailyJapaRounds.ifBlank { "4 rounds" })
                put("preferred_language", profile.preferredLanguage.ifBlank { "English" })
            }
            conn.outputStream.bufferedWriter().use { it.write(payload.toString()) }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = if (text.isBlank()) JSONObject() else JSONObject(text)
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException(json.optString("detail", "Registration failed. Please try again."))
            }
            val p = json.optJSONObject("profile")
            val userId = p?.optString("id", "").orEmpty()
            val savedProfile = profile.copy(
                userId = userId,
                email = p?.optString("email", profile.email).orEmpty(),
                registrationCompleted = true,
                accountStatus = p?.optString("status", "active").orEmpty().ifBlank { "active" }
            )
            SupabaseAuthResult(
                userId = userId,
                accessToken = json.optString("access_token", ""),
                refreshToken = json.optString("refresh_token", ""),
                profile = savedProfile
            )
        }
    }

    suspend fun checkMobileAvailable(
        mobileNumber: String,
        excludeUserId: String = ""
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("$baseUrl/api/mobile/check-mobile-available").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5000
                readTimeout = 5000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val payload = JSONObject().apply {
                put("mobile_number", mobileNumber.trim())
                put("exclude_user_id", excludeUserId.trim())
            }
            conn.outputStream.bufferedWriter().use { it.write(payload.toString()) }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = if (text.isBlank()) JSONObject() else JSONObject(text)
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException(json.optString("detail", "Could not validate mobile number."))
            }
            json.optBoolean("available", true)
        }
    }

    suspend fun loginWithIdentifier(
        identifier: String,
        password: String
    ): Result<SupabaseAuthResult> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("$baseUrl/api/web/auth/login").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6000
                readTimeout = 6000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val payload = JSONObject().apply {
                put("identifier", identifier.trim())
                put("password", password)
            }
            conn.outputStream.bufferedWriter().use { it.write(payload.toString()) }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = if (text.isBlank()) JSONObject() else JSONObject(text)
            if (conn.responseCode !in 200..299) {
                val detail = json.optString("detail", "No account found. Please register first.")
                throw IllegalStateException(detail)
            }
            val p = json.optJSONObject("profile")
            val journeyLabel = p?.optString("spiritual_journey", "").orEmpty()
            val journey = SpiritualJourneyStage.entries.firstOrNull {
                it.label.equals(journeyLabel, ignoreCase = true) || it.name == journeyLabel
            }
            val profile = DevoteeProfile(
                userId = p?.optString("id", "").orEmpty(),
                fullName = p?.optString("full_name", "").orEmpty(),
                email = p?.optString("email", identifier.trim()).orEmpty(),
                mobileNumber = p?.optString("mobile_number", "").orEmpty(),
                dateOfBirth = p?.optString("date_of_birth", "").orEmpty(),
                gender = p?.optString("gender", "").orEmpty(),
                city = p?.optString("city", "").orEmpty(),
                state = p?.optString("state", "").orEmpty(),
                country = p?.optString("country", "India").orEmpty().ifBlank { "India" },
                preferredLanguage = p?.optString("preferred_language", "").orEmpty(),
                profilePictureUrl = p?.optString("profile_picture_url", "").orEmpty(),
                spiritualName = p?.optString("spiritual_name", "").orEmpty(),
                associatedTemple = p?.optString("associated_temple", "").orEmpty(),
                dailyJapaRounds = p?.optString("daily_japa_rounds", "").orEmpty(),
                mentorName = p?.optString("mentor_name", "").orEmpty(),
                spiritualInterests = p?.optString("spiritual_interests", "").orEmpty(),
                spiritualJourney = journey,
                agreedToTerms = p?.optBoolean("agreed_to_terms", true) ?: true,
                acceptedPrivacyPolicy = p?.optBoolean("accepted_privacy_policy", true) ?: true,
                registrationCompleted = true,
                accountStatus = p?.optString("status", "active").orEmpty().ifBlank { "active" }
            )
            SupabaseAuthResult(
                userId = profile.userId,
                accessToken = json.optString("access_token", ""),
                refreshToken = json.optString("refresh_token", ""),
                profile = profile
            )
        }
    }

    suspend fun loginWithMobile(
        mobileNumber: String,
        password: String
    ): Result<SupabaseAuthResult> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = try {
                (URL("$baseUrl/api/mobile/login-with-mobile").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 5000
                    readTimeout = 5000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            } catch (e: java.io.IOException) {
                throw IllegalStateException(
                    "Mobile login server ($baseUrl) is unreachable. " +
                        "Please ensure SQL migration 007 is applied or configure BACKEND_URL."
                )
            }
            val payload = JSONObject().apply {
                put("mobile_number", mobileNumber.trim())
                put("password", password)
            }
            try {
                conn.outputStream.bufferedWriter().use { it.write(payload.toString()) }
            } catch (e: java.io.IOException) {
                throw IllegalStateException(
                    "Mobile login server ($baseUrl) is unreachable. " +
                        "Please ensure SQL migration 007 is applied or configure BACKEND_URL."
                )
            }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = if (text.isBlank()) JSONObject() else JSONObject(text)
            if (conn.responseCode !in 200..299) {
                val detail = json.optString("detail", "Incorrect password. Please try again.")
                throw IllegalStateException(detail)
            }
            val p = json.optJSONObject("profile")
            val journeyLabel = p?.optString("spiritual_journey", "").orEmpty()
            val journey = SpiritualJourneyStage.entries.firstOrNull {
                it.label.equals(journeyLabel, ignoreCase = true) || it.name == journeyLabel
            }
            val profile = DevoteeProfile(
                userId = json.optString("user_id", p?.optString("id", "").orEmpty()),
                fullName = p?.optString("full_name", "").orEmpty(),
                email = p?.optString("email", "").orEmpty(),
                mobileNumber = p?.optString("mobile_number", mobileNumber).orEmpty(),
                dateOfBirth = p?.optString("date_of_birth", "").orEmpty(),
                gender = p?.optString("gender", "").orEmpty(),
                city = p?.optString("city", "").orEmpty(),
                state = p?.optString("state", "").orEmpty(),
                country = p?.optString("country", "India").orEmpty().ifBlank { "India" },
                preferredLanguage = p?.optString("preferred_language", "").orEmpty(),
                profilePictureUrl = p?.optString("profile_picture_url", "").orEmpty(),
                spiritualName = p?.optString("spiritual_name", "").orEmpty(),
                associatedTemple = p?.optString("associated_temple", "").orEmpty(),
                dailyJapaRounds = p?.optString("daily_japa_rounds", "").orEmpty(),
                mentorName = p?.optString("mentor_name", "").orEmpty(),
                spiritualInterests = p?.optString("spiritual_interests", "").orEmpty(),
                spiritualJourney = journey,
                agreedToTerms = p?.optBoolean("agreed_to_terms", true) ?: true,
                acceptedPrivacyPolicy = p?.optBoolean("accepted_privacy_policy", true) ?: true,
                registrationCompleted = p?.optBoolean("registration_completed", true) ?: true,
                accountStatus = p?.optString("status", "active").orEmpty().ifBlank { "active" }
            )
            SupabaseAuthResult(
                userId = json.optString("user_id", profile.userId),
                accessToken = json.optString("access_token", ""),
                refreshToken = json.optString("refresh_token", ""),
                profile = profile
            )
        }
    }

    suspend fun deleteAccount(accessToken: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("$baseUrl/api/mobile/account").openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                connectTimeout = 4000
                readTimeout = 4000
                if (accessToken.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $accessToken")
                }
            }
            conn.responseCode in 200..299
        }.getOrDefault(false)
    }
}
