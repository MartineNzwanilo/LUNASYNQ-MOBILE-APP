package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.LockPerson
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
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
import com.example.model.ServerSession
import com.example.model.StayOsModule
import com.example.ui.screens.AdminSetupDialog
import com.example.ui.screens.BossReportingScreen
import com.example.ui.screens.HousekeepingScreen
import com.example.ui.screens.LoginScreen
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
    REPORTS(R.string.nav_reports, Icons.Filled.Analytics, Icons.Outlined.Analytics, "nav_tab_reports")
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

    val snackbarHostState = remember { SnackbarHostState() }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showAdminSetup by remember { mutableStateOf(false) }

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
        }
    }

    var currentTab by remember(session.isAuthenticated, authorizedTabs) {
        mutableStateOf(authorizedTabs.firstOrNull())
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 640.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (session.isAuthenticated && !useRail && authorizedTabs.size > 1) {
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
                    onPasswordLogin = viewModel::loginWithPassword,
                    onPinLogin = viewModel::loginWithPin,
                    onSaveServerUrl = viewModel::saveProvisionedServerUrl,
                    onResetServerUrl = viewModel::resetProvisionedServerUrl,
                    onTestConnection = viewModel::testServerConnection,
                    modifier = Modifier.padding(innerPadding)
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail && authorizedTabs.size > 1) {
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
                        // Compact Property & Business Date Header
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 1.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = session.propertyName,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = session.displayName.ifBlank { session.username },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "BIZ ${session.businessDate ?: "--"}",
                                            style = TelemetryMonoStyle,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { showAccountDialog = true },
                                        modifier = Modifier.size(48.dp).testTag("account_menu_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AccountCircle,
                                            contentDescription = "Staff Account",
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        if (session.isTrainingMode) {
                            Surface(color = MaterialTheme.colorScheme.tertiaryContainer) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WarningAmber,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.training_mode_banner),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }

                        mainState.globalConnectionError?.let { netErr ->
                            Surface(color = MaterialTheme.colorScheme.errorContainer) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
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
                                                null -> Unit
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
                                canAccessDispatch = session.canAccessHkDispatch,
                                canManageRooms = session.canManageHkRooms,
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
                                onSelectDatePreset = viewModel::selectReportDatePreset,
                                onUpdateCustomRange = viewModel::updateCustomReportRange,
                                onRefresh = viewModel::refreshBossReports,
                                modifier = Modifier.weight(1f)
                            )
                            null -> NoAuthorizedModulesView(
                                onLogout = viewModel::logout,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAccountDialog && session.isAuthenticated) {
        StaffAccountDialog(
            session = session,
            onOpenAdminSetup = if (session.canAccessAdminSetup) {
                {
                    showAccountDialog = false
                    showAdminSetup = true
                }
            } else null,
            onLogout = {
                showAccountDialog = false
                viewModel.logout()
            },
            onDismiss = { showAccountDialog = false }
        )
    }

    if (showAdminSetup && session.canAccessAdminSetup) {
        AdminSetupDialog(
            currentServerUrl = mainState.serverBaseUrl,
            isTestingConnection = mainState.isTestingConnection,
            connectionTestMessage = mainState.connectionTestMessage,
            connectionTestSuccess = mainState.connectionTestSuccess,
            onTestConnection = viewModel::testServerConnection,
            onSaveServerUrl = viewModel::saveProvisionedServerUrl,
            onResetDefault = viewModel::resetProvisionedServerUrl,
            onDismiss = { showAdminSetup = false }
        )
    }
}

@Composable
private fun NoAuthorizedModulesView(
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.LockPerson, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(36.dp))
                Text("No Mobile Modules Authorized", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Your LunaSynq session did not grant explicit POS, Housekeeping, or Reporting permissions for this device. Contact your property administrator.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onLogout,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(stringResource(R.string.sign_out))
                }
            }
        }
    }
}

@Composable
private fun StaffAccountDialog(
    session: ServerSession,
    onOpenAdminSetup: (() -> Unit)?,
    onLogout: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(session.displayName.ifBlank { session.username }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${session.propertyName} • ${session.serverRole.ifBlank { "Staff" }}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider()
                AccountInfoRow("Business Date", session.businessDate ?: "Not provided")
                AccountInfoRow("Time Zone", session.timeZoneId)
                AccountInfoRow("Mode", if (session.isTrainingMode) "Training (Isolated)" else "Live Operations")
                AccountInfoRow(
                    "Authorized Modules",
                    if (session.allowedModules.isEmpty()) "None" else session.allowedModules.joinToString(", ") { it.label }
                )

                if (onOpenAdminSetup != null) {
                    OutlinedButton(
                        onClick = onOpenAdminSetup,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("account_admin_setup_button")
                    ) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Admin Setup & Diagnostics")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onLogout,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("logout_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text(stringResource(R.string.sign_out))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@Composable
private fun AccountInfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = TelemetryMonoStyle)
    }
}
