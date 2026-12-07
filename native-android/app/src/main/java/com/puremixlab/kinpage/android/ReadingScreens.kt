package com.puremixlab.kinpage.android

import android.text.format.DateUtils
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.commonmark.node.BlockQuote
import org.commonmark.node.Code
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.ListBlock
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.parser.Parser
import org.commonmark.node.Text as MarkdownText

@Composable
internal fun ReadingHome(model: WorkspaceModel, add: () -> Unit, subscriptions: () -> Unit, open: (EntryRef) -> Unit) {
    val wording = language()
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme

    PageHeader(wording("阅读", "Reading")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = subscriptions,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    wording("订阅源", "Feeds"),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = colors.primary,
                )
            }
            if (model.sources.isNotEmpty()) {
                IconButton(onClick = model::refreshFeeds, enabled = !model.readingBusy) {
                    Icon(Icons.Default.Refresh, wording("刷新订阅", "Refresh subscriptions"), tint = colors.primary)
                }
            }
        }
    }
    if (model.readingBusy) LinearProgressIndicator(Modifier.fillMaxWidth())

    PaperList(bottomSpace = 108.dp, spacing = 14.dp) {
        item {
            SegmentedTabs(
                items = listOf(
                    ReadingFilter.All to wording("全部", "All"),
                    ReadingFilter.Unread to wording("未读", "Unread"),
                    ReadingFilter.Starred to wording("收藏", "Saved"),
                ),
                selected = model.readingFilter,
                onSelect = { model.filterReading(it) },
            )
        }
        if (model.readingSource != null) item {
            val source = model.sources.find { it.id == model.readingSource }
            KinCard(
                containerColor = colors.primaryContainer,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        source?.title.orEmpty(),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(
                        onClick = { model.filterReading(model.readingFilter, null) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(Icons.Default.Close, null, Modifier.size(15.dp))
                        Text(wording("全部订阅", "All Feeds"), Modifier.padding(start = 4.dp))
                    }
                }
            }
        }
        if (model.entries.isEmpty()) item {
            if (model.sources.isEmpty()) {
                EmptyPanel(
                    title = wording("还没有订阅", "No Subscriptions"),
                    body = wording("添加网站或 RSS 订阅源后，即可离线专注阅读。", "Add a website or RSS feed to read articles offline."),
                    icon = Icons.AutoMirrored.Outlined.List,
                    action = {
                        Button(onClick = add, shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                            Text(wording("添加订阅", "Add Subscription"), Modifier.padding(start = 6.dp))
                        }
                    },
                )
            } else {
                EmptyPanel(
                    title = wording("这里还没有文章", "No Articles Here"),
                    body = wording("试试刷新订阅，或切换到其他筛选标签。", "Refresh your subscriptions or choose another filter."),
                    icon = Icons.AutoMirrored.Outlined.List,
                )
            }
        } else {
            item {
                KinCard(contentPadding = PaddingValues(0.dp)) {
                    model.entries.forEachIndexed { index, item ->
                        val timeText = item.publishedAt?.let {
                            val flags = if (DateUtils.isToday(it)) DateUtils.FORMAT_SHOW_TIME
                                else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
                            DateUtils.formatDateTime(context, it, flags)
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button, onClick = { open(item.ref) })
                                .padding(start = 12.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                Modifier.width(16.dp).padding(top = 6.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (!item.read) {
                                    Box(Modifier.size(8.dp).background(colors.primary, CircleShape))
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        item.source,
                                        Modifier.weight(1f),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (item.starred) {
                                        Icon(
                                            Icons.Filled.Star,
                                            wording("已收藏", "Saved"),
                                            Modifier.size(14.dp),
                                            tint = colors.secondary,
                                        )
                                    }
                                    if (timeText != null) {
                                        Text(
                                            timeText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        null,
                                        Modifier.size(16.dp),
                                        tint = colors.outline,
                                    )
                                }
                                Text(
                                    item.title.ifBlank { wording("无标题文章", "Untitled article") },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (item.read) FontWeight.Normal else FontWeight.SemiBold,
                                    color = if (item.read) colors.onSurface.copy(alpha = 0.72f) else colors.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (item.body.isNotBlank()) {
                                    Text(
                                        item.body.replace("\n", " ").trim(),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if (index < model.entries.lastIndex) KinDivider(insetStart = 28.dp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SubscriptionsScreen(model: WorkspaceModel, back: () -> Unit, add: () -> Unit) {
    val wording = language()
    val colors = MaterialTheme.colorScheme
    var removing by remember { mutableStateOf<Subscription?>(null) }

    PageHeader(wording("订阅管理", "Subscriptions"), back) {
        TextButton(
            onClick = add,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Icon(Icons.Default.Add, null, Modifier.size(18.dp), tint = colors.primary)
            Text(
                wording("添加", "Add"),
                Modifier.padding(start = 2.dp),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = colors.primary,
            )
        }
    }
    PaperPage(spacing = 14.dp) {
        if (model.sources.isEmpty()) {
            EmptyPanel(
                title = wording("还没有订阅源", "No Subscriptions Yet"),
                body = wording("支持 HTTPS 站点、RSS、Atom、JSON Feed 和 Planet 站点。", "Supports HTTPS sites, RSS, Atom, JSON Feed, and Planet."),
                icon = Icons.AutoMirrored.Outlined.List,
                action = {
                    Button(onClick = add, shape = RoundedCornerShape(12.dp)) {
                        Text(wording("添加第一个订阅", "Add First Subscription"))
                    }
                },
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Section(wording("已订阅站点", "Subscribed Feeds"))
                KinCard(contentPadding = PaddingValues(0.dp)) {
                    model.sources.forEachIndexed { index, source ->
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                source.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                source.url,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = colors.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                TextButton(
                                    onClick = {
                                        model.filterReading(ReadingFilter.All, source.id)
                                        back()
                                    },
                                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                                ) {
                                    Text(wording("查看文章", "View Articles"), fontWeight = FontWeight.Medium)
                                }
                                TextButton(
                                    onClick = { removing = source },
                                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                                ) {
                                    Text(wording("移除", "Remove"), color = colors.error)
                                }
                            }
                        }
                        if (index < model.sources.lastIndex) KinDivider(insetStart = 16.dp)
                    }
                }
            }
        }
    }
    removing?.let { source ->
        ConfirmDialog(
            wording("移除此订阅？", "Remove this subscription?"),
            wording("此订阅的缓存文章和收藏会从本机移除。", "This removes cached articles and saved items for this subscription."),
            wording("移除", "Remove"), { removing = null },
        ) {
            removing = null
            model.removeFeed(source.id)
        }
    }
}

@Composable
internal fun AddFeedScreen(model: WorkspaceModel, back: () -> Unit) {
    val wording = language()
    var url by rememberSaveable { mutableStateOf("") }

    PageHeader(wording("添加订阅", "Add Subscription"), back)
    PaperPage {
        KinCard(contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(wording("站点或源地址", "Website or Feed URL"), style = MaterialTheme.typography.titleMedium)
                Muted(wording("输入 HTTPS 站点或 RSS、Atom、JSON Feed 地址。", "Enter an HTTPS website or RSS, Atom or JSON Feed URL."))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(wording("HTTPS 地址", "HTTPS URL")) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                if (model.readingBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Button(
                    onClick = { model.addFeed(url, back) },
                    enabled = url.isNotBlank() && !model.readingBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(wording("添加订阅", "Subscribe"), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
internal fun ColumnScope.EntryScreen(model: WorkspaceModel, source: String?, id: String?, back: () -> Unit) {
    val wording = language()
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val item = model.entry?.takeIf { it.ref.id == id && it.ref.subscriptionId == source }

    PageHeader(wording("文章", "Article"), back)
    PaperPage(Modifier.weight(1f), spacing = 14.dp, topSpace = 12.dp, bottomSpace = 28.dp) {
        if (item == null) {
            EmptyPanel(
                title = wording("这篇文章无法打开", "This Article Is Unavailable"),
                body = wording("文章可能已被移除或尚未同步。", "The article may have been removed or not synced yet."),
            )
        } else {
            KinCard(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            item.source,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary,
                        )
                        item.publishedAt?.let {
                            Text("·", color = colors.onSurfaceVariant)
                            Text(
                                displayTime(it),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        item.title.ifBlank { wording("无标题文章", "Untitled article") },
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.onSurface,
                    )
                    KinDivider(Modifier.padding(vertical = 4.dp))
                    if (item.body.isBlank()) {
                        Muted(wording("这个订阅源仅提供文章链接，请点击下方「打开原文」查看。", "This feed provides a link only. Open the original page below."))
                    } else {
                        ArticleText(item.body, item.format == "markdown")
                    }
                }
            }
        }
    }
    if (item != null) {
        BottomActions {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { model.setStarred(item) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Icon(
                        if (item.starred) Icons.Filled.Star else Icons.Outlined.Star,
                        null,
                        Modifier.size(20.dp),
                        tint = if (item.starred) colors.secondary else colors.primary,
                    )
                    Text(
                        if (item.starred) wording("已收藏", "Saved") else wording("收藏", "Save"),
                        Modifier.padding(start = 5.dp),
                        color = if (item.starred) colors.secondary else colors.primary,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { model.markUnread(item, back) }) {
                        Text(wording("标为未读", "Unread"), style = MaterialTheme.typography.bodyLarge)
                    }
                    if (httpsUri(item.url) != null) {
                        Button(
                            onClick = { context.openPage(item.url) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(wording("打开原文", "Original"), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ArticleText(body: String, markdown: Boolean) {
    val colors = MaterialTheme.colorScheme
    val linkColor = colors.primary
    val codeBg = colors.surfaceContainer
    val quoteColor = colors.onSurfaceVariant
    val text by produceState(AnnotatedString(""), body, markdown, linkColor, codeBg, quoteColor) {
        value = if (markdown) withContext(Dispatchers.Default) {
            buildAnnotatedString {
                renderMarkdown(Parser.builder().build().parse(body), linkColor, codeBg, quoteColor)
            }
        } else AnnotatedString(body)
    }
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 27.sp),
        color = colors.onSurface,
    )
}

private fun AnnotatedString.Builder.renderMarkdown(
    node: Node,
    linkColor: Color,
    codeBg: Color,
    quoteColor: Color,
) {
    fun children() {
        var child = node.firstChild
        while (child != null) {
            renderMarkdown(child, linkColor, codeBg, quoteColor)
            child = child.next
        }
    }
    when (node) {
        is MarkdownText -> append(node.literal)
        is SoftLineBreak -> append(' ')
        is HardLineBreak -> append('\n')
        is Heading -> {
            withStyle(
                SpanStyle(
                    fontWeight = FontWeight.Bold,
                    fontSize = if (node.level <= 2) 21.sp else 18.sp,
                ),
            ) { children() }
            append("\n\n")
        }
        is StrongEmphasis -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { children() }
        is Emphasis -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { children() }
        is BlockQuote -> {
            withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = quoteColor)) {
                append("│  ")
                children()
            }
        }
        is Code -> withStyle(
            SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp, background = codeBg),
        ) { append(" ${node.literal} ") }
        is FencedCodeBlock -> withStyle(
            SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 13.5.sp, background = codeBg),
        ) { append(node.literal + "\n") }
        is IndentedCodeBlock -> withStyle(
            SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 13.5.sp, background = codeBg),
        ) { append(node.literal + "\n") }
        is Link -> {
            val url = httpsUri(node.destination)?.toASCIIString()
            if (url == null) children()
            else withLink(
                LinkAnnotation.Url(
                    url,
                    TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                ),
            ) { children() }
        }
        is Paragraph -> {
            children()
            append(if (node.parent is ListItem) "\n" else "\n\n")
        }
        is ListItem -> {
            val list = node.parent as? OrderedList
            val index = generateSequence(node.previous) { it.previous }.count()
            append(if (list == null) "•  " else "${(list.markerStartNumber ?: 1) + index}.  ")
            children()
        }
        is ListBlock -> {
            children()
            append('\n')
        }
        is Image -> children()
        else -> children()
    }
}
