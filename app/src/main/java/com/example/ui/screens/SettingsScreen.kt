package com.example.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.WaviorViewModel
import com.example.data.AppThemeMode
import com.example.data.DecoderPreference
import com.example.data.formatFileSize
import com.example.ui.components.WaviorHairlineDivider
import com.example.ui.theme.LocalWaviorColors
import com.example.ui.theme.WaviorBadgeMonoStyle
import com.example.ui.theme.WaviorTabularTimerStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: WaviorViewModel,
    bottomContentPadding: Dp
) {
    val colors = LocalWaviorColors.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hiddenFolders by viewModel.hiddenFolders.collectAsStateWithLifecycle()
    val availableFolders by viewModel.availableFolders.collectAsStateWithLifecycle()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanningLibrary.collectAsStateWithLifecycle()

    var showDecoderSheet by remember { mutableStateOf(false) }
    var showHiddenFoldersSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshCacheSize()
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 10.dp,
            bottom = bottomContentPadding + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineLarge,
                color = colors.textPrimary
            )
            Text(
                text = "Playback engine, OLED appearance, local library filters, and stream cache",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        // Playback & Decoders
        item {
            SettingsGroupContainer(title = "PLAYBACK & DECODERS", icon = Icons.Filled.Memory) {
                SettingsActionRow(
                    title = "Decoder Preference",
                    subtitle = settings.decoderPreference.label,
                    testTag = "settings_decoder_row",
                    onClick = { showDecoderSheet = true }
                )
                WaviorHairlineDivider()
                SettingsToggleRow(
                    title = "Resume Playback Memory",
                    subtitle = "Remember last position for videos and streams in Room",
                    checked = settings.resumePlayback,
                    testTag = "settings_resume_toggle",
                    onCheckedChange = { viewModel.setResumePlayback(it) }
                )
                WaviorHairlineDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Default Double-Tap Seek Interval",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 30).forEach { seconds ->
                            val selected = settings.seekIntervalSeconds == seconds
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) colors.accentCyan.copy(alpha = 0.18f) else Color(0xFF171C28))
                                    .border(
                                        0.5.dp,
                                        if (selected) colors.accentCyan else colors.hairline,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { viewModel.setSeekInterval(seconds) }
                                    .padding(vertical = 10.dp)
                                    .testTag("settings_seek_${seconds}s"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${seconds}s",
                                    style = WaviorTabularTimerStyle,
                                    color = if (selected) colors.accentCyan else colors.textSecondary
                                )
                            }
                        }
                    }
                }
                WaviorHairlineDivider()
                SettingsToggleRow(
                    title = "Auto-Play Next",
                    subtitle = "Advance automatically to the next clip in folder or queue",
                    checked = settings.autoPlayNext,
                    testTag = "settings_autoplay_toggle",
                    onCheckedChange = { viewModel.setAutoPlayNext(it) }
                )
            }
        }

        // Appearance
        item {
            SettingsGroupContainer(title = "APPEARANCE", icon = Icons.Filled.Palette) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppThemeMode.entries.forEach { mode ->
                        val selected = settings.themeMode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) colors.accentCyan.copy(alpha = 0.14f) else Color(0xFF171C28))
                                .border(
                                    0.5.dp,
                                    if (selected) colors.accentCyan.copy(alpha = 0.6f) else colors.hairline,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { viewModel.setThemeMode(mode) }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("settings_theme_${mode.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) colors.accentCyan else colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Icon(Icons.Filled.Check, contentDescription = "Selected", tint = colors.accentCyan, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // Library & Folders
        item {
            SettingsGroupContainer(title = "LIBRARY & FOLDERS", icon = Icons.Filled.FolderOff) {
                SettingsToggleRow(
                    title = "Default Videos View: All Folders",
                    subtitle = "Open the Videos tab showing All Folders first",
                    checked = settings.defaultVideosFolderView,
                    testTag = "settings_default_folder_view_toggle",
                    onCheckedChange = { viewModel.setDefaultVideosFolderView(it) }
                )
                WaviorHairlineDivider()
                SettingsToggleRow(
                    title = "Built-in Demo Catalog",
                    subtitle = "Include playable built-in 4K/1080p videos & audio tracks alongside MediaStore",
                    checked = settings.demoCatalogEnabled,
                    testTag = "settings_demo_catalog_toggle",
                    onCheckedChange = { viewModel.setDemoCatalogEnabled(it) }
                )
                WaviorHairlineDivider()
                SettingsActionRow(
                    title = "Hidden Folders Manager",
                    subtitle = if (hiddenFolders.isEmpty()) {
                        "No folders excluded from MediaStore scans"
                    } else {
                        "${hiddenFolders.size} excluded: ${hiddenFolders.joinToString { it.folderName }}"
                    },
                    testTag = "settings_hidden_folders",
                    onClick = { showHiddenFoldersSheet = true }
                )
                WaviorHairlineDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isScanning) { viewModel.rescanLibrary() }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("settings_rescan_library"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isScanning) "Scanning MediaStore…" else "Manual Library Rescan",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.accentCyan
                        )
                        Text(
                            text = "Re-index device video and audio folders immediately",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        // Storage & About
        item {
            SettingsGroupContainer(title = "STORAGE & ABOUT", icon = Icons.Filled.Info) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.clearStreamCache() }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("settings_clear_cache"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.CleaningServices, contentDescription = null, tint = colors.accentIndigo, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Clear ExoPlayer Stream Cache",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Free buffered HLS/DASH/network stream segments",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Text(
                        text = formatFileSize(cacheSizeBytes),
                        style = WaviorTabularTimerStyle,
                        color = colors.accentCyan
                    )
                }
                WaviorHairlineDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Tune, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Wavior Media Player",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "AndroidX Media3 · Room Offline Engine · OLED UI",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = WaviorTabularTimerStyle,
                        color = colors.textMuted
                    )
                }
            }
        }
    }

    // Decoder Preference Sheet
    if (showDecoderSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDecoderSheet = false },
            containerColor = colors.frostedSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Decoder Preference", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                DecoderPreference.entries.forEach { pref ->
                    val selected = settings.decoderPreference == pref
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) colors.accentCyan.copy(alpha = 0.16f) else Color(0xFF171C28))
                            .clickable {
                                viewModel.setDecoderPreference(pref)
                                showDecoderSheet = false
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pref.label, style = MaterialTheme.typography.titleSmall, color = if (selected) colors.accentCyan else colors.textPrimary)
                            Text(pref.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                        if (selected) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = colors.accentCyan)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Hidden Folders Manager Sheet
    if (showHiddenFoldersSheet) {
        var customFolder by remember { mutableStateOf("") }
        val hiddenNames = remember(hiddenFolders) { hiddenFolders.map { it.folderName }.toSet() }
        val combinedFolders = remember(availableFolders, hiddenNames) {
            (availableFolders + hiddenNames).distinct().sorted()
        }

        ModalBottomSheet(
            onDismissRequest = { showHiddenFoldersSheet = false },
            containerColor = colors.frostedSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .navigationBarsPadding()
            ) {
                Text("Hidden Folders", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                Text(
                    text = "Checked folders are excluded from Videos and Music MediaStore scans.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customFolder,
                        onValueChange = { customFolder = it },
                        placeholder = { Text("Add folder name…", color = colors.textMuted) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accentCyan,
                            unfocusedBorderColor = colors.hairline,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            viewModel.addCustomHiddenFolder(customFolder)
                            customFolder = ""
                        },
                        enabled = customFolder.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan, contentColor = Color.Black)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add excluded folder")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(modifier = Modifier.height(300.dp)) {
                    items(combinedFolders, key = { it }) { folder ->
                        val isExcluded = folder in hiddenNames
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.toggleHiddenFolder(folder) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isExcluded,
                                onCheckedChange = { viewModel.toggleHiddenFolder(folder) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = colors.accentCyan,
                                    checkmarkColor = Color.Black
                                )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = folder,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isExcluded) colors.accentCyan else colors.textPrimary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SettingsGroupContainer(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    val colors = LocalWaviorColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(16.dp))
            Text(text = title, style = WaviorBadgeMonoStyle, color = colors.accentCyan)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.frostedSurface)
                .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = LocalWaviorColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag)
    ) {
        Text(text = title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalWaviorColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = colors.accentCyan
            )
        )
    }
}
