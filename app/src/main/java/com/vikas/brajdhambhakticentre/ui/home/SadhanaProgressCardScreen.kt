package com.vikas.brajdhambhakticentre.ui.home

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vikas.brajdhambhakticentre.BuildConfig
import com.vikas.brajdhambhakticentre.data.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale

data class SadhanaDayEntry(
    val date: String, // YYYY-MM-DD
    val getUp: Int = -1,
    val prevSleep: Int = -1,
    val daySleep: Int = -1,
    val takingBath: Int = -1,
    val japaAttendance: Int = -1,
    val roundsBy730: Int = -1,
    val totalRounds: Int = -1,
    val completion16Time: Int = -1,
    val bookReading: Int = -1,
    val lectureHearing: Int = -1,
    val selfStudy: Int = -1,
    val sameDayFilled: Int = -1,
    val ramayan9pm: Int = -1
) {
    val answeredCount: Int
        get() = listOf(
            getUp, prevSleep, daySleep, takingBath, japaAttendance,
            roundsBy730, totalRounds, completion16Time, bookReading,
            lectureHearing, selfStudy, sameDayFilled, ramayan9pm
        ).count { it >= 0 }

    val isComplete: Boolean
        get() = answeredCount == 13

    val totalScore: Int
        get() = listOf(
            getUp, prevSleep, daySleep, takingBath, japaAttendance,
            roundsBy730, totalRounds, completion16Time, bookReading,
            lectureHearing, selfStudy, sameDayFilled, ramayan9pm
        ).filter { it >= 0 }.sum()

    fun toJson(): JSONObject = JSONObject().apply {
        put("entry_date", date)
        put("get_up", getUp)
        put("prev_sleep", prevSleep)
        put("day_sleep", daySleep)
        put("taking_bath", takingBath)
        put("japa_attendance", japaAttendance)
        put("rounds_by_730", roundsBy730)
        put("total_rounds", totalRounds)
        put("completion_16_time", completion16Time)
        put("book_reading", bookReading)
        put("lecture_hearing", lectureHearing)
        put("self_study", selfStudy)
        put("same_day_filled", sameDayFilled)
        put("ramayan_9pm", ramayan9pm)
        put("total_score", totalScore)
    }

    companion object {
        fun fromJson(o: JSONObject): SadhanaDayEntry = SadhanaDayEntry(
            date = o.optString("entry_date", o.optString("date")),
            getUp = o.optInt("get_up"),
            prevSleep = o.optInt("prev_sleep"),
            daySleep = o.optInt("day_sleep"),
            takingBath = o.optInt("taking_bath"),
            japaAttendance = o.optInt("japa_attendance"),
            roundsBy730 = o.optInt("rounds_by_730"),
            totalRounds = o.optInt("total_rounds"),
            completion16Time = o.optInt("completion_16_time"),
            bookReading = o.optInt("book_reading"),
            lectureHearing = o.optInt("lecture_hearing"),
            selfStudy = o.optInt("self_study"),
            sameDayFilled = o.optInt("same_day_filled"),
            ramayan9pm = o.optInt("ramayan_9pm")
        )
    }
}

private class SadhanaProgressLocalStore(context: Context, userId: String) {
    private val key = "entries_${userId.ifBlank { "default" }}"
    private val prefs = context.getSharedPreferences("brajdham_sadhana_progress_cards", Context.MODE_PRIVATE)

    fun loadAll(): Map<String, SadhanaDayEntry> {
        val raw = prefs.getString(key, null) ?: return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            buildMap {
                for (i in 0 until arr.length()) {
                    val entry = SadhanaDayEntry.fromJson(arr.getJSONObject(i))
                    if (entry.date.isNotBlank()) put(entry.date, entry)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun saveAll(map: Map<String, SadhanaDayEntry>) {
        val arr = JSONArray()
        map.values.sortedByDescending { it.date }.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(key, arr.toString()).apply()
    }
}

private fun formatDate(year: Int, month0: Int, day: Int): String =
    String.format(Locale.US, "%04d-%02d-%02d", year, month0 + 1, day)

private fun todayDate(): String {
    val c = Calendar.getInstance()
    return formatDate(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
}

private fun daysInMonth(year: Int, month0: Int): Int {
    val c = Calendar.getInstance()
    c.set(year, month0, 1)
    return c.getActualMaximum(Calendar.DAY_OF_MONTH)
}

private fun monthLabel(year: Int, month0: Int): String {
    val names = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    return "${names[month0.coerceIn(0, 11)]} $year"
}

private val FilledGreen = Color(0xFF106A4A)
private val MissingRed = Color(0xFFB91C1C)
private val HeaderNavy = Color(0xFF132A42)
private val AccentGold = Color(0xFFC8942C)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SadhanaProgressCardScreen(
    userId: String,
    userName: String,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(userId) { SadhanaProgressLocalStore(context, userId) }
    val sessionManager = remember { SessionManager(context) }

    val now = remember { Calendar.getInstance() }
    val todayStr = remember { todayDate() }
    var viewYear by remember { mutableIntStateOf(now.get(Calendar.YEAR)) }
    var viewMonth0 by remember { mutableIntStateOf(now.get(Calendar.MONTH)) }
    var selectedDate by remember { mutableStateOf(todayStr) }
    var entries by remember { mutableStateOf(store.loadAll()) }
    var isSaving by remember { mutableStateOf(false) }
    var submittedPopupEntry by remember { mutableStateOf<SadhanaDayEntry?>(null) }

    // Form state bound to selectedDate (all 13 questions start unselected: -1)
    var form by remember(selectedDate, entries) {
        mutableStateOf(
            entries[selectedDate] ?: SadhanaDayEntry(date = selectedDate)
        )
    }

    // Fetch live entries from backend when signed in
    LaunchedEffect(userId) {
        val token = sessionManager.getAccessToken()
        if (token.isBlank()) return@LaunchedEffect
        val remote = withContext(Dispatchers.IO) {
            runCatching<Map<String, SadhanaDayEntry>?> {
                val base = BuildConfig.BACKEND_URL.trimEnd('/')
                val conn = (URL("$base/api/sadhana/progress").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("Authorization", "Bearer $token")
                }
                if (conn.responseCode !in 200..299) return@runCatching null
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val arr = json.optJSONArray("entries") ?: return@runCatching null
                buildMap<String, SadhanaDayEntry> {
                    for (i in 0 until arr.length()) {
                        val e = SadhanaDayEntry.fromJson(arr.getJSONObject(i))
                        if (e.date.isNotBlank()) put(e.date, e)
                    }
                }
            }.getOrNull()
        }
        if (remote != null) {
            entries = remote
            store.saveAll(remote)
        }
    }

    val totalDaysInView = daysInMonth(viewYear, viewMonth0)
    val monthPrefix = String.format(Locale.US, "%04d-%02d-", viewYear, viewMonth0 + 1)
    val filledThisMonth = entries.values.filter { it.date.startsWith(monthPrefix) }
    val missingDates = buildList {
        for (d in 1..totalDaysInView) {
            val ds = formatDate(viewYear, viewMonth0, d)
            if (ds <= todayStr && !entries.containsKey(ds)) {
                add(ds)
            }
        }
    }
    val totalScoreAll = entries.values.sumOf { it.totalScore }
    val avgScore = if (entries.isNotEmpty()) totalScoreAll.toDouble() / entries.size else 0.0

    fun saveEntry() {
        if (isSaving) return
        if (entries.containsKey(selectedDate)) {
            onShowMessage("Already submitted for $selectedDate. Duplicate entry is not allowed.")
            return
        }
        if (!form.isComplete) {
            onShowMessage("Please answer all 13 questions (${13 - form.answeredCount} remaining).")
            return
        }
        val token = sessionManager.getAccessToken()
        if (token.isBlank()) {
            onShowMessage("Please sign in with your registered account first to submit your Progress Card.")
            return
        }
        isSaving = true
        val toSave = form.copy(date = selectedDate)

        scope.launch {
            val resultPair = withContext(Dispatchers.IO) {
                runCatching {
                    val base = BuildConfig.BACKEND_URL.trimEnd('/')
                    val conn = (URL("$base/api/sadhana/progress").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 8000
                        readTimeout = 8000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json")
                        setRequestProperty("Authorization", "Bearer $token")
                    }
                    conn.outputStream.bufferedWriter().use { it.write(toSave.toJson().toString()) }
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    val detail = runCatching { JSONObject(body).optString("detail", "") }.getOrDefault("")
                    Pair(code, detail.ifBlank { body.take(160) })
                }.getOrElse { Pair(0, it.message ?: "Network error") }
            }
            isSaving = false
            val (code, detail) = resultPair
            if (code !in 200..299) {
                onShowMessage(
                    detail.ifBlank { "Could not save to server (HTTP $code). Please try again." }
                )
                return@launch
            }
            val updated = entries.toMutableMap().apply { put(selectedDate, toSave) }
            entries = updated
            store.saveAll(updated)
            submittedPopupEntry = toSave
        }
    }

    submittedPopupEntry?.let { saved ->
        val pct = String.format(Locale.US, "%.1f", (saved.totalScore / 65.0) * 100.0)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { submittedPopupEntry = null },
            title = {
                Text(
                    text = "Hare Krishna! Progress Card Saved",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Date: ${saved.date}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = HeaderNavy,
                        border = BorderStroke(2.dp, AccentGold)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("TODAY'S SCORE", color = Color(0xFFF0C975), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("${saved.totalScore} / 65", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                            Text("$pct% Complete", color = Color(0xFF4ADE80), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "This date is now locked and cannot be submitted again. Keep chanting Hare Krishna!",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = { submittedPopupEntry = null }) {
                    Text("Jaya! Done", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Sadhana Progress Card", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = HeaderNavy,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Summary Header Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = HeaderNavy),
                    border = BorderStroke(1.5.dp, AccentGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Hare Krishna, ${userName.ifBlank { "Devotee" }}",
                            color = Color(0xFFF0C975),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            SummaryStat("Filled", "${entries.size} days", Color(0xFF4ADE80))
                            SummaryStat("Missed", "${missingDates.size} days", Color(0xFFF87171))
                            SummaryStat("Score", "$totalScoreAll", Color(0xFFF0C975))
                            SummaryStat("Avg/Day", String.format(Locale.US, "%.1f/65", avgScore), Color.White)
                        }
                    }
                }
            }

            // Monthly Calendar Grid (Green = Filled, Red = Missing)
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                if (viewMonth0 == 0) { viewMonth0 = 11; viewYear -= 1 } else viewMonth0 -= 1
                            }) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                            }
                            Text(
                                text = "${monthLabel(viewYear, viewMonth0)} (${filledThisMonth.size}/$totalDaysInView filled)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            IconButton(onClick = {
                                if (viewMonth0 == 11) { viewMonth0 = 0; viewYear += 1 } else viewMonth0 += 1
                            }) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                            }
                        }

                        // Legend
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LegendDot(FilledGreen, "Filled")
                            Spacer(modifier = Modifier.width(12.dp))
                            LegendDot(MissingRed.copy(alpha = 0.7f), "Missing")
                            Spacer(modifier = Modifier.width(12.dp))
                            LegendDot(AccentGold, "Selected")
                        }

                        val firstDayCal = Calendar.getInstance().apply { set(viewYear, viewMonth0, 1) }
                        val offset = firstDayCal.get(Calendar.DAY_OF_WEEK) - 1 // Sun=0
                        val cells = offset + totalDaysInView
                        val rows = (cells + 6) / 7
                        for (r in 0 until rows) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                for (cIdx in 0 until 7) {
                                    val cellNum = r * 7 + cIdx - offset + 1
                                    if (cellNum < 1 || cellNum > totalDaysInView) {
                                        Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                                    } else {
                                        val ds = formatDate(viewYear, viewMonth0, cellNum)
                                        val isFilled = entries.containsKey(ds)
                                        val isSelected = ds == selectedDate
                                        val isFuture = ds > todayStr
                                        val bgColor = when {
                                            isFilled -> FilledGreen
                                            !isFuture -> MissingRed.copy(alpha = 0.18f)
                                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                        }
                                        val txtColor = when {
                                            isFilled -> Color.White
                                            !isFuture -> MissingRed
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .padding(2.dp)
                                                .clip(CircleShape)
                                                .background(bgColor)
                                                .clickable { selectedDate = ds },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isSelected) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = Color.Transparent,
                                                    border = BorderStroke(2.5.dp, AccentGold),
                                                    modifier = Modifier.fillMaxSize()
                                                ) {}
                                            }
                                            Text(
                                                text = cellNum.toString(),
                                                color = txtColor,
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected || isFilled) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (missingDates.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Missing Days (tap to fill):",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MissingRed
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                missingDates.take(10).forEach { ds ->
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MissingRed.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, MissingRed.copy(alpha = 0.45f)),
                                        modifier = Modifier.clickable { selectedDate = ds }
                                    ) {
                                        Text(
                                            text = ds.takeLast(5),
                                            color = MissingRed,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Form Header for Selected Date
            item {
                val alreadyFilled = entries.containsKey(selectedDate)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (alreadyFilled) FilledGreen.copy(alpha = 0.12f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Date: $selectedDate",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = if (alreadyFilled) "Already Submitted & Locked — cannot repeat" else "${form.answeredCount} / 13 questions answered",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (alreadyFilled) FilledGreen else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(shape = RoundedCornerShape(10.dp), color = if (alreadyFilled) FilledGreen else AccentGold) {
                            Text(
                                text = "${(entries[selectedDate] ?: form).totalScore} / 65",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            if (entries.containsKey(selectedDate)) {
                item {
                    val locked = entries[selectedDate]!!
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = FilledGreen.copy(alpha = 0.08f)),
                        border = BorderStroke(1.5.dp, FilledGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Progress Card Submitted & Locked",
                                color = FilledGreen,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "This date has already been recorded and cannot be submitted again. Select a missing date from the calendar above.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Get up: ${locked.getUp}/5 • Prev Sleep: ${locked.prevSleep}/5 • Day Sleep: ${locked.daySleep}/5 • Bath: ${locked.takingBath}/5",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                text = "Japa Att: ${locked.japaAttendance}/5 • By 7:30: ${locked.roundsBy730}/5 • Total Rounds: ${locked.totalRounds}/5 • 16 Done: ${locked.completion16Time}/5",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                text = "Book: ${locked.bookReading}/5 • Lecture: ${locked.lectureHearing}/5 • Study: ${locked.selfStudy}/5 • Same Day: ${locked.sameDayFilled}/5 • Ramayan: ${locked.ramayan9pm}/5",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            } else {

            // All 13 Exact Progress Card Questions
            item {
                ScoreQuestionCard(
                    title = "1. Get up *",
                    rubric = "By 4:30am - 5; 4:31–4:45am - 4; 4:46–5am - 3; 5:01–5:15am - 2; 5:16–5:30am - 1; After 5:31am - 0",
                    options = listOf(0, 1, 2, 3, 4, 5),
                    selected = form.getUp,
                    onSelect = { form = form.copy(getUp = it) }
                )
            }
            item {
                ScoreQuestionCard(
                    title = "2. Previous Night Sleep time *",
                    rubric = "By 10pm - 5; 10:01–10:15pm - 4; 10:16–10:30pm - 3; 10:31–10:45pm - 2; 10:46–11pm - 1; After 11:01pm - 0",
                    options = listOf(0, 1, 2, 3, 4, 5),
                    selected = form.prevSleep,
                    onSelect = { form = form.copy(prevSleep = it) }
                )
            }
            item {
                ScoreQuestionCard(
                    title = "3. Day Sleeping time *",
                    rubric = "Below 45mins - 5; 46–60mins - 4; 61–75mins - 3; 76–90mins - 2; 91–105mins - 1; More than 106mins - 0",
                    options = listOf(0, 1, 2, 3, 4, 5),
                    selected = form.daySleep,
                    onSelect = { form = form.copy(daySleep = it) }
                )
            }
            item {
                ScoreQuestionCard(
                    title = "4. Taking Bath *",
                    rubric = "If Yes - 5; If No - 0",
                    options = listOf(5, 0),
                    selected = form.takingBath,
                    onSelect = { form = form.copy(takingBath = it) }
                )
            }
            item {
                ScoreQuestionCard(
                    title = "5. Japa Attendance *",
                    rubric = "At least 1 round in morning Telegram Video call or Morning Program at Brajdham Centre = 5, else 0.\nNote: Only Japa Mala (beads) rounds count.",
                    options = listOf(5, 0),
                    selected = form.japaAttendance,
                    onSelect = { form = form.copy(japaAttendance = it) }
                )
            }
            item {
                ScoreQuestionCard(
                    title = "6. Rounds Chanted by 7:30am *",
                    rubric = "16+ = 5; 12–15 = 4; 8–11 = 3; 4–7 = 2; 1–3 = 1; No rounds = 0.\nNote: Only Japa Mala (beads) rounds count.",
                    options = listOf(0, 1, 2, 3, 4, 5),
                    selected = form.roundsBy730,
                    onSelect = { form = form.copy(roundsBy730 = it) }
                )
            }
            item {
                ScoreQuestionCard(
                    title = "7. Total Rounds chanted in the day *",
                    rubric = "16+ = 5; 12–15 = 4; 8–11 = 3; 4–7 = 2; 1–3 = 1; No rounds = 0.\nNote: Only Japa Mala (beads) rounds count.",
                    options = listOf(0, 1, 2, 3, 4, 5),
                    selected = form.totalRounds,
                    onSelect = { form = form.copy(totalRounds = it) }
                )
            }
            item {
                ScoreQuestionCard(
                    title = "8. 16 rounds Completion time *",
                    rubric = "7:30am - 5; By 9am - 4; By 12pm - 3; By 3pm - 2; By 6pm - 1; After 6pm / not 16 rounds - 0.\nNote: Only Japa Mala (beads) rounds count.",
                    options = listOf(0, 1, 2, 3, 4, 5),
                    selected = form.completion16Time,
                    onSelect = { form = form.copy(completion16Time = it) }
                )
            }
            item {
                ScoreQuestionCard(
                    title = "9. Prabhupad Book Reading *",
                    rubric = "More than 31mins - 5; 21–30mins - 4; 16–20mins - 3; 11–15mins - 2; 5–10mins - 1; Less than 5mins - 0",
                    options = listOf(0, 1, 2, 3, 4, 5),
                    selected = form.bookReading,
                    onSelect = { form = form.copy(bookReading = it) }
                )
            }
            item {
                ScoreQuestionCard(
                    title = "10. Lecture Hearing *",
                    rubric = "More than 31mins - 5; 21–30mins - 4; 16–20mins - 3; 11–15mins - 2; 5–10mins - 1; Less than 5mins - 0",
                    options = listOf(0, 1, 2, 3, 4, 5),
                    selected = form.lectureHearing,
                    onSelect = { form = form.copy(lectureHearing = it) }
                )
            }
            item {
                ScoreQuestionCard(
                    title = "11. Self Study / Job Hours *",
                    rubric = "More than 5hrs - 5; 4–5hrs - 4; 3–4hrs - 3; 2–3hrs - 2; 1–2hrs - 1; Less than 1hr - 0",
                    options = listOf(0, 1, 2, 3, 4, 5),
                    selected = form.selfStudy,
                    onSelect = { form = form.copy(selfStudy = it) }
                )
            }
            item {
                ScoreQuestionCard(
                    title = "12. Progress Card filled on same day *",
                    rubric = "Yes - 5; No - 0",
                    options = listOf(5, 0),
                    selected = form.sameDayFilled,
                    onSelect = { form = form.copy(sameDayFilled = it) }
                )
            }
            item {
                ScoreQuestionCard(
                    title = "13. Attended 9PM Ramayan Discussion (15+ min) *",
                    rubric = "Yes - 5; No - 0",
                    options = listOf(5, 0),
                    selected = form.ramayan9pm,
                    onSelect = { form = form.copy(ramayan9pm = it) }
                )
            }

            // Save Button
            item {
                Button(
                    onClick = { saveEntry() },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isSaving) "Saving..." else "Save Progress Card (${form.totalScore} / 65)",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            } // end else (not locked)

            // Filled History List
            if (entries.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Your Filled History (${entries.size} days)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
                items(entries.values.sortedByDescending { it.date }, key = { it.date }) { e ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedDate = e.date }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(e.date, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "GetUp:${e.getUp} • Rounds:${e.totalRounds} • Book:${e.bookReading} • Lecture:${e.lectureHearing}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(shape = RoundedCornerShape(999.dp), color = FilledGreen) {
                                Text(
                                    text = "${e.totalScore} / 65",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (isSaving) {
        com.vikas.brajdhambhakticentre.ui.common.BrajdhamLoadingOverlay(
            message = "Saving Sadhana Progress Card..."
        )
    }
}

@Composable
private fun SummaryStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = color, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        Text(label, color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ScoreQuestionCard(
    title: String,
    rubric: String,
    options: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = rubric,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { score ->
                    val isSelected = score == selected
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clickable { onSelect(score) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = score.toString(),
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
