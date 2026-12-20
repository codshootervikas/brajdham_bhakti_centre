package com.vikas.brajdhambhakticentre.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vikas.brajdhambhakticentre.R
import com.vikas.brajdhambhakticentre.data.CourseItem
import com.vikas.brajdhambhakticentre.data.SyncedMobileContent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeatureDetailScreen(
    feature: SpiritualFeatureId,
    sadhanaState: SadhanaState,
    ekadashiReminderIds: Set<String>,
    onBack: () -> Unit,
    onTapJapaBead: () -> Unit,
    onResetJapaBeads: () -> Unit,
    onToggleEkadashiReminder: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    syncedContent: SyncedMobileContent? = null
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = feature.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = feature.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (feature) {
                SpiritualFeatureId.JAPA_COUNTER -> {
                    JapaCounterContent(
                        sadhana = sadhanaState,
                        onTapBead = onTapJapaBead,
                        onResetBeads = onResetJapaBeads
                    )
                }

                SpiritualFeatureId.BHAGAVAD_GITA -> {
                    val liveVerses = syncedContent?.scriptures.orEmpty()
                    val headerVerse = syncedContent?.verseOfTheDay ?: SpiritualContentRepository.verseOfTheDay
                    SimpleListDetailContent(
                        headerTitle = headerVerse.reference,
                        headerBody = headerVerse.translation,
                        items = if (liveVerses.isNotEmpty()) {
                            liveVerses.map { "${it.reference} — ${it.translation}" }
                        } else {
                            SpiritualContentRepository.gitaChapters
                        },
                        onItemClick = { onShowMessage("Opening $it") }
                    )
                }

                SpiritualFeatureId.SRIMAD_BHAGAVATAM -> {
                    SimpleListDetailContent(
                        headerTitle = "Srimad Bhagavatam",
                        headerBody = "The ripened fruit of the Vedic desire tree, recounting the pastimes of Lord Sri Krishna and His pure devotees.",
                        items = SpiritualContentRepository.bhagavatamCantos,
                        onItemClick = { onShowMessage("Opening $it") }
                    )
                }

                SpiritualFeatureId.KIRTAN_BHAJANS -> {
                    AudioPlayableListContent(
                        header = "Sacred Kirtan & Bhajans",
                        tracks = SpiritualContentRepository.kirtanTracks,
                        onPlayToggle = { title, playing ->
                            onShowMessage(if (playing) "Playing: $title" else "Paused: $title")
                        }
                    )
                }

                SpiritualFeatureId.SPIRITUAL_LECTURES -> {
                    AudioPlayableListContent(
                        header = "Daily Pravachan & Lectures",
                        tracks = SpiritualContentRepository.lectureItems,
                        onPlayToggle = { title, playing ->
                            onShowMessage(if (playing) "Playing lecture: $title" else "Paused: $title")
                        }
                    )
                }

                SpiritualFeatureId.VAISHNAVA_CALENDAR -> {
                    EventsScreen(
                        ekadashiReminderIds = ekadashiReminderIds,
                        onToggleEkadashiReminder = onToggleEkadashiReminder,
                        syncedContent = syncedContent
                    )
                }

                SpiritualFeatureId.LIVE_DARSHAN -> {
                    LiveDarshanContent()
                }

                SpiritualFeatureId.TEMPLE_SEVA -> {
                    InteractiveActionListContent(
                        header = "Temple Seva Opportunities",
                        items = listOf(
                            "Annadaan Prasadam Seva" to "Sponsor or serve sanctified Krishna Prasadam",
                            "Deity Flower & Garland Seva" to "Offer fresh garlands for Sri Sri Radha Krishna",
                            "Goshala Cow Care Seva" to "Support daily nourishment and care for temple cows",
                            "Book Distribution Seva" to "Share Bhagavad Gita As It Is in the community"
                        ),
                        actionLabel = "Offer Seva",
                        completedLabel = "Registered",
                        onAction = { onShowMessage("Thank you! Registered interest for $it") }
                    )
                }

                SpiritualFeatureId.SPIRITUAL_COURSES -> {
                    val courses = syncedContent?.courses.orEmpty()
                    if (courses.isNotEmpty()) {
                        DynamicCoursesListContent(
                            courses = courses,
                            onEnroll = { onShowMessage("Enrolled in ${it.title}") }
                        )
                    } else {
                        InteractiveActionListContent(
                            header = "Structured Spiritual Courses",
                            items = listOf(
                                "Discover Yourself (6 Weeks)" to "Foundational introduction to Bhagavad Gita & Mantra Meditation",
                                "Bhagavad Gita Study Circle" to "Weekly interactive verse-by-verse exploration",
                                "Bhakti Shastri Preparation" to "Deep study of Gita, Nectar of Devotion & Isopanisad"
                            ),
                            actionLabel = "Enroll",
                            completedLabel = "Enrolled",
                            onAction = { onShowMessage("Enrolled in $it") }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DynamicCoursesListContent(
    courses: List<CourseItem>,
    onEnroll: (CourseItem) -> Unit
) {
    var enrolledIds by rememberSaveable { mutableStateOf(setOf<Int>()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Published Courses (${courses.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        items(courses, key = { it.id }) { course ->
            val enrolled = course.id in enrolledIds
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = course.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${course.level} • ${course.accessType} • ${course.lessons.size} lessons",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (course.description.isNotBlank()) {
                        Text(
                            text = course.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    course.lessons.forEach { lesson ->
                        Text(
                            text = "• ${lesson.title} (${lesson.mediaType} • ${lesson.durationMinutes}m)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (enrolled) {
                        FilledTonalButton(onClick = {}, enabled = false) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enrolled")
                        }
                    } else {
                        Button(
                            onClick = {
                                enrolledIds = enrolledIds + course.id
                                onEnroll(course)
                            }
                        ) {
                            Text("Enroll Now")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JapaCounterContent(
    sadhana: SadhanaState,
    onTapBead: () -> Unit,
    onResetBeads: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Hare Krishna Hare Krishna\nKrishna Krishna Hare Hare\nHare Rama Hare Rama\nRama Rama Hare Hare",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Rounds Today: ${sadhana.roundsCompleted} / ${sadhana.targetRounds}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (sadhana.currentBeadCount / 108f).coerceIn(0f, 1f) },
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
            )
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(4.dp, MaterialTheme.colorScheme.primary),
            shadowElevation = 6.dp,
            modifier = Modifier
                .size(210.dp)
                .clip(CircleShape)
                .clickable(onClick = onTapBead)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "${sadhana.currentBeadCount}",
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "of 108 beads",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Tap to Chant",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        OutlinedButton(
            onClick = onResetBeads,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Reset Current Bead Count")
        }
    }
}

@Composable
private fun DynamicCoursesListContent(
    courses: List<CourseItem>,
    onEnroll: (CourseItem) -> Unit
) {
    var enrolledIds by rememberSaveable { mutableStateOf(setOf<Int>()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Published Courses (${courses.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        items(courses, key = { it.id }) { course ->
            val enrolled = course.id in enrolledIds
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = course.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${course.level} • ${course.accessType} • ${course.lessons.size} lessons",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (course.description.isNotBlank()) {
                        Text(
                            text = course.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    course.lessons.forEach { lesson ->
                        Text(
                            text = "• ${lesson.title} (${lesson.mediaType} • ${lesson.durationMinutes}m)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (enrolled) {
                        FilledTonalButton(onClick = {}, enabled = false) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enrolled")
                        }
                    } else {
                        Button(
                            onClick = {
                                enrolledIds = enrolledIds + course.id
                                onEnroll(course)
                            }
                        ) {
                            Text("Enroll Now")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimpleListDetailContent(
    headerTitle: String,
    headerBody: String,
    items: List<String>,
    onItemClick: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = headerBody,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        items(items) { item ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onItemClick(item) }
            ) {
                Text(
                    text = item,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun DynamicCoursesListContent(
    courses: List<CourseItem>,
    onEnroll: (CourseItem) -> Unit
) {
    var enrolledIds by rememberSaveable { mutableStateOf(setOf<Int>()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Published Courses (${courses.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        items(courses, key = { it.id }) { course ->
            val enrolled = course.id in enrolledIds
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = course.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${course.level} • ${course.accessType} • ${course.lessons.size} lessons",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (course.description.isNotBlank()) {
                        Text(
                            text = course.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    course.lessons.forEach { lesson ->
                        Text(
                            text = "• ${lesson.title} (${lesson.mediaType} • ${lesson.durationMinutes}m)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (enrolled) {
                        FilledTonalButton(onClick = {}, enabled = false) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enrolled")
                        }
                    } else {
                        Button(
                            onClick = {
                                enrolledIds = enrolledIds + course.id
                                onEnroll(course)
                            }
                        ) {
                            Text("Enroll Now")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioPlayableListContent(
    header: String,
    tracks: List<Pair<String, String>>,
    onPlayToggle: (String, Boolean) -> Unit
) {
    var activeTrack by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = header,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        items(tracks) { (title, subtitle) ->
            val isPlaying = activeTrack == title
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isPlaying) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        activeTrack = if (isPlaying) null else title
                        onPlayToggle(title, !isPlaying)
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = if (isPlaying) "Now Playing • $subtitle" else subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DynamicCoursesListContent(
    courses: List<CourseItem>,
    onEnroll: (CourseItem) -> Unit
) {
    var enrolledIds by rememberSaveable { mutableStateOf(setOf<Int>()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Published Courses (${courses.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        items(courses, key = { it.id }) { course ->
            val enrolled = course.id in enrolledIds
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = course.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${course.level} • ${course.accessType} • ${course.lessons.size} lessons",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (course.description.isNotBlank()) {
                        Text(
                            text = course.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    course.lessons.forEach { lesson ->
                        Text(
                            text = "• ${lesson.title} (${lesson.mediaType} • ${lesson.durationMinutes}m)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (enrolled) {
                        FilledTonalButton(onClick = {}, enabled = false) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enrolled")
                        }
                    } else {
                        Button(
                            onClick = {
                                enrolledIds = enrolledIds + course.id
                                onEnroll(course)
                            }
                        ) {
                            Text("Enroll Now")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveDarshanContent() {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.radha_krishna_darshan),
                    contentDescription = "Sri Sri Radha Krishna Live Darshan",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        item {
            Text(
                text = "Daily Temple Arati Timings",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        items(
            listOf(
                "4:30 AM" to "Mangala Arati",
                "7:15 AM" to "Shringar Darshan & Guru Puja",
                "12:30 PM" to "Raj Bhoga Arati",
                "4:15 PM" to "Uthapan Darshan",
                "7:00 PM" to "Sandhya Gaura Arati",
                "8:30 PM" to "Shayana Arati"
            )
        ) { (time, name) ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    Text(time, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun DynamicCoursesListContent(
    courses: List<CourseItem>,
    onEnroll: (CourseItem) -> Unit
) {
    var enrolledIds by rememberSaveable { mutableStateOf(setOf<Int>()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Published Courses (${courses.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        items(courses, key = { it.id }) { course ->
            val enrolled = course.id in enrolledIds
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = course.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${course.level} • ${course.accessType} • ${course.lessons.size} lessons",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (course.description.isNotBlank()) {
                        Text(
                            text = course.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    course.lessons.forEach { lesson ->
                        Text(
                            text = "• ${lesson.title} (${lesson.mediaType} • ${lesson.durationMinutes}m)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (enrolled) {
                        FilledTonalButton(onClick = {}, enabled = false) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enrolled")
                        }
                    } else {
                        Button(
                            onClick = {
                                enrolledIds = enrolledIds + course.id
                                onEnroll(course)
                            }
                        ) {
                            Text("Enroll Now")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InteractiveActionListContent(
    header: String,
    items: List<Pair<String, String>>,
    actionLabel: String,
    completedLabel: String,
    onAction: (String) -> Unit
) {
    var completedSet by rememberSaveable { mutableStateOf(setOf<String>()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = header,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        items(items) { (title, desc) ->
            val isDone = title in completedSet
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isDone) {
                        FilledTonalButton(onClick = {}, enabled = false) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(completedLabel)
                        }
                    } else {
                        Button(
                            onClick = {
                                completedSet = completedSet + title
                                onAction(title)
                            }
                        ) {
                            Text(actionLabel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DynamicCoursesListContent(
    courses: List<CourseItem>,
    onEnroll: (CourseItem) -> Unit
) {
    var enrolledIds by rememberSaveable { mutableStateOf(setOf<Int>()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Published Courses (${courses.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        items(courses, key = { it.id }) { course ->
            val enrolled = course.id in enrolledIds
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = course.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${course.level} • ${course.accessType} • ${course.lessons.size} lessons",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (course.description.isNotBlank()) {
                        Text(
                            text = course.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    course.lessons.forEach { lesson ->
                        Text(
                            text = "• ${lesson.title} (${lesson.mediaType} • ${lesson.durationMinutes}m)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (enrolled) {
                        FilledTonalButton(onClick = {}, enabled = false) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enrolled")
                        }
                    } else {
                        Button(
                            onClick = {
                                enrolledIds = enrolledIds + course.id
                                onEnroll(course)
                            }
                        ) {
                            Text("Enroll Now")
                        }
                    }
                }
            }
        }
    }
}
