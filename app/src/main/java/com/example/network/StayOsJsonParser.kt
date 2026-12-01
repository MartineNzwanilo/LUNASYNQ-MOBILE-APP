package com.example.network

import com.example.model.HousekeepingRoom
import com.example.model.HousekeepingTask
import com.example.model.PosBill
import com.example.model.PosCategory
import com.example.model.PosKotTicket
import com.example.model.PosModifierGroup
import com.example.model.PosModifierLink
import com.example.model.PosModifierOption
import com.example.model.PosOrder
import com.example.model.PosOrderLineItem
import com.example.model.PosOutlet
import com.example.model.PosPayment
import com.example.model.PosProduct
import com.example.model.PosTable
import com.example.model.PosTaxItem
import com.example.model.ReportSection
import com.example.model.ServerSession
import com.example.model.StayOsModule
import com.example.util.TanzaniaFormatters
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tolerant JSON mapper for LunaSynq route handlers.
 * Derives UI access strictly from explicit server-returned permissions/modules
 * (never guessing from role-name text) and preserves server-computed totals.
 */
object StayOsJsonParser {

    fun parseSession(rawJson: String, fallbackUsername: String = ""): ServerSession {
        val root = JSONObject(rawJson)
        val userObj = root.optJSONObject("user")
            ?: root.optJSONObject("staff")
            ?: root.optJSONObject("session")?.optJSONObject("user")
            ?: root
        val propertyObj = root.optJSONObject("property")
            ?: root.optJSONObject("activeProperty")
            ?: root.optJSONObject("hotel")

        val username = userObj.firstNonBlank("username", "email", "handle") ?: fallbackUsername
        val displayName = userObj.firstNonBlank("name", "fullName", "displayName", "username") ?: username
        val userId = userObj.firstNonBlank("id", "userId", "staffId")
            ?: root.firstNonBlank("userId", "actorId", "staffId")
        val role = userObj.firstNonBlank("role", "roleName", "userRole") ?: root.firstNonBlank("role") ?: ""

        // Collect ONLY explicit permissions and module declarations — never role-name strings.
        val perms = mutableListOf<String>()
        collectStrings(root.opt("permissions"), perms)
        collectStrings(userObj.opt("permissions"), perms)
        collectStrings(root.optJSONObject("session")?.opt("permissions"), perms)
        collectStrings(root.opt("modules"), perms)
        collectStrings(userObj.opt("modules"), perms)
        collectStrings(root.opt("allowedModules"), perms)
        collectStrings(userObj.opt("allowedModules"), perms)

        val distinctPerms = perms.distinct()
        val access = deriveExplicitAccess(
            distinctPerms,
            root,
            userObj,
            hasServerFullAccess = root.optBoolean("fullAccess", userObj.optBoolean("fullAccess", false))
        )

        val propertyName = propertyObj?.firstNonBlank("name", "title", "propertyName")
            ?: root.firstNonBlank("propertyName", "hotelName")
            ?: "LunaSynq Property"
        val propertyId = propertyObj?.firstNonBlank("id", "propertyId") ?: root.firstNonBlank("propertyId")
        val businessDate = propertyObj?.firstNonBlank("businessDate", "currentBusinessDate", "auditDate")
            ?: root.firstNonBlank("businessDate", "currentBusinessDate", "auditDate")
        val tz = propertyObj?.firstNonBlank("timezone", "timeZone", "tz")
            ?: root.firstNonBlank("timezone", "timeZone")
            ?: TanzaniaFormatters.DEFAULT_TIMEZONE
        val training = root.optBoolean("trainingMode", false) ||
            root.optBoolean("isTrainingMode", false) ||
            root.optBoolean("isTraining", false) ||
            (propertyObj?.optBoolean("trainingMode", false) == true) ||
            (propertyObj?.optBoolean("isTraining", false) == true)

        return ServerSession(
            isAuthenticated = true,
            userId = userId,
            username = username,
            displayName = displayName,
            serverRole = role,
            rawPermissions = distinctPerms,
            allowedModules = access.modules,
            canAccessHkDispatch = access.hkDispatch,
            canManageHkRooms = access.hkRooms,
            canAccessAdminSetup = access.adminSetup,
            propertyId = propertyId,
            propertyName = propertyName,
            businessDate = businessDate,
            timeZoneId = tz,
            isTrainingMode = training
        )
    }

    private data class ExplicitAccess(
        val modules: Set<StayOsModule>,
        val hkDispatch: Boolean,
        val hkRooms: Boolean,
        val adminSetup: Boolean
    )

    private fun deriveExplicitAccess(
        perms: List<String>,
        root: JSONObject,
        userObj: JSONObject,
        hasServerFullAccess: Boolean
    ): ExplicitAccess {
        val tokens = perms.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val modules = mutableSetOf<StayOsModule>()
        var hkDispatch = false
        var hkRooms = false
        var adminSetup = false

        // Login and PIN-login return this server-calculated authorization flag.
        // Do not infer access from the role label: consume the trusted API result.
        if (hasServerFullAccess) {
            return ExplicitAccess(
                modules = StayOsModule.entries.toSet(),
                hkDispatch = true,
                hkRooms = true,
                adminSetup = true
            )
        }

        // 1. Explicit module booleans returned by server
        val moduleObjs = listOfNotNull(
            root.optJSONObject("allowedModules"),
            root.optJSONObject("modules"),
            userObj.optJSONObject("allowedModules"),
            userObj.optJSONObject("modules")
        )
        for (obj in moduleObjs) {
            if (obj.optBoolean("pos", false) || obj.optBoolean("waiterPos", false) || obj.optBoolean("waiter_pos", false)) {
                modules.add(StayOsModule.WAITER_POS)
            }
            if (obj.optBoolean("housekeeping", false)) {
                modules.add(StayOsModule.HOUSEKEEPING)
            }
            if (obj.optBoolean("housekeepingDispatch", false) || obj.optBoolean("housekeeping_dispatch", false)) {
                modules.add(StayOsModule.HOUSEKEEPING)
                hkDispatch = true
            }
            if (obj.optBoolean("housekeepingRooms", false) || obj.optBoolean("housekeeping_rooms", false)) {
                modules.add(StayOsModule.HOUSEKEEPING)
                hkRooms = true
            }
            if (obj.optBoolean("reports", false) || obj.optBoolean("bossReports", false) || obj.optBoolean("boss_reports", false)) {
                modules.add(StayOsModule.BOSS_REPORTING)
            }
            if (obj.optBoolean("admin", false) || obj.optBoolean("diagnostics", false) || obj.optBoolean("deviceSetup", false)) {
                adminSetup = true
            }
        }

        // 2. Explicit permission strings returned by server (never role-name text)
        for (t in tokens) {
            if (t == "*" || t == "*:*" || t == "all") {
                modules.addAll(StayOsModule.entries)
                hkDispatch = true
                hkRooms = true
                adminSetup = true
                continue
            }

            // Waiter POS permissions
            if (
                t == "pos" || t == "waiter_pos" || t == "waiterpos" ||
                t.startsWith("pos:") || t.startsWith("pos.") ||
                t.startsWith("restaurant:") || t.startsWith("restaurant.") ||
                t == "orders:write" || t == "kot:write" || t == "bill:write" || t == "payment:write"
            ) {
                modules.add(StayOsModule.WAITER_POS)
            }

            // Housekeeping permissions
            if (t == "housekeeping" || t.startsWith("housekeeping:") || t.startsWith("housekeeping.") || t.startsWith("hk:") || t.startsWith("hk.")) {
                modules.add(StayOsModule.HOUSEKEEPING)
            }
            if (
                t == "housekeeping:*" || t == "hk:*" ||
                t.contains("housekeeping:dispatch") || t.contains("housekeeping.dispatch") || t.contains("hk:dispatch") ||
                t.contains("housekeeping:supervisor") || t.contains("housekeeping.supervisor") ||
                t.contains("housekeeping:manage") || t.contains("housekeeping.manage") ||
                t.contains("housekeeping:assign") || t.contains("housekeeping.assign")
            ) {
                modules.add(StayOsModule.HOUSEKEEPING)
                hkDispatch = true
            }
            if (
                t == "housekeeping:*" || t == "hk:*" ||
                t.contains("housekeeping:rooms") || t.contains("housekeeping.rooms") ||
                t.contains("housekeeping:room") || t.contains("housekeeping.room") ||
                t.contains("housekeeping:ooo") || t.contains("housekeeping:manage") ||
                t.contains("housekeeping:supervisor")
            ) {
                modules.add(StayOsModule.HOUSEKEEPING)
                hkRooms = true
            }

            // Reports permissions
            if (
                t == "reports" || t == "boss_reports" || t == "bossreports" ||
                t.startsWith("reports:") || t.startsWith("reports.") ||
                t.startsWith("report:") || t.startsWith("report.") ||
                t.contains("hotel_performance") || t.contains("hotel-performance") ||
                t.contains("front_office.reports") || t.contains("front-office:reports") ||
                t.contains("pos:reports") || t.contains("pos.reports") ||
                t.contains("pos_sales_report")
            ) {
                modules.add(StayOsModule.BOSS_REPORTING)
            }

            // Admin setup & connection diagnostics permissions
            if (
                t == "admin:*" || t == "system:config" || t == "device:setup" ||
                t.startsWith("admin:") || t.startsWith("admin.") ||
                t.contains("diagnostics") || t.contains("server_setup") || t.contains("settings:server")
            ) {
                adminSetup = true
            }
        }

        return ExplicitAccess(
            modules = modules,
            hkDispatch = hkDispatch,
            hkRooms = hkRooms,
            adminSetup = adminSetup
        )
    }

    fun parseProductsAndOutlets(rawJson: String): Pair<List<PosProduct>, List<PosOutlet>> {
        val arr = extractArray(rawJson, "products", "items", "data", "menu")
        val products = mutableListOf<PosProduct>()
        val outlets = linkedMapOf<String, PosOutlet>()

        val rootObj = runCatching { JSONObject(rawJson) }.getOrNull()
        val outletArr = rootObj?.optJSONArray("outlets") ?: rootObj?.optJSONArray("revenueCenters")
        if (outletArr != null) {
            for (i in 0 until outletArr.length()) {
                val o = outletArr.optJSONObject(i) ?: continue
                val id = o.firstNonBlank("id", "outletId") ?: continue
                val name = o.firstNonBlank("name", "title") ?: "Outlet $id"
                outlets[id] = PosOutlet(id, name, o.firstNonBlank("menuSurface", "surface"))
            }
        }

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.firstNonBlank("id", "productId") ?: continue
            val name = obj.firstNonBlank("name", "title", "productName") ?: "Item $id"
            val outletId = obj.firstNonBlank("outletId", "revenueCenterId")
                ?: obj.optJSONObject("outlet")?.firstNonBlank("id")
            val outletName = obj.firstNonBlank("outletName", "revenueCenterName")
                ?: obj.optJSONObject("outlet")?.firstNonBlank("name")
            if (outletId != null && !outlets.containsKey(outletId)) {
                outlets[outletId] = PosOutlet(outletId, outletName ?: "Outlet $outletId")
            }
            products.add(
                PosProduct(
                    id = id,
                    name = name,
                    categoryId = obj.firstNonBlank("categoryId") ?: obj.optJSONObject("category")?.firstNonBlank("id"),
                    categoryName = obj.firstNonBlank("categoryName") ?: obj.optJSONObject("category")?.firstNonBlank("name"),
                    outletId = outletId,
                    menuSurface = obj.firstNonBlank("menuSurface", "surface"),
                    catalogPriceTzs = obj.firstDouble("price", "unitPrice", "sellingPrice", "priceTzs"),
                    isAvailable = obj.optBoolean("isAvailable", obj.optBoolean("available", obj.optBoolean("active", true))),
                    sku = obj.firstNonBlank("sku", "code")
                )
            )
        }
        return products to outlets.values.toList()
    }

    fun parseCategories(rawJson: String): List<PosCategory> {
        val arr = extractArray(rawJson, "categories", "items", "data")
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.firstNonBlank("id", "categoryId") ?: continue
                val name = obj.firstNonBlank("name", "title") ?: continue
                add(PosCategory(id, name))
            }
        }
    }

    fun parseModifierGroups(rawJson: String): List<PosModifierGroup> {
        val arr = extractArray(rawJson, "groups", "modifierGroups", "items", "data")
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.firstNonBlank("id", "groupId") ?: continue
                val name = obj.firstNonBlank("name", "title") ?: "Modifiers"
                val optsArr = obj.optJSONArray("options") ?: obj.optJSONArray("modifiers") ?: obj.optJSONArray("items") ?: JSONArray()
                val options = buildList {
                    for (j in 0 until optsArr.length()) {
                        val opt = optsArr.optJSONObject(j) ?: continue
                        val optId = opt.firstNonBlank("id", "modifierId") ?: continue
                        add(
                            PosModifierOption(
                                id = optId,
                                name = opt.firstNonBlank("name", "title") ?: optId,
                                priceTzs = opt.firstDouble("price", "priceDelta", "extraPrice")
                            )
                        )
                    }
                }
                add(
                    PosModifierGroup(
                        id = id,
                        name = name,
                        required = obj.optBoolean("required", obj.optBoolean("isRequired", false)),
                        maxSelect = obj.optInt("maxSelect", 0).takeIf { it > 0 },
                        options = options
                    )
                )
            }
        }
    }

    fun parseModifierLinks(rawJson: String): List<PosModifierLink> {
        val arr = extractArray(rawJson, "links", "modifierLinks", "items", "data")
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val prodId = obj.firstNonBlank("productId", "menuItemId") ?: continue
                val groupId = obj.firstNonBlank("groupId", "modifierGroupId") ?: continue
                add(PosModifierLink(prodId, groupId))
            }
        }
    }

    fun parseTables(rawJson: String): List<PosTable> {
        val arr = extractArray(rawJson, "tables", "items", "data")
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.firstNonBlank("id", "tableId") ?: continue
                add(
                    PosTable(
                        id = id,
                        name = obj.firstNonBlank("name", "tableNo", "tableNumber", "label") ?: "Table $id",
                        tableNo = obj.firstNonBlank("tableNo", "tableNumber", "number"),
                        area = obj.firstNonBlank("area", "section", "outletName"),
                        status = (obj.firstNonBlank("status", "state") ?: "AVAILABLE").uppercase(),
                        seats = obj.optInt("seats", obj.optInt("capacity", 0)).takeIf { it > 0 },
                        activeOrderId = obj.firstNonBlank("activeOrderId", "orderId")
                    )
                )
            }
        }
    }

    fun parseTaxes(rawJson: String): List<PosTaxItem> {
        val arr = extractArray(rawJson, "taxes", "items", "data")
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.firstNonBlank("id", "taxId") ?: i.toString()
                add(
                    PosTaxItem(
                        id = id,
                        name = obj.firstNonBlank("name", "label") ?: "Tax",
                        ratePercent = obj.firstDouble("rate", "ratePercent", "percentage"),
                        inclusive = if (obj.has("inclusive")) obj.optBoolean("inclusive") else null
                    )
                )
            }
        }
    }

    fun parseOrders(rawJson: String): List<PosOrder> {
        val arr = extractArray(rawJson, "orders", "items", "data")
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(parseSingleOrderObj(obj))
            }
        }
    }

    fun parseSingleOrder(rawJson: String): PosOrder? {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        val orderObj = root.optJSONObject("order") ?: root.optJSONObject("data") ?: root
        if (!orderObj.has("id") && !orderObj.has("orderId") && !orderObj.has("orderNumber")) return null
        return parseSingleOrderObj(orderObj)
    }

    private fun parseSingleOrderObj(obj: JSONObject): PosOrder {
        val id = obj.firstNonBlank("id", "orderId") ?: ""
        val linesArr = obj.optJSONArray("lines") ?: obj.optJSONArray("items") ?: obj.optJSONArray("orderItems") ?: JSONArray()
        val parsedLines = mutableListOf<PosOrderLineItem>()
        val lineStrings = mutableListOf<String>()
        for (j in 0 until linesArr.length()) {
            val line = linesArr.optJSONObject(j) ?: continue
            val lineId = line.firstNonBlank("id", "itemId", "orderItemId", "lineId") ?: ""
            val qty = line.optInt("quantity", line.optInt("qty", 1))
            val name = line.firstNonBlank("productName", "name", "title")
                ?: line.optJSONObject("product")?.firstNonBlank("name")
                ?: "Item"
            val kotStatus = line.firstNonBlank("kotStatus", "kitchenStatus", "status")?.uppercase()
            val lineTotal = line.firstDouble("total", "lineTotal", "amount")
            if (lineId.isNotBlank()) {
                parsedLines.add(
                    PosOrderLineItem(
                        id = lineId,
                        productName = name,
                        quantity = qty,
                        kotStatus = kotStatus,
                        lineTotalTzs = lineTotal
                    )
                )
            }
            lineStrings.add("${qty}x $name")
        }
        return PosOrder(
            id = id,
            orderNumber = obj.firstNonBlank("orderNumber", "number", "code") ?: id.take(8),
            outletId = obj.firstNonBlank("outletId", "revenueCenterId"),
            tableId = obj.firstNonBlank("tableId"),
            tableName = obj.firstNonBlank("tableName") ?: obj.optJSONObject("table")?.firstNonBlank("name"),
            status = (obj.firstNonBlank("status", "state") ?: "OPEN").uppercase(),
            serverSubtotalTzs = obj.firstDouble("subtotal", "subtotalAmount", "netAmount"),
            serverTaxTzs = obj.firstDouble("tax", "taxAmount", "vatAmount"),
            serverTotalTzs = obj.firstDouble("total", "totalAmount", "grandTotal"),
            createdAt = obj.firstNonBlank("createdAt", "updatedAt"),
            lines = parsedLines,
            linesSummary = lineStrings
        )
    }

    fun parseKots(rawJson: String): List<PosKotTicket> {
        val arr = extractArray(rawJson, "kots", "tickets", "items", "data")
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.firstNonBlank("id", "kotId") ?: continue
                val itemsArr = obj.optJSONArray("items") ?: obj.optJSONArray("lines") ?: JSONArray()
                val items = buildList {
                    for (j in 0 until itemsArr.length()) {
                        val item = itemsArr.optJSONObject(j) ?: continue
                        val qty = item.optInt("quantity", item.optInt("qty", 1))
                        val name = item.firstNonBlank("name", "productName", "title") ?: "Item"
                        add("${qty}x $name")
                    }
                }
                add(
                    PosKotTicket(
                        id = id,
                        orderId = obj.firstNonBlank("orderId"),
                        ticketNumber = obj.firstNonBlank("ticketNumber", "kotNumber", "number") ?: id.take(8),
                        tableName = obj.firstNonBlank("tableName") ?: obj.optJSONObject("table")?.firstNonBlank("name"),
                        status = (obj.firstNonBlank("status", "state") ?: "PENDING").uppercase(),
                        station = obj.firstNonBlank("station", "kitchenStation"),
                        itemsSummary = items,
                        createdAt = obj.firstNonBlank("createdAt")
                    )
                )
            }
        }
    }

    fun parseBills(rawJson: String): List<PosBill> {
        val arr = extractArray(rawJson, "bills", "items", "data")
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.firstNonBlank("id", "billId") ?: continue
                add(
                    PosBill(
                        id = id,
                        billNumber = obj.firstNonBlank("billNumber", "number") ?: id.take(8),
                        orderId = obj.firstNonBlank("orderId"),
                        tableName = obj.firstNonBlank("tableName") ?: obj.optJSONObject("table")?.firstNonBlank("name"),
                        status = (obj.firstNonBlank("status", "state") ?: "UNPAID").uppercase(),
                        serverSubtotalTzs = obj.firstDouble("subtotal", "subtotalAmount"),
                        serverTaxTzs = obj.firstDouble("tax", "taxAmount"),
                        serverTotalTzs = obj.firstDouble("total", "totalAmount", "grandTotal"),
                        balanceDueTzs = obj.firstDouble("balanceDue", "amountDue", "balance"),
                        createdAt = obj.firstNonBlank("createdAt")
                    )
                )
            }
        }
    }

    fun parsePayments(rawJson: String): List<PosPayment> {
        val arr = extractArray(rawJson, "payments", "items", "data")
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.firstNonBlank("id", "paymentId") ?: continue
                add(
                    PosPayment(
                        id = id,
                        billId = obj.firstNonBlank("billId"),
                        method = (obj.firstNonBlank("method", "paymentMethod", "tenderType") ?: "PAYMENT").uppercase(),
                        amountTzs = obj.firstDouble("amount", "amountPaid", "total"),
                        status = (obj.firstNonBlank("status", "state") ?: "POSTED").uppercase(),
                        reference = obj.firstNonBlank("reference", "receiptNumber", "transactionRef"),
                        createdAt = obj.firstNonBlank("createdAt")
                    )
                )
            }
        }
    }

    fun parseHousekeepingRooms(rawJson: String): List<HousekeepingRoom> {
        val arr = extractArray(rawJson, "rooms", "items", "data")
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.firstNonBlank("id", "roomId") ?: obj.firstNonBlank("roomNo", "roomNumber") ?: continue
                val roomNo = obj.firstNonBlank("roomNo", "roomNumber", "number", "name") ?: id
                add(
                    HousekeepingRoom(
                        id = id,
                        roomNumber = roomNo,
                        floor = obj.firstNonBlank("floor", "wing"),
                        roomType = obj.firstNonBlank("roomType", "type", "category"),
                        condition = (obj.firstNonBlank("condition", "hkStatus", "housekeepingStatus", "status") ?: "UNKNOWN").uppercase(),
                        occupancyStatus = obj.firstNonBlank("occupancyStatus", "frontOfficeStatus", "foStatus")?.uppercase(),
                        outOfOrder = obj.optBoolean("outOfOrder", obj.optBoolean("isOutOfOrder", false)),
                        assignedTo = obj.firstNonBlank("assignedToName", "assignedTo") ?: obj.optJSONObject("assignee")?.firstNonBlank("name"),
                        notes = obj.firstNonBlank("notes", "remark")
                    )
                )
            }
        }
    }

    fun parseHousekeepingTasks(rawJson: String): List<HousekeepingTask> {
        val arr = extractArray(rawJson, "queue", "tasks", "assignments", "items", "data")
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.firstNonBlank("id", "taskId", "assignmentId") ?: continue
                val roomObj = obj.optJSONObject("room")
                add(
                    HousekeepingTask(
                        id = id,
                        roomId = obj.firstNonBlank("roomId") ?: roomObj?.firstNonBlank("id") ?: id,
                        roomNumber = obj.firstNonBlank("roomNo", "roomNumber")
                            ?: roomObj?.firstNonBlank("roomNo", "roomNumber", "number")
                            ?: "Room",
                        taskType = (obj.firstNonBlank("taskType", "type", "action") ?: "CLEANING").uppercase(),
                        status = (obj.firstNonBlank("status", "state") ?: "PENDING").uppercase(),
                        priority = obj.firstNonBlank("priority")?.uppercase(),
                        assignedUserId = obj.firstNonBlank("assignedUserId", "workerId", "userId"),
                        assignedUsername = obj.firstNonBlank("assignedUsername", "workerName", "assigneeName"),
                        notes = obj.firstNonBlank("notes", "remarks"),
                        updatedAt = obj.firstNonBlank("updatedAt", "createdAt")
                    )
                )
            }
        }
    }

    fun parseReportSection(
        title: String,
        rawJson: String,
        requestedFromDate: String? = null,
        requestedToDate: String? = null
    ): ReportSection {
        val trimmed = rawJson.trim()
        val root = runCatching { JSONObject(trimmed) }.getOrNull()
        if (root == null) {
            // Handle top-level JSON array response gracefully as breakdown rows
            val arr = runCatching { JSONArray(trimmed) }.getOrNull()
            val rows = if (arr != null) parseBreakdownArray(arr) else emptyList()
            return ReportSection(
                title = title,
                fromDate = requestedFromDate,
                toDate = requestedToDate,
                breakdownRows = rows
            )
        }

        val payload = root.optJSONObject("report")
            ?: root.optJSONObject("summary")
            ?: root.optJSONObject("data")
            ?: root
        val businessDate = root.firstNonBlank("businessDate", "auditDate")
            ?: payload.firstNonBlank("businessDate", "auditDate")
        val fromDate = root.firstNonBlank("fromDate", "startDate", "from")
            ?: payload.firstNonBlank("fromDate", "startDate", "from")
            ?: requestedFromDate
        val toDate = root.firstNonBlank("toDate", "endDate", "to")
            ?: payload.firstNonBlank("toDate", "endDate", "to")
            ?: requestedToDate

        val metrics = mutableListOf<Pair<String, String>>()
        val breakdownRows = mutableListOf<Map<String, String>>()

        extractReportNodes(payload, prefix = "", metrics = metrics, breakdownRows = breakdownRows)
        // If root also has top-level summary/totals objects outside `data` or `report`, check common keys
        if (payload !== root) {
            for (extraKey in listOf("totals", "kpis", "metrics")) {
                root.optJSONObject(extraKey)?.let {
                    extractReportNodes(it, prefix = "", metrics = metrics, breakdownRows = breakdownRows)
                }
            }
        }

        return ReportSection(
            title = title,
            businessDate = businessDate,
            fromDate = fromDate,
            toDate = toDate,
            metrics = metrics.distinctBy { it.first },
            breakdownRows = breakdownRows
        )
    }

    private fun extractReportNodes(
        obj: JSONObject,
        prefix: String,
        metrics: MutableList<Pair<String, String>>,
        breakdownRows: MutableList<Map<String, String>>,
        depth: Int = 0
    ) {
        if (depth > 2) return
        val skipKeys = setOf("businessDate", "auditDate", "raw", "fromDate", "toDate", "startDate", "endDate", "from", "to", "ok", "success")
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key in skipKeys) continue
            val label = if (prefix.isBlank()) prettifyKey(key) else "$prefix • ${prettifyKey(key)}"
            when (val value = obj.opt(key)) {
                is Number -> {
                    metrics.add(label to formatServerNumericMetric(key, value.toDouble()))
                }
                is Boolean -> {
                    metrics.add(label to if (value) "Yes" else "No")
                }
                is String -> {
                    if (value.isNotBlank() && value.length <= 64) {
                        metrics.add(label to value)
                    }
                }
                is JSONObject -> {
                    extractReportNodes(value, prefix = if (prefix.isBlank()) prettifyKey(key) else label, metrics = metrics, breakdownRows = breakdownRows, depth = depth + 1)
                }
                is JSONArray -> {
                    breakdownRows.addAll(parseBreakdownArray(value))
                }
            }
        }
    }

    private fun parseBreakdownArray(arr: JSONArray): List<Map<String, String>> {
        val out = mutableListOf<Map<String, String>>()
        for (i in 0 until minOf(arr.length(), 40)) {
            val rowObj = arr.optJSONObject(i) ?: continue
            val rowMap = linkedMapOf<String, String>()
            val rKeys = rowObj.keys()
            while (rKeys.hasNext()) {
                val rk = rKeys.next()
                val rv = rowObj.opt(rk)
                if (rv is Number) {
                    rowMap[prettifyKey(rk)] = formatServerNumericMetric(rk, rv.toDouble())
                } else if (rv is String && rv.isNotBlank() && rv.length <= 64) {
                    rowMap[prettifyKey(rk)] = rv
                }
            }
            if (rowMap.isNotEmpty()) out.add(rowMap)
        }
        return out
    }

    private fun formatServerNumericMetric(key: String, value: Double): String {
        val lower = key.lowercase()
        return when {
            (lower.contains("rate") && lower.contains("occ")) || lower.contains("percent") || lower.contains("pct") ->
                TanzaniaFormatters.formatPercent(value)
            lower.contains("rev") || lower.contains("sales") || lower.contains("amount") ||
                (lower.contains("total") && !lower.contains("rooms") && !lower.contains("count") && !lower.contains("orders") && !lower.contains("nights") && !lower.contains("guests")) ||
                lower.contains("adr") || lower.contains("revpar") || lower.contains("tax") ||
                lower.contains("cash") || lower.contains("card") || lower.contains("mobile") || lower.contains("net") || lower.contains("gross") ->
                TanzaniaFormatters.formatTzs(value)
            value % 1.0 == 0.0 -> value.toLong().toString()
            else -> String.format("%.2f", value)
        }
    }

    private fun prettifyKey(raw: String): String {
        return raw.replace(Regex("([a-z])([A-Z])"), "$1 $2")
            .replace("_", " ")
            .replaceFirstChar { it.uppercase() }
    }

    private fun extractArray(rawJson: String, vararg candidateKeys: String): JSONArray {
        val trimmed = rawJson.trim()
        if (trimmed.startsWith("[")) {
            return runCatching { JSONArray(trimmed) }.getOrDefault(JSONArray())
        }
        val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return JSONArray()
        for (key in candidateKeys) {
            val arr = obj.optJSONArray(key)
            if (arr != null) return arr
        }
        val dataObj = obj.optJSONObject("data")
        if (dataObj != null) {
            for (key in candidateKeys) {
                val arr = dataObj.optJSONArray(key)
                if (arr != null) return arr
            }
        }
        return JSONArray()
    }

    private fun collectStrings(raw: Any?, out: MutableList<String>) {
        when (raw) {
            is JSONArray -> {
                for (i in 0 until raw.length()) {
                    val item = raw.opt(i)
                    if (item is String && item.isNotBlank()) out.add(item)
                    else if (item is JSONObject) {
                        item.firstNonBlank("code", "name", "key", "permission")?.let { out.add(it) }
                    }
                }
            }
            is JSONObject -> {
                val keys = raw.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (raw.optBoolean(k, false)) out.add(k)
                }
            }
            is String -> if (raw.isNotBlank()) out.add(raw)
        }
    }

    private fun JSONObject.firstNonBlank(vararg keys: String): String? {
        for (k in keys) {
            if (has(k) && !isNull(k)) {
                val v = optString(k, "").trim()
                if (v.isNotEmpty() && v != "null") return v
            }
        }
        return null
    }

    private fun JSONObject.firstDouble(vararg keys: String): Double? {
        for (k in keys) {
            if (has(k) && !isNull(k)) {
                val v = opt(k)
                when (v) {
                    is Number -> return v.toDouble()
                    is String -> v.toDoubleOrNull()?.let { return it }
                }
            }
        }
        return null
    }
}
