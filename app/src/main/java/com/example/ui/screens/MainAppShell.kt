package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.model.AppRole
import com.example.data.model.NavMenu
import com.example.ui.components.BaristamaScrollableTabs
import com.example.ui.components.BaristamaWordmark
import com.example.ui.components.PillTabItem
import com.example.ui.components.RoleBadgePill
import com.example.ui.theme.ScoutRed
import com.example.ui.theme.ScoutRedContainer
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.util.ApkInstallLaunchResult
import com.example.util.ApkUpdateUtils
import com.example.util.NetworkStatusBanner
import com.example.util.rememberNetworkStatus
import kotlinx.coroutines.launch
import java.io.File

fun navIconFor(menu: NavMenu): ImageVector = when (menu) {
    NavMenu.DASHBOARD -> Icons.Rounded.Dashboard
    NavMenu.MEMBERS -> Icons.Rounded.Groups
    NavMenu.ATTENDANCE -> Icons.Rounded.FactCheck
    NavMenu.SCAN_ATTENDANCE -> Icons.Rounded.QrCodeScanner
    NavMenu.ANALYTICS -> Icons.Rounded.Assessment
    NavMenu.LEARNING -> Icons.AutoMirrored.Rounded.MenuBook
    NavMenu.QUIZ -> Icons.Rounded.Quiz
    NavMenu.AGENDA -> Icons.Rounded.CalendarMonth
    NavMenu.ASSESSMENT -> Icons.Rounded.Badge
    NavMenu.ACHIEVEMENTS -> Icons.Rounded.EmojiEvents
    NavMenu.ADMINISTRATION -> Icons.Rounded.FolderShared
    NavMenu.INVENTORY -> Icons.Rounded.Inventory2
    NavMenu.GALLERY -> Icons.Rounded.PhotoLibrary
    NavMenu.PROFILE -> Icons.Rounded.AccountCircle
    NavMenu.SETTINGS -> Icons.Rounded.Settings
    NavMenu.ABOUT -> Icons.Rounded.Info
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppShell(
    viewModel: BaristamaViewModel,
    onSignOut: () -> Unit,
    onLockForMemberLogin: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val activePortalName by viewModel.activePortalName.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val appConfig by viewModel.appConfigState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val apkTransferProgress by viewModel.apkTransferProgress.collectAsStateWithLifecycle()
    val apkTransferLabel by viewModel.apkTransferLabel.collectAsStateWithLifecycle()
    var pendingInstallFile by remember { mutableStateOf<File?>(null) }
    var showUnknownSourcesDialog by remember { mutableStateOf(false) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val (networkStatus, refreshNetwork) = rememberNetworkStatus()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, viewModel) {
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            viewModel.setSessionForegroundActive(true)
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME ->
                    viewModel.setSessionForegroundActive(true)
                Lifecycle.Event.ON_STOP ->
                    viewModel.setSessionForegroundActive(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setSessionForegroundActive(false)
        }
    }

    var currentMenu by rememberSaveable { mutableStateOf(NavMenu.DASHBOARD) }
    var showPreviewRoleDialog by rememberSaveable { mutableStateOf(false) }
    var dismissedUpdateKey by rememberSaveable { mutableStateOf("") }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val pullToRefreshState = rememberPullToRefreshState()

    LaunchedEffect(feedbackMessage) {
        val msg = feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    BackHandler(enabled = drawerState.isOpen || currentMenu != NavMenu.DASHBOARD) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            currentMenu = NavMenu.DASHBOARD
        }
    }

    // Strict RBAC: Anggota (Siswa) ONLY sees enabled student features + Scan Presensi + Profil Saya.
    // Admin & Pembina do not scan member QRs for check-in; Pembina cannot access Administration.
    val visibleMenus = remember(activeRole, appConfig) {
        when (activeRole) {
            AppRole.ADMIN -> NavMenu.entries.filter {
                it != NavMenu.SCAN_ATTENDANCE && it != NavMenu.PROFILE
            }
            AppRole.PEMBINA -> NavMenu.entries.filter {
                it != NavMenu.ADMINISTRATION && it != NavMenu.SCAN_ATTENDANCE && it != NavMenu.PROFILE
            }
            AppRole.ANGGOTA -> buildList {
                add(NavMenu.DASHBOARD)
                add(NavMenu.SCAN_ATTENDANCE)
                if (appConfig.studentAllowLearning) add(NavMenu.LEARNING)
                if (appConfig.studentAllowQuiz) add(NavMenu.QUIZ)
                if (appConfig.studentAllowAgenda) add(NavMenu.AGENDA)
                if (appConfig.studentAllowAssessment) add(NavMenu.ASSESSMENT)
                if (appConfig.studentAllowAchievements) add(NavMenu.ACHIEVEMENTS)
                if (appConfig.studentAllowGallery) add(NavMenu.GALLERY)
                add(NavMenu.PROFILE)
                add(NavMenu.SETTINGS)
                add(NavMenu.ABOUT)
            }
        }
    }

    LaunchedEffect(visibleMenus) {
        if (currentMenu !in visibleMenus) {
            currentMenu = NavMenu.DASHBOARD
        }
    }

    val bottomTabs = remember(visibleMenus, activeRole) {
        if (activeRole == AppRole.ANGGOTA) {
            val studentPreferred = listOf(
                NavMenu.DASHBOARD,
                NavMenu.SCAN_ATTENDANCE,
                NavMenu.LEARNING,
                NavMenu.AGENDA,
                NavMenu.PROFILE
            ).filter { it in visibleMenus }
            studentPreferred.take(5)
        } else {
            listOf(
                NavMenu.DASHBOARD,
                NavMenu.MEMBERS,
                NavMenu.ATTENDANCE,
                NavMenu.ANALYTICS,
                NavMenu.AGENDA
            )
        }
    }

    val topPillTabs = remember(visibleMenus) {
        visibleMenus.map { menu ->
            PillTabItem(
                label = menu.shortLabel,
                icon = navIconFor(menu),
                testTag = "top_tab_${menu.route}"
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 720.dp

        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(
                    drawerContainerColor = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 12.dp)
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            BaristamaWordmark(showTagline = true)
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activePortalName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = appConfig.schoolName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                RoleBadgePill(activeRole)
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        visibleMenus.forEach { menu ->
                            NavigationDrawerItem(
                                label = { Text(menu.title) },
                                selected = currentMenu == menu,
                                onClick = {
                                    currentMenu = menu
                                    scope.launch { drawerState.close() }
                                },
                                icon = {
                                    Icon(navIconFor(menu), contentDescription = menu.title)
                                },
                                colors = NavigationDrawerItemDefaults.colors(
                                    selectedContainerColor = primaryContainer,
                                    selectedIconColor = primaryColor,
                                    selectedTextColor = primaryColor
                                ),
                                modifier = Modifier
                                    .padding(horizontal = 12.dp, vertical = 2.dp)
                                    .testTag("drawer_nav_${menu.route}")
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        if (!viewModel.isMemberPinSession && viewModel.hasFirebaseHostSession) {
                            NavigationDrawerItem(
                                label = { Text("Kunci ke Login Anggota") },
                                selected = false,
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    onLockForMemberLogin()
                                },
                                icon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                            )
                        }
                        NavigationDrawerItem(
                            label = { Text("Keluar") },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                onSignOut()
                            },
                            icon = { Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = ScoutRed) },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        header = {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Rounded.Menu, contentDescription = "Buka semua menu")
                            }
                        }
                    ) {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            visibleMenus.forEach { menu ->
                                NavigationRailItem(
                                    selected = currentMenu == menu,
                                    onClick = { currentMenu = menu },
                                    icon = { Icon(navIconFor(menu), contentDescription = menu.title) },
                                    label = { Text(menu.shortLabel, maxLines = 1) }
                                )
                            }
                        }
                    }
                }

                Scaffold(
                    modifier = Modifier.weight(1f),
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        Column(modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerLowest)) {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                                    navigationIconContentColor = primaryColor,
                                    actionIconContentColor = primaryColor
                                ),
                                navigationIcon = {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.testTag("open_drawer_button")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(primaryContainer.copy(alpha = 0.72f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Menu,
                                                contentDescription = "Menu Navigasi",
                                                tint = primaryColor,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                },
                                title = {
                                    Column {
                                        Text(
                                            text = currentMenu.title,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${appConfig.appName} • Gudep ${appConfig.gudepNumber}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = primaryColor
                                        )
                                    }
                                },
                                actions = {
                                    if (!viewModel.isMemberPinSession && viewModel.hasFirebaseHostSession) {
                                        IconButton(
                                            onClick = onLockForMemberLogin,
                                            modifier = Modifier.testTag("lock_member_login_button")
                                        ) {
                                            Icon(
                                                Icons.Rounded.Lock,
                                                contentDescription = "Mode Login Anggota",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            color = primaryContainer.copy(alpha = 0.85f),
                                            shape = RoundedCornerShape(999.dp),
                                            border = BorderStroke(0.75.dp, primaryColor.copy(alpha = 0.25f)),
                                            modifier = Modifier
                                                .padding(end = 10.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable { showPreviewRoleDialog = true }
                                                .testTag("role_switcher_chip")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = activeRole.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = primaryColor
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Icon(
                                                    Icons.Rounded.SwapHoriz,
                                                    contentDescription = "Pratinjau Tampilan",
                                                    tint = primaryColor,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        Surface(
                                            color = primaryContainer.copy(alpha = 0.85f),
                                            shape = RoundedCornerShape(999.dp),
                                            border = BorderStroke(0.75.dp, primaryColor.copy(alpha = 0.25f)),
                                            modifier = Modifier.padding(end = 4.dp)
                                        ) {
                                            Text(
                                                text = activeRole.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = primaryColor,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                        IconButton(onClick = onSignOut) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.Logout,
                                                contentDescription = "Keluar",
                                                tint = ScoutRed
                                            )
                                        }
                                    }
                                }
                            )

                            // Precision top module pill tab strip for 1-tap navigation across all permitted modules
                            if (!isWideScreen) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    BaristamaScrollableTabs(
                                        tabs = topPillTabs,
                                        selectedIndex = visibleMenus.indexOf(currentMenu).coerceAtLeast(0),
                                        onSelect = { idx ->
                                            visibleMenus.getOrNull(idx)?.let { currentMenu = it }
                                        },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                )
                            }
                        }
                    },
                    bottomBar = {
                        if (!isWideScreen) {
                            Column {
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                )
                                NavigationBar(
                                    windowInsets = WindowInsets.navigationBars,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    tonalElevation = 0.dp
                                ) {
                                    bottomTabs.forEach { tab ->
                                        NavigationBarItem(
                                            selected = currentMenu == tab,
                                            onClick = { currentMenu = tab },
                                            icon = { Icon(navIconFor(tab), contentDescription = tab.title) },
                                            label = { Text(tab.shortLabel, maxLines = 1) },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = primaryColor,
                                                selectedTextColor = primaryColor,
                                                indicatorColor = primaryContainer
                                            ),
                                            modifier = Modifier.testTag("bottom_nav_${tab.route}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(innerPadding)
                    ) {
                        NetworkStatusBanner(
                            status = networkStatus,
                            onRefresh = refreshNetwork,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                        PullToRefreshBox(
                            isRefreshing = isRefreshing,
                            onRefresh = { viewModel.refreshPageData(refreshNetwork) },
                            state = pullToRefreshState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            AnimatedContent(
                                targetState = currentMenu,
                                transitionSpec = {
                                    val forward = targetState.ordinal >= initialState.ordinal
                                    val slideSpec = spring<androidx.compose.ui.unit.IntOffset>(
                                        dampingRatio = 0.88f,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                    (fadeIn(animationSpec = tween(520, easing = FastOutSlowInEasing)) +
                                        scaleIn(initialScale = 0.98f, animationSpec = tween(520, easing = FastOutSlowInEasing)) +
                                        slideInHorizontally(animationSpec = slideSpec) { width ->
                                            if (forward) width / 5 else -width / 5
                                        }).togetherWith(
                                        fadeOut(animationSpec = tween(240, easing = FastOutSlowInEasing)) +
                                            scaleOut(targetScale = 0.99f, animationSpec = tween(240)) +
                                            slideOutHorizontally(animationSpec = tween(240)) { width ->
                                                if (forward) -width / 6 else width / 6
                                            }
                                    )
                                },
                                label = "menu_transition"
                            ) { menu ->
                                when (menu) {
                                    NavMenu.DASHBOARD -> DashboardScreen(
                                        viewModel = viewModel,
                                        onNavigate = { target ->
                                            if (target in visibleMenus) currentMenu = target
                                        }
                                    )
                                    NavMenu.MEMBERS -> MembersScreen(viewModel = viewModel)
                                    NavMenu.ATTENDANCE -> AttendanceScreen(viewModel = viewModel)
                                    NavMenu.SCAN_ATTENDANCE -> StudentScanAttendanceScreen(viewModel = viewModel)
                                    NavMenu.ANALYTICS -> AnalyticsScreen(viewModel = viewModel)
                                    NavMenu.LEARNING -> LearningCenterScreen(
                                        viewModel = viewModel,
                                        onOpenQuiz = { currentMenu = NavMenu.QUIZ }
                                    )
                                    NavMenu.QUIZ -> QuizScreen(viewModel = viewModel)
                                    NavMenu.AGENDA -> AgendaScreen(viewModel = viewModel)
                                    NavMenu.ASSESSMENT -> AssessmentScreen(viewModel = viewModel)
                                    NavMenu.ACHIEVEMENTS -> AchievementsScreen(viewModel = viewModel)
                                    NavMenu.ADMINISTRATION -> AdministrationScreen(viewModel = viewModel)
                                    NavMenu.INVENTORY -> InventoryScreen(viewModel = viewModel)
                                    NavMenu.GALLERY -> GalleryScreen(viewModel = viewModel)
                                    NavMenu.PROFILE -> StudentProfileScreen(
                                        viewModel = viewModel,
                                        onSignOut = onSignOut
                                    )
                                    NavMenu.SETTINGS -> SettingsScreen(
                                        viewModel = viewModel,
                                        onLockForMemberLogin = onLockForMemberLogin,
                                        onSignOut = onSignOut
                                    )
                                    NavMenu.ABOUT -> AboutAppScreen(viewModel = viewModel)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val isStudentSession = activeRole == AppRole.ANGGOTA || viewModel.isMemberPinSession
    val updateAvailableForStudent = isStudentSession &&
        appConfig.isNewerThan(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
    val currentUpdateKey = "${appConfig.latestAppVersionCode}|${appConfig.latestAppVersionName}|${appConfig.appApkUpdateId}|${appConfig.normalizedUpdateUrl}"

    if (updateAvailableForStudent && dismissedUpdateKey != currentUpdateKey) {
        val latestVersionLabel = appConfig.latestAppVersionName.trim()
            .ifBlank { "v${appConfig.latestAppVersionCode}" }
        AlertDialog(
            onDismissRequest = {
                if (apkTransferProgress == null) {
                    dismissedUpdateKey = currentUpdateKey
                }
            },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = "Pembaruan Aplikasi",
                    tint = primaryColor,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = "Pembaruan Aplikasi Tersedia",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Silahkan update aplikasi ke versi terbaru",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = buildString {
                            append("Versi terbaru Admin: $latestVersionLabel • Versi terpasang: ${BuildConfig.VERSION_NAME}. ")
                            if (appConfig.hasDirectApk) {
                                append("Ketuk Update untuk langsung mengunduh & memasang APK (${ApkUpdateUtils.formatFileSize(appConfig.appApkFileSizeBytes)}).")
                            } else {
                                append("Ketuk Update untuk mengunduh versi terbaru.")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (apkTransferProgress != null) {
                        val (done, total) = apkTransferProgress!!
                        val frac = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = apkTransferLabel ?: "Mengunduh APK ($done/$total)...",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryColor
                            )
                            LinearProgressIndicator(
                                progress = { frac },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (appConfig.hasDirectApk) {
                            viewModel.downloadAndPrepareUpdateApk(context, appConfig) { apkFile ->
                                when (val res = ApkUpdateUtils.installApkFile(context, apkFile)) {
                                    ApkInstallLaunchResult.Launched -> {
                                        dismissedUpdateKey = currentUpdateKey
                                    }
                                    ApkInstallLaunchResult.NeedsUnknownSourcesPermission -> {
                                        dismissedUpdateKey = currentUpdateKey
                                        pendingInstallFile = apkFile
                                        showUnknownSourcesDialog = true
                                    }
                                    is ApkInstallLaunchResult.Failed -> {
                                        viewModel.showMessage(res.message)
                                    }
                                }
                            }
                        } else {
                            dismissedUpdateKey = currentUpdateKey
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(appConfig.normalizedUpdateUrl)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }.onFailure { err ->
                                viewModel.showMessage("Tidak dapat membuka link update: ${err.localizedMessage}")
                            }
                        }
                    },
                    enabled = apkTransferProgress == null,
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                    modifier = Modifier.testTag("student_update_now_button")
                ) {
                    Text("Update")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (appConfig.hasDirectApk && appConfig.hasValidUpdateUrl && apkTransferProgress == null) {
                        TextButton(
                            onClick = {
                                dismissedUpdateKey = currentUpdateKey
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(appConfig.normalizedUpdateUrl)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(intent)
                                }.onFailure { err ->
                                    viewModel.showMessage("Tidak dapat membuka link update: ${err.localizedMessage}")
                                }
                            }
                        ) {
                            Text("Link")
                        }
                    }
                    TextButton(
                        onClick = {
                            if (apkTransferProgress != null) {
                                viewModel.cancelApkTransfer()
                            } else {
                                dismissedUpdateKey = currentUpdateKey
                            }
                        },
                        modifier = Modifier.testTag("student_update_later_button")
                    ) {
                        Text(if (apkTransferProgress != null) "Batalkan" else "Nanti")
                    }
                }
            }
        )
    }

    if (showUnknownSourcesDialog) {
        AlertDialog(
            onDismissRequest = { showUnknownSourcesDialog = false },
            title = { Text("Izinkan Pemasangan Aplikasi") },
            text = {
                Text(
                    "Aktifkan izin 'Pasang aplikasi tidak dikenal' untuk Baristama di Pengaturan agar file pembaruan bisa dipasang langsung."
                )
            },
            confirmButton = {
                Button(onClick = { ApkUpdateUtils.openUnknownSourcesSettings(context) }) {
                    Text("Buka Pengaturan")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showUnknownSourcesDialog = false }) { Text("Tutup") }
                    pendingInstallFile?.let { file ->
                        TextButton(
                            onClick = {
                                when (val retry = ApkUpdateUtils.installApkFile(context, file)) {
                                    ApkInstallLaunchResult.Launched -> showUnknownSourcesDialog = false
                                    ApkInstallLaunchResult.NeedsUnknownSourcesPermission -> {
                                        viewModel.showMessage("Aktifkan izin pemasangan terlebih dahulu di Pengaturan.")
                                    }
                                    is ApkInstallLaunchResult.Failed -> {
                                        showUnknownSourcesDialog = false
                                        viewModel.showMessage(retry.message)
                                    }
                                }
                            }
                        ) {
                            Text("Pasang Sekarang")
                        }
                    }
                }
            }
        )
    }

    if (showPreviewRoleDialog && !viewModel.isMemberPinSession) {
        AlertDialog(
            onDismissRequest = { showPreviewRoleDialog = false },
            title = { Text("Pratinjau Tampilan Peran") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Sebagai Admin, Anda dapat melihat tampilan sesuai peran di Gudep 22.119–22.120:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    AppRole.entries.forEach { role ->
                        Surface(
                            color = if (activeRole == role) ScoutRedContainer else MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.previewRoleAsAdmin(role)
                                    showPreviewRoleDialog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(role.badgeTitle, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = when (role) {
                                            AppRole.ADMIN -> "Kelola semua data, akun, absensi, nilai & rekap"
                                            AppRole.PEMBINA -> "Kelola anggota, absensi, materi, agenda & nilai"
                                            AppRole.ANGGOTA -> "Pratinjau menu siswa (Belajar, Kuis, Agenda, Prestasi)"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                RoleBadgePill(role)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPreviewRoleDialog = false }) {
                    Text("Tutup")
                }
            }
        )
    }
}
