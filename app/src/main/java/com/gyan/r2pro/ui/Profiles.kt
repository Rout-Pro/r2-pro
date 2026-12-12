package com.gyan.r2pro.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.gyan.r2pro.data.AppState
import com.gyan.r2pro.data.EntitlementManager
import com.gyan.r2pro.data.LocalProfile
import kotlinx.coroutines.delay

/**
 * Stage 12 — Multiple local profiles, parental controls, device management.
 * Each profile has an independent watchlist, history, progress, likes and
 * preferences. Age caps filter browsing; a hashed parental PIN guards
 * changes. Multi-device sync needs the backend (NOT CONFIGURED).
 */


/**
 * Process-wide parental-PIN attempt guard. The PIN dialogs used to allow
 * unlimited guesses (a 4-digit PIN falls in minutes), and any per-dialog
 * counter would reset by dismissing and reopening the dialog, so the
 * counter lives here and is shared by every PIN prompt. 5 wrong tries
 * lock PIN entry for 30 seconds. (Survives dialog/screen changes; a
 * process restart resets it — server-side enforcement is the backend's job.)
 */
private object PinAttemptGuard {
    private var failures = 0
    private var lockedUntilMs = 0L

    fun lockRemainingSec(): Long {
        val remaining = lockedUntilMs - System.currentTimeMillis()
        return if (remaining > 0) (remaining + 999) / 1000 else 0L
    }

    fun recordFailure(): String {
        failures++
        return if (failures >= 5) {
            lockedUntilMs = System.currentTimeMillis() + 30_000L
            failures = 0
            "Too many incorrect attempts. PIN entry is locked for 30 seconds."
        } else {
            "Incorrect PIN. ${5 - failures} attempt(s) left before a 30-second lock."
        }
    }

    fun recordSuccess() {
        failures = 0
        lockedUntilMs = 0L
    }
}

@Composable
fun ProfilePickerScreen(state: AppState, onPicked: () -> Unit) {
    var pinGateTarget by remember { mutableStateOf<LocalProfile?>(null) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            // Scrollable: with many profiles the lower rows were cut off
            // and unreachable on shorter screens.
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "R2 PRO", color = R2.TextPrimary, fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold, fontFamily = R2.DisplayFont, letterSpacing = 3.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(18.dp))
        Text(
            "Who is watching?", color = R2.TextPrimary,
            fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(8.dp))
        MetaText("Each profile keeps its own list, history and recommendations.")
        Spacer(Modifier.height(24.dp))
        if (state.profiles.isEmpty()) {
            MetaText("No profiles found on this device. Restart the app to restore the default profile.")
        }
        state.profiles.chunked(3).forEach { rowProfiles ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                rowProfiles.forEach { profile ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .semantics(mergeDescendants = true) {
                                contentDescription = "Watch as ${profile.name}" +
                                    if (profile.isChild) ", child profile" else ""
                            }
                            .clickable(role = Role.Button) {
                                // Leaving a child profile for an adult one
                                // needs the parental PIN here too — the
                                // picker used to bypass it completely.
                                val leavingChild = state.profiles.isNotEmpty() &&
                                    state.activeProfile.isChild &&
                                    !profile.isChild &&
                                    profile.id != state.activeProfileId
                                if (leavingChild && state.hasParentalPin) {
                                    pinGateTarget = profile
                                } else {
                                    state.switchProfile(profile.id)
                                    onPicked()
                                }
                            }
                            .padding(10.dp)
                    ) {
                        Box {
                            GlassAvatar(profile.name, size = 64.dp, seed = profile.avatarSeed)
                            if (profile.isChild) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(R2.Accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.ChildCare,
                                        contentDescription = "Child profile",
                                        tint = R2.OnAccent, modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            profile.name, color = R2.TextPrimary,
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        MetaText(profile.ageCapLabel, color = R2.TextMuted, size = 11)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
    pinGateTarget?.let { target ->
        PinGateDialog(
            state = state,
            onDismiss = { pinGateTarget = null },
            onVerified = {
                pinGateTarget = null
                state.switchProfile(target.id)
                onPicked()
            }
        )
    }
}

@Composable
fun ProfilesScreen(state: AppState, onBack: () -> Unit, onMembership: () -> Unit) {
    var editing by remember { mutableStateOf<LocalProfile?>(null) }
    var creating by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var pinGateAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var deleteTarget by remember { mutableStateOf<LocalProfile?>(null) }
    var errorNotice by remember { mutableStateOf<String?>(null) }

    fun gated(action: () -> Unit) {
        if (state.hasParentalPin) pinGateAction = action else action()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 60.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton(Icons.Filled.ArrowBack, "Back", onClick = onBack)
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        Icons.Filled.SwitchAccount, contentDescription = null,
                        tint = R2.TextPrimary, modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Profiles", color = R2.TextPrimary,
                        fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(8.dp))
                val limit = EntitlementManager.profilesLimit(state)
                MetaText(
                    "${state.profiles.size} of $limit profiles on your " +
                        "${EntitlementManager.currentPlan(state).id.label} plan. " +
                        "Each profile has its own watchlist, history and settings.",
                    size = 12
                )
                Spacer(Modifier.height(18.dp))
                notice?.let {
                    Text(it, color = R2.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(12.dp))
                }
            }
        }

        items(state.profiles, key = { it.id }) { profile ->
            val isActive = profile.id == state.activeProfileId
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                cornerRadius = 20.dp,
                strong = isActive
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        GlassAvatar(profile.name, size = 48.dp, seed = profile.avatarSeed)
                        if (profile.isChild) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(R2.Accent),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.ChildCare,
                                    contentDescription = "Child profile",
                                    tint = R2.OnAccent, modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            profile.name + if (isActive) "  •  Active" else "",
                            color = R2.TextPrimary, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        MetaText(
                            (if (profile.isChild) "Child profile • " else "") +
                                profile.ageCapLabel,
                            color = R2.TextMuted, size = 12
                        )
                    }
                    if (!isActive) {
                        GlassButton(
                            text = "Switch",
                            onClick = {
                                // Leaving a child profile needs the PIN.
                                if (state.activeProfile.isChild && state.hasParentalPin) {
                                    gated {
                                        state.switchProfile(profile.id)
                                        notice = "Switched to ${profile.name}."
                                    }
                                } else {
                                    state.switchProfile(profile.id)
                                    notice = "Switched to ${profile.name}."
                                }
                            }
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    GlassIconButton(
                        icon = Icons.Filled.Edit,
                        contentDescription = "Edit ${profile.name}",
                        size = 40.dp, iconSize = 18.dp,
                        onClick = { gated { editing = profile } }
                    )
                    if (state.profiles.size > 1 && !isActive) {
                        Spacer(Modifier.width(8.dp))
                        GlassIconButton(
                            icon = Icons.Filled.Delete,
                            contentDescription = "Delete ${profile.name}",
                            size = 40.dp, iconSize = 18.dp,
                            onClick = {
                                // Confirm first: deletion used to be
                                // instant and irreversible on one tap.
                                gated { deleteTarget = profile }
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        item {
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                GlassButton(
                    text = "Add Profile", icon = Icons.Filled.Add, filled = true,
                    onClick = { gated { creating = true } },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))
                SocialToggleRow(
                    "Ask who is watching on launch",
                    state.profilePickerOnLaunch
                ) { enabled ->
                    // Parental setting: a child must not switch it off
                    // (or on) without the PIN.
                    gated { state.updateProfilePickerOnLaunch(enabled) }
                }
                Spacer(Modifier.height(18.dp))
            }
        }

        item { ParentalCard(state, onNotice = { notice = it }) }
        item { DevicesCard(state) }
    }

    if (creating) {
        ProfileEditorDialog(
            state = state,
            existing = null,
            onDismiss = { creating = false },
            onMembership = onMembership
        )
    }
    editing?.let { profile ->
        ProfileEditorDialog(
            state = state,
            existing = profile,
            onDismiss = { editing = null },
            onMembership = onMembership
        )
    }
    pinGateAction?.let { action ->
        PinGateDialog(
            state = state,
            onDismiss = { pinGateAction = null },
            onVerified = {
                pinGateAction = null
                action()
            }
        )
    }
    deleteTarget?.let { target ->
        Dialog(onDismissRequest = { deleteTarget = null }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Delete ${target.name}?", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    MetaText(
                        "This profile's watchlist, history and progress on " +
                            "this device will be removed. This cannot be undone."
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "Delete", filled = true,
                            onClick = {
                                val error = state.deleteProfile(target.id)
                                deleteTarget = null
                                // Errors as a dialog: the inline notice is
                                // at the top of the list, off-screen here.
                                if (error != null) errorNotice = error
                                else notice = "Profile deleted."
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "Cancel",
                            onClick = { deleteTarget = null },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
    errorNotice?.let { message ->
        Dialog(onDismissRequest = { errorNotice = null }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Profiles", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(message, color = R2.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                    Spacer(Modifier.height(18.dp))
                    GlassButton(
                        text = "Got It", filled = true,
                        onClick = { errorNotice = null },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileEditorDialog(
    state: AppState,
    existing: LocalProfile?,
    onDismiss: () -> Unit,
    onMembership: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var isChild by remember { mutableStateOf(existing?.isChild ?: false) }
    var maxAge by remember { mutableIntStateOf(existing?.maxAge ?: 99) }
    var seed by remember { mutableIntStateOf(existing?.avatarSeed ?: state.profiles.size % 6) }
    var error by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text(
                    if (existing == null) "Add Profile" else "Edit Profile",
                    color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassAvatar(name.ifBlank { "?" }, size = 52.dp, seed = seed)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        MetaText("Avatar style", color = R2.TextMuted, size = 11)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (0..5).forEach { s ->
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .border(
                                            if (seed == s) 2.dp else 1.dp,
                                            if (seed == s) R2.Accent else R2.GlassBorder,
                                            CircleShape
                                        )
                                        .semantics {
                                            contentDescription = "Avatar style ${s + 1}"
                                            selected = seed == s
                                        }
                                        .clickable(role = Role.Button) { seed = s },
                                    contentAlignment = Alignment.Center
                                ) {
                                    GlassAvatar(name.ifBlank { "?" }, size = 34.dp, seed = s)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                GlassTextField(name, { name = it.take(30) }, "Profile name")
                Spacer(Modifier.height(8.dp))
                SocialToggleRow("Child profile", isChild) {
                    isChild = it
                    if (it && maxAge >= 99) maxAge = 13
                }
                MetaText(
                    "Child profiles hide Admin, Membership and Community, and " +
                        "only browse titles within the age cap.",
                    color = R2.TextMuted, size = 12
                )
                Spacer(Modifier.height(14.dp))
                MetaText("Age rating cap", color = R2.TextMuted, size = 11)
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf(7 to "7+", 13 to "13+", 16 to "16+", 18 to "18+", 99 to "All")
                        .forEach { (age, label) ->
                            GlassChip(label, maxAge == age, { maxAge = age })
                        }
                }
                error?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = Color(0xFFFF9E9E), fontSize = 13.sp, lineHeight = 18.sp)
                    if (it.contains("plan allows")) {
                        Spacer(Modifier.height(10.dp))
                        GlassButton(
                            text = "View Plans", filled = true,
                            onClick = {
                                onDismiss()
                                onMembership()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = if (existing == null) "Create" else "Save",
                        filled = true,
                        onClick = {
                            error = if (existing == null) {
                                val beforeIds = state.profiles.map { it.id }.toSet()
                                val createError = state.createProfile(name, isChild, maxAge)
                                if (createError == null) {
                                    // createProfile() assigns its own avatar
                                    // seed and ignores the style picked
                                    // above; apply the chosen seed to the
                                    // newly created profile.
                                    state.profiles.firstOrNull { it.id !in beforeIds }
                                        ?.let { created ->
                                            state.updateProfile(
                                                created.copy(avatarSeed = seed)
                                            )
                                        }
                                }
                                createError
                            } else {
                                state.updateProfile(
                                    existing.copy(
                                        name = name.trim(), avatarSeed = seed,
                                        isChild = isChild, maxAge = maxAge
                                    )
                                )
                            }
                            if (error == null) onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(text = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PinGateDialog(
    state: AppState,
    onDismiss: () -> Unit,
    onVerified: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var lockRemaining by remember { mutableLongStateOf(PinAttemptGuard.lockRemainingSec()) }
    LaunchedEffect(lockRemaining) {
        if (lockRemaining > 0) {
            delay(1000)
            lockRemaining = PinAttemptGuard.lockRemainingSec()
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Filled.Lock, contentDescription = null,
                    tint = R2.TextPrimary, modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Parental PIN", color = R2.TextPrimary,
                    fontSize = 17.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                MetaText("Enter the parental PIN to continue.")
                Spacer(Modifier.height(16.dp))
                GlassTextField(
                    pin, { pin = it.filter { c -> c.isDigit() }.take(8) },
                    "PIN", password = true, keyboardType = KeyboardType.NumberPassword
                )
                if (lockRemaining > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Too many incorrect attempts. Try again in ${lockRemaining}s.",
                        color = Color(0xFFFF9E9E), fontSize = 13.sp
                    )
                } else {
                    error?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = Color(0xFFFF9E9E), fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = "Unlock", filled = true,
                        enabled = lockRemaining == 0L && pin.isNotEmpty(),
                        onClick = {
                            if (state.verifyParentalPin(pin)) {
                                PinAttemptGuard.recordSuccess()
                                onVerified()
                            } else {
                                pin = ""
                                error = PinAttemptGuard.recordFailure()
                                lockRemaining = PinAttemptGuard.lockRemainingSec()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(text = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ParentalCard(state: AppState, onNotice: (String) -> Unit) {
    var showSetPin by remember { mutableStateOf(false) }
    var showClearPin by remember { mutableStateOf(false) }
    var blockedNotice by remember { mutableStateOf<String?>(null) }
    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Shield, contentDescription = null,
                tint = R2.TextPrimary, modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Parental Controls", color = R2.TextPrimary,
                fontSize = 17.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(6.dp))
        MetaText(
            "Age caps filter browsing per profile. The PIN (stored hashed, " +
                "never in plain text) guards profile changes and leaving a " +
                "child profile. Server-side enforcement arrives with the " +
                "backend (migration 004).",
            size = 12
        )
        Spacer(Modifier.height(12.dp))
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Lock, contentDescription = null,
                        tint = R2.TextSecondary, modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(9.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Parental PIN", color = R2.TextPrimary,
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                        )
                        MetaText(
                            if (state.hasParentalPin) "PIN is set" else "No PIN set",
                            color = R2.TextMuted, size = 12
                        )
                    }
                    if (state.hasParentalPin) {
                        Icon(
                            Icons.Filled.Check, contentDescription = "PIN set",
                            tint = Color(0xFF9AE6B4), modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = if (state.hasParentalPin) "Change PIN" else "Set PIN",
                        icon = Icons.Filled.Lock, filled = true,
                        onClick = {
                            // With no PIN set yet, a child profile must not
                            // create one — that would lock the parent out
                            // with a PIN only the child knows. Changing an
                            // existing PIN still requires the current PIN.
                            if (!state.hasParentalPin &&
                                state.profiles.isNotEmpty() &&
                                state.activeProfile.isChild
                            ) {
                                blockedNotice = "Switch to an adult profile " +
                                    "to set the parental PIN."
                            } else {
                                showSetPin = true
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (state.hasParentalPin) {
                        GlassButton(
                            text = "Remove PIN",
                            onClick = { showClearPin = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
    }
    blockedNotice?.let { message ->
        Dialog(onDismissRequest = { blockedNotice = null }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Parental Controls", color = R2.TextPrimary,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(message, color = R2.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                    Spacer(Modifier.height(18.dp))
                    GlassButton(
                        text = "Got It", filled = true,
                        onClick = { blockedNotice = null },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
    if (showSetPin) {
        SetPinDialog(state, onDismiss = { showSetPin = false }, onNotice = onNotice)
    }
    if (showClearPin) {
        ClearPinDialog(state, onDismiss = { showClearPin = false }, onNotice = onNotice)
    }
}

@Composable
private fun SetPinDialog(
    state: AppState,
    onDismiss: () -> Unit,
    onNotice: (String) -> Unit
) {
    var current by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onDismiss) {
        GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    if (state.hasParentalPin) "Change Parental PIN" else "Set Parental PIN",
                    color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(14.dp))
                if (state.hasParentalPin) {
                    GlassTextField(
                        current,
                        { current = it.filter { c -> c.isDigit() }.take(8) },
                        "Current PIN", password = true,
                        keyboardType = KeyboardType.NumberPassword
                    )
                    Spacer(Modifier.height(12.dp))
                }
                GlassTextField(
                    pin, { pin = it.filter { c -> c.isDigit() }.take(8) },
                    "New PIN (4-8 digits)", password = true,
                    keyboardType = KeyboardType.NumberPassword
                )
                Spacer(Modifier.height(12.dp))
                GlassTextField(
                    confirm, { confirm = it.filter { c -> c.isDigit() }.take(8) },
                    "Confirm PIN", password = true,
                    keyboardType = KeyboardType.NumberPassword
                )
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Color(0xFFFF9E9E), fontSize = 13.sp)
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = "Save PIN", filled = true,
                        onClick = {
                            error = when {
                                PinAttemptGuard.lockRemainingSec() > 0 ->
                                    "Too many incorrect attempts. Try again in " +
                                        "${PinAttemptGuard.lockRemainingSec()}s."
                                state.hasParentalPin &&
                                    !state.verifyParentalPin(current) -> {
                                    current = ""
                                    PinAttemptGuard.recordFailure()
                                }
                                pin != confirm -> "PINs do not match."
                                else -> {
                                    PinAttemptGuard.recordSuccess()
                                    state.setParentalPin(pin)
                                }
                            }
                            if (error == null) {
                                onNotice("Parental PIN saved.")
                                onDismiss()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(text = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ClearPinDialog(
    state: AppState,
    onDismiss: () -> Unit,
    onNotice: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onDismiss) {
        GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Remove Parental PIN", color = R2.TextPrimary,
                    fontSize = 17.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(14.dp))
                GlassTextField(
                    pin, { pin = it.filter { c -> c.isDigit() }.take(8) },
                    "Current PIN", password = true,
                    keyboardType = KeyboardType.NumberPassword
                )
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Color(0xFFFF9E9E), fontSize = 13.sp)
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = "Remove", filled = true,
                        onClick = {
                            error = if (PinAttemptGuard.lockRemainingSec() > 0) {
                                "Too many incorrect attempts. Try again in " +
                                    "${PinAttemptGuard.lockRemainingSec()}s."
                            } else {
                                val clearError = state.clearParentalPin(pin)
                                if (clearError != null) {
                                    pin = ""
                                    PinAttemptGuard.recordFailure()
                                } else {
                                    PinAttemptGuard.recordSuccess()
                                    null
                                }
                            }
                            if (error == null) {
                                onNotice("Parental PIN removed.")
                                onDismiss()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(text = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DevicesCard(state: AppState) {
    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Devices, contentDescription = null,
                tint = R2.TextPrimary, modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Devices", color = R2.TextPrimary,
                fontSize = 17.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(12.dp))
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.PhoneAndroid, contentDescription = null,
                        tint = R2.TextPrimary, modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                            color = R2.TextPrimary, fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        MetaText(
                            "This device • Android ${Build.VERSION.RELEASE} " +
                                "(API ${Build.VERSION.SDK_INT}) • " +
                                "profile ${state.activeProfile.name}",
                            color = R2.TextMuted, size = 12
                        )
                    }
                    Text(
                        "ACTIVE", color = Color(0xFF9AE6B4), fontSize = 10.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF1E4634))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                MetaText(
                    "Other devices and cross-device sync need the backend " +
                        "(NOT CONFIGURED). When Supabase is connected, signed-in " +
                        "devices will list here with sign-out controls.",
                    size = 12
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
