package com.example.data

import com.example.model.ApiCallTrace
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

class StayOsRepository(
    private val http: StayOsHttpClient
) {
    private val _traces = MutableStateFlow<List<ApiCallTrace>>(emptyList())
    val traces: StateFlow<List<ApiCallTrace>> = _traces.asStateFlow()

    private fun recordTrace(route: String, method: String, status: Int, body: String) {
        val trace = ApiCallTrace(
            route = route,
            method = method,
            statusCode = status,
            bodySnippet = body.take(1500)
        )
        _traces.update { (listOf(trace) + it).take(30) }
    }

    suspend fun testConnection(baseUrl: String): ApiResult<String> {
        val res = http.executeRaw(baseUrl, "/api/pos/taxes", method = "GET")
        when (res) {
            is ApiResult.Success -> recordTrace("/api/pos/taxes", "GET", res.statusCode, res.rawBody)
            is ApiResult.Failure -> recordTrace("/api/pos/taxes", "GET", res.statusCode, res.rawBody.ifBlank { res.message })
        }
        // Any HTTP response (even 401 Unauthorized) proves the StayOS server is reachable!
        return if (res is ApiResult.Failure && !res.isNetworkError && res.statusCode > 0) {
            ApiResult.Success("Reachable (HTTP ${res.statusCode})", res.statusCode, res.rawBody)
        } else {
            res
        }
    }

    suspend fun loginWithPassword(baseUrl: String, username: String, password: String): ApiResult<ServerSession> {
        val body = JSONObject().apply {
            put("username", username.trim())
            put("password", password)
        }
        return when (val res = http.executeRaw(baseUrl, "/api/auth/login", "POST", body)) {
            is ApiResult.Success -> {
                recordTrace("/api/auth/login", "POST", res.statusCode, res.rawBody)
                runCatching { StayOsJsonParser.parseSession(res.data, username) }
                    .fold(
                        onSuccess = { ApiResult.Success(it, res.statusCode, res.rawBody) },
                        onFailure = { ApiResult.Failure(res.statusCode, "Unexpected login response shape: ${it.message}", res.rawBody) }
                    )
            }
            is ApiResult.Failure -> {
                recordTrace("/api/auth/login", "POST", res.statusCode, res.rawBody.ifBlank { res.message })
                res
            }
        }
    }

    suspend fun loginWithPin(baseUrl: String, pin: String): ApiResult<ServerSession> {
        val body = JSONObject().apply {
            put("pin", pin.trim())
        }
        return when (val res = http.executeRaw(baseUrl, "/api/auth/pin/login", "POST", body)) {
            is ApiResult.Success -> {
                recordTrace("/api/auth/pin/login", "POST", res.statusCode, res.rawBody)
                runCatching { StayOsJsonParser.parseSession(res.data) }
                    .fold(
                        onSuccess = { ApiResult.Success(it, res.statusCode, res.rawBody) },
                        onFailure = { ApiResult.Failure(res.statusCode, "Unexpected PIN login response shape: ${it.message}", res.rawBody) }
                    )
            }
            is ApiResult.Failure -> {
                recordTrace("/api/auth/pin/login", "POST", res.statusCode, res.rawBody.ifBlank { res.message })
                res
            }
        }
    }

    suspend fun logout(baseUrl: String) {
        val res = http.executeRaw(baseUrl, "/api/auth/logout", "POST", JSONObject())
        when (res) {
            is ApiResult.Success -> recordTrace("/api/auth/logout", "POST", res.statusCode, res.rawBody)
            is ApiResult.Failure -> recordTrace("/api/auth/logout", "POST", res.statusCode, res.message)
        }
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

    suspend fun createOrder(baseUrl: String, draft: DraftOrder): ApiResult<PosOrder?> {
        val linesArr = JSONArray()
        for (line in draft.lines) {
            linesArr.put(
                JSONObject().apply {
                    put("productId", line.productId)
                    put("quantity", line.quantity)
                    if (line.modifierIds.isNotEmpty()) put("modifierIds", JSONArray(line.modifierIds))
                    if (line.note.isNotBlank()) put("note", line.note)
                }
            )
        }
        val body = JSONObject().apply {
            put("outletId", draft.outletId)
            put("revenueCenterId", draft.outletId)
            if (!draft.tableId.isNullOrBlank()) put("tableId", draft.tableId)
            if (draft.guestNote.isNotBlank()) put("note", draft.guestNote)
            put("clientRequestId", draft.clientRequestId)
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

    suspend fun cancelOrder(baseUrl: String, orderId: String): ApiResult<String> {
        return mapRaw(
            baseUrl = baseUrl,
            route = "/api/pos/order",
            method = "DELETE",
            queryParams = mapOf("orderId" to orderId, "id" to orderId)
        ) { it }
    }

    suspend fun fetchKots(baseUrl: String): ApiResult<List<PosKotTicket>> =
        mapRaw(baseUrl, "/api/pos/kot", "GET") { StayOsJsonParser.parseKots(it) }

    suspend fun submitKotAction(
        baseUrl: String,
        orderId: String,
        action: String, // "SEND" or "HOLD"
        kotId: String? = null,
        idempotencyKey: String
    ): ApiResult<String> {
        val method = if (kotId == null) "POST" else "PATCH"
        val body = JSONObject().apply {
            put("orderId", orderId)
            if (kotId != null) put("kotId", kotId)
            put("action", action)
            put("clientRequestId", idempotencyKey)
        }
        return mapRaw(baseUrl, "/api/pos/kot", method, jsonBody = body, idempotencyKey = idempotencyKey) { it }
    }

    suspend fun fetchBills(baseUrl: String): ApiResult<List<PosBill>> =
        mapRaw(baseUrl, "/api/pos/bill", "GET") { StayOsJsonParser.parseBills(it) }

    suspend fun createBillForOrder(baseUrl: String, orderId: String, idempotencyKey: String): ApiResult<String> {
        val body = JSONObject().apply {
            put("orderId", orderId)
            put("clientRequestId", idempotencyKey)
        }
        return mapRaw(baseUrl, "/api/pos/bill", "POST", jsonBody = body, idempotencyKey = idempotencyKey) { it }
    }

    suspend fun fetchPayments(baseUrl: String): ApiResult<List<PosPayment>> =
        mapRaw(baseUrl, "/api/pos/payment", "GET") { StayOsJsonParser.parsePayments(it) }

    suspend fun recordPayment(
        baseUrl: String,
        billId: String,
        method: String,
        amountTzs: Double,
        reference: String,
        idempotencyKey: String
    ): ApiResult<String> {
        val body = JSONObject().apply {
            put("billId", billId)
            put("method", method)
            put("paymentMethod", method)
            put("amount", amountTzs)
            if (reference.isNotBlank()) put("reference", reference)
            put("clientRequestId", idempotencyKey)
        }
        return mapRaw(baseUrl, "/api/pos/payment", "POST", jsonBody = body, idempotencyKey = idempotencyKey) { it }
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
    ): ApiResult<String> {
        val body = JSONObject().apply {
            put("taskId", taskId)
            put("assignmentId", taskId)
            put("action", action)
            if (note.isNotBlank()) put("note", note)
            put("clientRequestId", idempotencyKey)
        }
        return mapRaw(baseUrl, "/api/essential/housekeeping/worker/queue", "POST", jsonBody = body, idempotencyKey = idempotencyKey) { it }
    }

    suspend fun fetchHousekeepingDispatch(baseUrl: String): ApiResult<Pair<List<HousekeepingRoom>, List<HousekeepingTask>>> =
        mapRaw(baseUrl, "/api/essential/housekeeping/dispatch", "GET") {
            StayOsJsonParser.parseHousekeepingRooms(it) to StayOsJsonParser.parseHousekeepingTasks(it)
        }

    suspend fun updateHousekeepingRoom(
        baseUrl: String,
        roomId: String,
        action: String, // e.g. "SET_CONDITION", "MARK_OUT_OF_ORDER", "REOPEN"
        condition: String?,
        reason: String,
        idempotencyKey: String
    ): ApiResult<String> {
        val body = JSONObject().apply {
            put("roomId", roomId)
            put("action", action)
            if (!condition.isNullOrBlank()) put("condition", condition)
            if (reason.isNotBlank()) {
                put("reason", reason)
                put("note", reason)
            }
            put("clientRequestId", idempotencyKey)
        }
        return mapRaw(baseUrl, "/api/essential/housekeeping/rooms", "PATCH", jsonBody = body, idempotencyKey = idempotencyKey) { it }
    }

    // --- Boss Reporting ---

    suspend fun fetchHotelPerformanceReport(baseUrl: String): ApiResult<ReportSection> =
        mapRaw(baseUrl, "/api/essential/reports/hotel-performance", "GET") {
            StayOsJsonParser.parseReportSection("Hotel Performance", it)
        }

    suspend fun fetchFrontOfficeReports(baseUrl: String): ApiResult<ReportSection> =
        mapRaw(baseUrl, "/api/essential/front-office/reports", "GET") {
            StayOsJsonParser.parseReportSection("Front Office Reports", it)
        }

    suspend fun fetchPosSalesReport(baseUrl: String): ApiResult<ReportSection> =
        mapRaw(baseUrl, "/api/pos/reports/sales", "GET") {
            StayOsJsonParser.parseReportSection("POS Sales Report", it)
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
                recordTrace(route, method, res.statusCode, res.rawBody)
                runCatching { mapper(res.data) }
                    .fold(
                        onSuccess = { ApiResult.Success(it, res.statusCode, res.rawBody) },
                        onFailure = { ApiResult.Failure(res.statusCode, "Response parse issue on $route: ${it.message}", res.rawBody) }
                    )
            }
            is ApiResult.Failure -> {
                recordTrace(route, method, res.statusCode, res.rawBody.ifBlank { res.message })
                res
            }
        }
    }
}
