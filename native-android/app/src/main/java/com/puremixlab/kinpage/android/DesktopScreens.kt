package com.puremixlab.kinpage.android

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun DesktopScreen(model: WorkspaceModel, back: () -> Unit, pair: () -> Unit, direct: () -> Unit) {
    val wording = language()
    val colors = MaterialTheme.colorScheme
    var removing by remember { mutableStateOf<DesktopConnection?>(null) }

    PageHeader(wording("桌面连接", "Desktop Connection"), back) {
        IconButton(onClick = model::refresh, enabled = !model.refreshing && model.activeDevice != null) {
            Icon(Icons.Default.Refresh, wording("刷新", "Refresh"), tint = colors.primary)
        }
    }
    PaperPage(spacing = 14.dp) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = pair,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                Text(wording("配对桌面", "Pair Desktop"), Modifier.padding(start = 6.dp))
            }
            FilledTonalButton(
                onClick = direct,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(wording("手动连接", "Connect Manually"))
            }
        }

        if (model.connecting || model.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())

        if (model.devices.list.isEmpty()) {
            EmptyPanel(
                title = wording("在桌面生成配对码", "Generate a Pairing Code on Desktop"),
                body = wording(
                    "打开桌面版邻页的「设置 → 手机远程」，启用中继后点击生成配对二维码。",
                    "Open Settings → Mobile remote in Kinpage on your desktop to generate a pairing QR code.",
                ),
                icon = Icons.Outlined.Settings,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Section(wording("已配对的桌面", "Paired Desktops"))
                KinCard(contentPadding = PaddingValues(0.dp)) {
                    model.devices.list.forEachIndexed { index, device ->
                        val active = device.identity == model.activeDevice?.identity
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    device.name,
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onSurface,
                                )
                                if (active) {
                                    StatusMark(
                                        wording.presence(model.presence, model.connectionIssue),
                                        positive = model.presence == Presence.Online,
                                        error = model.presence == Presence.Attention,
                                        showDot = true,
                                    )
                                    Icon(Icons.Default.Check, null, Modifier.size(18.dp), tint = colors.primary)
                                }
                            }
                            if (active && model.connectionIssue == Issue.Authentication) {
                                Text(
                                    wording.issue(Issue.Authentication),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.error,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (!active) {
                                    TextButton(
                                        onClick = { model.selectDesktop(device.identity) },
                                        enabled = !model.connecting,
                                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                                    ) {
                                        Text(wording("设为当前桌面", "Select Desktop"), fontWeight = FontWeight.Medium)
                                    }
                                }
                                TextButton(
                                    onClick = { removing = device },
                                    enabled = !model.connecting,
                                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                                ) {
                                    Text(wording("移除连接", "Remove"), color = colors.error)
                                }
                            }
                        }
                        if (index < model.devices.list.lastIndex) KinDivider(insetStart = 16.dp)
                    }
                }
            }
        }
    }
    removing?.let { device ->
        ConfirmDialog(
            wording("移除连接？", "Remove this connection?"),
            wording("这会清除本机保存的桌面凭据。", "This clears the desktop credentials saved on this device."),
            wording("移除", "Remove"), { removing = null },
        ) {
            removing = null
            model.forgetDesktop(device.identity)
        }
    }
}

@Composable
internal fun PairScreen(model: WorkspaceModel, externalOffer: PairingOffer?, back: () -> Unit) {
    val wording = language()
    val colors = MaterialTheme.colorScheme
    val pending = model.devices.pending
    var offer by remember { mutableStateOf(externalOffer ?: pending?.offer) }
    var name by rememberSaveable { mutableStateOf(pending?.name ?: Build.MODEL.take(50)) }
    var scan by rememberSaveable { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    fun enter(value: String) {
        try {
            offer = pairingOffer(value)
            scan = false
            pasted = ""
            invalid = false
        } catch (_: KinpageError) {
            invalid = true
        }
    }
    LaunchedEffect(externalOffer) {
        if (externalOffer != null) {
            offer = externalOffer
            scan = false
        }
    }

    PageHeader(wording("配对桌面", "Pair Desktop"), back)
    PaperPage(spacing = 14.dp) {
        val selected = offer
        if (selected == null) {
            KinCard(contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(wording("扫描桌面二维码", "Scan Desktop QR Code"), style = MaterialTheme.typography.titleMedium)
                    Muted(
                        wording(
                            "打开桌面版邻页的「设置 → 手机远程」，生成配对二维码。",
                            "Open Settings → Mobile remote in Kinpage on the desktop to generate a pairing code.",
                        ),
                    )
                    if (scan) {
                        PairScanner(::enter)
                        TextButton(onClick = { scan = false }, modifier = Modifier.align(Alignment.End)) {
                            Text(wording("关闭相机", "Close Camera"))
                        }
                    } else {
                        Button(
                            onClick = { scan = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(wording("打开相机扫码", "Scan Pairing QR Code"))
                        }
                    }
                }
            }

            KinCard(contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(wording("或粘贴配对链接", "Or Paste Pairing Link"), style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = pasted,
                        onValueChange = { pasted = it; invalid = false },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        label = { Text(wording("配对链接", "Pairing link")) },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        isError = invalid,
                    )
                    if (invalid) {
                        Text(
                            wording.issue(Issue.PairLink),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error,
                        )
                    }
                    FilledTonalButton(
                        onClick = { enter(pasted) },
                        enabled = pasted.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(wording("解析配对链接", "Use Pairing Link"))
                    }
                }
            }
        } else {
            KinCard(contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(wording("确认配对信息", "Confirm Pairing"), style = MaterialTheme.typography.titleMedium)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            wording("中继地址", "Relay address"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                        Text(
                            selected.origin,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            color = colors.onSurface,
                        )
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(wording("手机名称", "Phone name")) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (model.connecting) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Button(
                        onClick = { model.pair(selected, name, back) },
                        enabled = !model.connecting && name.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(wording("授权这台手机", "Authorize This Phone"))
                    }
                    TextButton(
                        onClick = { offer = null },
                        enabled = !model.connecting,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(wording("更换另一个配对码", "Use Another Code"))
                    }
                }
            }
        }
    }
}

@Composable
internal fun DirectScreen(model: WorkspaceModel, back: () -> Unit) {
    val wording = language()
    var origin by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    PageHeader(wording("手动连接", "Connect Manually"), back)
    PaperPage {
        KinCard(contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Muted(
                    wording(
                        "使用转发桌面本地 API 的可信 HTTPS 地址，以及桌面端设置的用户名和口令。",
                        "Use the trusted HTTPS address forwarding to the desktop’s local API, and its configured username and password.",
                    ),
                )
                OutlinedTextField(
                    origin,
                    { origin = it },
                    label = { Text(wording("桌面端 HTTPS 地址", "Desktop HTTPS address")) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text(wording("用户名", "Username")) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    password,
                    { password = it },
                    label = { Text(wording("本地 API 口令", "Local API password")) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                if (model.connecting) LinearProgressIndicator(Modifier.fillMaxWidth())
                Spacer(Modifier.height(2.dp))
                Button(
                    onClick = { model.connectDirect(origin, name, password, back) },
                    enabled = !model.connecting && origin.isNotBlank() && name.isNotBlank() && password.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(wording("验证并保存", "Verify and Save"))
                }
            }
        }
    }
}

@Composable
internal fun SettingsHome(model: WorkspaceModel, desktops: () -> Unit, subscriptions: () -> Unit) {
    val wording = language()
    val colors = MaterialTheme.colorScheme
    val draftCount = model.drafts.size
    val sourceCount = model.sources.size
    val entryCount = model.entries.size
    val active = model.activeDevice
    val stats = remember(model.drafts) { computeWritingStats(model.drafts) }

    PageHeader(wording("设置", "Settings"))
    PaperPage(spacing = 18.dp, topSpace = 8.dp, bottomSpace = 108.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Section(wording("桌面与阅读", "Sync & Reading"))
            KinCard(contentPadding = PaddingValues(0.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .clickable(role = Role.Button, onClick = desktops)
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IosBadgeIcon(Icons.Outlined.Settings, colors.primary)
                    Text(
                        wording("桌面连接", "Desktop Connection"),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurface,
                    )
                    Text(
                        active?.name ?: wording("未配对", "Not paired"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (active != null && model.presence == Presence.Online) colors.tertiary else colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        null,
                        Modifier.size(18.dp),
                        tint = colors.outline,
                    )
                }
                KinDivider(insetStart = 58.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .clickable(role = Role.Button, onClick = subscriptions)
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IosBadgeIcon(Icons.AutoMirrored.Outlined.List, colors.secondary)
                    Text(
                        wording("订阅管理", "Subscriptions"),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurface,
                    )
                    Text(
                        "$sourceCount",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        null,
                        Modifier.size(18.dp),
                        tint = colors.outline,
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Section(wording("本机存储", "On This Device"))
            KinCard(contentPadding = PaddingValues(0.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(wording("本地草稿与文章", "Local drafts"), style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                    Text(wording("$draftCount 篇", "$draftCount"), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                KinDivider(insetStart = 16.dp)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(wording("已解锁写作徽章", "Writing badges"), style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                    Text("${stats.unlockedCount}/${stats.badges.size}", style = MaterialTheme.typography.bodyMedium, color = colors.primary, fontWeight = FontWeight.SemiBold)
                }
                KinDivider(insetStart = 16.dp)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(wording("已缓存订阅文章", "Cached articles"), style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                    Text(wording("$entryCount 篇", "$entryCount"), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
            Text(
                wording(
                    "草稿、配图和已下载的文章保存在本机 SQLite；配对凭据由 Android Keystore 保护。",
                    "Drafts, photos, and downloaded articles are stored locally in SQLite; pairing credentials are protected by Android Keystore.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
}
