package com.vikas.brajdhambhakticentre.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vikas.brajdhambhakticentre.BuildConfig
import com.vikas.brajdhambhakticentre.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.util.Locale

data class LeaderboardEntry(
    val rank: Int,
    val name: String,
    val totalScore: Int,
    val recordedDays: Int,
    val totalDays: Int = 365,
    val annualPercentage: Double
)

private val NavyHeader = Color(0xFF132A42)
private val GoldAccent = Color(0xFFC8942C)
private val SilverAccent = Color(0xFF6B859E)
private val BronzeAccent = Color(0xFFB4693E)
private val SlateAccent = Color(0xFF467396)
private val EmeraldBadge = Color(0xFF106A4A)

val defaultLeaderboard2026: List<LeaderboardEntry> = listOf(
    LeaderboardEntry(1, "HG Radha Mohan Prabhu", 25881, 354, 365, 70.91),
    LeaderboardEntry(2, "HG Mohini Radha Mataji", 25077, 324, 365, 68.70),
    LeaderboardEntry(3, "HG Hemangi Priya Mataji", 21617, 326, 365, 59.22),
    LeaderboardEntry(4, "HG Prema Vinodini Mataji", 14895, 235, 365, 40.81),
    LeaderboardEntry(5, "Jyoti", 14205, 355, 365, 38.92),
    LeaderboardEntry(6, "Sangeeta", 6440, 110, 365, 17.64),
    LeaderboardEntry(7, "HG Mayapur Lila Mataji", 6159, 146, 365, 16.87),
    LeaderboardEntry(8, "Charu", 5881, 112, 365, 16.11),
    LeaderboardEntry(9, "HG Divya Dham Prabhu", 4248, 99, 365, 11.64),
    LeaderboardEntry(10, "Vikas", 3836, 49, 365, 10.51),
    LeaderboardEntry(11, "Prashant", 2611, 71, 365, 7.15),
    LeaderboardEntry(12, "HG Shivanand Prabhu", 2294, 35, 365, 6.28),
    LeaderboardEntry(13, "HG Vraj Kishor Prabhu", 2123, 32, 365, 5.82),
    LeaderboardEntry(14, "Mansi", 1635, 27, 365, 4.48),
    LeaderboardEntry(15, "Pragya", 1410, 29, 365, 3.86),
    LeaderboardEntry(16, "HG Nand Nandan Prabhu", 1366, 24, 365, 3.74),
    LeaderboardEntry(17, "Kartik Sharma", 586, 13, 365, 1.61),
    LeaderboardEntry(18, "Honey", 551, 8, 365, 1.51),
    LeaderboardEntry(19, "Aarti", 482, 13, 365, 1.32),
    LeaderboardEntry(20, "Sujata", 373, 7, 365, 1.02),
    LeaderboardEntry(21, "Urvashi", 191, 3, 365, 0.52),
    LeaderboardEntry(22, "Kavya Sharma", 78, 2, 365, 0.21),
    LeaderboardEntry(23, "Nicoletta", 69, 1, 365, 0.19)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaderboardScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var entries by remember { mutableStateOf(defaultLeaderboard2026) }
    var search by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val live: List<LeaderboardEntry>? = withContext(Dispatchers.IO) {
            runCatching<List<LeaderboardEntry>?> {
                val base = BuildConfig.BACKEND_URL.trimEnd('/')
                val conn = (URL("$base/api/leaderboard?year=2026").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                if (conn.responseCode !in 200..299) return@runCatching null
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val arr = json.optJSONArray("entries") ?: return@runCatching null
                buildList<LeaderboardEntry> {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        add(
                            LeaderboardEntry(
                                rank = o.optInt("rank", i + 1),
                                name = o.optString("devotee_name"),
                                totalScore = o.optInt("total_score"),
                                recordedDays = o.optInt("recorded_days"),
                                totalDays = o.optInt("total_days", 365),
                                annualPercentage = o.optDouble("annual_percentage", 0.0)
                            )
                        )
                    }
                }
            }.getOrNull()
        }
        if (!live.isNullOrEmpty()) entries = live
    }

    val filtered = entries.filter {
        search.isBlank() || it.name.contains(search, ignoreCase = true)
    }
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale("en", "IN")) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("2026 Annual Ranking", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = NavyHeader,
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = NavyHeader),
                    border = BorderStroke(2.dp, GoldAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "BRAJDHAM BHAKTI CENTRE",
                            color = Color(0xFFF0C975),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.4.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "2026 Annual Ranking",
                            color = Color.White,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Progress Card • ${entries.size} members • Jan–Dec 2026",
                            color = Color.White.copy(alpha = 0.82f),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search devotee name...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            items(filtered, key = { it.rank }) { entry ->
                val accent = when (entry.rank) {
                    1 -> GoldAccent
                    2 -> SilverAccent
                    3 -> BronzeAccent
                    else -> SlateAccent
                }
                val initials = entry.name
                    .removePrefix("HG ")
                    .trim()
                    .split(" ")
                    .filter { it.isNotBlank() }
                    .take(2)
                    .joinToString("") { it.first().uppercaseChar().toString() }
                    .ifBlank { "D" }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        width = if (entry.rank <= 3) 1.5.dp else 1.dp,
                        color = if (entry.rank <= 3) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = accent,
                            modifier = Modifier.size(width = 36.dp, height = 28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "#${entry.rank}",
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        val avatarRes = when (entry.name.trim().lowercase(Locale.US)) {
                            "hg radha mohan prabhu" -> R.drawable.avatar_radha_mohan
                            "hg mohini radha mataji" -> R.drawable.avatar_mohini_radha
                            "hg hemangi priya mataji" -> R.drawable.avatar_hemangi_priya
                            "hg prema vinodini mataji" -> R.drawable.avatar_prema_vinodini
                            else -> null
                        }
                        if (avatarRes != null) {
                            Image(
                                painter = painterResource(id = avatarRes),
                                contentDescription = entry.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = accent.copy(alpha = 0.16f),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = initials,
                                        color = accent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = entry.name,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = String.format(Locale.US, "%.2f%%", entry.annualPercentage),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accent,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { (entry.annualPercentage / 100.0).toFloat().coerceIn(0.01f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = accent,
                                trackColor = accent.copy(alpha = 0.14f),
                                strokeCap = StrokeCap.Round
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Score: ${numFmt.format(entry.totalScore)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = EmeraldBadge
                                ) {
                                    Text(
                                        text = "${entry.recordedDays} / ${entry.totalDays} days",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Annual % = Total Score ÷ 365 days • Source: brajdham.iskconaligarh.com/p/2026-annual-report.html",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
    }
}
