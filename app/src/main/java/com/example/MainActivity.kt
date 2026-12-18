package com.example

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.MainUiEffect
import com.example.ui.MainViewModel
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SetupScreen
import com.example.ui.theme.SecondSpaceTheme
import com.example.work.ProfileRole
import kotlinx.serialization.Serializable

@Serializable
data object SetupRoute

@Serializable
data object DashboardRoute

@Serializable
data object SettingsRoute

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SecondSpaceTheme {
                SecondSpaceApp()
            }
        }
    }
}

@Composable
fun SecondSpaceApp(
    viewModel: MainViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    val notSupportedMsg = stringResource(R.string.setup_not_supported)
    val cancelledMsg = stringResource(R.string.setup_provision_cancelled)

    val provisionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        viewModel.onProvisioningResult(
            succeeded = result.resultCode == Activity.RESULT_OK,
            notSupportedMessage = notSupportedMsg,
            cancelledMessage = cancelledMsg,
        )
    }

    // Refresh installed apps & profile state whenever returning to foreground
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshProfileState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is MainUiEffect.ShowMessage -> {
                    snackbarHostState.showSnackbar(effect.message)
                }
            }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val hasWorkProfile = uiState.profileRole != ProfileRole.PERSONAL_NO_WORK_PROFILE

    // Keep navigation graph synchronized with whether a Work Profile exists
    LaunchedEffect(hasWorkProfile, uiState.isLoading) {
        if (uiState.isLoading) return@LaunchedEffect
        val onSetup = currentDestination?.hasRoute<SetupRoute>() == true
        if (hasWorkProfile && onSetup) {
            navController.navigate(DashboardRoute) {
                popUpTo<SetupRoute> { inclusive = true }
                launchSingleTop = true
            }
        } else if (!hasWorkProfile && !onSetup && currentDestination != null) {
            navController.navigate(SetupRoute) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    val startDestination: Any = if (hasWorkProfile) DashboardRoute else SetupRoute

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp && hasWorkProfile
        val showBottomBar = !useNavigationRail && hasWorkProfile

        val isDashboardSelected = currentDestination?.hasRoute<DashboardRoute>() == true
        val isSettingsSelected = currentDestination?.hasRoute<SettingsRoute>() == true

        val onNavigateToTab: (Any) -> Unit = { route ->
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = isDashboardSelected,
                            onClick = { onNavigateToTab(DashboardRoute) },
                            icon = {
                                Icon(
                                    imageVector = if (isDashboardSelected) Icons.Filled.Apps else Icons.Outlined.Apps,
                                    contentDescription = null,
                                )
                            },
                            label = { Text(stringResource(R.string.nav_dashboard)) },
                            modifier = Modifier.testTag("nav_dashboard_item"),
                        )
                        NavigationBarItem(
                            selected = isSettingsSelected,
                            onClick = { onNavigateToTab(SettingsRoute) },
                            icon = {
                                Icon(
                                    imageVector = if (isSettingsSelected) Icons.Filled.Security else Icons.Outlined.Security,
                                    contentDescription = null,
                                )
                            },
                            label = { Text(stringResource(R.string.nav_settings)) },
                            modifier = Modifier.testTag("nav_settings_item"),
                        )
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        NavigationRailItem(
                            selected = isDashboardSelected,
                            onClick = { onNavigateToTab(DashboardRoute) },
                            icon = {
                                Icon(
                                    imageVector = if (isDashboardSelected) Icons.Filled.Apps else Icons.Outlined.Apps,
                                    contentDescription = null,
                                )
                            },
                            label = { Text(stringResource(R.string.nav_dashboard)) },
                            modifier = Modifier.testTag("rail_dashboard_item"),
                        )
                        NavigationRailItem(
                            selected = isSettingsSelected,
                            onClick = { onNavigateToTab(SettingsRoute) },
                            icon = {
                                Icon(
                                    imageVector = if (isSettingsSelected) Icons.Filled.Security else Icons.Outlined.Security,
                                    contentDescription = null,
                                )
                            },
                            label = { Text(stringResource(R.string.nav_settings)) },
                            modifier = Modifier.testTag("rail_settings_item"),
                        )
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    enterTransition = { fadeIn() },
                    exitTransition = { fadeOut() },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = {
                        scaleOut(
                            targetScale = 0.92f,
                            transformOrigin = TransformOrigin(0.5f, 0.5f),
                        ) + fadeOut()
                    },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    composable<SetupRoute> {
                        SetupScreen(
                            uiState = uiState,
                            onCreateSecondSpace = {
                                val intent = viewModel.buildProvisionIntent()
                                provisionLauncher.launch(intent)
                            },
                            onOpenSecondSpaceApp = viewModel::onOpenSecondSpaceApp,
                            onRefreshStatus = viewModel::refreshProfileState,
                        )
                    }

                    composable<DashboardRoute> {
                        DashboardScreen(
                            uiState = uiState,
                            onSelectTab = viewModel::onSelectTab,
                            onSearchQueryChanged = viewModel::onSearchQueryChanged,
                            onRefresh = viewModel::refreshProfileState,
                            onOpenSecondSpaceApp = viewModel::onOpenSecondSpaceApp,
                            onCloneApp = viewModel::onCloneApp,
                            onOpenApp = viewModel::onOpenApp,
                            onToggleFreezeApp = viewModel::onToggleFreezeApp,
                            onUninstallApp = viewModel::onUninstallApp,
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            uiState = uiState,
                            onToggleCopyPaste = viewModel::onToggleCopyPasteRestriction,
                            onToggleCallerId = viewModel::onToggleCallerIdRestriction,
                            onToggleQuietMode = viewModel::onToggleQuietMode,
                            onOpenSecondSpaceApp = viewModel::onOpenSecondSpaceApp,
                            onRequestDestroySpace = viewModel::onRequestDestroySpace,
                            onDismissDestroyDialog = viewModel::onDismissDestroyDialog,
                            onConfirmDestroySpace = viewModel::onConfirmDestroySpace,
                        )
                    }
                }
            }
        }
    }
}
