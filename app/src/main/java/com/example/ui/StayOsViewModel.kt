package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.StayOsApp
import com.example.data.preferences.StayOsLocalPrefs
import com.example.model.ApiCallTrace
import com.example.model.DraftOrder
import com.example.model.DraftOrderLine
import com.example.model.HousekeepingRoom
import com.example.model.HousekeepingTask
import com.example.model.PosBill
import com.example.model.PosCategory
import com.example.model.PosKotTicket
import com.example.model.PosModifierGroup
import com.example.model.PosModifierLink
import com.example.model.PosOrder
import com.example.model.PosOutlet
import com.example.model.PosPayment
import com.example.model.PosProduct
import com.example.model.PosTable
import com.example.model.PosTaxItem
import com.example.model.ReportSection
import com.example.model.ServerSession
import com.example.model.StayOsModule
import com.example.network.ApiResult
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class WaiterPosUiState(
    val isLoading: Boolean = false,
    val isSubmittingOrder: Boolean = false,
    val isSubmittingPayment: Boolean = false,
    val outlets: List<PosOutlet> = emptyList(),
    val selectedOutletId: String? = null,
    val selectedMenuSurface: String? = null,
    val categories: List<PosCategory> = emptyList(),
    val selectedCategoryId: String? = null,
    val products: List<PosProduct> = emptyList(),
    val modifierGroups: List<PosModifierGroup> = emptyList(),
    val modifierLinks: List<PosModifierLink> = emptyList(),
    val tables: List<PosTable> = emptyList(),
    val taxes: List<PosTaxItem> = emptyList(),
    val orders: List<PosOrder> = emptyList(),
    val kots: List<PosKotTicket> = emptyList(),
    val bills: List<PosBill> = emptyList(),
    val payments: List<PosPayment> = emptyList(),
    val draftOrder: DraftOrder = DraftOrder(clientRequestId = UUID.randomUUID().toString(), outletId = ""),
    val lastError: String? = null
)

data class HousekeepingUiState(
    val isLoading: Boolean = false,
    val isMutating: Boolean = false,
    val dashboard: ReportSection? = null,
    val workerQueue: List<HousekeepingTask> = emptyList(),
    val dispatchRooms: List<HousekeepingRoom> = emptyList(),
    val dispatchTasks: List<HousekeepingTask> = emptyList(),
    val preservedNote: String = "",
    val lastError: String? = null,
    val permissionDeniedMessage: String? = null
)

data class BossReportsUiState(
    val isLoading: Boolean = false,
    val hotelPerformance: ReportSection? = null,
    val frontOffice: ReportSection? = null,
    val posSales: ReportSection? = null,
    val lastError: String? = null
)

data class StayOsMainUiState(
    val serverBaseUrl: String = "",
    val isTestingConnection: Boolean = false,
    val connectionTestMessage: String? = null,
    val connectionTestSuccess: Boolean? = null,
    val isLoggingIn: Boolean = false,
    val loginError: String? = null,
    val session: ServerSession = ServerSession(),
    val globalConnectionError: String? = null,
    val statusBannerMessage: String? = null
)

class StayOsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as StayOsApp
    private val repo = app.repository
    private val prefsRepo = app.preferencesRepository

    val localPrefs: StateFlow<StayOsLocalPrefs> = prefsRepo.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StayOsLocalPrefs()
    )

    val apiTraces: StateFlow<List<ApiCallTrace>> = repo.traces

    private val _mainState = MutableStateFlow(StayOsMainUiState())
    val mainState: StateFlow<StayOsMainUiState> = _mainState.asStateFlow()

    private val _posState = MutableStateFlow(WaiterPosUiState())
    val posState: StateFlow<WaiterPosUiState> = _posState.asStateFlow()

    private val _hkState = MutableStateFlow(HousekeepingUiState())
    val hkState: StateFlow<HousekeepingUiState> = _hkState.asStateFlow()

    private val _bossState = MutableStateFlow(BossReportsUiState())
    val bossState: StateFlow<BossReportsUiState> = _bossState.asStateFlow()

    init {
        viewModelScope.launch {
            val prefs = prefsRepo.preferences.first()
            _mainState.update { it.copy(serverBaseUrl = prefs.serverBaseUrl) }
            prefs.preservedDraftOrder?.let { restoredDraft ->
                _posState.update { it.copy(draftOrder = restoredDraft, selectedOutletId = restoredDraft.outletId.ifBlank { null }) }
            }
        }
    }

    fun updateServerUrl(url: String) {
        _mainState.update {
            it.copy(
                serverBaseUrl = url,
                connectionTestMessage = null,
                connectionTestSuccess = null,
                loginError = null
            )
        }
    }

    fun testServerConnection(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.isBlank()) {
            _mainState.update {
                it.copy(connectionTestMessage = "Enter your LunaSynq server URL first.", connectionTestSuccess = false)
            }
            return
        }
        viewModelScope.launch {
            prefsRepo.saveServerBaseUrl(clean)
            _mainState.update { it.copy(isTestingConnection = true, connectionTestMessage = null, serverBaseUrl = clean) }
            when (val res = repo.testConnection(clean)) {
                is ApiResult.Success -> _mainState.update {
                    it.copy(isTestingConnection = false, connectionTestMessage = res.data, connectionTestSuccess = true)
                }
                is ApiResult.Failure -> _mainState.update {
                    it.copy(isTestingConnection = false, connectionTestMessage = res.message, connectionTestSuccess = false)
                }
            }
        }
    }

    fun loginWithPassword(serverUrl: String, username: String, password: String) {
        val cleanUrl = serverUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank() || username.isBlank() || password.isBlank()) {
            _mainState.update { it.copy(loginError = "Server URL, username, and password are required.") }
            return
        }
        viewModelScope.launch {
            prefsRepo.saveServerBaseUrl(cleanUrl)
            prefsRepo.saveLastUsername(username)
            _mainState.update { it.copy(isLoggingIn = true, loginError = null, serverBaseUrl = cleanUrl) }
            when (val res = repo.loginWithPassword(cleanUrl, username, password)) {
                is ApiResult.Success -> onLoginSucceeded(res.data)
                is ApiResult.Failure -> _mainState.update { it.copy(isLoggingIn = false, loginError = res.message) }
            }
        }
    }

    fun loginWithPin(serverUrl: String, pin: String) {
        val cleanUrl = serverUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank() || pin.length != 6) {
            _mainState.update { it.copy(loginError = "Enter your LunaSynq server URL and 6-digit staff PIN.") }
            return
        }
        viewModelScope.launch {
            prefsRepo.saveServerBaseUrl(cleanUrl)
            _mainState.update { it.copy(isLoggingIn = true, loginError = null, serverBaseUrl = cleanUrl) }
            when (val res = repo.loginWithPin(cleanUrl, pin)) {
                is ApiResult.Success -> onLoginSucceeded(res.data)
                is ApiResult.Failure -> _mainState.update { it.copy(isLoggingIn = false, loginError = res.message) }
            }
        }
    }

    private fun onLoginSucceeded(session: ServerSession) {
        _mainState.update {
            it.copy(
                isLoggingIn = false,
                loginError = null,
                session = session,
                globalConnectionError = null
            )
        }
        // Load only modules authorized by the server session
        if (StayOsModule.WAITER_POS in session.allowedModules) refreshPosData()
        if (StayOsModule.HOUSEKEEPING in session.allowedModules) refreshHousekeepingData()
        if (StayOsModule.BOSS_REPORTING in session.allowedModules) refreshBossReports()
    }

    fun logout() {
        val url = _mainState.value.serverBaseUrl
        viewModelScope.launch {
            if (url.isNotBlank()) repo.logout(url)
            _mainState.update {
                it.copy(
                    session = ServerSession(),
                    globalConnectionError = null,
                    statusBannerMessage = null
                )
            }
            _posState.value = WaiterPosUiState(draftOrder = _posState.value.draftOrder)
            _hkState.value = HousekeepingUiState()
            _bossState.value = BossReportsUiState()
        }
    }

    fun dismissBannerMessage() {
        _mainState.update { it.copy(statusBannerMessage = null) }
    }

    // --- Waiter POS ---

    fun refreshPosData() {
        val baseUrl = _mainState.value.serverBaseUrl
        if (baseUrl.isBlank()) return
        val outlet = _posState.value.selectedOutletId
        val surface = _posState.value.selectedMenuSurface

        viewModelScope.launch {
            _posState.update { it.copy(isLoading = true, lastError = null) }
            val productsDeferred = async { repo.fetchProducts(baseUrl, outlet, surface) }
            val catsDeferred = async { repo.fetchCategories(baseUrl) }
            val modGroupsDeferred = async { repo.fetchModifierGroups(baseUrl) }
            val modLinksDeferred = async { repo.fetchModifierLinks(baseUrl) }
            val tablesDeferred = async { repo.fetchTables(baseUrl) }
            val taxesDeferred = async { repo.fetchTaxes(baseUrl) }
            val ordersDeferred = async { repo.fetchOrders(baseUrl) }
            val kotsDeferred = async { repo.fetchKots(baseUrl) }
            val billsDeferred = async { repo.fetchBills(baseUrl) }
            val paymentsDeferred = async { repo.fetchPayments(baseUrl) }

            val prodRes = productsDeferred.await()
            val catsRes = catsDeferred.await()
            val modGroupsRes = modGroupsDeferred.await()
            val modLinksRes = modLinksDeferred.await()
            val tablesRes = tablesDeferred.await()
            val taxesRes = taxesDeferred.await()
            val ordersRes = ordersDeferred.await()
            val kotsRes = kotsDeferred.await()
            val billsRes = billsDeferred.await()
            val paymentsRes = paymentsDeferred.await()

            val firstFailure = listOf(prodRes, catsRes, tablesRes, ordersRes).filterIsInstance<ApiResult.Failure>().firstOrNull()
            handleGlobalAuthOrNetworkError(firstFailure)

            _posState.update { cur ->
                val (prods, outlets) = (prodRes as? ApiResult.Success)?.data ?: (cur.products to cur.outlets)
                val nextOutlet = cur.selectedOutletId ?: outlets.firstOrNull()?.id ?: cur.draftOrder.outletId
                cur.copy(
                    isLoading = false,
                    products = prods,
                    outlets = outlets,
                    selectedOutletId = nextOutlet.ifBlank { null },
                    categories = (catsRes as? ApiResult.Success)?.data ?: cur.categories,
                    modifierGroups = (modGroupsRes as? ApiResult.Success)?.data ?: cur.modifierGroups,
                    modifierLinks = (modLinksRes as? ApiResult.Success)?.data ?: cur.modifierLinks,
                    tables = (tablesRes as? ApiResult.Success)?.data ?: cur.tables,
                    taxes = (taxesRes as? ApiResult.Success)?.data ?: cur.taxes,
                    orders = (ordersRes as? ApiResult.Success)?.data ?: cur.orders,
                    kots = (kotsRes as? ApiResult.Success)?.data ?: cur.kots,
                    bills = (billsRes as? ApiResult.Success)?.data ?: cur.bills,
                    payments = (paymentsRes as? ApiResult.Success)?.data ?: cur.payments,
                    draftOrder = if (cur.draftOrder.outletId.isBlank() && nextOutlet.isNotBlank()) {
                        cur.draftOrder.copy(outletId = nextOutlet)
                    } else cur.draftOrder,
                    lastError = firstFailure?.message
                )
            }
        }
    }

    fun selectOutlet(outletId: String?) {
        _posState.update {
            val updatedDraft = it.draftOrder.copy(outletId = outletId.orEmpty())
            saveDraftAsync(updatedDraft)
            it.copy(selectedOutletId = outletId, draftOrder = updatedDraft)
        }
        refreshPosData()
    }

    fun selectMenuSurface(surface: String?) {
        _posState.update { it.copy(selectedMenuSurface = surface) }
        refreshPosData()
    }

    fun selectCategory(categoryId: String?) {
        _posState.update { it.copy(selectedCategoryId = categoryId) }
    }

    fun selectDraftTable(table: PosTable?) {
        _posState.update {
            val updatedDraft = it.draftOrder.copy(tableId = table?.id, tableName = table?.name)
            saveDraftAsync(updatedDraft)
            it.copy(draftOrder = updatedDraft)
        }
    }

    fun addLineToDraft(product: PosProduct, modifierIds: List<String>, modifierNames: List<String>, note: String) {
        _posState.update { cur ->
            val currentLines = cur.draftOrder.lines.toMutableList()
            val existingIdx = currentLines.indexOfFirst {
                it.productId == product.id && it.modifierIds == modifierIds && it.note == note
            }
            if (existingIdx >= 0) {
                val existing = currentLines[existingIdx]
                currentLines[existingIdx] = existing.copy(quantity = existing.quantity + 1)
            } else {
                currentLines.add(
                    DraftOrderLine(
                        productId = product.id,
                        productName = product.name,
                        quantity = 1,
                        modifierIds = modifierIds,
                        modifierNames = modifierNames,
                        note = note,
                        catalogUnitPriceTzs = product.catalogPriceTzs
                    )
                )
            }
            val outletId = cur.draftOrder.outletId.ifBlank { product.outletId ?: cur.selectedOutletId.orEmpty() }
            val updated = cur.draftOrder.copy(outletId = outletId, lines = currentLines)
            saveDraftAsync(updated)
            cur.copy(draftOrder = updated)
        }
    }

    fun updateDraftLineQuantity(index: Int, delta: Int) {
        _posState.update { cur ->
            val lines = cur.draftOrder.lines.toMutableList()
            if (index !in lines.indices) return@update cur
            val nextQty = lines[index].quantity + delta
            if (nextQty <= 0) lines.removeAt(index) else lines[index] = lines[index].copy(quantity = nextQty)
            val updated = cur.draftOrder.copy(lines = lines)
            saveDraftAsync(updated)
            cur.copy(draftOrder = updated)
        }
    }

    fun clearDraftOrder() {
        val fresh = DraftOrder(
            clientRequestId = UUID.randomUUID().toString(),
            outletId = _posState.value.selectedOutletId.orEmpty()
        )
        saveDraftAsync(null)
        _posState.update { it.copy(draftOrder = fresh) }
    }

    fun submitDraftOrder() {
        val curPos = _posState.value
        if (curPos.isSubmittingOrder || curPos.draftOrder.lines.isEmpty()) return
        val baseUrl = _mainState.value.serverBaseUrl
        val outletId = curPos.draftOrder.outletId.ifBlank { curPos.selectedOutletId.orEmpty() }
        if (outletId.isBlank()) {
            _posState.update { it.copy(lastError = "Select a revenue center / outlet before sending order.") }
            return
        }
        val payloadDraft = curPos.draftOrder.copy(outletId = outletId)

        viewModelScope.launch {
            _posState.update { it.copy(isSubmittingOrder = true, lastError = null) }
            when (val res = repo.createOrder(baseUrl, payloadDraft)) {
                is ApiResult.Success -> {
                    val nextDraft = DraftOrder(
                        clientRequestId = UUID.randomUUID().toString(),
                        outletId = outletId
                    )
                    saveDraftAsync(null)
                    _posState.update { it.copy(isSubmittingOrder = false, draftOrder = nextDraft) }
                    _mainState.update {
                        it.copy(
                            globalConnectionError = null,
                            statusBannerMessage = "Order sent to LunaSynq. Server calculated totals."
                        )
                    }
                    refreshPosData()
                }
                is ApiResult.Failure -> {
                    // Keep exact draft & clientRequestId preserved on failure!
                    handleGlobalAuthOrNetworkError(res)
                    _posState.update { it.copy(isSubmittingOrder = false, lastError = res.message) }
                }
            }
        }
    }

    fun cancelOrder(orderId: String) {
        val baseUrl = _mainState.value.serverBaseUrl
        viewModelScope.launch {
            _posState.update { it.copy(isSubmittingOrder = true, lastError = null) }
            when (val res = repo.cancelOrder(baseUrl, orderId)) {
                is ApiResult.Success -> {
                    _posState.update { it.copy(isSubmittingOrder = false) }
                    _mainState.update { it.copy(statusBannerMessage = "Order cancelled.") }
                    refreshPosData()
                }
                is ApiResult.Failure -> {
                    handleGlobalAuthOrNetworkError(res)
                    _posState.update { it.copy(isSubmittingOrder = false, lastError = res.message) }
                }
            }
        }
    }

    fun triggerKotAction(orderId: String, action: String, kotId: String? = null) {
        if (_posState.value.isSubmittingOrder) return
        val baseUrl = _mainState.value.serverBaseUrl
        val key = UUID.randomUUID().toString()
        viewModelScope.launch {
            _posState.update { it.copy(isSubmittingOrder = true, lastError = null) }
            when (val res = repo.submitKotAction(baseUrl, orderId, action, kotId, key)) {
                is ApiResult.Success -> {
                    _posState.update { it.copy(isSubmittingOrder = false) }
                    _mainState.update { it.copy(statusBannerMessage = "KOT $action acknowledged by server.") }
                    refreshPosData()
                }
                is ApiResult.Failure -> {
                    handleGlobalAuthOrNetworkError(res)
                    _posState.update { it.copy(isSubmittingOrder = false, lastError = res.message) }
                }
            }
        }
    }

    fun createBillForOrder(orderId: String) {
        if (_posState.value.isSubmittingOrder) return
        val baseUrl = _mainState.value.serverBaseUrl
        val key = UUID.randomUUID().toString()
        viewModelScope.launch {
            _posState.update { it.copy(isSubmittingOrder = true, lastError = null) }
            when (val res = repo.createBillForOrder(baseUrl, orderId, key)) {
                is ApiResult.Success -> {
                    _posState.update { it.copy(isSubmittingOrder = false) }
                    _mainState.update { it.copy(statusBannerMessage = "Bill generated by LunaSynq server.") }
                    refreshPosData()
                }
                is ApiResult.Failure -> {
                    handleGlobalAuthOrNetworkError(res)
                    _posState.update { it.copy(isSubmittingOrder = false, lastError = res.message) }
                }
            }
        }
    }

    fun recordPayment(billId: String, method: String, amountTzs: Double, reference: String) {
        // Strict single-flight guard so double taps never double-charge
        if (_posState.value.isSubmittingPayment) return
        val baseUrl = _mainState.value.serverBaseUrl
        val idempotencyKey = "pay_${billId}_${UUID.randomUUID()}"
        viewModelScope.launch {
            _posState.update { it.copy(isSubmittingPayment = true, lastError = null) }
            when (val res = repo.recordPayment(baseUrl, billId, method, amountTzs, reference, idempotencyKey)) {
                is ApiResult.Success -> {
                    _posState.update { it.copy(isSubmittingPayment = false) }
                    _mainState.update { it.copy(statusBannerMessage = "Payment recorded by LunaSynq.") }
                    refreshPosData()
                }
                is ApiResult.Failure -> {
                    handleGlobalAuthOrNetworkError(res)
                    _posState.update {
                        it.copy(
                            isSubmittingPayment = false,
                            lastError = "${res.message} (Do not blindly retry if payment may have settled; refresh Bills first.)"
                        )
                    }
                }
            }
        }
    }

    // --- Housekeeping ---

    fun refreshHousekeepingData() {
        val baseUrl = _mainState.value.serverBaseUrl
        if (baseUrl.isBlank()) return

        viewModelScope.launch {
            _hkState.update { it.copy(isLoading = true, lastError = null, permissionDeniedMessage = null) }
            val dashDef = async { repo.fetchHousekeepingDashboard(baseUrl) }
            val queueDef = async { repo.fetchWorkerQueue(baseUrl) }
            val dispatchDef = async { repo.fetchHousekeepingDispatch(baseUrl) }

            val dashRes = dashDef.await()
            val queueRes = queueDef.await()
            val dispatchRes = dispatchDef.await()

            val failures = listOf(dashRes, queueRes, dispatchRes).filterIsInstance<ApiResult.Failure>()
            val permFailure = failures.firstOrNull { it.isPermissionDenied }
            val firstError = failures.firstOrNull()
            handleGlobalAuthOrNetworkError(firstError)

            _hkState.update { cur ->
                cur.copy(
                    isLoading = false,
                    dashboard = (dashRes as? ApiResult.Success)?.data ?: cur.dashboard,
                    workerQueue = (queueRes as? ApiResult.Success)?.data ?: cur.workerQueue,
                    dispatchRooms = (dispatchRes as? ApiResult.Success)?.data?.first ?: cur.dispatchRooms,
                    dispatchTasks = (dispatchRes as? ApiResult.Success)?.data?.second ?: cur.dispatchTasks,
                    lastError = firstError?.message,
                    permissionDeniedMessage = permFailure?.message
                )
            }
        }
    }

    fun updatePreservedHkNote(note: String) {
        _hkState.update { it.copy(preservedNote = note) }
    }

    fun submitWorkerTaskAction(taskId: String, action: String, note: String) {
        if (_hkState.value.isMutating) return
        val baseUrl = _mainState.value.serverBaseUrl
        val key = UUID.randomUUID().toString()
        viewModelScope.launch {
            _hkState.update { it.copy(isMutating = true, lastError = null, permissionDeniedMessage = null) }
            when (val res = repo.postWorkerQueueAction(baseUrl, taskId, action, note, key)) {
                is ApiResult.Success -> {
                    _hkState.update { it.copy(isMutating = false, preservedNote = "") }
                    _mainState.update { it.copy(statusBannerMessage = "Assignment updated ($action).") }
                    refreshHousekeepingData()
                }
                is ApiResult.Failure -> {
                    handleGlobalAuthOrNetworkError(res)
                    _hkState.update {
                        it.copy(
                            isMutating = false,
                            lastError = res.message,
                            permissionDeniedMessage = if (res.isPermissionDenied) res.message else null
                        )
                    }
                }
            }
        }
    }

    fun updateRoomCondition(roomId: String, action: String, condition: String?, reason: String) {
        if (_hkState.value.isMutating) return
        val baseUrl = _mainState.value.serverBaseUrl
        val key = UUID.randomUUID().toString()
        viewModelScope.launch {
            _hkState.update { it.copy(isMutating = true, lastError = null, permissionDeniedMessage = null) }
            when (val res = repo.updateHousekeepingRoom(baseUrl, roomId, action, condition, reason, key)) {
                is ApiResult.Success -> {
                    _hkState.update { it.copy(isMutating = false, preservedNote = "") }
                    _mainState.update { it.copy(statusBannerMessage = "Room updated by LunaSynq.") }
                    refreshHousekeepingData()
                }
                is ApiResult.Failure -> {
                    handleGlobalAuthOrNetworkError(res)
                    _hkState.update {
                        it.copy(
                            isMutating = false,
                            lastError = res.message,
                            permissionDeniedMessage = if (res.isPermissionDenied) {
                                "Permission required by LunaSynq to update room status: ${res.message}"
                            } else null
                        )
                    }
                }
            }
        }
    }

    // --- Boss Reporting ---

    fun refreshBossReports() {
        val baseUrl = _mainState.value.serverBaseUrl
        if (baseUrl.isBlank()) return

        viewModelScope.launch {
            _bossState.update { it.copy(isLoading = true, lastError = null) }
            val perfDef = async { repo.fetchHotelPerformanceReport(baseUrl) }
            val foDef = async { repo.fetchFrontOfficeReports(baseUrl) }
            val posDef = async { repo.fetchPosSalesReport(baseUrl) }

            val perfRes = perfDef.await()
            val foRes = foDef.await()
            val posRes = posDef.await()

            val firstFailure = listOf(perfRes, foRes, posRes).filterIsInstance<ApiResult.Failure>().firstOrNull()
            handleGlobalAuthOrNetworkError(firstFailure)

            _bossState.update { cur ->
                cur.copy(
                    isLoading = false,
                    hotelPerformance = (perfRes as? ApiResult.Success)?.data ?: cur.hotelPerformance,
                    frontOffice = (foRes as? ApiResult.Success)?.data ?: cur.frontOffice,
                    posSales = (posRes as? ApiResult.Success)?.data ?: cur.posSales,
                    lastError = firstFailure?.message
                )
            }
        }
    }

    private fun handleGlobalAuthOrNetworkError(failure: ApiResult.Failure?) {
        if (failure == null) {
            _mainState.update { it.copy(globalConnectionError = null) }
            return
        }
        if (failure.isUnauthorized) {
            app.cookieJar.clearAll()
            _mainState.update {
                it.copy(
                    session = ServerSession(),
                    loginError = "Your LunaSynq session expired (HTTP 401). Please sign in again."
                )
            }
        } else if (failure.isNetworkError) {
            _mainState.update { it.copy(globalConnectionError = failure.message) }
        }
    }

    private fun saveDraftAsync(draft: DraftOrder?) {
        viewModelScope.launch {
            prefsRepo.savePreservedDraftOrder(draft)
        }
    }
}
