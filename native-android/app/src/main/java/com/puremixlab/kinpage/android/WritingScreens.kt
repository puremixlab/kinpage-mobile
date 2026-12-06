package com.puremixlab.kinpage.android

import android.graphics.BitmapFactory
import android.text.format.DateUtils
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun WritingHome(model: WorkspaceModel, edit: (String) -> Unit, desktops: () -> Unit, tasks: () -> Unit) {
    val wording = language()
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var published by rememberSaveable { mutableStateOf(false) }
    val drafts = model.drafts.filter { (it.publishedAt != null) == published }
    val activeTaskCount = model.taskRows.count { row ->
        val status = row.task?.status
        row.local?.blocked != null || status == TaskStatus.failed ||
            (status != null && !status.finished) || (row.local != null && status == null)
    }

    PageHeader(wording("写作台", "Writing")) {
        TextButton(
            onClick = tasks,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(
                if (activeTaskCount > 0) wording("发布任务 ($activeTaskCount)", "Tasks ($activeTaskCount)")
                else wording("发布任务", "Tasks"),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = colors.primary,
            )
        }
    }

    Box(Modifier.fillMaxSize()) {
        PaperList(Modifier.fillMaxSize(), bottomSpace = 90.dp, spacing = 14.dp) {
            item {
                SegmentedTabs(
                    items = listOf(
                        false to wording("草稿", "Drafts"),
                        true to wording("已发布", "Published"),
                    ),
                    selected = published,
                    onSelect = { published = it },
                )
            }
            item { DesktopConnectionRow(model, desktops) }
            if (drafts.isEmpty()) item {
                if (published) EmptyPanel(
                    title = wording("还没有发布记录", "No published articles"),
                    body = wording("从这台手机发布的文章会显示在这里。", "Articles published from this phone appear here."),
                    icon = Icons.AutoMirrored.Filled.List,
                ) else EmptyPanel(
                    title = wording("还没有草稿", "No drafts yet"),
                    body = wording("新建草稿后离线保存在本机，随时同步桌面发布。", "Write offline on this device and publish via your desktop."),
                    icon = Icons.Outlined.Edit,
                )
            } else {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (published) wording("已发布文章", "PUBLISHED") else wording("全部草稿", "DRAFTS"),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant,
                            )
                            Text(
                                wording("${drafts.size} 篇", "${drafts.size}"),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        KinCard(contentPadding = PaddingValues(0.dp)) {
                            drafts.forEachIndexed { index, draft ->
                                val dateFlags = if (DateUtils.isToday(draft.updatedAt)) DateUtils.FORMAT_SHOW_TIME
                                    else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
                                val timeLabel = DateUtils.formatDateTime(context, draft.updatedAt, dateFlags)
                                val charCount = draft.content.trim().length
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable(role = Role.Button, onClick = { edit(draft.id) })
                                        .padding(horizontal = 16.dp, vertical = 13.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                draft.title.ifBlank { wording("无标题草稿", "Untitled draft") },
                                                Modifier.weight(1f),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = if (draft.title.isBlank()) colors.onSurfaceVariant else colors.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                timeLabel,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onSurfaceVariant,
                                            )
                                        }
                                        if (draft.preview.isNotBlank()) {
                                            Text(
                                                draft.preview.replace("\n", " ").trim(),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                color = colors.onSurfaceVariant,
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                        }
                                        val metaParts = buildList {
                                            if (published) draft.siteName?.let(::add)
                                            if (draft.photo != null) add(wording("含配图", "Photo"))
                                            if (charCount > 0) add(wording("$charCount 字", "$charCount chars"))
                                        }
                                        if (metaParts.isNotEmpty()) {
                                            Text(
                                                metaParts.joinToString(" · "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (published && draft.siteName != null) colors.primary else colors.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        null,
                                        Modifier.size(18.dp),
                                        tint = colors.outline,
                                    )
                                }
                                if (index < drafts.lastIndex) KinDivider(insetStart = 16.dp)
                            }
                        }
                    }
                }
            }
        }

        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Button(
                onClick = { model.createDraft(opened = edit) },
                modifier = Modifier.align(Alignment.CenterEnd).heightIn(min = 48.dp),
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 11.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp, pressedElevation = 1.dp),
            ) {
                Icon(Icons.Default.Add, null, Modifier.size(19.dp))
                Text(
                    wording("新建草稿", "New Draft"),
                    Modifier.padding(start = 6.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
internal fun DesktopConnectionRow(model: WorkspaceModel, open: () -> Unit) {
    val wording = language()
    val active = model.activeDevice
    val colors = MaterialTheme.colorScheme
    val online = model.presence == Presence.Online
    val attention = model.presence == Presence.Attention
    val statusColor = when {
        online -> colors.tertiary
        attention -> colors.error
        else -> colors.outline
    }
    KinCard(
        onClick = open,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(10.dp)
                    .background(if (active == null) colors.primary else statusColor, CircleShape),
            )
            if (active != null) {
                Text(
                    active.name,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    wording.presence(model.presence, model.connectionIssue),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (online || attention) statusColor else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    wording("连接桌面版邻页", "Connect Kinpage Desktop"),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.primary,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                null,
                Modifier.size(18.dp),
                tint = colors.outline,
            )
        }
    }
}

@Composable
internal fun ColumnScope.DraftScreen(
    model: WorkspaceModel, id: String, back: () -> Unit, publish: () -> Unit, task: () -> Unit, edit: (String) -> Unit,
) {
    val wording = language()
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val bodyFocus = remember(id) { FocusRequester() }
    val draft = model.draft?.takeIf { it.id == id }
    var titleInput by remember(id) { mutableStateOf(TextFieldValue(draft?.title.orEmpty())) }
    var bodyInput by remember(id) { mutableStateOf(TextFieldValue(draft?.content.orEmpty())) }
    var preview by rememberSaveable(id) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var remove by remember { mutableStateOf(false) }
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val saveStatus = when {
        draft == null || draft.locked -> null
        model.savingDraft -> wording("正在保存…", "Saving…")
        model.draftSaveFailed -> wording("保存失败", "Save failed")
        else -> wording("已保存到本机", "Saved on device")
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.pickPhoto(id, uri)
    }

    PageHeader(
        if (draft?.publishedAt != null) wording("文章", "Article") else wording("草稿", "Draft"),
        back,
        subtitle = saveStatus,
    ) {
        if (draft != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!draft.locked) {
                    TextButton(
                        onClick = {
                            focus.clearFocus()
                            preview = !preview
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Text(
                            if (preview) wording("编辑", "Edit") else wording("预览", "Preview"),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = colors.primary,
                        )
                    }
                }
                Box {
                    IconButton(onClick = { menu = true }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.MoreVert, wording("更多", "More"), tint = colors.primary)
                    }
                    DropdownMenu(
                        expanded = menu,
                        onDismissRequest = { menu = false },
                        containerColor = colors.surfaceContainerLow,
                    ) {
                        DropdownMenuItem(text = { Text(wording("分享 Markdown", "Share Markdown")) }, onClick = {
                            menu = false
                            context.shareText("# ${draft.title}\n\n${draft.content}", wording("分享 Markdown", "Share Markdown"))
                        })
                        DropdownMenuItem(text = { Text(wording("复制为新草稿", "Duplicate draft")) }, onClick = {
                            menu = false
                            model.createDraft(draft, edit)
                        })
                        if (model.task(id)?.let { it.task != null || it.local?.blocked != null } != false) {
                            DropdownMenuItem(
                                text = { Text(wording("移除本地副本", "Remove local copy"), color = colors.error) },
                                onClick = {
                                    menu = false
                                    remove = true
                                },
                            )
                        }
                    }
                }
            }
        }
    }
    if (draft == null) return
    val editable = !draft.locked && !model.confirming
    val charCount = draft.content.trim().length

    PaperPage(Modifier.weight(1f), spacing = 14.dp, topSpace = 14.dp, bottomSpace = 20.dp) {
        if (draft.locked) {
            StatusMark(
                draft.siteName ?: wording("等待桌面", "Waiting for desktop"),
                positive = draft.publishedAt != null,
                showDot = true,
            )
        }
        if (model.draftSaveFailed) {
            KinCard(
                containerColor = colors.errorContainer,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        wording("本机保存未成功", "Local save failed"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onErrorContainer,
                    )
                    TextButton(onClick = { model.changeDraft(id, draft.title, draft.content) }) {
                        Text(wording("重试", "Retry"), color = colors.onErrorContainer, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        KinCard(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp)) {
            if (editable && !preview) {
                DraftField(
                    label = wording("文章标题", "Article title"),
                    placeholder = wording("标题", "Title"),
                    value = titleInput.withDraftText(draft.title),
                    onChange = {
                        titleInput = it
                        if (it.text != draft.title) model.changeDraft(id, title = it.text)
                    },
                    onNext = { bodyFocus.requestFocus() },
                )
                KinDivider(Modifier.padding(vertical = 10.dp))
                DraftField(
                    label = wording("正文 Markdown", "Body Markdown"),
                    placeholder = wording("开始写作（支持 Markdown）…", "Start writing (Markdown supported)…"),
                    value = bodyInput.withDraftText(draft.content),
                    onChange = {
                        bodyInput = it
                        if (it.text != draft.content) model.changeDraft(id, content = it.text)
                    },
                    modifier = Modifier.focusRequester(bodyFocus),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Markdown", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    Text(
                        wording("$charCount 字", "$charCount chars"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        draft.title.ifBlank { wording("无标题草稿", "Untitled draft") },
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.onSurface,
                    )
                    KinDivider()
                    if (draft.content.isBlank()) Muted(wording("暂无正文", "No body yet"))
                    else ArticleText(draft.content, true)
                    draft.photo?.let {
                        DraftPhoto(it, Modifier.fillMaxWidth().heightIn(max = 320.dp))
                    }
                }
            }
        }
    }

    if (!draft.locked) {
        BottomActions {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (editable && !preview && !imeVisible && draft.photo != null) {
                    DraftAttachment(draft.photo, !model.loadingPhoto) { model.pickPhoto(id, null) }
                }
                if (model.loadingPhoto) LinearProgressIndicator(Modifier.fillMaxWidth())
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (editable && !preview) {
                        TextButton(
                            onClick = {
                                focus.clearFocus()
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            enabled = !model.loadingPhoto,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            if (draft.photo == null) {
                                Icon(Icons.Default.Add, null, Modifier.size(18.dp).padding(end = 3.dp))
                            }
                            Text(
                                if (draft.photo == null) wording("添加配图", "Add Photo")
                                else wording("更换配图", "Replace Photo"),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                    Button(
                        onClick = {
                            focus.clearFocus()
                            publish()
                        },
                        modifier = if (preview) Modifier.fillMaxWidth().heightIn(min = 48.dp) else Modifier.heightIn(min = 44.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                        enabled = draft.title.isNotBlank() && draft.content.isNotBlank() &&
                            !model.loadingPhoto && !model.draftSaveFailed && editable,
                    ) {
                        Text(wording("发布", "Publish"), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    } else if (model.task(id) != null) {
        BottomActions {
            FilledTonalButton(
                onClick = task,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(wording("查看发布任务", "View Publish Task"))
            }
        }
    }

    if (remove) ConfirmDialog(
        wording("移除本地副本？", "Remove the local copy?"),
        wording("这份草稿将从手机移除。桌面已接收的文章和任务仍可在桌面查看。",
            "This removes the draft from your phone. The desktop keeps any article and task it already accepted."),
        wording("移除", "Remove"), { remove = false },
    ) {
        remove = false
        model.deleteDraft(id, back)
    }
}

private fun TextFieldValue.withDraftText(text: String): TextFieldValue =
    if (this.text == text) this else copy(text = text, composition = null)

@Composable
private fun DraftField(
    label: String,
    placeholder: String,
    value: TextFieldValue,
    onChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    onNext: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val isTitle = onNext != null
    val style = if (isTitle) {
        MaterialTheme.typography.headlineMedium
    } else MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = label },
        textStyle = style.copy(color = colors.onSurface),
        singleLine = isTitle,
        minLines = if (isTitle) 1 else 10,
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = if (isTitle) ImeAction.Next else ImeAction.Default),
        keyboardActions = if (onNext == null) KeyboardActions.Default else KeyboardActions(onNext = { onNext() }),
        decorationBox = { field ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = 42.dp).padding(vertical = 2.dp),
                contentAlignment = if (isTitle) Alignment.CenterStart else Alignment.TopStart,
            ) {
                if (value.text.isEmpty()) {
                    Text(
                        placeholder,
                        Modifier.clearAndSetSemantics {},
                        style = style,
                        color = colors.outline,
                    )
                }
                field()
            }
        },
    )
}

@Composable
private fun DraftAttachment(encoded: String, enabled: Boolean, remove: () -> Unit) {
    val wording = language()
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(11.dp),
        color = colors.background,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DraftPhoto(encoded, Modifier.size(38.dp), thumbnail = true)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(wording("草稿配图", "Draft Photo"), style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                Text(wording("将随正文一同发布", "Included when publishing"), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            IconButton(onClick = remove, enabled = enabled) {
                Icon(Icons.Default.Close, wording("移除照片", "Remove photo"), tint = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DraftPhoto(encoded: String, modifier: Modifier, thumbnail: Boolean = false) {
    val wording = language()
    val bitmap by produceState<ImageBitmap?>(null, encoded, thumbnail) {
        value = null
        value = withContext(Dispatchers.Default) {
            runCatching {
                val bytes = Base64.decode(encoded, Base64.DEFAULT)
                val options = BitmapFactory.Options().apply { inSampleSize = if (thumbnail) 4 else 1 }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
            }.getOrNull()
        }
    }
    Box(
        modifier.clip(RoundedCornerShape(if (thumbnail) 8.dp else 12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.let {
            Image(
                it,
                wording("这篇草稿的配图", "Draft photo"),
                modifier = if (thumbnail) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
                contentScale = if (thumbnail) ContentScale.Crop else ContentScale.Fit,
            )
        }
    }
}

@Composable
internal fun ColumnScope.TargetScreen(
    model: WorkspaceModel, id: String, back: () -> Unit, desktops: () -> Unit, confirmed: () -> Unit,
) {
    val wording = language()
    val draft = model.draft?.takeIf { it.id == id }
    val space = model.workspace
    val device = model.activeDevice
    val sites = space?.sites.orEmpty().filter(Site::canPublish)
    val online = model.presence == Presence.Online
    val phoneOffline = model.presence == Presence.PhoneOffline
    var selectedId by rememberSaveable(id, device?.identity, space?.desktopId) { mutableStateOf<String?>(null) }
    var confirm by rememberSaveable(id, device?.identity, space?.desktopId) { mutableStateOf(false) }
    val target = sites.find { it.id == selectedId }
    val canChooseSite = device != null && model.presence != Presence.Attention && sites.isNotEmpty()
    val colors = MaterialTheme.colorScheme

    PageHeader(wording("选择发布站点", "Choose Site"), back) {
        IconButton(onClick = model::refresh, enabled = !model.refreshing) {
            Icon(Icons.Default.Refresh, wording("刷新", "Refresh"), tint = colors.primary)
        }
    }
    PaperPage(Modifier.weight(1f), spacing = 14.dp) {
        if (device != null) {
            KinCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(wording("当前桌面", "Active Desktop"), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        Text(device.name, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                    }
                    StatusMark(
                        wording.presence(model.presence, model.connectionIssue),
                        positive = online,
                        error = model.presence == Presence.Attention,
                        showDot = true,
                    )
                }
            }
        }
        if (model.refreshing && space == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (device == null || model.presence == Presence.Attention) {
            EmptyPanel(
                title = wording("需要连接桌面", "Connect your desktop"),
                body = model.connectionIssue?.let(wording::issue)
                    ?: wording("配对后即可选择发布站点。", "Pair to choose a site."),
                action = {
                    Button(onClick = desktops, shape = RoundedCornerShape(12.dp)) {
                        Text(wording("前往桌面连接", "Desktop Connection"))
                    }
                },
            )
        } else if (sites.isEmpty() && !model.refreshing) {
            EmptyPanel(
                title = wording("没有可选的发布站点", "No publishing sites available"),
                body = if (space == null) wording("桌面在线后会同步可用站点。", "Sites will appear when the desktop is online.")
                else wording("请在桌面版邻页为站点配置发布。", "Configure publishing for a site in Kinpage on the desktop."),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Section(wording("可用站点", "Available Sites"))
                KinCard(contentPadding = PaddingValues(0.dp)) {
                    sites.forEachIndexed { index, site ->
                        val selected = target == site
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .selectable(selected = selected, role = Role.RadioButton, onClick = { selectedId = site.id })
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                site.name,
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurface,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            if (selected) {
                                Icon(Icons.Default.Check, null, Modifier.size(20.dp), tint = colors.primary)
                            }
                        }
                        if (index < sites.lastIndex) KinDivider(insetStart = 16.dp)
                    }
                }
            }
            if (draft?.photo != null && space?.supportsImages != true) {
                KinCard(containerColor = colors.secondaryContainer) {
                    Text(
                        wording.issue(Issue.Unsupported),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSecondaryContainer,
                    )
                }
            }
        }
    }
    if (canChooseSite) {
        val canConfirm = target != null && draft != null && !draft.locked &&
            (draft.photo == null || space?.supportsImages == true) && !model.confirming && !model.loadingPhoto
        BottomActions {
            Button(
                onClick = { confirm = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = RoundedCornerShape(12.dp),
                enabled = canConfirm,
            ) {
                Text(
                    when {
                        online -> wording("确认发布", "Confirm Publication")
                        phoneOffline -> wording("联网后发布", "Publish After Reconnecting")
                        else -> wording("桌面上线后发布", "Publish When Desktop Is Online")
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
    if (confirm && canChooseSite && target != null && space != null && draft != null) {
        val title = when {
            online -> wording("确认发布文章？", "Publish this article?")
            phoneOffline -> wording("联网后发布？", "Publish after reconnecting?")
            else -> wording("桌面上线后发布？", "Publish when the desktop is online?")
        }
        ConfirmDialog(
            title,
            wording("《${draft.title.trim()}》将由 ${device.name} 发布至「${target.name}」。确认后会保存当前稿件和配图。",
                "“${draft.title.trim()}” will be published to ${target.name} by ${device.name}. Confirmation saves this version and photo for delivery."),
            wording("确认", "Confirm"), { confirm = false },
        ) {
            confirm = false
            model.confirm(id, target, device.identity, space.desktopId, confirmed)
        }
    }
}
