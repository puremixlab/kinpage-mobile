package com.puremixlab.kinpage.android

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun TasksScreen(model: WorkspaceModel, back: () -> Unit, desktops: () -> Unit, open: (TaskRow) -> Unit) {
    val wording = language()
    val colors = MaterialTheme.colorScheme
    val rows = model.taskRows

    PageHeader(wording("发布任务", "Publish Tasks"), back) {
        IconButton(onClick = model::refresh, enabled = !model.refreshing && model.activeDevice != null) {
            Icon(Icons.Default.Refresh, wording("刷新", "Refresh"), tint = colors.primary)
        }
    }
    if (model.refreshing && rows.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())

    PaperList(spacing = 14.dp) {
        item { DesktopConnectionRow(model, desktops) }
        if (rows.isEmpty() && !model.refreshing) item {
            EmptyPanel(
                title = wording("还没有发布任务", "No Publish Tasks"),
                body = wording("从桌面或手机发起的发布会显示在这里。", "Publications from the desktop or phone appear here."),
                icon = Icons.AutoMirrored.Filled.List,
            )
        } else if (rows.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Section(wording("任务记录", "History"))
                    KinCard(contentPadding = PaddingValues(0.dp)) {
                        rows.forEachIndexed { index, row ->
                            val status = taskResult(row, model, wording)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button, onClick = { open(row) })
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        row.title.ifBlank { row.siteName },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        StatusMark(
                                            text = status.label,
                                            positive = status.success,
                                            error = status.problem,
                                            warning = status.working,
                                            showDot = true,
                                        )
                                        if (row.siteName.isNotBlank()) {
                                            Text(
                                                row.siteName,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    null,
                                    Modifier.size(18.dp),
                                    tint = colors.outline,
                                )
                            }
                            if (index < rows.lastIndex) KinDivider(insetStart = 16.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ColumnScope.TaskScreen(
    model: WorkspaceModel, row: TaskRow?, back: () -> Unit, openDraft: (String) -> Unit,
) {
    val wording = language()
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme

    PageHeader(wording("发布详情", "Publish Details"), back) {
        IconButton(onClick = model::refresh, enabled = !model.refreshing && model.activeDevice != null) {
            Icon(Icons.Default.Refresh, wording("刷新", "Refresh"), tint = colors.primary)
        }
    }
    if (row == null) {
        if (model.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
        else PaperPage {
            EmptyPanel(
                title = wording("找不到这条任务", "This Task Is Unavailable"),
                body = wording("任务可能已被清理或属于其他桌面。", "The task may have been cleared or belongs to another desktop."),
            )
        }
        return
    }
    val task = row.task
    val local = row.local
    val articleUrl = task?.articleUrl
    val result = taskResult(row, model, wording)
    val issue = when {
        local?.blocked != null -> wording.issue(local.blocked)
        task?.failure != null -> task.failure
        task?.status?.finished == true -> null
        !result.matchesDesktop -> wording.issue(Issue.WrongDesktop)
        model.presence == Presence.PhoneOffline -> wording(
            "手机恢复联网后会更新任务。", "The task will update when your phone reconnects.",
        )
        model.presence == Presence.Offline -> wording(
            "桌面重新上线后会更新任务。", "The task will update when the desktop comes back online.",
        )
        else -> model.connectionIssue?.let(wording::issue)
    }

    PaperPage(Modifier.weight(1f), spacing = 14.dp, topSpace = 14.dp) {
        KinCard(contentPadding = PaddingValues(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    row.title.ifBlank { row.siteName },
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onSurface,
                )
                val tint = when {
                    result.problem -> colors.onErrorContainer
                    result.success -> colors.onTertiaryContainer
                    result.working -> colors.onPrimaryContainer
                    else -> colors.onSurfaceVariant
                }
                val surface = when {
                    result.problem -> colors.errorContainer
                    result.success -> colors.tertiaryContainer
                    result.working -> colors.primaryContainer
                    else -> colors.surfaceContainer
                }
                Row(
                    Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).background(surface, CircleShape), contentAlignment = Alignment.Center) {
                        if (result.working) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = tint)
                        } else {
                            Icon(
                                if (result.success) Icons.Default.Check else Icons.Default.Info,
                                null,
                                Modifier.size(20.dp),
                                tint = tint,
                            )
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(result.label, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                        articleUrl?.let(::httpsUri)?.host?.let { host ->
                            Text(host, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                    }
                }

                PublishStepRail(task?.status, result.problem, wording)

                if (issue != null) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(
                                if (result.problem) colors.errorContainer else colors.background,
                                RoundedCornerShape(10.dp),
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(
                            issue,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (result.problem) colors.onErrorContainer else colors.onSurfaceVariant,
                        )
                    }
                }

                if (articleUrl != null) {
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { context.openPage(articleUrl) },
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(wording("打开文章", "Open Article"))
                        }
                        FilledTonalButton(
                            onClick = { context.shareText(articleUrl, wording("分享链接", "Share link")) },
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(Icons.Default.Share, null, Modifier.size(16.dp))
                            Text(wording("分享链接", "Share Link"), Modifier.padding(start = 6.dp))
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Section(wording("任务信息", "Task Details"))
            KinCard(contentPadding = PaddingValues(0.dp)) {
                if (row.siteName.isNotBlank()) DetailLine(wording("发布站点", "Site"), row.siteName)
                DetailLine(wording("发起方式", "Submitted by"), taskSource(row, wording))
                if (row.updatedAt > 0) DetailLine(
                    wording("更新时间", "Updated"),
                    displayTime(row.updatedAt),
                    showDivider = task != null,
                )
                if (task != null) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                wording("任务 ID", "Task ID"),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                            Text(
                                task.id,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = colors.onSurface,
                            )
                        }
                        TextButton(onClick = { context.copyText(task.id, wording("任务 ID", "Task ID")) }) {
                            Text(wording("复制", "Copy"), fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }

    if (local != null) {
        BottomActions {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (task?.status?.finished != true && local.blocked == null && result.matchesDesktop) {
                    Button(
                        onClick = { model.retry(local.draftId) },
                        enabled = !model.refreshing,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(wording("重试连接", "Retry Connection"))
                    }
                }
                FilledTonalButton(
                    onClick = { openDraft(local.draftId) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(wording("查看草稿", "View Draft"))
                }
            }
        }
    }
}

@Composable
private fun PublishStepRail(status: TaskStatus?, failed: Boolean, wording: Language) {
    val colors = MaterialTheme.colorScheme
    val steps = listOf(
        wording("已接收", "Accepted"),
        wording("发布中", "Publish"),
        wording("核验", "Verify"),
        wording("完成", "Done"),
    )
    val activeIndex = when (status) {
        TaskStatus.accepted -> 0
        TaskStatus.publishing -> 1
        TaskStatus.verifying -> 2
        TaskStatus.completed -> 3
        TaskStatus.failed -> 1
        null -> -1
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            steps.indices.forEach { index ->
                val color = when {
                    failed && index == activeIndex -> colors.error
                    status == TaskStatus.completed -> colors.tertiary
                    activeIndex >= index -> colors.primary
                    else -> colors.surfaceContainer
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(4.dp)
                        .background(color, CircleShape),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            steps.forEachIndexed { index, label ->
                val isCurrent = index == activeIndex
                Text(
                    label,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                    color = when {
                        failed && isCurrent -> colors.error
                        activeIndex >= index -> colors.onSurface
                        else -> colors.onSurfaceVariant
                    },
                    textAlign = when (index) {
                        0 -> TextAlign.Start
                        steps.lastIndex -> TextAlign.End
                        else -> TextAlign.Center
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String, showDivider: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
        Spacer(Modifier.size(16.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.End,
        )
    }
    if (showDivider) KinDivider(insetStart = 16.dp)
}

private data class TaskResult(
    val label: String,
    val success: Boolean,
    val problem: Boolean,
    val working: Boolean,
    val matchesDesktop: Boolean,
)

private fun taskResult(row: TaskRow, model: WorkspaceModel, wording: Language): TaskResult {
    val status = row.task?.status
    val expected = row.task?.desktopId ?: row.local?.desktopId
    val current = model.workspace?.desktopId ?: (model.activeDevice as? DesktopConnection.Relay)?.desktopId
    val selected = model.activeDevice?.identity == row.identity
    val matches = selected && (current == null || current == expected)
    val presence = if (matches) model.presence else Presence.Offline
    val wrongWorkspace = selected && !matches && status?.finished != true
    val hosted = status == TaskStatus.completed && row.task.hosted
    val problem = row.local?.blocked != null || status == TaskStatus.failed || wrongWorkspace
    val label = when {
        hosted -> wording("已托管", "Hosted")
        wrongWorkspace && status == null -> wording("待处理", "Needs review")
        else -> wording.taskStatus(row, presence)
    }
    return TaskResult(
        label,
        status == TaskStatus.completed,
        problem,
        !problem && status?.finished != true && presence == Presence.Online,
        matches,
    )
}

private fun taskSource(row: TaskRow, wording: Language) = if (row.task?.source == "desktop") {
    wording("桌面发起", "From desktop")
} else wording("手机发起", "From phone")
