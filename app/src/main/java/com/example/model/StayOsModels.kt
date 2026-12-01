package com.example.model

enum class StayOsModule(val label: String) {
    WAITER_POS("Waiter POS"),
    HOUSEKEEPING("Housekeeping"),
    BOSS_REPORTING("Reports")
}

data class ServerSession(
    val isAuthenticated: Boolean = false,
    val userId: String? = null,
    val username: String = "",
    val displayName: String = "",
    val serverRole: String = "",
    val rawPermissions: List<String> = emptyList(),
    val allowedModules: Set<StayOsModule> = emptySet(),
    val canAccessHkDispatch: Boolean = false,
    val canManageHkRooms: Boolean = false,
    val canAccessAdminSetup: Boolean = false,
    val propertyId: String? = null,
    val propertyName: String = "",
    val businessDate: String? = null,
    val timeZoneId: String = "Africa/Dar_es_Salaam",
    val isTrainingMode: Boolean = false
) {
    /** Actor identifier sent to bill/payment routes */
    val actorId: String
        get() = userId?.takeIf { it.isNotBlank() } ?: username.trim()
}

data class PosOutlet(
    val id: String,
    val name: String,
    val menuSurface: String? = null
)

data class PosCategory(
    val id: String,
    val name: String
)

data class PosModifierOption(
    val id: String,
    val name: String,
    val priceTzs: Double? = null
)

data class PosModifierGroup(
    val id: String,
    val name: String,
    val required: Boolean = false,
    val maxSelect: Int? = null,
    val options: List<PosModifierOption> = emptyList()
)

data class PosModifierLink(
    val productId: String,
    val groupId: String
)

data class PosProduct(
    val id: String,
    val name: String,
    val categoryId: String? = null,
    val categoryName: String? = null,
    val outletId: String? = null,
    val menuSurface: String? = null,
    val catalogPriceTzs: Double? = null,
    val isAvailable: Boolean = true,
    val sku: String? = null
)

data class PosTable(
    val id: String,
    val name: String,
    val tableNo: String? = null,
    val area: String? = null,
    val status: String = "AVAILABLE",
    val seats: Int? = null,
    val activeOrderId: String? = null
)

data class DraftOrderLine(
    val productId: String,
    val productName: String,
    val itemCode: String = productId,
    val quantity: Int,
    val modifierIds: List<String> = emptyList(),
    val modifierNames: List<String> = emptyList(),
    val note: String = "",
    val catalogUnitPriceTzs: Double? = null
)

data class DraftOrder(
    val clientRequestId: String,
    val outletId: String,
    val serviceMode: String = "WALK_IN",
    val tableId: String? = null,
    val tableName: String? = null,
    val tableNo: String? = null,
    val guestNote: String = "",
    val lines: List<DraftOrderLine> = emptyList()
)

data class PosOrderLineItem(
    val id: String,
    val productName: String,
    val quantity: Int,
    val kotStatus: String? = null,
    val lineTotalTzs: Double? = null
)

data class PosOrder(
    val id: String,
    val orderNumber: String,
    val outletId: String? = null,
    val tableId: String? = null,
    val tableName: String? = null,
    val status: String = "",
    val serverSubtotalTzs: Double? = null,
    val serverTaxTzs: Double? = null,
    val serverTotalTzs: Double? = null,
    val createdAt: String? = null,
    val lines: List<PosOrderLineItem> = emptyList(),
    val linesSummary: List<String> = emptyList()
)

data class PosKotTicket(
    val id: String,
    val orderId: String? = null,
    val ticketNumber: String,
    val tableName: String? = null,
    val status: String,
    val station: String? = null,
    val itemsSummary: List<String> = emptyList(),
    val createdAt: String? = null
)

data class PosBill(
    val id: String,
    val billNumber: String,
    val orderId: String? = null,
    val tableName: String? = null,
    val status: String,
    val serverSubtotalTzs: Double? = null,
    val serverTaxTzs: Double? = null,
    val serverTotalTzs: Double? = null,
    val balanceDueTzs: Double? = null,
    val createdAt: String? = null
)

data class PosPayment(
    val id: String,
    val billId: String? = null,
    val method: String,
    val amountTzs: Double?,
    val status: String,
    val reference: String? = null,
    val createdAt: String? = null
)

data class PosTaxItem(
    val id: String,
    val name: String,
    val ratePercent: Double? = null,
    val inclusive: Boolean? = null
)

data class HousekeepingRoom(
    val id: String,
    val roomNumber: String,
    val floor: String? = null,
    val roomType: String? = null,
    val condition: String,
    val occupancyStatus: String? = null,
    val outOfOrder: Boolean = false,
    val assignedTo: String? = null,
    val notes: String? = null
)

data class HousekeepingTask(
    val id: String,
    val roomId: String,
    val roomNumber: String,
    val taskType: String,
    val status: String,
    val priority: String? = null,
    val assignedUserId: String? = null,
    val assignedUsername: String? = null,
    val notes: String? = null,
    val updatedAt: String? = null
)

data class ReportSection(
    val title: String,
    val businessDate: String? = null,
    val fromDate: String? = null,
    val toDate: String? = null,
    val metrics: List<Pair<String, String>> = emptyList(),
    val breakdownRows: List<Map<String, String>> = emptyList()
)
