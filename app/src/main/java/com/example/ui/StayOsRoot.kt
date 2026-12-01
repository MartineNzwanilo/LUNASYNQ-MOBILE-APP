package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.model.StayOsModule
import com.example.ui.screens.BossReportingScreen
import com.example.ui.screens.HousekeepingScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.SessionInspectorScreen
import com.example.ui.screens.WaiterPosScreen
import com.example.ui.theme.TelemetryMonoStyle

private enum class LunaTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    POS(R.string.nav_pos, Icons.Filled.PointOfSale, Icons.Outlined.PointOfSale, "nav_tab_pos"),
    HOUSEKEEPING(R.string.nav_housekeeping, Icons.Filled.CleaningServices, Icons.Outlined.CleaningServices, "nav_tab_housekeeping"),
    REPORTS(R.string.nav_reports, Icons.Filled.Analytics, Icons.Outlined.Analytics, "nav_tab_reports"),
    SESSION(R.string.nav_session, Icons.Filled.VerifiedUser, Icons.Outlined.VerifiedUser, "nav_tab_session")
}

@Composable
fun StayOsRoot(
    viewModel: StayOsViewModel = viewModel()
) {
    val mainState by viewModel.mainState.collectAsStateWithLifecycle()
    val localPrefs by viewModel.localPrefs.collectAsStateWithLifecycle()
    val posState by viewModel.posState.collectAsStateWithLifecycle()
    val hkState by viewModel.hkState.collectAsStateWithLifecycle()
    val bossState by viewModel.bossState.collectAsStateWithLifecycle()
    val traces by viewModel.apiTraces.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(mainState.statusBannerMessage) {
        val msg = mainState.statusBannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.dismissBannerMessage()
    }

    val session = mainState.session
    val authorizedTabs = remember(session.allowedModules) {
        buildList {
            if (StayOsModule.WAITER_POS in session.allowedModules) add(LunaTab.POS)
            if (StayOsModule.HOUSEKEEPING in session.allowedModules) add(LunaTab.HOUSEKEEPING)
            if (StayOsModule.BOSS_REPORTING in session.allowedModules) add(LunaTab.REPORTS)
            add(LunaTab.SESSION)
        }
    }

    var currentTab by remember(session.isAuthenticated, authorizedTabs) {
        mutableStateOf(authorizedTabs.first())
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 640.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (session.isAuthenticated && !useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        authorizedTabs.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            if (!session.isAuthenticated) {
                LoginScreen(
                    mainState = mainState,
                    savedUsername = localPrefs.lastUsername,
                    hasPreservedDraft = posState.draftOrder.lines.isNotEmpty(),
                    onServerUrlChanged = viewModel::updateServerUrl,
                    onTestConnection = viewModel::testServerConnection,
                    onPasswordLogin = viewModel::loginWithPassword,
                    onPinLogin = viewModel::loginWithPin,
                    modifier = Modifier.padding(innerPadding)
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            authorizedTabs.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                        // Property & Business Date Header
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = session.propertyName,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "${session.displayName.ifBlank { session.username }} • ${session.serverRole.ifBlank { "Staff" }}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "BIZ ${session.businessDate ?: "--"}",
                                        style = TelemetryMonoStyle,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }

                        // Training mode isolation banner
                        if (session.isTrainingMode) {
                            Surface(color = MaterialTheme.colorScheme.tertiaryContainer) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.WarningAmber, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = stringResource(R.string.training_mode_banner),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }

                        // Visible connection & preserved-draft banner
                        mainState.globalConnectionError?.let { netErr ->
                            Surface(color = MaterialTheme.colorScheme.errorContainer) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.WifiOff, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                                        Text(
                                            text = "${stringResource(R.string.offline_banner_prefix)}$netErr ${stringResource(R.string.draft_preserved_hint)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            when (currentTab) {
                                                LunaTab.POS -> viewModel.refreshPosData()
                                                LunaTab.HOUSEKEEPING -> viewModel.refreshHousekeepingData()
                                                LunaTab.REPORTS -> viewModel.refreshBossReports()
                                                LunaTab.SESSION -> Unit
                                            }
                                        }
                                    ) {
                                        Text(stringResource(R.string.retry))
                                    }
                                }
                            }
                        }

                        when (currentTab) {
                            LunaTab.POS -> WaiterPosScreen(
                                state = posState,
                                timeZoneId = session.timeZoneId,
                                onRefresh = viewModel::refreshPosData,
                                onSelectOutlet = viewModel::selectOutlet,
                                onSelectCategory = viewModel::selectCategory,
                                onSelectTable = viewModel::selectDraftTable,
                                onAddLine = viewModel::addLineToDraft,
                                onUpdateLineQty = viewModel::updateDraftLineQuantity,
                                onClearDraft = viewModel::clearDraftOrder,
                                onSubmitDraftOrder = viewModel::submitDraftOrder,
                                onKotAction = viewModel::triggerKotAction,
                                onCancelOrder = viewModel::cancelOrder,
                                onCreateBill = viewModel::createBillForOrder,
                                onRecordPayment = viewModel::recordPayment,
                                modifier = Modifier.weight(1f)
                            )
                            LunaTab.HOUSEKEEPING -> HousekeepingScreen(
                                state = hkState,
                                timeZoneId = session.timeZoneId,
                                onRefresh = viewModel::refreshHousekeepingData,
                                onNoteChanged = viewModel::updatePreservedHkNote,
                                onWorkerTaskAction = viewModel::submitWorkerTaskAction,
                                onUpdateRoom = viewModel::updateRoomCondition,
                                modifier = Modifier.weight(1f)
                            )
                            LunaTab.REPORTS -> BossReportingScreen(
                                state = bossState,
                                propertyBusinessDate = session.businessDate,
                                timeZoneId = session.timeZoneId,
                                onRefresh = viewModel::refreshBossReports,
                                modifier = Modifier.weight(1f)
                            )
                            LunaTab.SESSION -> SessionInspectorScreen(
                                serverUrl = mainState.serverBaseUrl,
                                session = session,
                                traces = traces,
                                onLogout = viewModel::logout,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
