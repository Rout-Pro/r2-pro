package com.gyan.r2pro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.gyan.r2pro.data.AppState
import com.gyan.r2pro.data.TitleItem
import com.gyan.r2pro.ui.AdminScreen
import com.gyan.r2pro.ui.CinematicBackground
import com.gyan.r2pro.ui.DetailsScreen
import com.gyan.r2pro.ui.ExploreScreen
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

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home),
    EXPLORE("Explore", Icons.Filled.Explore),
    SEARCH("Search", Icons.Filled.Search),
    MY_LIST("My List", Icons.Filled.Bookmark),
    PROFILE("Profile", Icons.Filled.Person)
}

private sealed interface Screen {
    data class TabScreen(val tab: Tab) : Screen
    data class Details(val titleId: String, val fromTab: Tab) : Screen
    data class Player(val titleId: String, val episode: Int, val fromTab: Tab, val fromDetails: Boolean) : Screen
    data object Admin : Screen
    data object Membership : Screen
}

@Composable
private fun R2ProApp() {
    val context = LocalContext.current
    val state = remember { AppState(context.applicationContext) }
    var screen by remember { mutableStateOf<Screen>(Screen.TabScreen(Tab.HOME)) }
    var showNotifications by remember { mutableStateOf(false) }

    val currentTab = when (val s = screen) {
        is Screen.TabScreen -> s.tab
        is Screen.Details -> s.fromTab
        is Screen.Player -> s.fromTab
        is Screen.Admin -> Tab.PROFILE
        is Screen.Membership -> Tab.PROFILE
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

        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                    scaleIn(initialScale = 0.985f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)))
                    .togetherWith(fadeOut(spring(stiffness = Spring.StiffnessMediumLow)))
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
                    Tab.EXPLORE -> ExploreScreen(state = state, onOpen = ::openDetails)
                    Tab.SEARCH -> SearchScreen(state = state, onOpen = ::openDetails)
                    Tab.MY_LIST -> MyListScreen(state = state, onOpen = ::openDetails, onPlay = ::play)
                    Tab.PROFILE -> ProfileScreen(
                        state = state,
                        onOpen = ::openDetails,
                        onSignOut = { state.signOut() },
                        onAdmin = { screen = Screen.Admin },
                        onMembership = { screen = Screen.Membership }
                    )
                }

                is Screen.Details -> {
                    val item = state.findTitle(target.titleId)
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
            }
        }

        // Floating Liquid Glass dock (hidden in player and admin)
        if (screen !is Screen.Player && screen !is Screen.Admin && screen !is Screen.Membership) {
            GlassDock(
                current = currentTab,
                onSelect = { tab -> screen = Screen.TabScreen(tab) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 14.dp)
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
    }
}

/** Floating frosted-glass bottom navigation with animated active pill. */
@Composable
private fun GlassDock(
    current: Tab,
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
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Tab.values().forEach { tab ->
            val selected = tab == current
            val scale by animateFloatAsState(
                targetValue = if (selected) 1.08f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "dockScale"
            )
            val interaction = remember { MutableInteractionSource() }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable(interactionSource = interaction, indication = null) { onSelect(tab) }
                    .padding(vertical = 7.dp)
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = if (selected) R2.TextPrimary else R2.TextMuted,
                    modifier = Modifier
                        .size(23.dp)
                        .graphicsLayer(scaleX = scale, scaleY = scale)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = tab.label,
                    color = if (selected) R2.TextPrimary else R2.TextMuted,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }
    }
}

/** Glass notifications sheet: new episodes + recently added titles. */
@Composable
private fun NotificationsDialog(
    state: AppState,
    onDismiss: () -> Unit,
    onOpen: (TitleItem) -> Unit
) {
    val fresh = state.publishedTitles
        .filter { it.addedDaysAgo <= 7 }
        .sortedBy { it.addedDaysAgo }
        .take(6)

    Dialog(onDismissRequest = onDismiss) {
        GlassCard(cornerRadius = 28.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Notifications, contentDescription = null,
                        tint = R2.TextPrimary, modifier = Modifier.size(21.dp)
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        "Notifications", color = R2.TextPrimary, fontSize = 18.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
                    )
                    GlassIconButton(Icons.Filled.Close, "Close", onClick = onDismiss, size = 36.dp, iconSize = 18.dp)
                }
                Spacer(Modifier.height(6.dp))
                MetaText(
                    if (state.notificationsOn) "New episodes and fresh arrivals for you."
                    else "Notifications are off in Profile settings — showing recent arrivals anyway."
                )
                Spacer(Modifier.height(16.dp))
                fresh.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onOpen(item) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TitleArtwork(
                            item,
                            modifier = Modifier
                                .width(54.dp)
                                .height(76.dp),
                            showTitle = false,
                            cornerRadius = 12
                        )
                        Spacer(Modifier.width(13.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                item.title, color = R2.TextPrimary, fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            MetaText(
                                when {
                                    item.isEpisodic && item.addedDaysAgo <= 3 ->
                                        "New episodes available • ${item.genres.firstOrNull() ?: ""}"
                                    item.addedDaysAgo == 0 -> "Added today"
                                    item.addedDaysAgo == 1 -> "Added yesterday"
                                    else -> "Added ${item.addedDaysAgo} days ago"
                                }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(R2.Accent)
                        )
                    }
                }
            }
        }
    }
}
