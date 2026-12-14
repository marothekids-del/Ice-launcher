package com.example.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.ai.IceAiRepository
import com.example.core.local.IceLocalRepository
import com.example.core.local.LauncherAccount
import com.example.core.security.EncryptedTokenStore
import com.example.features.accounts.MicrosoftAuthManager
import com.example.features.files.InstanceFileManager
import com.example.features.packs.ContentPackManager
import com.example.features.servers.ServerPinger
import com.example.features.skins.SkinStorageManager
import com.example.features.worlds.WorldManager
import com.example.icecore.IceCoreEngine
import com.example.icecore.ModrinthProjectType
import com.example.ui.auth.AuthScreen
import com.example.ui.screens.AccountsAndCosmeticsScreen
import com.example.ui.screens.ControlsScreen
import com.example.ui.screens.DiagnosticsAndPerformanceScreen
import com.example.ui.screens.FileManagerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ModsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WorldsAndServersScreen
import com.example.ui.theme.IceBackground
import com.example.ui.theme.IceCyan
import com.example.ui.theme.IceDeepBlue
import com.example.ui.theme.IceGlacier
import com.example.ui.theme.IceOnAccent
import com.example.ui.theme.IceOutlineSubtle
import com.example.ui.theme.IceSurfaceElevated
import com.example.ui.theme.IceTextMuted
import com.example.ui.theme.IceTextPrimary
import com.example.ui.theme.IceTextSecondary
import com.example.ui.theme.IceVoid
import com.example.ui.viewmodel.IceLauncherViewModel

const val ROUTE_HOME = "home"
const val ROUTE_LIBRARY = "library"
const val ROUTE_MODS = "mods"
const val ROUTE_MODS_RESOURCE = "mods_resource"
const val ROUTE_MODS_SHADER = "mods_shader"
const val ROUTE_CONTROLS = "controls"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_ACCOUNTS_SKINS = "accounts_skins"
const val ROUTE_WORLDS_SERVERS = "worlds_servers"
const val ROUTE_FILE_MANAGER = "file_manager"
const val ROUTE_DIAGNOSTICS = "diagnostics"

private data class SidebarNavItem(
    val route: String,
    val label: String,
    val compactLabel: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val sidebarNavItems = listOf(
    SidebarNavItem(ROUTE_HOME, "Play", "Play", Icons.Rounded.PlayArrow, Icons.Outlined.PlayArrow, "nav_home"),
    SidebarNavItem(ROUTE_MODS, "Mods", "Mods", Icons.Rounded.GridView, Icons.Outlined.GridView, "nav_mods"),
    SidebarNavItem(ROUTE_MODS_RESOURCE, "Resource Pack", "Packs", Icons.Rounded.Layers, Icons.Outlined.Layers, "nav_resource_packs"),
    SidebarNavItem(ROUTE_MODS_SHADER, "Shaders", "Shader", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_shaders"),
    SidebarNavItem(ROUTE_LIBRARY, "Installed", "Library", Icons.Rounded.Folder, Icons.Outlined.Folder, "nav_library"),
    SidebarNavItem(ROUTE_CONTROLS, "Controls", "HUD", Icons.Rounded.Gamepad, Icons.Outlined.Gamepad, "nav_controls"),
    SidebarNavItem(ROUTE_SETTINGS, "Settings", "Config", Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_settings"),
    SidebarNavItem(ROUTE_ACCOUNTS_SKINS, "Skins", "Skins", Icons.Rounded.Face, Icons.Outlined.Face, "nav_skins")
)

@Composable
fun AppNavigation() {
    val context = LocalContext.current.applicationContext
    val viewModel: IceLauncherViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                IceLauncherViewModel(
                    repository = IceLocalRepository(context),
                    aiRepository = IceAiRepository(),
                    iceCore = com.example.icecore.IceCoreSessionHost.getEngine(context),
                    msAuth = MicrosoftAuthManager(EncryptedTokenStore(context)),
                    serverPinger = ServerPinger(),
                    worldManager = WorldManager(context),
                    fileManager = InstanceFileManager(context),
                    packManager = ContentPackManager(context),
                    skinStorage = SkinStorageManager(context)
                )
            }
        }
    )

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && com.example.ui.theme.IceThemeState.acquireWakeLock) {
            com.example.core.service.IceWakeLockService.start(context)
        }
    }

    LaunchedEffect(com.example.ui.theme.IceThemeState.acquireWakeLock) {
        if (com.example.ui.theme.IceThemeState.acquireWakeLock) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                com.example.core.service.IceWakeLockService.start(context)
            }
        }
    }

    val activeAccount by viewModel.activeAccount.collectAsStateWithLifecycle()

    AnimatedContent(targetState = activeAccount != null, label = "auth_gate") { signedIn ->
        if (!signedIn) {
            AuthScreen(viewModel = viewModel)
        } else {
            MainLauncherShell(
                viewModel = viewModel,
                activeAccount = activeAccount!!
            )
        }
    }
}

@Composable
private fun MainLauncherShell(
    viewModel: IceLauncherViewModel,
    activeAccount: LauncherAccount
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_HOME

    // Full-screen Controls Studio hides the sidebar so touch grid fills 100% of screen width like the reference
    val shellRoutes = remember {
        setOf(
            ROUTE_HOME,
            ROUTE_MODS,
            ROUTE_MODS_RESOURCE,
            ROUTE_MODS_SHADER,
            ROUTE_LIBRARY,
            ROUTE_SETTINGS
        )
    }
    val showSidebar = currentRoute in shellRoutes

    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingDiagnosticLogs by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    fun navigateSidebar(route: String) {
        if (route == ROUTE_ACCOUNTS_SKINS) {
            navController.navigate(ROUTE_ACCOUNTS_SKINS) { launchSingleTop = true }
            return
        }
        if (route == ROUTE_CONTROLS) {
            navController.navigate(ROUTE_CONTROLS) { launchSingleTop = true }
            return
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(IceVoid)
    ) {
        val wideSidebar = maxWidth >= 520.dp

        Scaffold(
            containerColor = IceVoid,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showSidebar) {
                    IceLeftSidebar(
                        items = sidebarNavItems,
                        currentRoute = currentRoute,
                        wide = wideSidebar,
                        onSelect = { navigateSidebar(it) }
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(IceOutlineSubtle)
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_HOME
                    ) {
                        composable(ROUTE_HOME) {
                            HomeScreen(
                                viewModel = viewModel,
                                activeAccount = activeAccount,
                                onOpenLibrary = { navigateSidebar(ROUTE_LIBRARY) },
                                onOpenMods = { navigateSidebar(ROUTE_MODS) },
                                onOpenSettings = { navigateSidebar(ROUTE_SETTINGS) },
                                onOpenAccountsAndSkins = { navController.navigate(ROUTE_ACCOUNTS_SKINS) },
                                onOpenWorldsAndServers = { navController.navigate(ROUTE_WORLDS_SERVERS) },
                                onOpenFileManager = { navController.navigate(ROUTE_FILE_MANAGER) },
                                onOpenDiagnostics = { logs ->
                                    pendingDiagnosticLogs = logs
                                    navController.navigate(ROUTE_DIAGNOSTICS)
                                }
                            )
                        }
                        composable(ROUTE_LIBRARY) {
                            LibraryScreen(viewModel = viewModel)
                        }
                        composable(ROUTE_MODS) {
                            ModsScreen(
                                viewModel = viewModel,
                                initialProjectType = ModrinthProjectType.MOD
                            )
                        }
                        composable(ROUTE_MODS_RESOURCE) {
                            ModsScreen(
                                viewModel = viewModel,
                                initialProjectType = ModrinthProjectType.RESOURCE_PACK
                            )
                        }
                        composable(ROUTE_MODS_SHADER) {
                            ModsScreen(
                                viewModel = viewModel,
                                initialProjectType = ModrinthProjectType.SHADER
                            )
                        }
                        composable(ROUTE_CONTROLS) {
                            ControlsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(ROUTE_SETTINGS) {
                            SettingsScreen(
                                viewModel = viewModel,
                                onOpenAccountsAndSkins = { navController.navigate(ROUTE_ACCOUNTS_SKINS) },
                                onOpenDiagnostics = { navController.navigate(ROUTE_DIAGNOSTICS) }
                            )
                        }
                        composable(ROUTE_ACCOUNTS_SKINS) {
                            AccountsAndCosmeticsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(ROUTE_WORLDS_SERVERS) {
                            WorldsAndServersScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(ROUTE_FILE_MANAGER) {
                            FileManagerScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(ROUTE_DIAGNOSTICS) {
                            DiagnosticsAndPerformanceScreen(
                                viewModel = viewModel,
                                initialLogs = pendingDiagnosticLogs,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IceLeftSidebar(
    items: List<SidebarNavItem>,
    currentRoute: String,
    wide: Boolean,
    onSelect: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .width(if (wide) 182.dp else 72.dp)
            .fillMaxHeight()
            .background(IceBackground)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = if (wide) 10.dp else 6.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Brand Logo Header matching Horizon top-left badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (wide) 6.dp else 0.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (wide) Arrangement.Start else Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Brush.linearGradient(listOf(IceCyan, IceGlacier))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "I",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = IceOnAccent
                )
            }
            if (wide) {
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "ICE Launcher",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = IceTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Android 1.0",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = IceTextMuted,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        items.forEach { item ->
            val selected = currentRoute == item.route
            val pillShape = RoundedCornerShape(if (wide) 22.dp else 14.dp)
            val activeBrush = Brush.horizontalGradient(
                listOf(
                    IceDeepBlue,
                    IceSurfaceElevated
                )
            )

            if (wide) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(pillShape)
                        .then(
                            if (selected) {
                                Modifier
                                    .background(activeBrush)
                                    .border(1.dp, IceCyan.copy(alpha = 0.4f), pillShape)
                            } else {
                                Modifier
                            }
                        )
                        .clickable { onSelect(item.route) }
                        .padding(horizontal = 12.dp)
                        .testTag(item.testTag),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.label,
                            tint = if (selected) IceTextPrimary else IceTextSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 13.sp
                            ),
                            color = if (selected) IceTextPrimary else IceTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Surface(
                    onClick = { onSelect(item.route) },
                    color = if (selected) IceDeepBlue else Color.Transparent,
                    shape = pillShape,
                    border = if (selected) BorderStroke(1.dp, IceCyan.copy(alpha = 0.45f)) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag(item.testTag)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.label,
                            tint = if (selected) IceTextPrimary else IceTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.compactLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (selected) IceTextPrimary else IceTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
