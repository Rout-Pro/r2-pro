package com.gyan.r2pro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.content.res.Configuration
import android.os.Bundle
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.gyan.r2pro.R
import com.gyan.r2pro.data.AppState
import com.gyan.r2pro.data.NotificationKind
import com.gyan.r2pro.data.TitleItem
import com.gyan.r2pro.ui.AdminScreen
import com.gyan.r2pro.ui.CinematicBackground
import com.gyan.r2pro.ui.DetailsScreen
import com.gyan.r2pro.ui.ExploreScreen
import com.gyan.r2pro.ui.GlassButton
import com.gyan.r2pro.ui.GlassCard
import com.gyan.r2pro.ui.GlassIconButton
import com.gyan.r2pro.ui.HomeScreen
import com.gyan.r2pro.ui.MembershipScreen
import com.gyan.r2pro.ui.MetaText
import com.gyan.r2pro.ui.MyListScreen
import com.gyan.r2pro.ui.PlayerScreen
import com.gyan.r2pro.ui.PlayerSession
import com.gyan.r2pro.ui.ProfileScreen
import com.gyan.r2pro.ui.R2
import com.gyan.r2pro.ui.R2ProTheme
import com.gyan.r2pro.ui.SearchScreen
import com.gyan.r2pro.ui.SignInScreen
import com.gyan.r2pro.ui.CommunityScreen
import com.gyan.r2pro.ui.DownloadsScreen
import com.gyan.r2pro.ui.ProfilesScreen
import com.gyan.r2pro.ui.ProfilePickerScreen
import com.gyan.r2pro.ui.LocalReducedMotion
import com.gyan.r2pro.ui.LocalHighContrast
import com.gyan.r2pro.ui.LocalDataSaver
import com.gyan.r2pro.ui.TitleArtwork

class MainActivity : ComponentActivity() {

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == PlayerSession.ACTION_TOGGLE) {
                PlayerSession.toggle?.invoke()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val filter = IntentFilter(PlayerSession.ACTION_TOGGLE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(pipReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(pipReceiver, filter)
        }
        setContent {
            R2ProTheme {
                R2ProApp()
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipReceiver) }
        super.onDestroy()
    }

    /** Stage 5: pressing Home while playing enters Picture-in-Picture. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (PlayerSession.isPlaying) {
            PlayerSession.enterPip?.invoke()
        }
    }
}

private enum class Tab(val labelRes: Int, val icon: ImageVector) {
    HOME(R.string.nav_home, Icons.Filled.Home),
    EXPLORE(R.string.nav_explore, Icons.Filled.Explore),
    MY_LIST(R.string.nav_my_list, Icons.Filled.Bookmark),
    PROFILE(R.string.nav_profile, Icons.Filled.Person)
}

private sealed interface Screen {
    data class TabScreen(val tab: Tab) : Screen
    data class Details(val titleId: String, val fromTab: Tab) : Screen
    data class Player(val titleId: String, val episode: Int, val fromTab: Tab, val fromDetails: Boolean) : Screen
    data object Admin : Screen
    data object Membership : Screen
    data object Community : Screen
    data object Downloads : Screen
    data object Profiles : Screen
    data object Search : Screen
}

/** Persists navigation across process death instead of resetting to Home. */
private val ScreenSaver = listSaver<Screen, Any>(
    save = { screen ->
        when (screen) {
            is Screen.TabScreen -> listOf("tab", screen.tab.name)
            is Screen.Details -> listOf("details", screen.titleId, screen.fromTab.name)
            is Screen.Player -> listOf(
                "player", screen.titleId, screen.episode,
                screen.fromTab.name, screen.fromDetails
            )
            is Screen.Admin -> listOf("admin")
            is Screen.Membership -> listOf("membership")
            is Screen.Community -> listOf("community")
            is Screen.Downloads -> listOf("downloads")
            is Screen.Profiles -> listOf("profiles")
            is Screen.Search -> listOf("search")
        }
    },
    restore = { values ->
        fun tabAt(index: Int): Tab =
            runCatching { Tab.valueOf(values.getOrNull(index) as? String ?: "") }
                .getOrDefault(Tab.HOME)
        when (values.getOrNull(0) as? String) {
            "details" -> Screen.Details(values.getOrNull(1) as? String ?: "", tabAt(2))
            "player" -> Screen.Player(
                titleId = values.getOrNull(1) as? String ?: "",
                episode = values.getOrNull(2) as? Int ?: 0,
                fromTab = tabAt(3),
                fromDetails = values.getOrNull(4) as? Boolean ?: false
            )
            "admin" -> Screen.Admin
            "membership" -> Screen.Membership
            "community" -> Screen.Community
            "downloads" -> Screen.Downloads
            "profiles" -> Screen.Profiles
            "search" -> Screen.Search
            else -> Screen.TabScreen(tabAt(1))
        }
    }
)

@Composable
private fun R2ProApp() {
    val context = LocalContext.current
    val state = remember { AppState(context.applicationContext) }
    var screen by rememberSaveable(stateSaver = ScreenSaver) {
        mutableStateOf<Screen>(Screen.TabScreen(Tab.HOME))
    }
    var showNotifications by remember { mutableStateOf(false) }

    val currentTab = when (val s = screen) {
        is Screen.TabScreen -> s.tab
        is Screen.Details -> s.fromTab
        is Screen.Player -> s.fromTab
        is Screen.Admin -> Tab.PROFILE
        is Screen.Membership -> Tab.PROFILE
        is Screen.Community -> Tab.PROFILE
        is Screen.Downloads -> Tab.MY_LIST
        is Screen.Profiles -> Tab.PROFILE
        is Screen.Search -> Tab.EXPLORE
    }

    fun openDetails(item: TitleItem) {
        screen = Screen.Details(item.id, currentTab)
    }

    fun play(item: TitleItem, episode: Int) {
        if (!item.playable) {
            openDetails(item)
            return
        }
        screen = Screen.Player(
            titleId = item.id,
            episode = episode,
            fromTab = currentTab,
            fromDetails = screen is Screen.Details
        )
    }

    // Stage 15: apply the selected UI language (English/Hindi ship now)
    // by wrapping the context; string resources resolve from values-hi.
    val baseContext = LocalContext.current
    val localizedContext = remember(state.appLanguage, baseContext) {
        val locale = Locale(state.appLanguage)
        val config = Configuration(baseContext.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        baseContext.createConfigurationContext(config)
    }
    var pickerDone by rememberSaveable { mutableStateOf(false) }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalReducedMotion provides state.reducedMotion,
        LocalHighContrast provides state.highContrastText,
        LocalDataSaver provides state.dataSaver
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        CinematicBackground()

        if (!state.signedIn) {
            SignInScreen(state = state, onSignIn = {
                state.signedIn = true
                state.saveSettings()
                screen = Screen.TabScreen(Tab.HOME)
            })
            return@Box
        }

        BackHandler(
            enabled = screen is Screen.TabScreen &&
                (screen as Screen.TabScreen).tab != Tab.HOME
        ) { screen = Screen.TabScreen(Tab.HOME) }

        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                if (initialState is Screen.Player || targetState is Screen.Player) {
                    fadeIn(tween(120)).togetherWith(fadeOut(tween(120)))
                } else if (state.reducedMotion) {
                    fadeIn(spring(stiffness = Spring.StiffnessHigh))
                        .togetherWith(fadeOut(spring(stiffness = Spring.StiffnessHigh)))
                } else {
                    (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                        scaleIn(
                            initialScale = 0.985f,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        ))
                        .togetherWith(fadeOut(spring(stiffness = Spring.StiffnessMediumLow)))
                }
            },
            label = "screenTransition"
        ) { target ->
            when (target) {
                is Screen.TabScreen -> when (target.tab) {
                    Tab.HOME -> HomeScreen(
                        state = state,
                        onOpen = ::openDetails,
                        onPlay = ::play,
                        onNotifications = { showNotifications = true },
                        onProfile = { screen = Screen.TabScreen(Tab.PROFILE) },
                        onExplore = { screen = Screen.TabScreen(Tab.EXPLORE) }
                    )
                    Tab.EXPLORE -> ExploreScreen(
                        state = state, onOpen = ::openDetails,
                        onSearch = { screen = Screen.Search }
                    )
                    Tab.MY_LIST -> MyListScreen(
                        state = state, onOpen = ::openDetails, onPlay = ::play,
                        onDownloads = { screen = Screen.Downloads },
                        onCommunity = { screen = Screen.Community }
                    )
                    Tab.PROFILE -> ProfileScreen(
                        state = state,
                        onOpen = ::openDetails,
                        onSignOut = { state.signOut() },
                        onAdmin = { screen = Screen.Admin },
                        onMembership = { screen = Screen.Membership },
                        onCommunity = { screen = Screen.Community },
                        onDownloads = { screen = Screen.Downloads },
                        onProfiles = { screen = Screen.Profiles }
                    )
                }

                is Screen.Details -> {
                    val item = state.findTitle(target.titleId)
                    LaunchedEffect(target.titleId, item == null) {
                        if (item == null && screen == target) {
                            screen = Screen.TabScreen(target.fromTab)
                        }
                    }
                    BackHandler { screen = Screen.TabScreen(target.fromTab) }
                    if (item != null) {
                        DetailsScreen(
                            item = item,
                            state = state,
                            onBack = { screen = Screen.TabScreen(target.fromTab) },
                            onPlay = ::play,
                            onOpen = { next -> screen = Screen.Details(next.id, target.fromTab) }
                        )
                    }
                }

                is Screen.Player -> {
                    val item = state.findTitle(target.titleId)
                    val goBack: () -> Unit = {
                        screen = if (target.fromDetails) {
                            Screen.Details(target.titleId, target.fromTab)
                        } else {
                            Screen.TabScreen(target.fromTab)
                        }
                    }
                    LaunchedEffect(target.titleId, item == null) {
                        if (item == null && screen == target) goBack()
                    }
                    BackHandler { goBack() }
                    if (item != null) {
                        PlayerScreen(
                            item = item,
                            startEpisode = target.episode,
                            state = state,
                            onBack = goBack
                        )
                    }
                }

                is Screen.Admin -> {
                    BackHandler { screen = Screen.TabScreen(Tab.PROFILE) }
                    AdminScreen(
                        state = state,
                        onBack = { screen = Screen.TabScreen(Tab.PROFILE) },
                        onOpen = { item -> screen = Screen.Details(item.id, Tab.PROFILE) }
                    )
                }

                is Screen.Membership -> {
                    BackHandler { screen = Screen.TabScreen(Tab.PROFILE) }
                    MembershipScreen(
                        state = state,
                        onBack = { screen = Screen.TabScreen(Tab.PROFILE) }
                    )
                }

                is Screen.Community -> {
                    BackHandler { screen = Screen.TabScreen(Tab.PROFILE) }
                    CommunityScreen(
                        state = state,
                        onBack = { screen = Screen.TabScreen(Tab.PROFILE) },
                        onOpen = { item -> screen = Screen.Details(item.id, Tab.PROFILE) },
                        onPlay = ::play,
                        onMembership = { screen = Screen.Membership }
                    )
                }

                is Screen.Downloads -> {
                    BackHandler { screen = Screen.TabScreen(Tab.MY_LIST) }
                    DownloadsScreen(
                        state = state,
                        onBack = { screen = Screen.TabScreen(Tab.MY_LIST) },
                        onOpen = { item -> screen = Screen.Details(item.id, Tab.MY_LIST) },
                        onPlay = ::play,
                        onMembership = { screen = Screen.Membership }
                    )
                }

                is Screen.Profiles -> {
                    BackHandler { screen = Screen.TabScreen(Tab.PROFILE) }
                    ProfilesScreen(
                        state = state,
                        onBack = { screen = Screen.TabScreen(Tab.PROFILE) },
                        onMembership = { screen = Screen.Membership }
                    )
                }

                is Screen.Search -> {
                    BackHandler { screen = Screen.TabScreen(Tab.EXPLORE) }
                    SearchScreen(state = state, onOpen = ::openDetails)
                }
            }
        }

        // Floating Liquid Glass dock (hidden in player and admin)
        if (screen !is Screen.Player && screen !is Screen.Admin && screen !is Screen.Membership &&
            screen !is Screen.Community && screen !is Screen.Downloads && screen !is Screen.Profiles
        ) {
            GlassDock(
                current = currentTab,
                reducedMotion = state.reducedMotion,
                myListCount = state.myList.size,
                onSelect = { tab -> screen = Screen.TabScreen(tab) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            )
        }

        if (showNotifications) {
            NotificationsDialog(
                state = state,
                onDismiss = { showNotifications = false },
                onOpen = { item ->
                    showNotifications = false
                    openDetails(item)
                }
            )
        }

        // Stage 12: optional "Who is watching?" gate on launch.
        if (state.profilePickerOnLaunch && state.profiles.size > 1 && !pickerDone) {
            val pickerInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(R2.Bg.copy(alpha = 0.92f))
                    .clickable(
                        interactionSource = pickerInteraction, indication = null
                    ) { /* consume touches while the picker is up */ }
            ) {
                ProfilePickerScreen(state = state, onPicked = { pickerDone = true })
            }
        }
    }
    }
}

/** Floating frosted-glass bottom navigation with animated active pill. */
@Composable
private fun GlassDock(
    current: Tab,
    reducedMotion: Boolean,
    myListCount: Int,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(24.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0x2EFFFFFF), Color(0x14FFFFFF))
                )
            )
            .border(
                1.dp,
                Brush.verticalGradient(listOf(Color(0x4DFFFFFF), R2.GlassBorder)),
                shape
            )
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Tab.values().forEach { tab ->
            val selected = tab == current
            val scale by animateFloatAsState(
                targetValue = if (selected && !reducedMotion) 1.08f else 1f,
                animationSpec = if (reducedMotion) {
                    snap()
                } else {
                    spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                },
                label = "dockScale"
            )
            val interaction = remember { MutableInteractionSource() }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable(interactionSource = interaction, indication = null) { onSelect(tab) }
                    .padding(vertical = 6.dp)
            ) {
                Box {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = stringResource(tab.labelRes),
                        tint = if (selected) R2.TextPrimary else R2.TextMuted,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer(scaleX = scale, scaleY = scale)
                    )
                    if (tab == Tab.MY_LIST && myListCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(start = 14.dp, bottom = 12.dp)
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(R2.Accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (myListCount > 9) "9+" else "$myListCount",
                                color = R2.OnAccent, fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(tab.labelRes),
                    color = if (selected) R2.TextPrimary else R2.TextMuted,
                    fontSize = 10.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }
    }
}

/**
 * Stage 11 notifications center: real local notifications (new arrivals,
 * new episodes, plan expiry, party invites, download completions) with
 * unread state, mark-read and dismiss. Push delivery needs FCM + backend
 * (NOT CONFIGURED) and is labelled as such.
 */
@Composable
private fun NotificationsDialog(
    state: AppState,
    onDismiss: () -> Unit,
    onOpen: (TitleItem) -> Unit
) {
    androidx.compose.runtime.LaunchedEffect(Unit) { state.refreshNotifications() }
    val notifications = state.notifications

    Dialog(onDismissRequest = onDismiss) {
        GlassCard(cornerRadius = 24.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Notifications, contentDescription = null,
                        tint = R2.TextPrimary, modifier = Modifier.size(21.dp)
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        stringResource(R.string.home_notifications),
                        color = R2.TextPrimary, fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
                    )
                    if (state.unreadNotificationCount > 0) {
                        Text(
                            "${state.unreadNotificationCount} new",
                            color = R2.OnAccent, fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(R2.Accent)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    GlassIconButton(
                        Icons.Filled.Close, "Close",
                        onClick = onDismiss, size = 36.dp, iconSize = 18.dp
                    )
                }
                Spacer(Modifier.height(6.dp))
                MetaText(
                    when {
                        !state.notificationsOn ->
                            "Notifications are off in Profile settings."
                        else -> "New episodes, arrivals, plan and download updates. " +
                            "Push delivery activates with the backend (NOT CONFIGURED)."
                    }
                )
                Spacer(Modifier.height(14.dp))

                if (notifications.isEmpty()) {
                    MetaText(
                        "Nothing here yet. New arrivals and updates will appear here.",
                        color = R2.TextMuted
                    )
                    Spacer(Modifier.height(8.dp))
                }

                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp)
                ) {
                    items(notifications, key = { it.id }) { notification ->
                        val item = notification.titleId?.let { state.findTitle(it) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    state.markNotificationRead(notification.id)
                                    if (item != null) onOpen(item)
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (item != null) {
                                TitleArtwork(
                                    item,
                                    modifier = Modifier.width(48.dp).height(68.dp),
                                    showTitle = false,
                                    cornerRadius = 12
                                )
                                Spacer(Modifier.width(12.dp))
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(R2.GlassStrong)
                                        .border(1.dp, R2.GlassBorder, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.Notifications,
                                        contentDescription = null,
                                        tint = R2.TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    notification.title, color = R2.TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = if (notification.read) {
                                        FontWeight.Medium
                                    } else FontWeight.Bold,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                MetaText(notification.body)
                                Spacer(Modifier.height(2.dp))
                                MetaText(
                                    when (notification.kind) {
                                        NotificationKind.NEW_EPISODE -> "New episode"
                                        NotificationKind.NEW_ARRIVAL -> "New arrival"
                                        NotificationKind.PLAN_EXPIRY -> "Membership"
                                        NotificationKind.PARTY -> "Watch Party"
                                        NotificationKind.DOWNLOAD -> "Download"
                                        NotificationKind.SYSTEM -> "R2 PRO"
                                    },
                                    color = R2.TextMuted, size = 11
                                )
                            }
                            if (!notification.read) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(R2.Accent)
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        state.dismissNotification(notification.id)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Dismiss notification",
                                    tint = R2.TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (notifications.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "Mark All Read",
                            onClick = { state.markAllNotificationsRead() },
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "Clear All",
                            onClick = { state.clearNotifications() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
