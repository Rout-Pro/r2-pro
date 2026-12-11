package com.gyan.r2pro.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.gyan.r2pro.data.AppState
import com.gyan.r2pro.data.EntitlementManager
import com.gyan.r2pro.data.LocalProfile

/**
 * Stage 12 — Multiple local profiles, parental controls, device management.
 * Each profile has an independent watchlist, history, progress, likes and
 * preferences. Age caps filter browsing; a hashed parental PIN guards
 * changes. Multi-device sync needs the backend (NOT CONFIGURED).
 */

@Composable
fun ProfilePickerScreen(state: AppState, onPicked: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "R2 PRO", color = R2.TextPrimary, fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp
        )
        Spacer(Modifier.height(26.dp))
        Text(
            "Who is watching?", color = R2.TextPrimary,
            fontSize = 26.sp, fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(8.dp))
        MetaText("Each profile keeps its own list, history and recommendations.")
        Spacer(Modifier.height(34.dp))
        state.profiles.chunked(3).forEach { rowProfiles ->
            Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                rowProfiles.forEach { profile ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .clickable {
                                state.switchProfile(profile.id)
                                onPicked()
                            }
                            .padding(10.dp)
                    ) {
                        Box {
                            GlassAvatar(profile.name, size = 78.dp, seed = profile.avatarSeed)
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
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        MetaText(profile.ageCapLabel, color = R2.TextMuted, size = 11)
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}

@Composable
fun ProfilesScreen(state: AppState, onBack: () -> Unit, onMembership: () -> Unit) {
    var editing by remember { mutableStateOf<LocalProfile?>(null) }
    var creating by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var pinGateAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun gated(action: () -> Unit) {
        if (state.hasParentalPin && !state.activeProfile.isChild) {
            pinGateAction = action
        } else if (state.hasParentalPin && state.activeProfile.isChild) {
            pinGateAction = action
        } else {
            action()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 60.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton(Icons.Filled.ArrowBack, "Back", onClick = onBack)
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        Icons.Filled.SwitchAccount, contentDescription = null,
                        tint = R2.TextPrimary, modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Profiles", color = R2.TextPrimary,
                        fontSize = 24.sp, fontWeight = FontWeight.ExtraBold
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
                    .padding(horizontal = 20.dp),
                cornerRadius = 24.dp,
                strong = isActive
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        GlassAvatar(profile.name, size = 54.dp, seed = profile.avatarSeed)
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
                        size = 38.dp, iconSize = 18.dp,
                        onClick = { gated { editing = profile } }
                    )
                    if (state.profiles.size > 1 && !isActive) {
                        Spacer(Modifier.width(8.dp))
                        GlassIconButton(
                            icon = Icons.Filled.Delete,
                            contentDescription = "Delete ${profile.name}",
                            size = 38.dp, iconSize = 18.dp,
                            onClick = {
                                gated {
                                    notice = state.deleteProfile(profile.id)
                                        ?: "Profile deleted."
                                }
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                GlassButton(
                    text = "Add Profile", icon = Icons.Filled.Add, filled = true,
                    onClick = { gated { creating = true } },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))
                SocialToggleRow(
                    "Ask who is watching on launch",
                    state.profilePickerOnLaunch
                ) { state.updateProfilePickerOnLaunch(it) }
                Spacer(Modifier.height(22.dp))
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
        GlassCard(cornerRadius = 26.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    if (existing == null) "Add Profile" else "Edit Profile",
                    color = R2.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold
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
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .border(
                                            if (seed == s) 2.dp else 1.dp,
                                            if (seed == s) R2.Accent else R2.GlassBorder,
                                            CircleShape
                                        )
                                        .clickable { seed = s },
                                    contentAlignment = Alignment.Center
                                ) {
                                    GlassAvatar(name.ifBlank { "?" }, size = 22.dp, seed = s)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                GlassTextField(name, { name = it }, "Profile name")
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                state.createProfile(name, isChild, maxAge)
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
    Dialog(onDismissRequest = onDismiss) {
        GlassCard(cornerRadius = 26.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Filled.Lock, contentDescription = null,
                    tint = R2.TextPrimary, modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Parental PIN", color = R2.TextPrimary,
                    fontSize = 18.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                MetaText("Enter the parental PIN to continue.")
                Spacer(Modifier.height(16.dp))
                GlassTextField(
                    pin, { pin = it.filter { c -> c.isDigit() }.take(8) },
                    "PIN", password = true, keyboardType = KeyboardType.NumberPassword
                )
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Color(0xFFFF9E9E), fontSize = 13.sp)
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = "Unlock", filled = true,
                        onClick = {
                            if (state.verifyParentalPin(pin)) onVerified()
                            else error = "Incorrect PIN."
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
    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Shield, contentDescription = null,
                tint = R2.TextPrimary, modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Parental Controls", color = R2.TextPrimary,
                fontSize = 18.sp, fontWeight = FontWeight.Bold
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
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Lock, contentDescription = null,
                        tint = R2.TextSecondary, modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(9.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Parental PIN", color = R2.TextPrimary,
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold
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
                        onClick = { showSetPin = true },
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
        Spacer(Modifier.height(22.dp))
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
        GlassCard(cornerRadius = 26.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    if (state.hasParentalPin) "Change Parental PIN" else "Set Parental PIN",
                    color = R2.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold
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
                                state.hasParentalPin &&
                                    !state.verifyParentalPin(current) ->
                                    "Current PIN is incorrect."
                                pin != confirm -> "PINs do not match."
                                else -> state.setParentalPin(pin)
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
        GlassCard(cornerRadius = 26.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    "Remove Parental PIN", color = R2.TextPrimary,
                    fontSize = 18.sp, fontWeight = FontWeight.Bold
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
                            error = state.clearParentalPin(pin)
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
    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Devices, contentDescription = null,
                tint = R2.TextPrimary, modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Devices", color = R2.TextPrimary,
                fontSize = 18.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(12.dp))
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.PhoneAndroid, contentDescription = null,
                        tint = R2.TextPrimary, modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                            color = R2.TextPrimary, fontSize = 15.sp,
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
