package com.vikas.brajdhambhakticentre.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.vikas.brajdhambhakticentre.data.RemoteSyncClient
import com.vikas.brajdhambhakticentre.data.SyncedMobileContent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vikas.brajdhambhakticentre.R
import com.vikas.brajdhambhakticentre.ui.auth.CompleteProfileScreen
import com.vikas.brajdhambhakticentre.ui.auth.DevoteeProfile
import com.vikas.brajdhambhakticentre.ui.auth.DevoteeWelcomeScreen
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppShell(
    devotee: DevoteeProfile,
    onSignOut: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    onUpdateProfile: ((DevoteeProfile) -> Unit)? = null,
    onChangePassword: ((String, String) -> Unit)? = null,
    onSwitchAccount: (() -> Unit)? = null,
    onDeleteAccount: (() -> Unit)? = null,
    networkError: String? = null,
    onDismissError: () -> Unit = {}
) {
    val initialTarget = rememberSaveable(devotee.dailyJapaRounds) {
        parseTargetRounds(devotee.dailyJapaRounds)
    }

    var currentTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var selectedFeature by rememberSaveable { mutableStateOf<SpiritualFeatureId?>(null) }
    var sadhanaRounds by rememberSaveable { mutableStateOf(4) }
    var sadhanaBeads by rememberSaveable { mutableStateOf(0) }
    var mangalaDone by rememberSaveable { mutableStateOf(true) }
    var gitaDone by rememberSaveable { mutableStateOf(true) }
    var kirtanDone by rememberSaveable { mutableStateOf(false) }
    var sevaDone by rememberSaveable { mutableStateOf(false) }
    var ekadashiReminders by rememberSaveable { mutableStateOf(setOf("ekadashi_1")) }
    var notifications by rememberSaveable { mutableStateOf(SpiritualContentRepository.initialNotifications) }
    var showNotificationsDialog by rememberSaveable { mutableStateOf(false) }
    var isEditingProfile by rememberSaveable { mutableStateOf(false) }
    var syncedContent by remember { mutableStateOf<SyncedMobileContent?>(null) }

    LaunchedEffect(Unit) {
        syncedContent = RemoteSyncClient.fetchMobileSync()
    }

    val sadhanaState = SadhanaState(
        roundsCompleted = sadhanaRounds,
        targetRounds = initialTarget,
        currentBeadCount = sadhanaBeads,
        mangalaAratiDone = mangalaDone,
        gitaReadingDone = gitaDone,
        kirtanHearingDone = kirtanDone,
        sevaOfferedDone = sevaDone
    )

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val unreadCount = notifications.count { it.isUnread }

    BackHandler(enabled = isEditingProfile || selectedFeature != null || drawerState.isOpen || currentTab != MainTab.HOME) {
        when {
            isEditingProfile -> isEditingProfile = false
            selectedFeature != null -> selectedFeature = null
            drawerState.isOpen -> scope.launch { drawerState.close() }
            currentTab != MainTab.HOME -> currentTab = MainTab.HOME
        }
    }

    if (isEditingProfile) {
        CompleteProfileScreen(
            initialProfile = devotee,
            isEditing = true,
            onSubmitProfile = { updated, _ ->
                onUpdateProfile?.invoke(updated)
                isEditingProfile = false
            },
            onSwitchAccountOrSignOut = { isEditingProfile = false }
        )
        return
    }

    if (showNotificationsDialog) {
        NotificationsDialog(
            notifications = notifications,
            onMarkAllRead = {
                notifications = notifications.map { it.copy(isUnread = false) }
            },
            onDismiss = { showNotificationsDialog = false }
        )
    }

    val activeFeature = selectedFeature
    if (activeFeature != null) {
        AnimatedContent(
            targetState = activeFeature,
            transitionSpec = {
                (slideInHorizontally(animationSpec = tween(250)) { it / 4 } + fadeIn()) togetherWith
                    (slideOutHorizontally(animationSpec = tween(200)) { -it / 4 } + fadeOut())
            },
            label = "feature_detail_transition"
        ) { feature ->
            FeatureDetailScreen(
                feature = feature,
                sadhanaState = sadhanaState,
                ekadashiReminderIds = ekadashiReminders,
                onBack = { selectedFeature = null },
                onTapJapaBead = {
                    val nextBead = sadhanaBeads + 1
                    if (nextBead >= 108) {
                        sadhanaBeads = 0
                        sadhanaRounds += 1
                        onShowSnackbar("Hare Krishna! 1 Japa round completed.")
                    } else {
                        sadhanaBeads = nextBead
                    }
                },
                onResetJapaBeads = { sadhanaBeads = 0 },
                onToggleEkadashiReminder = { id ->
                    val updated = if (id in ekadashiReminders) {
                        ekadashiReminders - id
                    } else {
                        ekadashiReminders + id
                    }
                    ekadashiReminders = updated
                    onShowSnackbar(
                        if (id in updated) "Ekadashi reminder enabled" else "Reminder removed"
                    )
                },
                onShowMessage = onShowSnackbar
            )
        }
        return
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        shadowElevation = 1.dp
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.brajdham_logo),
                            contentDescription = "Brajdham Bhakti Centre",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .fillMaxWidth()
                                .height(48.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Hare Krishna, ${devotee.spiritualName.ifBlank { devotee.fullName.ifBlank { "Devotee" } }}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))

                MainTab.entries.forEach { tab ->
                    NavigationDrawerItem(
                        label = { Text(tab.label) },
                        selected = currentTab == tab,
                        icon = { Icon(tabIcon(tab, selected = currentTab == tab), contentDescription = null) },
                        onClick = {
                            currentTab = tab
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                NavigationDrawerItem(
                    label = { Text("Japa Counter") },
                    selected = false,
                    icon = { Icon(featureIcon(SpiritualFeatureId.JAPA_COUNTER), contentDescription = null) },
                    onClick = {
                        scope.launch { drawerState.close() }
                        selectedFeature = SpiritualFeatureId.JAPA_COUNTER
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                NavigationDrawerItem(
                    label = { Text("Live Darshan") },
                    selected = false,
                    icon = { Icon(featureIcon(SpiritualFeatureId.LIVE_DARSHAN), contentDescription = null) },
                    onClick = {
                        scope.launch { drawerState.close() }
                        selectedFeature = SpiritualFeatureId.LIVE_DARSHAN
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                NavigationDrawerItem(
                    label = { Text("Sign Out") },
                    selected = false,
                    icon = { Icon(Icons.Outlined.Close, contentDescription = null) },
                    onClick = {
                        scope.launch { drawerState.close() }
                        onSignOut()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        }
    ) {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(
                                imageVector = Icons.Filled.Menu,
                                contentDescription = "Open navigation menu"
                            )
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White,
                                shadowElevation = 1.dp
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.brajdham_logo),
                                    contentDescription = "Brajdham Bhakti Centre Logo",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                        .height(26.dp)
                                        .width(96.dp)
                                )
                            }
                            Text(
                                text = if (currentTab == MainTab.HOME) "" else currentTab.label,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { showNotificationsDialog = true }) {
                            BadgedBox(
                                badge = {
                                    if (unreadCount > 0) {
                                        Badge { Text("$unreadCount") }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Notifications,
                                    contentDescription = "Notifications"
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp
                ) {
                    MainTab.entries.forEach { tab ->
                        val isSelected = currentTab == tab
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = { currentTab = tab },
                            icon = {
                                Icon(
                                    imageVector = tabIcon(tab, isSelected),
                                    contentDescription = tab.label
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    maxLines = 1
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Crossfade(targetState = currentTab, label = "main_tab_crossfade") { tab ->
                    when (tab) {
                        MainTab.HOME -> {
                            HomeScreen(
                                devotee = devotee,
                                sadhanaState = sadhanaState,
                                ekadashiReminderIds = ekadashiReminders,
                                onFeatureClick = { feature -> selectedFeature = feature },
                                onOpenTab = { targetTab -> currentTab = targetTab },
                                onIncrementRound = {
                                    sadhanaRounds += 1
                                    onShowSnackbar("Added 1 Japa round ($sadhanaRounds/${initialTarget})")
                                },
                                onToggleEkadashiReminder = { id ->
                                    val updated = if (id in ekadashiReminders) {
                                        ekadashiReminders - id
                                    } else {
                                        ekadashiReminders + id
                                    }
                                    ekadashiReminders = updated
                                    onShowSnackbar(
                                        if (id in updated) "Ekadashi reminder enabled" else "Reminder removed"
                                    )
                                },
                                onAnnouncementClick = { currentTab = MainTab.EVENTS },
                                syncedContent = syncedContent
                            )
                        }

                        MainTab.EXPLORE -> {
                            ExploreScreen(
                                onFeatureClick = { feature -> selectedFeature = feature }
                            )
                        }

                        MainTab.SADHANA -> {
                            SadhanaScreen(
                                sadhana = sadhanaState,
                                onIncrementRound = { sadhanaRounds += 1 },
                                onDecrementRound = { if (sadhanaRounds > 0) sadhanaRounds -= 1 },
                                onToggleMangalaArati = { mangalaDone = !mangalaDone },
                                onToggleGitaReading = { gitaDone = !gitaDone },
                                onToggleKirtanHearing = { kirtanDone = !kirtanDone },
                                onToggleSevaOffered = { sevaDone = !sevaDone },
                                onOpenJapaCounter = { selectedFeature = SpiritualFeatureId.JAPA_COUNTER }
                            )
                        }

                        MainTab.EVENTS -> {
                            EventsScreen(
                                ekadashiReminderIds = ekadashiReminders,
                                onToggleEkadashiReminder = { id ->
                                    val updated = if (id in ekadashiReminders) {
                                        ekadashiReminders - id
                                    } else {
                                        ekadashiReminders + id
                                    }
                                    ekadashiReminders = updated
                                    onShowSnackbar(
                                        if (id in updated) "Ekadashi reminder enabled" else "Reminder removed"
                                    )
                                }
                            )
                        }

                        MainTab.PROFILE -> {
                            DevoteeWelcomeScreen(
                                devotee = devotee,
                                onSignOut = onSignOut,
                                onEditProfile = { isEditingProfile = true },
                                onChangePassword = onChangePassword,
                                onSwitchAccount = onSwitchAccount,
                                onDeleteAccount = onDeleteAccount,
                                networkError = networkError,
                                onDismissError = onDismissError
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: MainTab, selected: Boolean) = when (tab) {
    MainTab.HOME -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
    MainTab.EXPLORE -> if (selected) Icons.Filled.Search else Icons.Outlined.Search
    MainTab.SADHANA -> if (selected) Icons.Filled.Star else Icons.Outlined.Star
    MainTab.EVENTS -> if (selected) Icons.Filled.DateRange else Icons.Outlined.DateRange
    MainTab.PROFILE -> if (selected) Icons.Filled.Person else Icons.Outlined.Person
}

private fun parseTargetRounds(dailyJapaRounds: String): Int {
    val digits = dailyJapaRounds.filter { it.isDigit() }
    return digits.toIntOrNull()?.takeIf { it > 0 } ?: 16
}

@Composable
private fun NotificationsDialog(
    notifications: List<NotificationItem>,
    onMarkAllRead: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Notifications", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onMarkAllRead) {
                    Text("Mark all read")
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                notifications.forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (item.isUnread) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = item.timeAgo,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.body,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
