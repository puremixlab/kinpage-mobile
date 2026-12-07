package com.puremixlab.kinpage.android

import android.graphics.BitmapFactory
import android.text.format.DateUtils
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val SheetEase = CubicBezierEasing(0.32f, 0.86f, 0.28f, 1f)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WritingHome(
    model: WorkspaceModel,
    edit: (String) -> Unit,
    desktops: () -> Unit,
    tasks: () -> Unit,
    sheetOpen: Boolean,
    onSheetChange: (Boolean) -> Unit,
) {
    val wording = language()
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var published by rememberSaveable { mutableStateOf(false) }
    var heroPage by rememberSaveable { mutableIntStateOf(0) }
    var edgeHint by remember { mutableStateOf<String?>(null) }
    val drafts = model.drafts.filter { (it.publishedAt != null) == published }
    val stats = remember(model.drafts) { computeWritingStats(model.drafts) }
    val activeTaskCount = model.taskRows.count { row ->
        val status = row.task?.status
        row.local?.blocked != null || status == TaskStatus.failed ||
            (status != null && !status.finished) || (row.local != null && status == null)
    }

    LaunchedEffect(edgeHint) {
        if (edgeHint != null) {
            delay(1500)
            edgeHint = null
        }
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

    val listState = rememberLazyListState()
    val collapseFraction by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 280f).coerceIn(0f, 1f)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                state = listState,
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().fillMaxSize(),
                contentPadding = PaddingValues(bottom = if (sheetOpen) 340.dp else 108.dp),
            ) {
                // #6 SWIPE THE HERO + #2 LINKED HEADLINE + #4 FILL THE GAP + Scroll Compression
                item(key = "hero") {
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        SwipeableHeroCard(
                            page = heroPage,
                            published = published,
                            draftsCount = drafts.size,
                            stats = stats,
                            collapseFraction = collapseFraction,
                            edgeHint = edgeHint,
                            onPageChange = { heroPage = it },
                            onEdgeBounce = { atStart ->
                                edgeHint = if (atStart) wording("已经是第一张", "Already at first")
                                else wording("已经是最后一张", "Already at last")
                            },
                            onFillGap = { model.createDraft(opened = edit) },
                            onOpenBadges = { onSheetChange(true) },
                        )
                    }
                }

                // #1 OVERLAP STATS (overlaps hero bottom edge at rest, sticks to top on scroll)
                stickyHeader(key = "overlap-stats") {
                    val overlapOffset = (-20f * (1f - collapseFraction)).dp
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(colors.background.copy(alpha = 0.94f * collapseFraction))
                            .padding(horizontal = 16.dp)
                            .padding(top = (6f * collapseFraction).dp, bottom = 10.dp),
                    ) {
                        OverlapStatsBar(
                            stats = stats,
                            modifier = Modifier.offset(y = overlapOffset),
                            onClick = { onSheetChange(!sheetOpen) },
                        )
                    }
                }

                item(key = "controls") {
                    Column(
                        Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SegmentedTabs(
                            items = listOf(
                                false to wording("草稿", "Drafts"),
                                true to wording("已发布", "Published"),
                            ),
                            selected = published,
                            onSelect = { published = it },
                        )
                        DesktopConnectionRow(model, desktops)
                    }
                }

                if (drafts.isEmpty()) {
                    item(key = "empty") {
                        Box(Modifier.padding(horizontal = 16.dp)) {
                            if (published) EmptyPanel(
                                title = wording("还没有发布记录", "No published articles"),
                                body = wording("从这台手机发布的文章会显示在这里。", "Articles published from this phone appear here."),
                                icon = Icons.AutoMirrored.Filled.List,
                            ) else EmptyPanel(
                                title = wording("还没有草稿", "No drafts yet"),
                                body = wording("点击右下角 + 或在月历空白处补写一篇新草稿。", "Tap + below or any empty calendar day to start writing."),
                                icon = Icons.Outlined.Edit,
                            )
                        }
                    }
                } else {
                    item(key = "draft-list") {
                        Column(
                            Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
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
                                    val charCount = maxOf(draft.charCount, draft.content.trim().length)
                                    val hasPhoto = draft.hasPhoto || draft.photo != null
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
                                                if (hasPhoto) add(wording("含配图", "Photo"))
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
        }

        // #3 SCRIMLESS SHEET — no dark overlay, background stays bright & scrollable, drag > 40dp to dismiss
        AnimatedVisibility(
            visible = sheetOpen,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(550, easing = SheetEase)) { it },
            exit = slideOutVertically(tween(420, easing = SheetEase)) { it },
        ) {
            ScrimlessAchievementsSheet(
                stats = stats,
                onDismiss = { onSheetChange(false) },
                onCompose = {
                    onSheetChange(false)
                    model.createDraft(opened = edit)
                },
            )
        }
    }
}

@Composable
private fun SwipeableHeroCard(
    page: Int,
    published: Boolean,
    draftsCount: Int,
    stats: WritingStats,
    collapseFraction: Float,
    edgeHint: String?,
    onPageChange: (Int) -> Unit,
    onEdgeBounce: (Boolean) -> Unit,
    onFillGap: () -> Unit,
    onOpenBadges: () -> Unit,
) {
    val wording = language()
    val dark = isSystemInDarkTheme()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val thresholdPx = with(density) { 44.dp.toPx() }
    val dragX = remember { Animatable(0f) }

    Box(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val scale = 1f - collapseFraction * 0.045f
                scaleX = scale
                scaleY = scale
                alpha = 1f - collapseFraction * 0.35f
            }
            .offset { IntOffset(dragX.value.roundToInt(), 0) }
            .clip(RoundedCornerShape(22.dp))
            .pointerInput(page) {
                var totalDrag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onHorizontalDrag = { _, amount ->
                        totalDrag += amount
                        val atBoundary = (page == 0 && totalDrag > 0) || (page == 2 && totalDrag < 0)
                        val damped = if (atBoundary) totalDrag * 0.22f else totalDrag * 0.45f
                        scope.launch { dragX.snapTo(damped) }
                    },
                    onDragEnd = {
                        when {
                            totalDrag < -thresholdPx -> {
                                if (page < 2) onPageChange(page + 1) else onEdgeBounce(false)
                            }
                            totalDrag > thresholdPx -> {
                                if (page > 0) onPageChange(page - 1) else onEdgeBounce(true)
                            }
                        }
                        scope.launch {
                            dragX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
                        }
                    },
                    onDragCancel = {
                        scope.launch { dragX.animateTo(0f, spring()) }
                    },
                )
            },
    ) {
        // Illustrated vector scene backdrop with scroll parallax
        HeroSceneArtwork(
            page = page,
            dark = dark,
            parallax = collapseFraction,
            modifier = Modifier.matchParentSize(),
        )

        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 38.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val tabs = listOf(
                        wording("概览", "Overview"),
                        wording("月历", "Calendar"),
                        wording("徽章", "Badges"),
                    )
                    tabs.forEachIndexed { idx, label ->
                        val active = idx == page
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(if (active) Color.White.copy(alpha = 0.26f) else Color.Black.copy(alpha = 0.12f))
                                .clickable(role = Role.Tab, onClick = { onPageChange(idx) })
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) Color.White else Color.White.copy(alpha = 0.78f),
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }
                if (edgeHint != null) {
                    Text(
                        edgeHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.34f), CircleShape)
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                } else {
                    Text(
                        wording("左右滑翻篇", "Swipe"),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                }
            }

            AnimatedContent(
                targetState = page,
                transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
                label = "hero slide",
            ) { activePage ->
                when (activePage) {
                    0 -> HeroOverviewSlide(published, draftsCount, stats, onOpenBadges)
                    1 -> HeroCalendarSlide(stats, onFillGap)
                    else -> HeroBadgesSlide(stats, onOpenBadges)
                }
            }
        }
    }
}

@Composable
private fun HeroOverviewSlide(
    published: Boolean,
    draftsCount: Int,
    stats: WritingStats,
    onOpenBadges: () -> Unit,
) {
    val wording = language()
    val unlockedBadges = remember(stats.badges) { stats.badges.filter { it.unlocked }.take(3) }
    val pillInteraction = remember { MutableInteractionSource() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            wording("今日写作状态", "TODAY'S STUDIO"),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.86f),
            letterSpacing = 0.8.sp,
        )
        // #2 LINKED HEADLINE — masked clip-slot vertical rolling typography (0.7s)
        Box(Modifier.fillMaxWidth().clipToBounds()) {
            AnimatedContent(
                targetState = Pair(published, draftsCount),
                transitionSpec = {
                    (slideInVertically(tween(700, easing = SheetEase)) { it } + fadeIn(tween(420))) togetherWith
                        (slideOutVertically(tween(580, easing = SheetEase)) { -it } + fadeOut(tween(280)))
                },
                label = "linked headline",
            ) { (isPub, count) ->
                Text(
                    if (isPub) wording("已发布 $count 篇作品", "$count Published Articles")
                    else wording("手头有 $count 篇草稿", "$count Active Drafts"),
                    style = MaterialTheme.typography.headlineLarge.copy(fontSize = 27.sp),
                    color = Color.White,
                )
            }
        }
        Row(
            Modifier
                .pressScale(pillInteraction)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.22f))
                .clickable(
                    interactionSource = pillInteraction,
                    indication = null,
                    role = Role.Button,
                    onClick = onOpenBadges,
                )
                .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (unlockedBadges.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                    unlockedBadges.forEach { badge ->
                        BadgeMedalGraphic(badge.id, unlocked = true, size = 24.dp)
                    }
                }
            }
            Text(
                wording(
                    "已解锁 ${stats.unlockedCount}/${stats.badges.size} 枚徽章 · 查看 ›",
                    "${stats.unlockedCount}/${stats.badges.size} badges · View ›",
                ),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun HeroCalendarSlide(stats: WritingStats, onFillGap: () -> Unit) {
    val wording = language()
    val weekdays = if (wording.chinese) listOf("一", "二", "三", "四", "五", "六", "日")
        else listOf("M", "T", "W", "T", "F", "S", "S")
    val weeks = remember(stats.calendar) { stats.calendar.chunked(7) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                wording("近 5 周写作日历", "5-Week Writing Calendar"),
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
            )
            Text(
                wording("点空格直接补写", "Tap empty day to write"),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.82f),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            weekdays.forEach { day ->
                Text(
                    day,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                )
            }
        }
        weeks.forEach { week ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                week.forEach { cell ->
                    Box(Modifier.weight(1f).height(28.dp), contentAlignment = Alignment.Center) {
                        when {
                            cell.isFuture -> {
                                Box(
                                    Modifier
                                        .size(6.dp)
                                        .background(Color.White.copy(alpha = 0.2f), CircleShape),
                                )
                            }
                            cell.hasEntry -> {
                                CalendarDaySticker(
                                    dayOfMonth = cell.date.dayOfMonth,
                                    seed = cell.date.dayOfYear,
                                    isToday = cell.isToday,
                                )
                            }
                            else -> {
                                // #4 FILL THE GAP — dashed circle + radial fill from center on tap
                                EmptyCalendarSlot(isToday = cell.isToday, onFillGap = onFillGap)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCalendarSlot(isToday: Boolean, onFillGap: () -> Unit) {
    val wording = language()
    val scope = rememberCoroutineScope()
    val fillProgress = remember { Animatable(0f) }

    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button) {
                if (fillProgress.value == 0f) {
                    scope.launch {
                        fillProgress.animateTo(1f, tween(210, easing = SheetEase))
                        onFillGap()
                        fillProgress.snapTo(0f)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = if (isToday) Color.White else Color.White.copy(alpha = 0.52f),
                style = Stroke(
                    width = if (isToday) 1.5.dp.toPx() else 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f)),
                ),
            )
            if (fillProgress.value > 0f) {
                drawCircle(
                    color = Color(0xffffd166),
                    radius = (size.minDimension / 2f) * fillProgress.value,
                )
            }
        }
        Icon(
            Icons.Default.Add,
            wording("补写草稿", "Write for this day"),
            Modifier.size(11.dp),
            tint = if (fillProgress.value > 0.4f) Color(0xff14261c)
            else Color.White.copy(alpha = if (isToday) 1f else 0.78f),
        )
    }
}

@Composable
private fun HeroBadgesSlide(stats: WritingStats, onOpenBadges: () -> Unit) {
    val wording = language()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                wording("已解锁 ${stats.unlockedCount}/${stats.badges.size} 枚徽章", "${stats.unlockedCount}/${stats.badges.size} Badges"),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
            Text(
                wording("全部成就 ›", "View All ›"),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.24f))
                    .clickable(role = Role.Button, onClick = onOpenBadges)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            stats.badges.take(3).forEach { badge ->
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = if (badge.unlocked) 0.22f else 0.14f))
                        .clickable(role = Role.Button, onClick = onOpenBadges)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    BadgeMedalGraphic(badge.id, badge.unlocked, size = 38.dp)
                    Text(
                        if (wording.chinese) badge.titleZh else badge.titleEn,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (wording.chinese) badge.progressTextZh else badge.progressTextEn,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun OverlapStatsBar(
    stats: WritingStats,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val wording = language()
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.98f)
            .shadow(12.dp, RoundedCornerShape(16.dp), clip = false)
            .clip(RoundedCornerShape(16.dp))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(0.5.dp, colors.outlineVariant),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 13.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatColumn(
                value = formatCompactNumber(stats.totalChars),
                label = wording("累计字数", "Chars"),
                accent = colors.primary,
                modifier = Modifier.weight(1f),
            )
            Box(Modifier.width(0.5.dp).height(28.dp).background(colors.outlineVariant))
            StatColumn(
                value = wording("${stats.currentStreak}天", "${stats.currentStreak}d"),
                label = wording("连续写作", "Streak"),
                accent = colors.tertiary,
                modifier = Modifier.weight(1f),
            )
            Box(Modifier.width(0.5.dp).height(28.dp).background(colors.outlineVariant))
            StatColumn(
                value = "${stats.unlockedCount}/${stats.badges.size}",
                label = wording("徽章成就", "Badges"),
                accent = colors.secondary,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StatColumn(value: String, label: String, accent: Color, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

private fun formatCompactNumber(value: Int): String = when {
    value >= 10_000 -> String.format("%.1fw", value / 10_000f)
    value >= 1_000 -> String.format("%.1fk", value / 1_000f)
    else -> value.toString()
}

@Composable
private fun ScrimlessAchievementsSheet(
    stats: WritingStats,
    onDismiss: () -> Unit,
    onCompose: () -> Unit,
) {
    val wording = language()
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val dismissThreshold = with(density) { 40.dp.toPx() }
    val dragY = remember { Animatable(0f) }

    Surface(
        modifier = Modifier
            .widthIn(max = 680.dp)
            .fillMaxWidth()
            .offset { IntOffset(0, dragY.value.roundToInt().coerceAtLeast(0)) }
            .shadow(24.dp, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp), clip = false),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(0.5.dp, colors.outlineVariant),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                )
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { _, delta ->
                            scope.launch { dragY.snapTo((dragY.value + delta).coerceAtLeast(0f)) }
                        },
                        onDragEnd = {
                            if (dragY.value > dismissThreshold) {
                                onDismiss()
                                scope.launch { dragY.snapTo(0f) }
                            } else {
                                scope.launch {
                                    dragY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch { dragY.animateTo(0f, spring()) }
                        },
                    )
                }
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .background(colors.outline.copy(alpha = 0.4f), CircleShape),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        wording("写作记录与徽章成就", "Writing Stats & Badges"),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onSurface,
                    )
                    Text(
                        wording(
                            "活跃 ${stats.activeDaysCount} 天 · 累计 ${stats.totalChars} 字 · 已发布 ${stats.publishedCount} 篇",
                            "${stats.activeDaysCount} active days · ${stats.totalChars} chars · ${stats.publishedCount} published",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Close, wording("关闭", "Close"), tint = colors.onSurfaceVariant)
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 310.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                stats.badges.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { badge ->
                            BadgeTile(badge, Modifier.weight(1f))
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            Button(
                onClick = onCompose,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                Text(wording("继续写作，解锁下一枚徽章", "Write to unlock next badge"), Modifier.padding(start = 6.dp))
            }
        }
    }
}

@Composable
private fun BadgeTile(badge: WritingBadge, modifier: Modifier = Modifier) {
    val wording = language()
    val colors = MaterialTheme.colorScheme
    val accent = badgeAccentColor(badge.id)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = if (badge.unlocked) accent.copy(alpha = 0.09f) else colors.background,
        border = BorderStroke(
            0.5.dp,
            if (badge.unlocked) accent.copy(alpha = 0.25f) else colors.outlineVariant,
        ),
    ) {
        Column(
            Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BadgeMedalGraphic(badge.id, badge.unlocked, size = 40.dp)
                Text(
                    if (badge.unlocked) wording("已解锁", "Unlocked")
                    else if (wording.chinese) badge.progressTextZh else badge.progressTextEn,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (badge.unlocked) accent else colors.onSurfaceVariant,
                )
            }
            Text(
                if (wording.chinese) badge.titleZh else badge.titleEn,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (wording.chinese) badge.descZh else badge.descEn,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            LinearProgressIndicator(
                progress = { badge.progress },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                color = if (badge.unlocked) accent else colors.primary.copy(alpha = 0.55f),
                trackColor = colors.surfaceContainer,
            )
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
