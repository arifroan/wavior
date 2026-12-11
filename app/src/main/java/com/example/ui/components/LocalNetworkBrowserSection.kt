package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.WaviorViewModel
import com.example.data.LanBrowseItem
import com.example.data.MediaKind
import com.example.data.ShareProtocol
import com.example.data.SmbHost
import com.example.data.formatFileSize
import com.example.ui.theme.LocalWaviorColors
import com.example.ui.theme.WaviorBadgeMonoStyle
import com.example.ui.theme.WaviorTabularTimerStyle

private enum class LanSectionFilter(val label: String) {
    ALL("All"),
    DLNA("DLNA"),
    SMB("SMB"),
    SAVED("Saved")
}

@Composable
fun LocalNetworkBrowserSection(
    viewModel: WaviorViewModel,
    modifier: Modifier = Modifier
) {
    val colors = LocalWaviorColors.current
    val lanState by viewModel.lanState.collectAsStateWithLifecycle()
    val savedShares by viewModel.savedShares.collectAsStateWithLifecycle()

    var selectedFilter by rememberSaveable { mutableStateOf(LanSectionFilter.ALL) }
    var browserSearchQuery by rememberSaveable { mutableStateOf("") }
    var showAddShareDialog by remember { mutableStateOf(false) }

    if (lanState.activeBrowseTitle != null) {
        BackHandler {
            browserSearchQuery = ""
            viewModel.navigateLanUp()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.frostedSurface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Local Wi-Fi LAN IP pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Local Network Browser",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "Live DLNA/UPnP, mDNS & SMB2/3 shares, WebDAV",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x99000000))
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(50))
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Wifi,
                    contentDescription = null,
                    tint = if (lanState.localIpAddress != null) colors.accentCyan else colors.textMuted,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = lanState.localIpAddress ?: "NO LAN",
                    style = WaviorBadgeMonoStyle,
                    color = if (lanState.localIpAddress != null) colors.textPrimary else colors.textMuted
                )
            }
        }

        // Primary Discovery & Connect Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { viewModel.scanLocalNetwork() },
                enabled = !lanState.isScanningNetwork,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentCyan,
                    contentColor = Color.Black
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("lan_scan_network")
            ) {
                if (lanState.isScanningNetwork) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        color = Color.Black,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(17.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (lanState.isScanningNetwork) "Scanning…" else "Scan LAN")
            }

            OutlinedButton(
                onClick = {
                    val defaultPrefix = lanState.localIpAddress?.substringBeforeLast('.') ?: "192.168.1"
                    viewModel.openSmbConnectPrompt(
                        SmbHost(
                            hostName = "Manual SMB Server",
                            ipAddress = "$defaultPrefix.",
                            port = 445,
                            discoverySource = "Manual"
                        )
                    )
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("lan_quick_smb")
            ) {
                Icon(Icons.Filled.Storage, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.accentIndigo)
                Spacer(modifier = Modifier.width(5.dp))
                Text("SMB")
            }

            IconButton(
                onClick = { showAddShareDialog = true },
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF171C28))
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
                    .testTag("lan_add_share")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Bookmark manual network share",
                    tint = colors.textPrimary
                )
            }
        }

        if (lanState.isScanningNetwork) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(50)),
                    color = colors.accentCyan,
                    trackColor = Color(0xFF171C28)
                )
                if (lanState.scanStage.isNotBlank()) {
                    Text(
                        text = lanState.scanStage,
                        style = WaviorTabularTimerStyle,
                        color = colors.accentCyan
                    )
                }
            }
        }

        lanState.errorMessage?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        lanState.statusMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        // Active Hierarchical Directory Browser (DLNA / SMB2-3 / WebDAV / HTTP)
        if (lanState.activeBrowseTitle != null) {
            WaviorHairlineDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = {
                        browserSearchQuery = ""
                        viewModel.navigateLanUp()
                    },
                    modifier = Modifier.testTag("lan_browser_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Navigate up one folder",
                        tint = colors.accentCyan
                    )
                }

                lanState.activeProtocol?.let { proto ->
                    LanProtocolPill(badge = proto.name)
                }

                Text(
                    text = lanState.activeBrowseTitle.orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (lanState.isBrowsing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = colors.accentCyan,
                        strokeWidth = 2.dp
                    )
                }

                IconButton(
                    onClick = {
                        browserSearchQuery = ""
                        viewModel.closeLanBrowser()
                    },
                    modifier = Modifier.testTag("lan_browser_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close network folder browser",
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Clickable Breadcrumb Trail
            if (lanState.browseBreadcrumb.isNotEmpty()) {
                LazyRow(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(lanState.browseBreadcrumb) { index, (label, _) ->
                        val isLast = index == lanState.browseBreadcrumb.lastIndex
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = label,
                                style = WaviorBadgeMonoStyle,
                                color = if (isLast) colors.accentCyan else colors.textSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(enabled = !isLast) {
                                        browserSearchQuery = ""
                                        viewModel.navigateLanBreadcrumb(index)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                            if (!isLast) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (lanState.activeBrowseItems.size > 4) {
                OutlinedTextField(
                    value = browserSearchQuery,
                    onValueChange = { browserSearchQuery = it },
                    placeholder = { Text("Filter files in folder…", color = colors.textMuted) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (browserSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { browserSearchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear filter", tint = colors.textMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.hairline,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedContainerColor = Color(0x80000000),
                        unfocusedContainerColor = Color(0x66000000)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lan_folder_filter_input")
                )
            }

            val filteredItems = remember(lanState.activeBrowseItems, browserSearchQuery) {
                if (browserSearchQuery.isBlank()) lanState.activeBrowseItems
                else lanState.activeBrowseItems.filter { it.title.contains(browserSearchQuery, ignoreCase = true) }
            }

            if (filteredItems.isEmpty() && !lanState.isBrowsing) {
                Text(
                    text = if (browserSearchQuery.isNotBlank()) "No files match \"$browserSearchQuery\"" else "No playable media items or subfolders here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                filteredItems.forEach { browseItem ->
                    LanBrowseItemRow(
                        item = browseItem,
                        onOpen = {
                            if (browseItem.isDirectory) browserSearchQuery = ""
                            viewModel.openLanItem(browseItem, audioOnly = false)
                        },
                        onPlayAudioOnly = {
                            viewModel.openLanItem(browseItem, audioOnly = true)
                        }
                    )
                    WaviorHairlineDivider()
                }
            }
        } else {
            // Filter Tabs: All / DLNA / SMB / Saved
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LanSectionFilter.entries) { filter ->
                    val count = when (filter) {
                        LanSectionFilter.ALL -> lanState.dlnaDevices.size + lanState.smbHosts.size + savedShares.size
                        LanSectionFilter.DLNA -> lanState.dlnaDevices.size
                        LanSectionFilter.SMB -> lanState.smbHosts.size
                        LanSectionFilter.SAVED -> savedShares.size
                    }
                    val selected = selectedFilter == filter
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) colors.accentCyan.copy(alpha = 0.18f) else Color(0xFF171C28))
                            .border(
                                0.5.dp,
                                if (selected) colors.accentCyan.copy(alpha = 0.6f) else colors.hairline,
                                RoundedCornerShape(50)
                            )
                            .clickable { selectedFilter = filter }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("lan_filter_${filter.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selected) colors.accentCyan else colors.textSecondary
                        )
                        Text(
                            text = count.toString(),
                            style = WaviorBadgeMonoStyle,
                            color = if (selected) colors.accentCyan else colors.textMuted
                        )
                    }
                }
            }

            val showDlna = selectedFilter == LanSectionFilter.ALL || selectedFilter == LanSectionFilter.DLNA
            val showSmb = selectedFilter == LanSectionFilter.ALL || selectedFilter == LanSectionFilter.SMB
            val showSaved = selectedFilter == LanSectionFilter.ALL || selectedFilter == LanSectionFilter.SAVED

            var anyDisplayed = false

            // Live Discovered DLNA / UPnP MediaServers
            if (showDlna && lanState.dlnaDevices.isNotEmpty()) {
                anyDisplayed = true
                Text(
                    text = "DLNA / UPNP MEDIASERVERS",
                    style = WaviorBadgeMonoStyle,
                    color = colors.accentCyan
                )
                lanState.dlnaDevices.forEach { device ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF171C28))
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
                            .clickable { viewModel.browseDlnaDevice(device) }
                            .padding(12.dp)
                            .testTag("lan_dlna_device_${device.ipAddress}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Router,
                            contentDescription = null,
                            tint = colors.accentCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = device.friendlyName,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = listOfNotNull(
                                device.manufacturer.takeIf { it.isNotBlank() },
                                device.modelName.takeIf { it.isNotBlank() },
                                device.ipAddress.takeIf { it.isNotBlank() }
                            ).joinToString(" · ")
                            Text(
                                text = meta,
                                style = WaviorTabularTimerStyle,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        LanProtocolPill(badge = "DLNA")
                    }
                }
            }

            // Live Discovered SMB2/SMB3 Hosts (mDNS + LAN :445)
            if (showSmb && lanState.smbHosts.isNotEmpty()) {
                anyDisplayed = true
                Text(
                    text = "DISCOVERED SMB / SAMBA HOSTS",
                    style = WaviorBadgeMonoStyle,
                    color = colors.accentIndigo
                )
                lanState.smbHosts.forEach { host ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF171C28))
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
                            .clickable { viewModel.openSmbConnectPrompt(host) }
                            .padding(12.dp)
                            .testTag("lan_smb_host_${host.ipAddress}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Storage,
                            contentDescription = null,
                            tint = colors.accentIndigo,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = host.hostName,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${host.ipAddress}:${host.port} · Tap to authenticate & browse",
                                style = WaviorTabularTimerStyle,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        LanProtocolPill(badge = host.discoverySource)
                    }
                }
            }

            // Saved Bookmarks (Room)
            if (showSaved && savedShares.isNotEmpty()) {
                anyDisplayed = true
                Text(
                    text = "SAVED NETWORK BOOKMARKS",
                    style = WaviorBadgeMonoStyle,
                    color = colors.textSecondary
                )
                savedShares.forEach { share ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF171C28))
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
                            .clickable { viewModel.browseSavedShare(share) }
                            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
                            .testTag("lan_saved_share_${share.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (share.protocol == ShareProtocol.SMB.name) Icons.Filled.Storage else Icons.Filled.Dns,
                            contentDescription = null,
                            tint = if (share.protocol == ShareProtocol.SMB.name) colors.accentIndigo else colors.accentCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = share.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val addr = buildString {
                                append(share.hostUrl)
                                if (share.sharePath.isNotBlank()) {
                                    append("/")
                                    append(share.sharePath.trimStart('/'))
                                }
                            }
                            Text(
                                text = addr,
                                style = WaviorTabularTimerStyle,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        LanProtocolPill(badge = share.protocol)
                        IconButton(onClick = { viewModel.deleteNetworkShare(share.id) }) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete saved share ${share.name}",
                                tint = colors.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (!anyDisplayed && !lanState.isScanningNetwork) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x66000000))
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
                        .padding(14.dp)
                ) {
                    Text(
                        text = "Tap Scan LAN to discover Wi-Fi DLNA MediaServers and SMB2/3 NAS hosts automatically, or tap SMB / + to connect directly by IP.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }

    // SMB Connect & Authenticate Modal Sheet
    lanState.smbPromptDraft?.let { draft ->
        SmbConnectBottomSheet(
            draft = draft,
            lanState = lanState,
            onDismiss = { viewModel.dismissSmbConnectPrompt() },
            onProbeShares = { host, port, user, pass, domain, guest ->
                viewModel.probeSmbShares(host, port, user, pass, domain, guest)
            },
            onConnect = { config, saveBookmark ->
                viewModel.connectAndBrowseSmb(config, relativePath = "", saveBookmark = saveBookmark, resetRoot = true)
            }
        )
    }

    if (showAddShareDialog) {
        AddNetworkShareDialog(
            onDismiss = { showAddShareDialog = false },
            onSave = { name, proto, hostUrl, path, user ->
                viewModel.addNetworkShare(name, proto, hostUrl, path, user)
            }
        )
    }
}

@Composable
private fun LanBrowseItemRow(
    item: LanBrowseItem,
    onOpen: () -> Unit,
    onPlayAudioOnly: () -> Unit
) {
    val colors = LocalWaviorColors.current
    val icon = when {
        item.isDirectory -> Icons.Filled.Folder
        item.mediaKind == MediaKind.AUDIO -> Icons.Filled.MusicNote
        item.mediaKind == MediaKind.VIDEO -> Icons.Filled.Movie
        else -> Icons.Filled.PlayArrow
    }
    val tint = when {
        item.isDirectory -> colors.accentIndigo
        item.mediaKind == MediaKind.AUDIO -> Color(0xFF34D399)
        else -> colors.accentCyan
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onOpen)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!item.isDirectory && item.sizeBytes > 0L) {
                Text(
                    text = formatFileSize(item.sizeBytes),
                    style = WaviorTabularTimerStyle,
                    color = colors.textMuted
                )
            }
        }
        if (item.isDirectory) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open folder",
                tint = colors.textMuted,
                modifier = Modifier.size(20.dp)
            )
        } else {
            IconButton(onClick = onPlayAudioOnly) {
                Icon(
                    imageVector = Icons.Filled.Headphones,
                    contentDescription = "Play ${item.title} as Audio Only",
                    tint = colors.accentIndigo,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun LanProtocolPill(badge: String) {
    val colors = LocalWaviorColors.current
    val tint = when {
        badge.contains("DLNA", ignoreCase = true) -> colors.accentCyan
        badge.contains("SMB", ignoreCase = true) || badge.contains("mDNS", ignoreCase = true) || badge.contains("445") -> colors.accentIndigo
        badge.contains("WEBDAV", ignoreCase = true) -> Color(0xFF34D399)
        else -> colors.textSecondary
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tint.copy(alpha = 0.16f))
            .border(0.5.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = badge,
            style = WaviorBadgeMonoStyle,
            color = tint
        )
    }
}
