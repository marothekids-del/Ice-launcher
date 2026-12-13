package com.example.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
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
import com.example.ui.theme.IceOutlineSubtle
import com.example.ui.theme.IceTextMuted
import com.example.ui.theme.IceVoid
import com.example.ui.viewmodel.IceLauncherViewModel

const val ROUTE_HOME = "home"
const val ROUTE_LIBRARY = "library"
const val ROUTE_MODS = "mods"
const val ROUTE_CONTROLS = "controls"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_ACCOUNTS_SKINS = "accounts_skins"
const val ROUTE_WORLDS_SERVERS = "worlds_servers"
const val ROUTE_FILE_MANAGER = "file_manager"
const val ROUTE_DIAGNOSTICS = "diagnostics"

private data class PrimaryNavItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val primaryNavItems = listOf(
    PrimaryNavItem(ROUTE_HOME, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    PrimaryNavItem(ROUTE_LIBRARY, R.string.nav_library, Icons.Rounded.LibraryBooks, Icons.Outlined.LibraryBooks, "nav_library"),
    PrimaryNavItem(ROUTE_MODS, R.string.nav_mods, Icons.Rounded.Extension, Icons.Outlined.Extension, "nav_mods"),
    PrimaryNavItem(ROUTE_CONTROLS, R.string.nav_controls, Icons.Rounded.Gamepad, Icons.Outlined.Gamepad, "nav_controls"),
    PrimaryNavItem(ROUTE_SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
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
                    iceCore = IceCoreEngine(context),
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
    val primaryRoutes = remember { primaryNavItems.map { it.route }.toSet() }
    val showPrimaryChrome = currentRoute in primaryRoutes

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

    fun navigatePrimary(route: String) {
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
        val isWideScreen = maxWidth >= 600.dp

        Scaffold(
            containerColor = IceVoid,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showPrimaryChrome && !isWideScreen) {
                    Column {
                        HorizontalDivider(thickness = 1.dp, color = IceOutlineSubtle)
                        NavigationBar(
                            containerColor = IceBackground,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            primaryNavItems.forEach { item ->
                                val selected = currentRoute == item.route
                                val label = stringResource(item.labelRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigatePrimary(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = IceCyan,
                                        selectedTextColor = IceCyan,
                                        indicatorColor = IceDeepBlue,
                                        unselectedIconColor = IceTextMuted,
                                        unselectedTextColor = IceTextMuted
                                    ),
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showPrimaryChrome && isWideScreen) {
                    NavigationRail(
                        containerColor = IceBackground,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        primaryNavItems.forEach { item ->
                            val selected = currentRoute == item.route
                            val label = stringResource(item.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigatePrimary(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = IceCyan,
                                    selectedTextColor = IceCyan,
                                    indicatorColor = IceDeepBlue,
                                    unselectedIconColor = IceTextMuted,
                                    unselectedTextColor = IceTextMuted
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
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
                                onOpenLibrary = { navigatePrimary(ROUTE_LIBRARY) },
                                onOpenMods = { navigatePrimary(ROUTE_MODS) },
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
                            ModsScreen(viewModel = viewModel)
                        }
                        composable(ROUTE_CONTROLS) {
                            ControlsScreen(viewModel = viewModel)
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
