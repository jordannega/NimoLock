package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.AppTab
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.components.ArmLockSheet
import com.example.ui.components.ExtendLockSheet
import com.example.ui.components.StatusPill
import com.example.ui.screens.AppsScreen
import com.example.ui.screens.ArmorScreen
import com.example.ui.screens.LogScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.IronlockTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            IronlockTheme(darkTheme = state.darkTheme) {
                IronlockRootApp(
                    state = state,
                    viewModel = viewModel,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isInForeground = true
        com.example.service.OverlayShieldHelper.dismissNow()
        viewModel.refreshOnResume()
    }

    override fun onPause() {
        isInForeground = false
        super.onPause()
    }

    companion object {
        @Volatile
        var isInForeground: Boolean = false
            private set
    }
}

private data class NavDestination(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val NAV_DESTINATIONS = listOf(
    NavDestination(AppTab.VAULT, R.string.nav_vault, Icons.Filled.Lock, Icons.Outlined.Lock, "nav_vault"),
    NavDestination(AppTab.APPS, R.string.nav_apps, Icons.Filled.Apps, Icons.Outlined.Apps, "nav_apps"),
    NavDestination(AppTab.ARMOR, R.string.nav_armor, Icons.Filled.Shield, Icons.Outlined.Shield, "nav_armor"),
    NavDestination(AppTab.LOG, R.string.nav_log, Icons.Filled.History, Icons.Outlined.History, "nav_log"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IronlockRootApp(
    state: MainUiState,
    viewModel: MainViewModel,
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.feedbackMessage) {
        val message = state.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearFeedback()
    }

    // Sub-tabs navigate back to Vault before exiting
    BackHandler(enabled = state.selectedTab != AppTab.VAULT) {
        viewModel.selectTab(AppTab.VAULT)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                            )
                            if (state.activeSnapshot != null) {
                                Spacer(modifier = Modifier.width(10.dp))
                                StatusPill(
                                    text = "ARMED",
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    dotColor = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = viewModel::toggleDarkTheme,
                            modifier = Modifier.testTag("toggle_theme_button"),
                        ) {
                            Icon(
                                imageVector = if (state.darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                contentDescription = if (state.darkTheme) "Switch to light theme" else "Switch to dark theme",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        NAV_DESTINATIONS.forEach { dest ->
                            val selected = state.selectedTab == dest.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        NAV_DESTINATIONS.forEach { dest ->
                            val selected = state.selectedTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val contentModifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp)

                    when (state.selectedTab) {
                        AppTab.VAULT -> VaultScreen(
                            state = state,
                            onQuickLock5h = viewModel::quickLockFiveHours,
                            onOpenArmSheet = viewModel::openArmSheet,
                            onOpenExtendSheet = viewModel::openExtendSheet,
                            onNavigateToApps = { viewModel.selectTab(AppTab.APPS) },
                            onNavigateToArmor = { viewModel.selectTab(AppTab.ARMOR) },
                            onShuffleQuote = viewModel::shuffleDailyQuote,
                            modifier = contentModifier,
                        )

                        AppTab.APPS -> AppsScreen(
                            state = state,
                            onSearchChange = viewModel::updateSearchQuery,
                            onFilterChange = viewModel::selectFilter,
                            onToggleApp = viewModel::toggleApp,
                            onSelectAllSocial = viewModel::selectAllSocialMedia,
                            onClearSelection = viewModel::clearSelections,
                            onRefreshApps = viewModel::refreshApps,
                            modifier = contentModifier,
                        )

                        AppTab.ARMOR -> ArmorScreen(
                            state = state,
                            onRequestPermission = viewModel::requestPermission,
                            onRefreshPermissions = viewModel::refreshOnResume,
                            modifier = contentModifier,
                        )

                        AppTab.LOG -> LogScreen(
                            state = state,
                            modifier = contentModifier,
                        )
                    }
                }
            }
        }
    }

    if (state.showArmSheet) {
        ArmLockSheet(
            selectedAppCount = state.selectedCount,
            armorScore = state.armorScore,
            onDismiss = viewModel::dismissArmSheet,
            onConfirmArm = { label, durationMs, antiBypass, overlay ->
                viewModel.armStrictLockdown(
                    label = label,
                    durationMs = durationMs,
                    antiBypassEnabled = antiBypass,
                    overlayEnabled = overlay,
                )
            },
        )
    }

    if (state.showExtendSheet) {
        ExtendLockSheet(
            onDismiss = viewModel::dismissExtendSheet,
            onExtend = viewModel::extendActiveLock,
        )
    }
}
