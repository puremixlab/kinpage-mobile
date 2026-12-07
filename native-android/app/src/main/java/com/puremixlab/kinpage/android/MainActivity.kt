package com.puremixlab.kinpage.android

import android.content.Intent
import android.net.ConnectivityManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.util.UUID

class MainActivity : ComponentActivity() {
    private val model by viewModels<WorkspaceModel>()
    private var incomingLink by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        if (savedInstanceState == null) accept(intent)
        setContent {
            KinpageTheme {
                KinpageWorkspace(model, incomingLink) { incomingLink = null }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        accept(intent)
    }

    private fun accept(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) incomingLink = intent.dataString
    }
}

private enum class HomeTab(val outlinedIcon: ImageVector, val activeIcon: ImageVector) {
    Writing(Icons.Outlined.Edit, Icons.Filled.Edit),
    Reading(Icons.AutoMirrored.Outlined.List, Icons.AutoMirrored.Filled.List),
    Settings(Icons.Outlined.Settings, Icons.Filled.Settings),
}

@Composable
private fun WorkspaceDock(
    selected: HomeTab,
    writingAttention: Boolean,
    hasUnread: Boolean,
    onSelect: (HomeTab) -> Unit,
    onCompose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wording = language()
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.widthIn(max = 680.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .shadow(12.dp, CircleShape, clip = false),
                shape = CircleShape,
                color = colors.surfaceContainerLow.copy(alpha = 0.96f),
                border = BorderStroke(0.5.dp, colors.outlineVariant),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .selectableGroup(),
                ) {
                    HomeTab.entries.forEach { tab ->
                        val active = selected == tab
                        val tint by animateColorAsState(
                            if (active) colors.primary else colors.outline,
                            animationSpec = tween(150),
                            label = "dock tab tint",
                        )
                        val pillBg by animateColorAsState(
                            if (active) colors.primaryContainer.copy(alpha = 0.55f) else Color.Transparent,
                            animationSpec = tween(150),
                            label = "dock tab pill",
                        )
                        val label = when (tab) {
                            HomeTab.Writing -> wording("写作", "Writing")
                            HomeTab.Reading -> wording("阅读", "Reading")
                            HomeTab.Settings -> wording("设置", "Settings")
                        }
                        val showDot = when (tab) {
                            HomeTab.Writing -> writingAttention
                            HomeTab.Reading -> hasUnread
                            HomeTab.Settings -> false
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(pillBg)
                                .selectable(selected = active, role = Role.Tab, onClick = { onSelect(tab) })
                                .padding(vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Box(Modifier.size(width = 30.dp, height = 22.dp), contentAlignment = Alignment.Center) {
                                Icon(
                                    if (active) tab.activeIcon else tab.outlinedIcon,
                                    null,
                                    Modifier.size(21.dp),
                                    tint = tint,
                                )
                                if (showDot && !active) {
                                    Box(
                                        Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(end = 1.dp)
                                            .size(6.dp)
                                            .background(colors.primary, CircleShape),
                                    )
                                }
                            }
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                color = tint,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            val composeInteraction = remember { MutableInteractionSource() }
            Surface(
                modifier = Modifier
                    .size(58.dp)
                    .pressScale(composeInteraction, pressedScale = 0.90f)
                    .shadow(12.dp, CircleShape, clip = false)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = composeInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onCompose,
                    ),
                shape = CircleShape,
                color = colors.primary,
                contentColor = colors.onPrimary,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Add,
                        wording("新建草稿", "New draft"),
                        Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}

private enum class Page {
    Home, Desktops, Pair, Direct, Editor, Target, Tasks, Publication, Task, Subscriptions, AddFeed, Entry
}

private data class Destination(
    val page: Page,
    val draftId: String? = null,
    val task: RemoteSelection? = null,
    val article: EntryRef? = null,
)

private data class PageEntry(
    val destination: Destination,
    val id: String = UUID.randomUUID().toString(),
)

private data class VisiblePage(val entry: PageEntry, val tab: HomeTab, val depth: Int) {
    val key: String get() = if (entry.destination.page == Page.Home) "${entry.id}/${tab.name}" else entry.id
}

private val pageStackSaver = listSaver<List<PageEntry>, Any>(
    save = { stack ->
        stack.map { entry ->
            val destination = entry.destination
            Bundle().apply {
                putString("entry", entry.id)
                putString("page", destination.page.name)
                putString("draft", destination.draftId)
                destination.task?.let {
                    putString("task", it.taskId)
                    putString("identity", it.identity)
                    putString("desktop", it.desktopId)
                }
                destination.article?.let {
                    putString("article", it.id)
                    putString("source", it.subscriptionId)
                }
            }
        }
    },
    restore = { saved ->
        saved.mapNotNull { (it as? Bundle)?.pageEntry() }
            .takeIf { it.size == saved.size && it.firstOrNull()?.destination?.page == Page.Home }
    },
)

private fun Bundle.pageEntry(): PageEntry? {
    val id = getString("entry") ?: return null
    val page = Page.entries.find { it.name == getString("page") } ?: return null
    val draftId = getString("draft")
    val task = if (page == Page.Task) RemoteSelection(
        getString("identity") ?: return null, getString("desktop") ?: return null, getString("task") ?: return null,
    ) else null
    val article = if (page == Page.Entry) EntryRef(
        getString("source") ?: return null, getString("article") ?: return null,
    ) else null
    if (page in setOf(Page.Editor, Page.Target, Page.Publication) && draftId == null) return null
    return PageEntry(Destination(page, draftId, task, article), id)
}

@Composable
private fun KinpageWorkspace(model: WorkspaceModel, incomingLink: String?, consumedLink: () -> Unit) {
    val wording = language()
    val messages = remember { SnackbarHostState() }
    val pageState = rememberSaveableStateHolder()
    val focus = LocalFocusManager.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var tabName by rememberSaveable { mutableStateOf(HomeTab.Writing.name) }
    var stack by rememberSaveable(stateSaver = pageStackSaver) { mutableStateOf(listOf(PageEntry(Destination(Page.Home)))) }
    var externalOffer by remember { mutableStateOf<PairingOffer?>(null) }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }

    val tab = HomeTab.valueOf(tabName)
    val current = stack.last()
    val destination = current.destination
    val visiblePage = VisiblePage(current, tab, stack.size)
    fun currentPage() = VisiblePage(stack.last(), HomeTab.valueOf(tabName), stack.size)
    fun go(next: Destination, from: VisiblePage = currentPage(), replace: Boolean = false) {
        val active = currentPage()
        if (from.key != active.key || active.entry.destination == next) return
        focus.clearFocus()
        if (replace && stack.size > 1) {
            stack = stack.dropLast(1) + PageEntry(next)
            pageState.removeState(active.key)
        } else {
            stack = stack + PageEntry(next)
        }
    }
    fun back(from: VisiblePage = currentPage()) {
        val active = currentPage()
        if (stack.size <= 1 || from.key != active.key) return
        focus.clearFocus()
        stack = stack.dropLast(1)
        pageState.removeState(active.key)
    }

    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, context) {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (connectivity != null) connectivity.defaultNetworkChanges().collect(model::phoneNetworkChanged)
        }
    }
    LaunchedEffect(owner, destination.page, tab) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                model.refresh()
                val followsTask = destination.page in setOf(Page.Tasks, Page.Publication, Page.Task, Page.Target, Page.Desktops)
                delay(if (followsTask) 5_000 else 20_000)
            }
        }
    }
    LaunchedEffect(incomingLink, model.ready) {
        if (incomingLink != null && model.ready) {
            val validated = runCatching { pairingOffer(incomingLink) }.getOrNull()
            consumedLink()
            if (validated == null) messages.showSnackbar(wording.issue(Issue.PairLink))
            else {
                externalOffer = validated
                go(Destination(Page.Pair))
            }
        }
    }
    LaunchedEffect(current.id, model.ready) {
        if (model.ready) {
            when (destination.page) {
                Page.Editor, Page.Target -> destination.draftId?.let(model::openDraft)
                Page.Entry -> destination.article?.let(model::openEntry)
                else -> Unit
            }
        }
    }
    LaunchedEffect(model.actionIssue) {
        model.actionIssue?.let {
            messages.showSnackbar(wording.issue(it), withDismissAction = true)
            model.dismissIssue()
        }
    }

    val observedTarget = destination.task ?: if (destination.page == Page.Publication) {
        destination.draftId?.let(model::task)?.target
    } else null
    LaunchedEffect(observedTarget) { model.openTask(observedTarget) }
    BackHandler(stack.size > 1) { back() }

    val writingAttention = model.taskRows.any { row ->
        val status = row.task?.status
        row.local?.blocked != null || status == TaskStatus.failed ||
            (status != null && !status.finished) || (row.local != null && status == null)
    }
    val hasUnread = model.entries.any { !it.read }

    val showDock = destination.page == Page.Home && !sheetOpen
    val dockEase = CubicBezierEasing(0.32f, 0.86f, 0.28f, 1f)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(
                messages,
                Modifier
                    .imePadding()
                    .padding(horizontal = 14.dp, vertical = if (showDock) 82.dp else 10.dp),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = MaterialTheme.colorScheme.onSurface,
                    contentColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    actionColor = MaterialTheme.colorScheme.primaryContainer,
                )
            }
        },
    ) { insets ->
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.padding(insets).consumeWindowInsets(insets).fillMaxSize().imePadding()) {
                if (!model.ready) {
                    PageHeader(wording("写作台", "Writing desk"))
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            Modifier.size(28.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    return@Column
                }
                AnimatedContent(
                    targetState = visiblePage,
                    modifier = Modifier.fillMaxSize(),
                    contentKey = VisiblePage::key,
                    transitionSpec = {
                        val step = targetState.depth.compareTo(initialState.depth) * if (rtl) -1 else 1
                        val enter = fadeIn(tween(180))
                        val exit = fadeOut(tween(150))
                        if (step == 0) enter togetherWith exit
                        else (enter + slideInHorizontally(tween(240)) { it * step / 4 }) togetherWith
                            (exit + slideOutHorizontally(tween(220)) { -it * step / 8 })
                    },
                    label = "workspace destination",
                ) { frame ->
                    val change = frame.entry.destination
                    val outgoing = if (frame.key == visiblePage.key) Modifier
                        else Modifier.clearAndSetSemantics { hideFromAccessibility() }
                    pageState.SaveableStateProvider(frame.key) {
                        Column(Modifier.fillMaxSize().then(outgoing)) {
                            val goBack = { back(frame) }
                            fun open(next: Page, draft: String? = null) {
                                go(Destination(next, draftId = draft), frame)
                            }
                            when (change.page) {
                                Page.Home -> when (frame.tab) {
                                    HomeTab.Writing -> WritingHome(
                                        model = model,
                                        edit = { open(Page.Editor, it) },
                                        desktops = { open(Page.Desktops) },
                                        tasks = { open(Page.Tasks) },
                                        sheetOpen = sheetOpen,
                                        onSheetChange = { sheetOpen = it },
                                    )
                                    HomeTab.Reading -> ReadingHome(model, { open(Page.AddFeed) }, { open(Page.Subscriptions) }) {
                                        go(Destination(Page.Entry, article = it), frame)
                                    }
                                    HomeTab.Settings -> SettingsHome(model, { open(Page.Desktops) }, { open(Page.Subscriptions) })
                                }
                                Page.Desktops -> DesktopScreen(model, goBack, {
                                    if (currentPage().key == frame.key) {
                                        externalOffer = null
                                        open(Page.Pair)
                                    }
                                }, { open(Page.Direct) })
                                Page.Pair -> PairScreen(model, externalOffer, goBack)
                                Page.Direct -> DirectScreen(model, goBack)
                                Page.Editor -> change.draftId?.let { id ->
                                    DraftScreen(model, id, goBack, {
                                        if (model.activeDevice == null) open(Page.Desktops) else open(Page.Target, id)
                                    }, { open(Page.Publication, id) }, { open(Page.Editor, it) })
                                }
                                Page.Target -> change.draftId?.let { id ->
                                    TargetScreen(model, id, goBack, { open(Page.Desktops) }) {
                                        go(Destination(Page.Publication, draftId = id), frame, replace = true)
                                    }
                                }
                                Page.Tasks -> TasksScreen(model, goBack, { open(Page.Desktops) }) { item ->
                                    val local = item.local
                                    val task = item.target
                                    if (local != null) open(Page.Publication, local.draftId)
                                    else if (task != null) go(Destination(Page.Task, task = task), frame)
                                }
                                Page.Task, Page.Publication -> {
                                    val local = change.draftId?.let(model::task)
                                    val task = local?.target?.let(model::task) ?: local ?: change.task?.let(model::task)
                                    TaskScreen(model, task, goBack, { open(Page.Editor, it) })
                                }
                                Page.Subscriptions -> SubscriptionsScreen(model, goBack, { open(Page.AddFeed) })
                                Page.AddFeed -> AddFeedScreen(model, goBack)
                                Page.Entry -> EntryScreen(model, change.article?.subscriptionId, change.article?.id, goBack)
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showDock && model.ready,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(tween(340, easing = dockEase)) { it } + fadeIn(tween(220)),
                exit = slideOutVertically(tween(280, easing = dockEase)) { it } + fadeOut(tween(180)),
            ) {
                WorkspaceDock(
                    selected = tab,
                    writingAttention = writingAttention,
                    hasUnread = hasUnread,
                    onSelect = { selected ->
                        if (currentPage().entry.destination.page == Page.Home) {
                            sheetOpen = false
                            tabName = selected.name
                        }
                    },
                    onCompose = {
                        sheetOpen = false
                        tabName = HomeTab.Writing.name
                        model.createDraft { createdId ->
                            go(Destination(Page.Editor, draftId = createdId))
                        }
                    },
                )
            }
        }
    }
}
