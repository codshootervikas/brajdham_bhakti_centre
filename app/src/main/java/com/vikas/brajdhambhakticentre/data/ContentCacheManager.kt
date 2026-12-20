package com.vikas.brajdhambhakticentre.data

import android.content.Context
import com.vikas.brajdhambhakticentre.ui.home.AnnouncementItem
import com.vikas.brajdhambhakticentre.ui.home.DarshanSlide
import com.vikas.brajdhambhakticentre.ui.home.FestivalItem
import com.vikas.brajdhambhakticentre.ui.home.GitaVerse
import org.json.JSONArray
import org.json.JSONObject

data class HomeSectionConfig(
    val sectionKey: String,
    val title: String,
    val subtitle: String,
    val isVisible: Boolean,
    val position: Int
)

data class LessonItem(
    val id: Int,
    val courseId: Int,
    val title: String,
    val description: String,
    val mediaType: String,
    val mediaUrl: String,
    val durationMinutes: Int
)

data class CourseItem(
    val id: Int,
    val title: String,
    val level: String,
    val accessType: String,
    val description: String,
    val lessons: List<LessonItem> = emptyList()
)

data class SyncedMobileContent(
    val appName: String = "Brajdham Bhakti Centre",
    val dailyMessage: String = "",
    val maintenanceMode: Boolean = false,
    val homeSections: List<HomeSectionConfig> = emptyList(),
    val verseOfTheDay: GitaVerse? = null,
    val scriptures: List<GitaVerse> = emptyList(),
    val courses: List<CourseItem> = emptyList(),
    val darshanSlides: List<DarshanSlide> = emptyList(),
    val festivals: List<FestivalItem> = emptyList(),
    val announcements: List<AnnouncementItem> = emptyList(),
    val fromCache: Boolean = false
)

class ContentCacheManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "brajdham_content_cache",
        Context.MODE_PRIVATE
    )

    fun save(content: SyncedMobileContent) {
        val root = JSONObject().apply {
            put("appName", content.appName)
            put("dailyMessage", content.dailyMessage)
            put("maintenanceMode", content.maintenanceMode)
            put(
                "homeSections",
                JSONArray().apply {
                    content.homeSections.forEach { s ->
                        put(
                            JSONObject().apply {
                                put("sectionKey", s.sectionKey)
                                put("title", s.title)
                                put("subtitle", s.subtitle)
                                put("isVisible", s.isVisible)
                                put("position", s.position)
                            }
                        )
                    }
                }
            )
            content.verseOfTheDay?.let { v ->
                put(
                    "verseOfTheDay",
                    JSONObject().apply {
                        put("reference", v.reference)
                        put("sanskrit", v.sanskrit)
                        put("transliteration", v.transliteration)
                        put("translation", v.translation)
                        put("purport", v.purport)
                    }
                )
            }
            put(
                "scriptures",
                JSONArray().apply {
                    content.scriptures.forEach { v ->
                        put(
                            JSONObject().apply {
                                put("reference", v.reference)
                                put("sanskrit", v.sanskrit)
                                put("transliteration", v.transliteration)
                                put("translation", v.translation)
                                put("purport", v.purport)
                            }
                        )
                    }
                }
            )
            put(
                "courses",
                JSONArray().apply {
                    content.courses.forEach { c ->
                        put(
                            JSONObject().apply {
                                put("id", c.id)
                                put("title", c.title)
                                put("level", c.level)
                                put("accessType", c.accessType)
                                put("description", c.description)
                                put(
                                    "lessons",
                                    JSONArray().apply {
                                        c.lessons.forEach { l ->
                                            put(
                                                JSONObject().apply {
                                                    put("id", l.id)
                                                    put("courseId", l.courseId)
                                                    put("title", l.title)
                                                    put("description", l.description)
                                                    put("mediaType", l.mediaType)
                                                    put("mediaUrl", l.mediaUrl)
                                                    put("durationMinutes", l.durationMinutes)
                                                }
                                            )
                                        }
                                    }
                                )
                            }
                        )
                    }
                }
            )
            put(
                "darshanSlides",
                JSONArray().apply {
                    content.darshanSlides.forEach { d ->
                        put(
                            JSONObject().apply {
                                put("id", d.id)
                                put("title", d.title)
                                put("templeName", d.templeName)
                                put("aratiTime", d.aratiTime)
                            }
                        )
                    }
                }
            )
            put(
                "festivals",
                JSONArray().apply {
                    content.festivals.forEach { f ->
                        put(
                            JSONObject().apply {
                                put("id", f.id)
                                put("title", f.title)
                                put("dateLabel", f.dateLabel)
                                put("type", f.type)
                                put("details", f.details)
                                put("isEkadashi", f.isEkadashi)
                            }
                        )
                    }
                }
            )
            put(
                "announcements",
                JSONArray().apply {
                    content.announcements.forEach { a ->
                        put(
                            JSONObject().apply {
                                put("id", a.id)
                                put("title", a.title)
                                put("schedule", a.schedule)
                                put("location", a.location)
                                put("description", a.description)
                                put("tag", a.tag)
                            }
                        )
                    }
                }
            )
        }
        prefs.edit().putString(KEY_PAYLOAD, root.toString()).apply()
    }

    fun load(): SyncedMobileContent? {
        val raw = prefs.getString(KEY_PAYLOAD, null) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            val sections = buildList {
                val arr = root.optJSONArray("homeSections") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        HomeSectionConfig(
                            o.optString("sectionKey"),
                            o.optString("title"),
                            o.optString("subtitle"),
                            o.optBoolean("isVisible", true),
                            o.optInt("position", i)
                        )
                    )
                }
            }
            val votd = root.optJSONObject("verseOfTheDay")?.let {
                GitaVerse(
                    it.optString("reference"),
                    it.optString("sanskrit"),
                    it.optString("transliteration"),
                    it.optString("translation"),
                    it.optString("purport")
                )
            }
            val scriptures = buildList {
                val arr = root.optJSONArray("scriptures") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        GitaVerse(
                            o.optString("reference"),
                            o.optString("sanskrit"),
                            o.optString("transliteration"),
                            o.optString("translation"),
                            o.optString("purport")
                        )
                    )
                }
            }
            val courses = buildList {
                val arr = root.optJSONArray("courses") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val lArr = o.optJSONArray("lessons") ?: JSONArray()
                    val lessons = buildList {
                        for (j in 0 until lArr.length()) {
                            val l = lArr.getJSONObject(j)
                            add(
                                LessonItem(
                                    l.optInt("id"),
                                    l.optInt("courseId"),
                                    l.optString("title"),
                                    l.optString("description"),
                                    l.optString("mediaType"),
                                    l.optString("mediaUrl"),
                                    l.optInt("durationMinutes", 15)
                                )
                            )
                        }
                    }
                    add(
                        CourseItem(
                            o.optInt("id"),
                            o.optString("title"),
                            o.optString("level"),
                            o.optString("accessType"),
                            o.optString("description"),
                            lessons
                        )
                    )
                }
            }
            val slides = buildList {
                val arr = root.optJSONArray("darshanSlides") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        DarshanSlide(
                            o.optString("id"),
                            o.optString("title"),
                            o.optString("templeName"),
                            o.optString("aratiTime")
                        )
                    )
                }
            }
            val festivals = buildList {
                val arr = root.optJSONArray("festivals") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        FestivalItem(
                            o.optString("id"),
                            o.optString("title"),
                            o.optString("dateLabel"),
                            o.optString("type"),
                            o.optString("details"),
                            o.optBoolean("isEkadashi")
                        )
                    )
                }
            }
            val announcements = buildList {
                val arr = root.optJSONArray("announcements") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        AnnouncementItem(
                            o.optString("id"),
                            o.optString("title"),
                            o.optString("schedule"),
                            o.optString("location"),
                            o.optString("description"),
                            o.optString("tag")
                        )
                    )
                }
            }
            SyncedMobileContent(
                appName = root.optString("appName", "Brajdham Bhakti Centre"),
                dailyMessage = root.optString("dailyMessage", ""),
                maintenanceMode = root.optBoolean("maintenanceMode", false),
                homeSections = sections,
                verseOfTheDay = votd,
                scriptures = scriptures,
                courses = courses,
                darshanSlides = slides,
                festivals = festivals,
                announcements = announcements,
                fromCache = true
            )
        }.getOrNull()
    }

    private companion object {
        const val KEY_PAYLOAD = "cached_sync_payload_v1"
    }
}
