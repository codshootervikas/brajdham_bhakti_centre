package com.vikas.brajdhambhakticentre.ui.home

import androidx.annotation.DrawableRes
import com.vikas.brajdhambhakticentre.R

enum class MainTab(val label: String) {
    HOME("Home"),
    EXPLORE("Explore"),
    SADHANA("Sadhana"),
    EVENTS("Events"),
    PROFILE("Profile")
}

enum class SpiritualFeatureId(
    val title: String,
    val subtitle: String,
    val badge: String
) {
    BHAGAVAD_GITA("Bhagavad Gita", "As It Is • 18 Chapters", "Scripture"),
    SRIMAD_BHAGAVATAM("Srimad Bhagavatam", "12 Cantos of Wisdom", "Scripture"),
    JAPA_COUNTER("Japa Counter", "Track 108 Beads & Rounds", "Sadhana"),
    KIRTAN_BHAJANS("Kirtan & Bhajans", "Sacred Melodies & Mantras", "Audio"),
    SPIRITUAL_LECTURES("Spiritual Lectures", "Daily Pravachan & Classes", "Talks"),
    VAISHNAVA_CALENDAR("Vaishnava Calendar", "Ekadashi & Festival Dates", "Calendar"),
    LIVE_DARSHAN("Live Darshan", "Temple Altar & Arati Timings", "Live"),
    TEMPLE_SEVA("Temple Seva", "Serve Sri Sri Radha Krishna", "Seva"),
    SPIRITUAL_COURSES("Spiritual Courses", "Bhakti Shastri & Basics", "Learn")
}

data class DarshanSlide(
    val id: String,
    val title: String,
    val templeName: String,
    val aratiTime: String,
    @DrawableRes val imageRes: Int = R.drawable.radha_krishna_darshan
)

data class GitaVerse(
    val reference: String,
    val sanskrit: String,
    val transliteration: String,
    val translation: String,
    val purport: String
)

data class FestivalItem(
    val id: String,
    val title: String,
    val dateLabel: String,
    val type: String,
    val details: String,
    val isEkadashi: Boolean = false
)

data class AnnouncementItem(
    val id: String,
    val title: String,
    val schedule: String,
    val location: String,
    val description: String,
    val tag: String
)

data class NotificationItem(
    val id: String,
    val title: String,
    val body: String,
    val timeAgo: String,
    val isUnread: Boolean = true
)

data class SadhanaState(
    val roundsCompleted: Int = 4,
    val targetRounds: Int = 16,
    val currentBeadCount: Int = 0,
    val mangalaAratiDone: Boolean = true,
    val gitaReadingDone: Boolean = true,
    val kirtanHearingDone: Boolean = false,
    val sevaOfferedDone: Boolean = false
) {
    val completedHabitsCount: Int
        get() = listOf(
            roundsCompleted >= targetRounds,
            mangalaAratiDone,
            gitaReadingDone,
            kirtanHearingDone,
            sevaOfferedDone
        ).count { it }

    val totalHabitsCount: Int = 5

    val overallProgress: Float
        get() = (completedHabitsCount.toFloat() / totalHabitsCount.toFloat()).coerceIn(0f, 1f)
}

object SpiritualContentRepository {

    val darshanSlides = listOf(
        DarshanSlide(
            id = "shringar",
            title = "Shringar Arati Darshan",
            templeName = "Sri Sri Radha Krishna Mandir",
            aratiTime = "7:15 AM • Today"
        ),
        DarshanSlide(
            id = "mangala",
            title = "Mangala Arati Darshan",
            templeName = "Brajdham Bhakti Centre",
            aratiTime = "4:30 AM • Daily"
        ),
        DarshanSlide(
            id = "sandhya",
            title = "Sandhya Gaura Arati",
            templeName = "Main Sanctum Hall",
            aratiTime = "7:00 PM • Evening"
        )
    )

    val verseOfTheDay = GitaVerse(
        reference = "Bhagavad Gita 9.26",
        sanskrit = "पत्रं पुष्पं फलं तोयं यो मे भक्त्या प्रयच्छति ।\nतदहं भक्त्युपहृतमश्नामि प्रयतात्मनः ॥",
        transliteration = "patram puspam phalam toyam yo me bhaktya prayacchati\ntad aham bhakty-upahrtam asnami prayatatmanah",
        translation = "If one offers Me with love and devotion a leaf, a flower, a fruit or water, I will accept it.",
        purport = "Lord Krishna emphasizes that devotion (bhakti) is the only qualification required to please Him. Even the simplest offering made with a pure, loving heart is joyfully accepted by the Supreme Personality of Godhead."
    )

    val gitaChapters = listOf(
        "Chapter 1 • Observing the Armies on the Battlefield of Kurukshetra",
        "Chapter 2 • Contents of the Gita Summarized",
        "Chapter 3 • Karma-yoga",
        "Chapter 4 • Transcendental Knowledge",
        "Chapter 7 • Knowledge of the Absolute",
        "Chapter 9 • The Most Confidential Knowledge",
        "Chapter 12 • Devotional Service",
        "Chapter 15 • The Yoga of the Supreme Person",
        "Chapter 18 • Conclusion — The Perfection of Renunciation"
    )

    val bhagavatamCantos = listOf(
        "Canto 1 • Creation & Questions by the Sages of Naimisharanya",
        "Canto 2 • The Cosmic Manifestation",
        "Canto 3 • The Status Quo (Teachings of Lord Kapila)",
        "Canto 4 • Creation of the Fourth Order (Dhruva & Prithu Maharaja)",
        "Canto 7 • The Science of God (Prahlada Maharaja)",
        "Canto 10 • The Summum Bonum (Krishna-lila in Vrindavan)",
        "Canto 11 • General History (Uddhava Gita)",
        "Canto 12 • The Age of Deterioration"
    )

    val kirtanTracks = listOf(
        "Hare Krishna Maha-Mantra (Morning Bhairavi)" to "18:40",
        "Sri Guru Vandana & Mangala Arati" to "12:15",
        "Jaya Radha Madhava (Vrindavan Kirtan)" to "09:50",
        "Narasimha Pranama & Evening Arati" to "14:20",
        "Damodarashtakam (Kartik Special)" to "08:30"
    )

    val lectureItems = listOf(
        "Essence of Bhagavad Gita Chapter 9" to "34 min • Srimad Bhagavatam Class",
        "How to Improve Daily Japa Concentration" to "28 min • Sadhana Workshop",
        "Pastimes of Sri Vrindavan Dham" to "42 min • Evening Katha",
        "Developing Humility in Bhakti Yoga" to "25 min • Sunday Feast Talk"
    )

    val upcomingFestivals = listOf(
        FestivalItem(
            id = "ekadashi_1",
            title = "Mokshada Ekadashi",
            dateLabel = "Dec 20 • Fast & Break Fast 6:52–10:12 AM",
            type = "Ekadashi Reminder",
            details = "Observe Ekadashi fasting from grains and beans, chant extra rounds of the Hare Krishna Maha-Mantra, and recite Bhagavad Gita.",
            isEkadashi = true
        ),
        FestivalItem(
            id = "gita_jayanti",
            title = "Gita Jayanti Mahotsava",
            dateLabel = "Dec 20 • 6:00 PM Onwards",
            type = "Major Festival",
            details = "Complete recitation of all 700 verses of Srimad Bhagavad Gita followed by Maha-Arati and Prasadam.",
            isEkadashi = false
        ),
        FestivalItem(
            id = "ekadashi_2",
            title = "Saphala Ekadashi",
            dateLabel = "Jan 4 • Fast & Kirtan Night",
            type = "Ekadashi Reminder",
            details = "Saphala Ekadashi bestows spiritual success and removes obstacles on the path of bhakti.",
            isEkadashi = true
        )
    )

    val announcements = listOf(
        AnnouncementItem(
            id = "sunday_feast",
            title = "Sunday Love Feast & Bhagavad Gita Class",
            schedule = "Every Sunday • 5:30 PM – 8:00 PM",
            location = "Main Temple Hall, Brajdham Bhakti Centre",
            description = "Join ecstatic Harinam Sankirtan, an inspiring Bhagavad Gita discourse, Sandhya Arati, and sanctified Krishna Prasadam for all.",
            tag = "Weekly"
        ),
        AnnouncementItem(
            id = "japa_retreat",
            title = "Morning Japa & Sadhana Sangha",
            schedule = "Daily • 5:15 AM – 7:00 AM",
            location = "Govinda Prayer Hall",
            description = "Chant your morning rounds together in the association of senior devotees with Mangala Arati & Tulasi Puja.",
            tag = "Daily"
        ),
        AnnouncementItem(
            id = "annadaan",
            title = "Prasadam Seva & Book Distribution Drive",
            schedule = "Saturday • 10:00 AM – 2:00 PM",
            location = "Brajdham Community Courtyard",
            description = "Volunteer to serve warm Khichdi Prasadam and share Bhagavad Gita As It Is with visitors.",
            tag = "Seva"
        )
    )

    val initialNotifications = listOf(
        NotificationItem(
            id = "n1",
            title = "Ekadashi Reminder: Mokshada Ekadashi",
            body = "Ekadashi is in 2 days. Prepare for grain-free fasting and extra japa.",
            timeAgo = "2h ago",
            isUnread = true
        ),
        NotificationItem(
            id = "n2",
            title = "Live Shringar Darshan Available",
            body = "Sri Sri Radha Krishna morning darshan is now updated.",
            timeAgo = "5h ago",
            isUnread = true
        ),
        NotificationItem(
            id = "n3",
            title = "Sunday Love Feast Invitation",
            body = "Join us at 5:30 PM for Kirtan, Gita Katha, and Prasadam.",
            timeAgo = "1d ago",
            isUnread = false
        )
    )
}
