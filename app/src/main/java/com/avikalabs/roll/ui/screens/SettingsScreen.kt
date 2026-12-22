package com.avikalabs.roll.ui.screens

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.avikalabs.roll.ui.tutorial.tutorialTarget
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.avikalabs.roll.BuildConfig
import com.avikalabs.roll.R
import com.avikalabs.roll.data.local.ThemeMode
import com.avikalabs.roll.ui.components.GlassBox
import com.avikalabs.roll.ui.theme.AccentSunset
import com.avikalabs.roll.ui.theme.LocalGlassColors
import com.avikalabs.roll.wallpaper.RollLiveWallpaperService
import com.avikalabs.roll.wallpaper.WallpaperApplier

@Composable
fun SettingsScreen(
    currentThemeMode: ThemeMode,
    onThemeModeChanged: (ThemeMode) -> Unit,
    homeDoubleTapEnabled: Boolean,
    onHomeDoubleTapToggle: (Boolean) -> Unit,
    onNavigatePrivacyPolicy: () -> Unit = {},
    onNavigateLicenses: () -> Unit = {},
    onResetTutorials: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val glassColors = LocalGlassColors.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Live check of live wallpaper status (§7.6.2)
    var isLiveWallpaperActive by remember { mutableStateOf(checkIsLiveWallpaperActive(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isLiveWallpaperActive = checkIsLiveWallpaperActive(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // 1. APPEARANCE SECTION (§7.6.1)
        SectionHeader(title = "Appearance", icon = Icons.Outlined.Palette)

        GlassBox(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "Theme mode",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = glassColors.textPrimary,
                    modifier = Modifier.padding(bottom = 10.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(21.dp))
                        .background(glassColors.glassBorder.copy(alpha = 0.25f))
                        .padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val themes = listOf(
                        ThemeMode.SYSTEM to "System",
                        ThemeMode.DAY to "Day",
                        ThemeMode.NIGHT to "Night"
                    )

                    themes.forEach { (mode, label) ->
                        val isSelected = mode == currentThemeMode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (isSelected) AccentSunset else Color.Transparent)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Tab
                                ) { onThemeModeChanged(mode) }
                                .testTag("theme_${mode.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) Color.White else glassColors.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = glassColors.glassBorder.copy(alpha = 0.35f))
                Spacer(modifier = Modifier.height(8.dp))

                // Show tips again row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onResetTutorials() }
                        .padding(vertical = 4.dp, horizontal = 4.dp)
                        .testTag("row_show_tips_again"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(glassColors.glassBorder.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Restore,
                                contentDescription = null,
                                tint = AccentSunset,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.settings_show_tips_again),
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = glassColors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Restart all onboarding tutorials and tips",
                                fontSize = 12.sp,
                                color = glassColors.textSecondary
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = glassColors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // 2. LIVE WALLPAPER (HOME SCREEN) SECTION (§7.6.2)
        SectionHeader(title = "Live wallpaper (Home screen)", icon = Icons.Outlined.Wallpaper)

        GlassBox(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                // Live Status Row
                // The button sits beside the status when there is room, and moves to its own
                // line on small screens / large text (never squeezes the text)
                SideBySideOrStacked(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(end = 8.dp)) {
                        Text(
                            text = "Live wallpaper status",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = glassColors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isLiveWallpaperActive) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = AccentSunset,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Active",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AccentSunset
                                )
                            } else {
                                Text(
                                    text = "Not set",
                                    fontSize = 13.sp,
                                    color = glassColors.textSecondary
                                )
                            }
                        }
                    }

                    if (!isLiveWallpaperActive) {
                        Button(
                            onClick = {
                                launchLiveWallpaperPicker(context)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentSunset,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .testTag("btn_set_live_wallpaper")
                                .tutorialTarget("btn_set_live_wallpaper")
                        ) {
                            Text(
                                text = "Set as live wallpaper",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Double Tap to Change Wallpaper Checkbox (§7.6.2)
                val doubleTapEnabledState = homeDoubleTapEnabled && isLiveWallpaperActive
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = isLiveWallpaperActive) {
                            onHomeDoubleTapToggle(!homeDoubleTapEnabled)
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = doubleTapEnabledState,
                        onCheckedChange = {
                            if (isLiveWallpaperActive) {
                                onHomeDoubleTapToggle(it)
                            }
                        },
                        enabled = isLiveWallpaperActive,
                        colors = CheckboxDefaults.colors(
                            checkedColor = AccentSunset,
                            uncheckedColor = glassColors.textSecondary,
                            disabledCheckedColor = AccentSunset.copy(alpha = 0.4f),
                            disabledUncheckedColor = glassColors.textSecondary.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .testTag("checkbox_double_tap")
                            .tutorialTarget("checkbox_double_tap")
                    )
                    Column(modifier = Modifier.padding(start = 6.dp)) {
                        Text(
                            text = "Double tap to change wallpaper",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isLiveWallpaperActive) glassColors.textPrimary else glassColors.textSecondary.copy(alpha = 0.6f)
                        )
                        if (!isLiveWallpaperActive) {
                            Text(
                                text = "Set Roll as your live wallpaper first",
                                fontSize = 11.sp,
                                color = glassColors.textSecondary.copy(alpha = 0.6f)
                            )
                        } else {
                            // Phones with "double tap to turn off screen" lock before Roll sees the tap
                            Text(
                                text = stringResource(R.string.double_tap_lock_conflict_hint),
                                fontSize = 11.sp,
                                color = glassColors.textSecondary,
                                modifier = Modifier.testTag("double_tap_conflict_hint")
                            )
                        }
                    }
                }
            }
        }

        // 3. ABOUT SECTION (§7.6.3)
        SectionHeader(title = "About", icon = Icons.Outlined.TouchApp)

        GlassBox(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 32.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // App Icon & Name
                Image(
                    painter = painterResource(id = R.drawable.roll_icon_512),
                    contentDescription = "Roll app icon",
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Roll",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = glassColors.textPrimary
                )

                // Version from BuildConfig.VERSION_NAME (§7.6.3)
                Text(
                    text = "Version ${BuildConfig.VERSION_NAME}",
                    fontSize = 12.sp,
                    color = glassColors.textSecondary
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "A product of Avikalabs.",
                    fontSize = 12.5.sp,
                    color = glassColors.textSecondary
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Contact Row (mailto:avikalabs@gmail.com with ACTION_SENDTO)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(glassColors.glassBorder.copy(alpha = 0.2f))
                        .clickable {
                            val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:avikalabs@gmail.com")
                            }
                            try {
                                context.startActivity(emailIntent)
                            } catch (_: Exception) {}
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("contact_support_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Email,
                        contentDescription = null,
                        tint = AccentSunset,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "avikalabs@gmail.com",
                        fontSize = 13.5.sp,
                        color = glassColors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = glassColors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Privacy Policy Row (§7.6.3 & §14)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(glassColors.glassBorder.copy(alpha = 0.2f))
                        .clickable { onNavigatePrivacyPolicy() }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("privacy_policy_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PrivacyTip,
                        contentDescription = null,
                        tint = AccentSunset,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Privacy Policy",
                        fontSize = 13.5.sp,
                        color = glassColors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = glassColors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Licences Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(glassColors.glassBorder.copy(alpha = 0.2f))
                        .clickable { onNavigateLicenses() }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("licenses_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = AccentSunset,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Licences",
                        fontSize = 13.5.sp,
                        color = glassColors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = glassColors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    icon: ImageVector
) {
    val glassColors = LocalGlassColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = AccentSunset,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = glassColors.textPrimary,
            letterSpacing = 0.5.sp
        )
    }
}

private fun checkIsLiveWallpaperActive(context: Context): Boolean {
    return WallpaperApplier.isLiveWallpaperActive(context)
}

private fun launchLiveWallpaperPicker(context: Context) {
    WallpaperApplier.launchLiveWallpaperPicker(context)
}

/**
 * Places its children on one line (first at the start, the rest at the end) when they fit,
 * otherwise stacks them, so large text or a narrow screen never squeezes the text.
 */
@Composable
private fun SideBySideOrStacked(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    androidx.compose.ui.layout.Layout(content = content, modifier = modifier) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        val width = constraints.maxWidth
        val gap = 8.dp.roundToPx()
        val fits = placeables.sumOf { it.width } <= width
        if (fits) {
            val height = placeables.maxOfOrNull { it.height } ?: 0
            layout(width, height) {
                var x = 0
                placeables.forEachIndexed { i, p ->
                    val px = if (i == placeables.lastIndex && i > 0) width - p.width else x
                    p.placeRelative(px, (height - p.height) / 2)
                    x += p.width
                }
            }
        } else {
            val height = placeables.sumOf { it.height } + gap * (placeables.size - 1).coerceAtLeast(0)
            layout(width, height) {
                var y = 0
                placeables.forEach { p -> p.placeRelative(0, y); y += p.height + gap }
            }
        }
    }
}

