package com.example.ui.components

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.LanBrowserState
import com.example.data.ShareProtocol
import com.example.data.SmbConnectionConfig
import com.example.ui.theme.LocalWaviorColors
import com.example.ui.theme.WaviorBadgeMonoStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmbConnectBottomSheet(
    draft: SmbConnectionConfig,
    lanState: LanBrowserState,
    onDismiss: () -> Unit,
    onProbeShares: (host: String, port: Int, username: String, password: String, domain: String, isGuest: Boolean) -> Unit,
    onConnect: (config: SmbConnectionConfig, saveBookmark: Boolean) -> Unit
) {
    val colors = LocalWaviorColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var displayName by remember(draft) { mutableStateOf(draft.displayName) }
    var host by remember(draft) { mutableStateOf(draft.host) }
    var portText by remember(draft) { mutableStateOf(draft.port.toString()) }
    var shareName by remember(draft) { mutableStateOf(draft.shareName) }
    var isGuest by remember(draft) { mutableStateOf(draft.isGuest) }
    var username by remember(draft) { mutableStateOf(draft.username) }
    var password by remember(draft) { mutableStateOf(draft.password) }
    var domain by remember(draft) { mutableStateOf(draft.domain) }
    var showPassword by remember { mutableStateOf(false) }
    var saveBookmark by remember { mutableStateOf(true) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accentCyan,
        unfocusedBorderColor = colors.hairline,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedContainerColor = Color(0x99000000),
        unfocusedContainerColor = Color(0x80000000)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0A0C12),
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Storage,
                    contentDescription = null,
                    tint = colors.accentIndigo,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Connect to SMB2 / SMB3 Share",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Direct LAN streaming with full Media3 range seeking",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            WaviorHairlineDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("Host / IP Address") },
                    placeholder = { Text("192.168.1.10", color = colors.textMuted) },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("smb_host_input")
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) },
                    label = { Text("Port") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = fieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .width(88.dp)
                        .testTag("smb_port_input")
                )
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Label (Optional)") },
                placeholder = { Text("Home NAS", color = colors.textMuted) },
                singleLine = true,
                colors = fieldColors,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Authentication section
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x80000000))
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Guest / Anonymous Login", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                    Text("Turn off for Windows / NAS username & password", style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                }
                Switch(
                    checked = isGuest,
                    onCheckedChange = { isGuest = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = colors.accentCyan
                    ),
                    modifier = Modifier.testTag("smb_guest_switch")
                )
            }

            if (!isGuest) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null, tint = colors.textSecondary) },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("smb_username_input")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = colors.textSecondary) },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password",
                                tint = colors.textSecondary
                            )
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("smb_password_input")
                )
                OutlinedTextField(
                    value = domain,
                    onValueChange = { domain = it },
                    label = { Text("Domain / Workgroup (Optional)") },
                    placeholder = { Text("WORKGROUP", color = colors.textMuted) },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Share Name + Probe Shares
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = shareName,
                    onValueChange = { shareName = it },
                    label = { Text("Share Name") },
                    placeholder = { Text("Media, Movies, Public…", color = colors.textMuted) },
                    leadingIcon = { Icon(Icons.Filled.FolderShared, contentDescription = null, tint = colors.accentCyan) },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("smb_share_name_input")
                )
                OutlinedButton(
                    onClick = {
                        val port = portText.toIntOrNull() ?: 445
                        onProbeShares(host, port, username, password, domain, isGuest)
                    },
                    enabled = host.isNotBlank() && !lanState.isProbingSmbShares,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(56.dp)
                        .testTag("smb_probe_shares_button")
                ) {
                    if (lanState.isProbingSmbShares) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = colors.accentCyan,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(17.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Probe")
                }
            }

            if (lanState.probedSmbShares.isNotEmpty()) {
                Text(
                    text = "ACCESSIBLE SHARES FOUND",
                    style = WaviorBadgeMonoStyle,
                    color = colors.accentCyan
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(lanState.probedSmbShares) { discoveredShare ->
                        val selected = shareName.equals(discoveredShare, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (selected) colors.accentCyan.copy(alpha = 0.22f)
                                    else Color(0xFF171C28)
                                )
                                .border(
                                    0.5.dp,
                                    if (selected) colors.accentCyan else colors.hairline,
                                    RoundedCornerShape(50)
                                )
                                .clickable { shareName = discoveredShare }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "/$discoveredShare",
                                style = WaviorBadgeMonoStyle,
                                color = if (selected) colors.accentCyan else colors.textPrimary
                            )
                        }
                    }
                }
            }

            lanState.probeError?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = colors.accentIndigo)
            }

            lanState.errorMessage?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Save bookmark to Stream tab", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                    Text("Passwords remain in session memory only", style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                }
                Switch(
                    checked = saveBookmark,
                    onCheckedChange = { saveBookmark = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = colors.accentIndigo
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(0.4f)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val port = portText.toIntOrNull() ?: 445
                        onConnect(
                            SmbConnectionConfig(
                                displayName = displayName.trim().ifBlank { host.trim() },
                                host = host.trim(),
                                port = port,
                                shareName = shareName.trim(),
                                username = if (isGuest) "" else username.trim(),
                                password = if (isGuest) "" else password,
                                domain = if (isGuest) "" else domain.trim(),
                                isGuest = isGuest
                            ),
                            saveBookmark
                        )
                    },
                    enabled = host.isNotBlank() && shareName.isNotBlank() && !lanState.isBrowsing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentCyan,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(0.6f)
                        .testTag("smb_connect_submit")
                ) {
                    if (lanState.isBrowsing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.Black,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(if (lanState.isBrowsing) "Connecting…" else "Connect & Browse")
                }
            }
        }
    }
}

@Composable
fun AddNetworkShareDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, protocol: ShareProtocol, hostUrl: String, sharePath: String, username: String) -> Unit
) {
    val colors = LocalWaviorColors.current
    var name by remember { mutableStateOf("") }
    var selectedProtocol by remember { mutableStateOf(ShareProtocol.SMB) }
    var hostUrl by remember { mutableStateOf("smb://192.168.1.10") }
    var sharePath by remember { mutableStateOf("Media") }
    var username by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0A0C12),
        title = { Text("Add Network Share Bookmark", color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(ShareProtocol.SMB, ShareProtocol.WEBDAV, ShareProtocol.HTTP).forEach { proto ->
                        val active = selectedProtocol == proto
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) colors.accentCyan.copy(alpha = 0.2f) else Color(0xFF171C28))
                                .border(
                                    0.5.dp,
                                    if (active) colors.accentCyan else colors.hairline,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    selectedProtocol = proto
                                    hostUrl = when (proto) {
                                        ShareProtocol.SMB -> "smb://192.168.1.10"
                                        ShareProtocol.WEBDAV -> "http://192.168.1.10:8080/webdav"
                                        else -> "http://192.168.1.10:8080/"
                                    }
                                    sharePath = if (proto == ShareProtocol.SMB) "Media" else ""
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = proto.name,
                                style = WaviorBadgeMonoStyle,
                                color = if (active) colors.accentCyan else colors.textSecondary
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display Name") },
                    placeholder = { Text("Living Room NAS") },
                    singleLine = true,
                    modifier = Modifier.testTag("add_share_name_input")
                )
                OutlinedTextField(
                    value = hostUrl,
                    onValueChange = { hostUrl = it },
                    label = { Text(if (selectedProtocol == ShareProtocol.SMB) "SMB Host / IP" else "Server URL") },
                    singleLine = true,
                    modifier = Modifier.testTag("add_share_host_input")
                )
                OutlinedTextField(
                    value = sharePath,
                    onValueChange = { sharePath = it },
                    label = {
                        Text(
                            if (selectedProtocol == ShareProtocol.SMB) "Share Name (e.g. Media, Public)"
                            else "Subfolder Path (Optional)"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.testTag("add_share_path_input")
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username (Leave blank for Guest)") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(name, selectedProtocol, hostUrl, sharePath, username)
                    onDismiss()
                },
                enabled = name.isNotBlank() && hostUrl.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentCyan,
                    contentColor = Color.Black
                ),
                modifier = Modifier.testTag("add_share_save_button")
            ) {
                Text("Save Share")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        }
    )
}
