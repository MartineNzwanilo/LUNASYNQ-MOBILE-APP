package com.example.data

import com.example.model.DraftOrder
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
import com.example.network.ApiResult
import com.example.network.StayOsHttpClient
import com.example.network.StayOsJsonParser
import org.json.JSONArray
import org.json.JSONObject

class StayOsRepository(
    private val http: StayOsHttpClient
) {
    /**
     * Admin-only connection check. Never caches or returns raw server payload bodies.
     */
    suspend fun testConnection(baseUrl: String): ApiResult<String> {
        val res = http.executeRaw(baseUrl, "/api/pos/taxes", method = "GET")
        // Any HTTP response (even 401 Unauthorized) proves the LunaSynq server is reachable.
        return when (res) {
            is ApiResult.Success -> ApiResult.Success("Reachable (HTTP ${res.statusCode})", res.statusCode, "")
            is ApiResult.Failure -> if (!res.isNetworkError && res.statusCode > 0) {
                ApiResult.Success("Reachable (HTTP ${res.statusCode})", res.statusCode, "")
            } else {
                res.copy(rawBody = "")
            }
        }
    }

    suspend fun loginWithPassword(baseUrl: String, username: String, password: String): ApiResult<ServerSession> {
        val body = JSONObject().apply {
            put("username", username.trim())
            put("password", password)
        }
        return when (val res = http.executeRaw(baseUrl, "/api/auth/login", "POST", body)) {
            is ApiResult.Success -> runCatching { StayOsJsonParser.parseSession(res.data, username) }
                .fold(
                    onSuccess = { ApiResult.Success(it, res.statusCode, "") },
                    onFailure = { ApiResult.Failure(res.statusCode, "Unexpected login response shape: ${it.message}") }
                )
            is ApiResult.Failure -> res.copy(rawBody = "")
        }
    }

    suspend fun loginWithPin(baseUrl: String, pin: String): ApiResult<ServerSession> {
        val body = JSONObject().apply {
            put("pin", pin.trim())
        }
        return when (val res = http.executeRaw(baseUrl, "/api/auth/pin/login", "POST", body)) {
            is ApiResult.Success -> runCatching { StayOsJsonParser.parseSession(res.data) }
                .fold(
                    onSuccess = { ApiResult.Success(it, res.statusCode, "") },
                    onFailure = { ApiResult.Failure(res.statusCode, "Unexpected PIN login response shape: ${it.message}") }
                )
            is ApiResult.Failure -> res.copy(rawBody = "")
        }
    }

    suspend fun logout(baseUrl: String) {
        http.executeRaw(baseUrl, "/api/auth/logout", "POST", JSONObject())
        http.cookieJar.clearAll()
    }

    // --- Waiter POS ---

    suspend fun fetchProducts(
        baseUrl: String,
        outletId: String? = null,
        menuSurface: String? = null
    ): ApiResult<Pair<List<PosProduct>, List<PosOutlet>>> {
        val params = buildMap {
            if (!outletId.isNullOrBlank()) put("outletId", outletId)
            if (!menuSurface.isNullOrBlank()) put("menuSurface", menuSurface)
        }
        return mapRaw(baseUrl, "/api/pos/products", "GET", queryParams = params) {
            StayOsJsonParser.parseProductsAndOutlets(it)
        }
    }

    suspend fun fetchCategories(baseUrl: String): ApiResult<List<PosCategory>> =
        mapRaw(baseUrl, "/api/restaurant/categories", "GET") { StayOsJsonParser.parseCategories(it) }

    suspend fun fetchModifierGroups(baseUrl: String): ApiResult<List<PosModifierGroup>> =
        mapRaw(baseUrl, "/api/pos/modifiers/groups", "GET") { StayOsJsonParser.parseModifierGroups(it) }

    suspend fun fetchModifierLinks(baseUrl: String): ApiResult<List<PosModifierLink>> =
        mapRaw(baseUrl, "/api/pos/modifiers/links", "GET") { StayOsJsonParser.parseModifierLinks(it) }

    suspend fun fetchTables(baseUrl: String): ApiResult<List<PosTable>> =
        mapRaw(baseUrl, "/api/pos/tables", "GET") { StayOsJsonParser.parseTables(it) }

    suspend fun fetchTaxes(baseUrl: String): ApiResult<List<PosTaxItem>> =
        mapRaw(baseUrl, "/api/pos/taxes", "GET") { StayOsJsonParser.parseTaxes(it) }

    suspend fun fetchOrders(baseUrl: String): ApiResult<List<PosOrder>> =
        mapRaw(baseUrl, "/api/pos/order", "GET") { StayOsJsonParser.parseOrders(it) }

    suspend fun createOrder(baseUrl: String, draft: DraftOrder, actorId: String): ApiResult<PosOrder?> {
        val linesMissingPrice = draft.lines.any { it.catalogUnitPriceTzs == null }
        if (linesMissingPrice) {
            return ApiResult.Failure(0, "A menu item is missing its server price. Refresh the menu before sending this order.")
        }
        val linesArr = JSONArray()
        for (line in draft.lines) {
            linesArr.put(
                JSONObject().apply {
                    put("itemId", line.productId)
                    put("itemCode", line.itemCode.ifBlank { line.productId })
                    put("itemName", line.productName)
                    put("qty", line.quantity)
                    put("price", line.catalogUnitPriceTzs)
                    if (line.modifierIds.isNotEmpty() || line.note.isNotBlank()) {
                        put("modifierJson", JSONObject().apply {
                            put("modifierIds", JSONArray(line.modifierIds))
                            put("modifierNames", JSONArray(line.modifierNames))
                            if (line.note.isNotBlank()) put("note", line.note)
                        }.toString())
                    }
                }
            )
        }
        val body = JSONObject().apply {
            put("outletId", draft.outletId)
            put("revenueCenterId", draft.outletId)
            put("serviceMode", if (draft.tableNo.isNullOrBlank()) "WALK_IN" else "TABLE_SERVICE")
            if (!draft.tableNo.isNullOrBlank()) put("tableNo", draft.tableNo)
            put("pax", 1)
            if (draft.guestNote.isNotBlank()) put("note", draft.guestNote)
            if (actorId.isNotBlank()) put("actorId", actorId)
            put("clientRequestId", draft.clientRequestId)
            put("idempotencyKey", draft.clientRequestId)
            put("lines", linesArr)
        }
        return mapRaw(
            baseUrl = baseUrl,
            route = "/api/pos/order",
            method = "POST",
            jsonBody = body,
            idempotencyKey = draft.clientRequestId
        ) { StayOsJsonParser.parseSingleOrder(it) }
    }

    suspend fun cancelOrder(baseUrl: String, orderId: String): ApiResult<Unit> {
        return mapRaw(
            baseUrl = baseUrl,
            route = "/api/pos/order",
            method = "DELETE",
            queryParams = mapOf("orderId" to orderId, "id" to orderId)
        ) { }
    }

    suspend fun fetchKots(baseUrl: String): ApiResult<List<PosKotTicket>> =
        mapRaw(baseUrl, "/api/pos/kot", "GET") { StayOsJsonParser.parseKots(it) }

    /**
     * Builds the exact POST /api/pos/kot JSON payload: orderId, itemIds, and mode ("SEND" or "HOLD").
     */
    fun buildKotPayload(
        orderId: String,
        itemIds: List<String>,
        mode: String,
        idempotencyKey: String,
        actorId: String
    ): JSONObject = JSONObject().apply {
        put("orderId", orderId)
        put("itemIds", JSONArray(itemIds))
        put("mode", mode) // "SEND" or "HOLD"
        if (actorId.isNotBlank()) put("actorId", actorId)
        put("idempotencyKey", idempotencyKey)
        put("clientRequestId", idempotencyKey)
    }

    suspend fun submitKotAction(
        baseUrl: String,
        orderId: String,
        itemIds: List<String>,
        mode: String, // "SEND" or "HOLD"
        actorId: String,
        idempotencyKey: String
    ): ApiResult<Unit> {
        val body = buildKotPayload(orderId, itemIds, mode, idempotencyKey, actorId)
        return mapRaw(baseUrl, "/api/pos/kot", "POST", jsonBody = body, idempotencyKey = idempotencyKey) { }
    }

    suspend fun fetchBills(baseUrl: String): ApiResult<List<PosBill>> =
        mapRaw(baseUrl, "/api/pos/bill", "GET") { StayOsJsonParser.parseBills(it) }

    fun buildCreateBillPayload(
        orderId: String,
        actorId: String,
        idempotencyKey: String
    ): JSONObject = JSONObject().apply {
        put("orderId", orderId)
        put("actorId", actorId)
        put("idempotencyKey", idempotencyKey)
        put("clientRequestId", idempotencyKey)
    }

    suspend fun createBillForOrder(
        baseUrl: String,
        orderId: String,
        actorId: String,
        idempotencyKey: String
    ): ApiResult<Unit> {
        val body = buildCreateBillPayload(orderId, actorId, idempotencyKey)
        return mapRaw(baseUrl, "/api/pos/bill", "POST", jsonBody = body, idempotencyKey = idempotencyKey) { }
    }

    suspend fun fetchPayments(baseUrl: String): ApiResult<List<PosPayment>> =
        mapRaw(baseUrl, "/api/pos/payment", "GET") { StayOsJsonParser.parsePayments(it) }

    fun buildPaymentPayload(
        billId: String,
        actorId: String,
        method: String,
        amountTzs: Double,
        reference: String,
        idempotencyKey: String
    ): JSONObject = JSONObject().apply {
        put("billId", billId)
        put("actorId", actorId)
        put("method", method)
        put("paymentMethod", method)
        put("amount", amountTzs)
        if (reference.isNotBlank()) put("reference", reference)
        put("idempotencyKey", idempotencyKey)
        put("clientRequestId", idempotencyKey)
    }

    suspend fun recordPayment(
        baseUrl: String,
        billId: String,
        actorId: String,
        method: String,
        amountTzs: Double,
        reference: String,
        idempotencyKey: String
    ): ApiResult<Unit> {
        val body = buildPaymentPayload(billId, actorId, method, amountTzs, reference, idempotencyKey)
        return mapRaw(baseUrl, "/api/pos/payment", "POST", jsonBody = body, idempotencyKey = idempotencyKey) { }
    }

    // --- Housekeeping ---

    suspend fun fetchHousekeepingDashboard(baseUrl: String): ApiResult<ReportSection> =
        mapRaw(baseUrl, "/api/essential/housekeeping/dashboard", "GET") {
            StayOsJsonParser.parseReportSection("Housekeeping Dashboard", it)
        }

    suspend fun fetchWorkerQueue(baseUrl: String): ApiResult<List<HousekeepingTask>> =
        mapRaw(baseUrl, "/api/essential/housekeeping/worker/queue", "GET") {
            StayOsJsonParser.parseHousekeepingTasks(it)
        }

    suspend fun postWorkerQueueAction(
        baseUrl: String,
        taskId: String,
        action: String,
        note: String,
        idempotencyKey: String
    ): ApiResult<Unit> {
        val body = JSONObject().apply {
            put("taskId", taskId)
            put("assignmentId", taskId)
            put("action", action)
            if (note.isNotBlank()) put("note", note)
            put("idempotencyKey", idempotencyKey)
            put("clientRequestId", idempotencyKey)
        }
        return mapRaw(baseUrl, "/api/essential/housekeeping/worker/queue", "POST", jsonBody = body, idempotencyKey = idempotencyKey) { }
    }

    suspend fun fetchHousekeepingDispatch(baseUrl: String): ApiResult<Pair<List<HousekeepingRoom>, List<HousekeepingTask>>> =
        mapRaw(baseUrl, "/api/essential/housekeeping/dispatch", "GET") {
            StayOsJsonParser.parseHousekeepingRooms(it) to StayOsJsonParser.parseHousekeepingTasks(it)
        }

    fun buildRoomUpdatePayload(
        roomNo: String,
        action: String, // "SET_CONDITION", "MARK_OOO", "REOPEN_ROOM"
        condition: String?,
        reason: String,
        idempotencyKey: String
    ): JSONObject = JSONObject().apply {
        put("roomNo", roomNo)
        put("action", action)
        if (!condition.isNullOrBlank()) put("condition", condition)
        if (reason.isNotBlank()) {
            put("reason", reason)
            put("note", reason)
        }
        put("idempotencyKey", idempotencyKey)
        put("clientRequestId", idempotencyKey)
    }

    suspend fun updateHousekeepingRoom(
        baseUrl: String,
        roomNo: String,
        action: String, // "SET_CONDITION", "MARK_OOO", or "REOPEN_ROOM"
        condition: String?,
        reason: String,
        idempotencyKey: String
    ): ApiResult<Unit> {
        val body = buildRoomUpdatePayload(roomNo, action, condition, reason, idempotencyKey)
        return mapRaw(baseUrl, "/api/essential/housekeeping/rooms", "PATCH", jsonBody = body, idempotencyKey = idempotencyKey) { }
    }

    // --- Management / Boss Reporting ---

    suspend fun fetchHotelPerformanceReport(
        baseUrl: String,
        fromDate: String?,
        toDate: String?
    ): ApiResult<ReportSection> {
        val params = buildDateRangeParams(fromDate, toDate)
        return mapRaw(baseUrl, "/api/essential/reports/hotel-performance", "GET", queryParams = params) {
            StayOsJsonParser.parseReportSection("Hotel Performance", it, fromDate, toDate)
        }
    }

    suspend fun fetchFrontOfficeReports(
        baseUrl: String,
        fromDate: String?,
        toDate: String?
    ): ApiResult<ReportSection> {
        val params = buildDateRangeParams(fromDate, toDate)
        return mapRaw(baseUrl, "/api/essential/front-office/reports", "GET", queryParams = params) {
            StayOsJsonParser.parseReportSection("Front Office Reports", it, fromDate, toDate)
        }
    }

    suspend fun fetchPosSalesReport(
        baseUrl: String,
        fromDate: String?,
        toDate: String?
    ): ApiResult<ReportSection> {
        val params = buildDateRangeParams(fromDate, toDate)
        return mapRaw(baseUrl, "/api/pos/reports/sales", "GET", queryParams = params) {
            StayOsJsonParser.parseReportSection("POS Sales Report", it, fromDate, toDate)
        }
    }

    private fun buildDateRangeParams(fromDate: String?, toDate: String?): Map<String, String> = buildMap {
        if (!fromDate.isNullOrBlank()) {
            put("from", fromDate)
            put("fromDate", fromDate)
            put("startDate", fromDate)
        }
        if (!toDate.isNullOrBlank()) {
            put("to", toDate)
            put("toDate", toDate)
            put("endDate", toDate)
        }
        if (!fromDate.isNullOrBlank() && fromDate == toDate) {
            put("businessDate", fromDate)
            put("date", fromDate)
        }
    }

    private suspend fun <T> mapRaw(
        baseUrl: String,
        route: String,
        method: String,
        jsonBody: JSONObject? = null,
        queryParams: Map<String, String> = emptyMap(),
        idempotencyKey: String? = null,
        mapper: (String) -> T
    ): ApiResult<T> {
        return when (val res = http.executeRaw(baseUrl, route, method, jsonBody, queryParams, idempotencyKey)) {
            is ApiResult.Success -> {
                runCatching { mapper(res.data) }
                    .fold(
                        onSuccess = { ApiResult.Success(it, res.statusCode, "") },
                        onFailure = { ApiResult.Failure(res.statusCode, "Response parse issue on $route: ${it.message}") }
                    )
            }
            is ApiResult.Failure -> res.copy(rawBody = "")
        }
    }
}
