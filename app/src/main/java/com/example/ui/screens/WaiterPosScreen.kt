package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.TableRestaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.PosBill
import com.example.model.PosModifierGroup
import com.example.model.PosOrder
import com.example.model.PosProduct
import com.example.model.PosTable
import com.example.ui.WaiterPosUiState
import com.example.ui.theme.TelemetryMonoStyle
import com.example.util.TanzaniaFormatters

@Composable
fun WaiterPosScreen(
    state: WaiterPosUiState,
    timeZoneId: String,
    onRefresh: () -> Unit,
    onSelectOutlet: (String?) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onSelectTable: (PosTable?) -> Unit,
    onAddLine: (PosProduct, List<String>, List<String>, String) -> Unit,
    onUpdateLineQty: (Int, Int) -> Unit,
    onClearDraft: () -> Unit,
    onSubmitDraftOrder: () -> Unit,
    onKotAction: (String, List<String>, String) -> Unit,
    onCancelOrder: (String) -> Unit,
    onCreateBill: (String) -> Unit,
    onRecordPayment: (String, String, Double, String) -> Unit,
    modifier: Modifier = Modifier
) {
    // 0: Open Checks, 1: Take Order, 2: KOT, 3: Bills
    var activeTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var productForModifiers by remember { mutableStateOf<PosProduct?>(null) }
    var orderForKot by remember { mutableStateOf<Pair<PosOrder, String>?>(null) } // order to mode ("SEND"/"HOLD")
    var billForPayment by remember { mutableStateOf<PosBill?>(null) }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                val tabs = listOf("Checks", "Order", "KOT", "Bills")
                tabs.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                        modifier = Modifier.testTag("pos_subtab_$idx")
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.size(48.dp).testTag("pos_refresh_button")
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh))
                }
            }
        }

        state.lastError?.let { err ->
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        when (activeTab) {
            0 -> OpenChecksTab(
                state = state,
                timeZoneId = timeZoneId,
                onSelectTableToOrder = { table ->
                    onSelectTable(table)
                    activeTab = 1
                },
                onNewWalkInOrder = {
                    onSelectTable(null)
                    activeTab = 1
                },
                onSendKotClick = { order -> orderForKot = order to "SEND" },
                onCreateBill = { orderId ->
                    onCreateBill(orderId)
                    activeTab = 3
                },
                onViewBills = { activeTab = 3 },
                modifier = Modifier.weight(1f)
            )
            1 -> TakeOrderTab(
                state = state,
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                onSelectOutlet = onSelectOutlet,
                onSelectCategory = onSelectCategory,
                onProductTap = { product ->
                    val linkedGroupIds = state.modifierLinks.filter { it.productId == product.id }.map { it.groupId }
                    if (linkedGroupIds.isNotEmpty()) {
                        productForModifiers = product
                    } else {
                        onAddLine(product, emptyList(), emptyList(), "")
                    }
                },
                onUpdateLineQty = onUpdateLineQty,
                onClearDraft = onClearDraft,
                onSubmitDraft = onSubmitDraftOrder,
                modifier = Modifier.weight(1f)
            )
            2 -> KotTab(
                state = state,
                timeZoneId = timeZoneId,
                onKotActionRequest = { order, mode -> orderForKot = order to mode },
                onCancelOrder = onCancelOrder,
                modifier = Modifier.weight(1f)
            )
            3 -> BillsAndPaymentsTab(
                state = state,
                timeZoneId = timeZoneId,
                onPayBill = { billForPayment = it },
                modifier = Modifier.weight(1f)
            )
        }
    }

    productForModifiers?.let { product ->
        val linkedGroupIds = state.modifierLinks.filter { it.productId == product.id }.map { it.groupId }.toSet()
        val groups = state.modifierGroups.filter { it.id in linkedGroupIds }
        ModifierSelectionDialog(
            product = product,
            groups = groups,
            onDismiss = { productForModifiers = null },
            onConfirm = { modIds, modNames, note ->
                onAddLine(product, modIds, modNames, note)
                productForModifiers = null
            }
        )
    }

    orderForKot?.let { (order, initialMode) ->
        KotItemSelectionDialog(
            order = order,
            initialMode = initialMode,
            isSubmitting = state.isSubmittingOrder,
            onDismiss = { orderForKot = null },
            onSubmit = { itemIds, mode ->
                onKotAction(order.id, itemIds, mode)
                orderForKot = null
            }
        )
    }

    billForPayment?.let { bill ->
        PaymentConfirmDialog(
            bill = bill,
            isSubmitting = state.isSubmittingPayment,
            onDismiss = { billForPayment = null },
            onConfirmPay = { method, amount, ref ->
                onRecordPayment(bill.id, method, amount, ref)
                billForPayment = null
            }
        )
    }
}

@Composable
private fun OpenChecksTab(
    state: WaiterPosUiState,
    timeZoneId: String,
    onSelectTableToOrder: (PosTable) -> Unit,
    onNewWalkInOrder: () -> Unit,
    onSendKotClick: (PosOrder) -> Unit,
    onCreateBill: (String) -> Unit,
    onViewBills: () -> Unit,
    modifier: Modifier = Modifier
) {
    val openOrders = remember(state.orders) {
        state.orders.filter { it.status != "CANCELLED" && it.status != "VOID" }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("OPEN CHECKS (${openOrders.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(
                    onClick = onNewWalkInOrder,
                    modifier = Modifier.height(48.dp).testTag("pos_new_order_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Take Order")
                }
            }
        }

        if (openOrders.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Text(
                        text = "No open checks right now. Tap a table below or Take Order to begin.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(openOrders, key = { "chk_${it.id}" }) { order ->
                val hasUnsentLines = order.lines.any { it.kotStatus == null || it.kotStatus == "PENDING" || it.kotStatus == "NEW" }
                val hasBill = state.bills.any { it.orderId == order.id }

                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "${order.tableName ?: "Walk-in"} • #${order.orderNumber}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(order.status, style = TelemetryMonoStyle, color = MaterialTheme.colorScheme.primary)
                        }
                        if (order.linesSummary.isNotEmpty()) {
                            Text(
                                text = order.linesSummary.joinToString(" • "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total: ${TanzaniaFormatters.formatTzs(order.serverTotalTzs)}", style = TelemetryMonoStyle)
                            order.createdAt?.let {
                                Text(
                                    text = TanzaniaFormatters.formatTimeOnly(it, timeZoneId),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Single obvious next action per open check
                        when {
                            hasBill -> {
                                Button(
                                    onClick = onViewBills,
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text("View Bill & Pay")
                                }
                            }
                            hasUnsentLines || order.lines.isNotEmpty() -> {
                                Button(
                                    onClick = { onSendKotClick(order) },
                                    enabled = !state.isSubmittingOrder,
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text(stringResource(R.string.pos_kot_send))
                                }
                            }
                            else -> {
                                Button(
                                    onClick = { onCreateBill(order.id) },
                                    enabled = !state.isSubmittingOrder,
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text(stringResource(R.string.pos_create_bill))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.tables.isNotEmpty()) {
            item {
                Text(
                    text = "TABLES",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            val tableRows = state.tables.chunked(2)
            items(tableRows) { rowPair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowPair.forEach { table ->
                        val isSelected = table.id == state.draftOrder.tableId
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectTableToOrder(table) }
                                .testTag("pos_table_${table.id}"),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Default.TableRestaurant, contentDescription = null, modifier = Modifier.size(18.dp))
                                    if (isSelected) Icon(Icons.Default.Check, contentDescription = "Selected", modifier = Modifier.size(18.dp))
                                }
                                Text(table.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = table.status,
                                    style = TelemetryMonoStyle,
                                    color = if (table.status == "AVAILABLE") MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }
                    if (rowPair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TakeOrderTab(
    state: WaiterPosUiState,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onSelectOutlet: (String?) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onProductTap: (PosProduct) -> Unit,
    onUpdateLineQty: (Int, Int) -> Unit,
    onClearDraft: () -> Unit,
    onSubmitDraft: () -> Unit,
    modifier: Modifier = Modifier
) {
    val filteredProducts = remember(state.products, state.selectedCategoryId, searchQuery) {
        state.products.filter { prod ->
            val catMatch = state.selectedCategoryId == null || prod.categoryId == state.selectedCategoryId
            val queryMatch = searchQuery.isBlank() || prod.name.contains(searchQuery, ignoreCase = true)
            catMatch && queryMatch
        }
    }

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.outlets.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.outlets.forEach { outlet ->
                    FilterChip(
                        selected = state.selectedOutletId == outlet.id,
                        onClick = { onSelectOutlet(outlet.id) },
                        label = { Text(outlet.name) }
                    )
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Search menu items...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("pos_search_input")
        )

        if (state.categories.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.selectedCategoryId == null,
                    onClick = { onSelectCategory(null) },
                    label = { Text("All") }
                )
                state.categories.forEach { cat ->
                    FilterChip(
                        selected = state.selectedCategoryId == cat.id,
                        onClick = { onSelectCategory(cat.id) },
                        label = { Text(cat.name) }
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            if (filteredProducts.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.RestaurantMenu, contentDescription = null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = if (state.isLoading) "Loading menu..." else "No menu items returned by server.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 152.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredProducts, key = { it.id }) { prod ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = prod.isAvailable) { onProductTap(prod) }
                                .testTag("pos_product_${prod.id}"),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = prod.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                prod.categoryName?.let {
                                    Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = TanzaniaFormatters.formatTzs(prod.catalogPriceTzs),
                                    style = TelemetryMonoStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.draftOrder.lines.isNotEmpty() || state.draftOrder.tableName != null) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val tableLabel = state.draftOrder.tableName?.let { "Table: $it" } ?: "Walk-in"
                        Text(
                            text = "Draft (${state.draftOrder.lines.sumOf { it.quantity }} items) • $tableLabel",
                            style = MaterialTheme.typography.titleMedium
                        )
                        TextButton(onClick = onClearDraft) { Text("Clear") }
                    }

                    if (state.draftOrder.lines.isNotEmpty()) {
                        LazyColumn(modifier = Modifier.height(minOf(120, state.draftOrder.lines.size * 42).dp)) {
                            itemsIndexed(state.draftOrder.lines) { idx, line ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(line.productName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (line.modifierNames.isNotEmpty()) {
                                            Text(line.modifierNames.joinToString(", "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { onUpdateLineQty(idx, -1) }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.Remove, contentDescription = "Decrease quantity")
                                        }
                                        Text("${line.quantity}", style = TelemetryMonoStyle)
                                        IconButton(onClick = { onUpdateLineQty(idx, 1) }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.Add, contentDescription = "Increase quantity")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = stringResource(R.string.pos_server_totals_note),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = onSubmitDraft,
                        enabled = !state.isSubmittingOrder && state.draftOrder.lines.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pos_submit_order_button")
                    ) {
                        if (state.isSubmittingOrder) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.size(8.dp))
                        } else {
                            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                        }
                        Text(stringResource(R.string.pos_submit_order))
                    }
                }
            }
        }
    }
}

@Composable
private fun KotTab(
    state: WaiterPosUiState,
    timeZoneId: String,
    onKotActionRequest: (PosOrder, String) -> Unit,
    onCancelOrder: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        if (state.orders.isEmpty() && state.kots.isEmpty()) {
            item {
                Text("No active orders or KOT tickets.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(state.orders, key = { "kot_ord_${it.id}" }) { order ->
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${order.tableName ?: "Walk-in"} • Order #${order.orderNumber}", style = MaterialTheme.typography.titleMedium)
                        Text(order.status, style = TelemetryMonoStyle, color = MaterialTheme.colorScheme.primary)
                    }
                    if (order.linesSummary.isNotEmpty()) {
                        Text(order.linesSummary.joinToString(" • "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total: ${TanzaniaFormatters.formatTzs(order.serverTotalTzs)}", style = TelemetryMonoStyle)
                        Text("Tax: ${TanzaniaFormatters.formatTzs(order.serverTaxTzs)}", style = MaterialTheme.typography.labelMedium)
                    }
                    order.createdAt?.let {
                        Text(TanzaniaFormatters.formatServerTimestamp(it, timeZoneId), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onKotActionRequest(order, "SEND") },
                            enabled = !state.isSubmittingOrder && order.lines.isNotEmpty(),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text(stringResource(R.string.pos_kot_send), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onKotActionRequest(order, "HOLD") },
                            enabled = !state.isSubmittingOrder && order.lines.isNotEmpty(),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text(stringResource(R.string.pos_kot_hold), maxLines = 1)
                        }
                    }
                    TextButton(
                        onClick = { onCancelOrder(order.id) },
                        enabled = !state.isSubmittingOrder,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Cancel Order")
                    }
                }
            }
        }

        if (state.kots.isNotEmpty()) {
            item {
                Text("KITCHEN TICKETS (KOT)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
            items(state.kots, key = { "kot_${it.id}" }) { kot ->
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("KOT #${kot.ticketNumber}${kot.tableName?.let { " • $it" } ?: ""}", style = MaterialTheme.typography.titleMedium)
                            Text(kot.status, style = TelemetryMonoStyle, color = MaterialTheme.colorScheme.secondary)
                        }
                        if (kot.itemsSummary.isNotEmpty()) {
                            Text(kot.itemsSummary.joinToString(", "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BillsAndPaymentsTab(
    state: WaiterPosUiState,
    timeZoneId: String,
    onPayBill: (PosBill) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        if (state.bills.isEmpty()) {
            item {
                Text("No bills returned by /api/pos/bill.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(state.bills, key = { "bill_${it.id}" }) { bill ->
            val isPaid = bill.status == "PAID" || bill.status == "SETTLED"
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Bill #${bill.billNumber}", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = bill.status,
                            style = TelemetryMonoStyle,
                            color = if (isPaid) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                        )
                    }
                    bill.tableName?.let { Text("Table: $it", style = MaterialTheme.typography.bodyMedium) }
                    HorizontalDivider()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Server Total", style = MaterialTheme.typography.bodyMedium)
                        Text(TanzaniaFormatters.formatTzs(bill.serverTotalTzs), style = TelemetryMonoStyle)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Balance Due", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = TanzaniaFormatters.formatTzs(bill.balanceDueTzs ?: bill.serverTotalTzs),
                            style = TelemetryMonoStyle,
                            color = if (isPaid) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                    }
                    if (!isPaid) {
                        Button(
                            onClick = { onPayBill(bill) },
                            enabled = !state.isSubmittingPayment,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pay_bill_${bill.id}")
                        ) {
                            Icon(Icons.Default.Payments, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(R.string.pos_record_payment))
                        }
                    }
                }
            }
        }

        if (state.payments.isNotEmpty()) {
            item {
                Text("PAYMENT HISTORY", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
            items(state.payments, key = { "pay_${it.id}" }) { pay ->
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${pay.method} • ${pay.status}", style = MaterialTheme.typography.titleMedium)
                            pay.createdAt?.let {
                                Text(TanzaniaFormatters.formatServerTimestamp(it, timeZoneId), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(TanzaniaFormatters.formatTzs(pay.amountTzs), style = TelemetryMonoStyle, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun KotItemSelectionDialog(
    order: PosOrder,
    initialMode: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (List<String>, String) -> Unit
) {
    var mode by remember(initialMode) { mutableStateOf(initialMode) }
    val selectedItemIds = remember(order.id) {
        mutableStateListOf<String>().apply {
            addAll(order.lines.map { it.id })
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("KOT • Order #${order.orderNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("SEND", "HOLD").forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m) }
                        )
                    }
                }
                Text("Select order items for kitchen:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                order.lines.forEach { line ->
                    val checked = line.id in selectedItemIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (checked) selectedItemIds.remove(line.id) else selectedItemIds.add(line.id)
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Text("${line.quantity}x ${line.productName}", modifier = Modifier.weight(1f))
                        line.kotStatus?.let {
                            Text(it, style = TelemetryMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedItemIds.toList(), mode) },
                enabled = !isSubmitting && selectedItemIds.isNotEmpty()
            ) {
                Text(if (mode == "HOLD") "Hold Selected KOT" else "Send Selected KOT")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun ModifierSelectionDialog(
    product: PosProduct,
    groups: List<PosModifierGroup>,
    onDismiss: () -> Unit,
    onConfirm: (List<String>, List<String>, String) -> Unit
) {
    val selectedIds = remember { mutableStateListOf<String>() }
    val selectedNames = remember { mutableStateListOf<String>() }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(product.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                groups.forEach { group ->
                    Text(group.name, style = MaterialTheme.typography.labelLarge)
                    group.options.forEach { opt ->
                        val checked = opt.id in selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) {
                                        selectedIds.remove(opt.id)
                                        selectedNames.remove(opt.name)
                                    } else {
                                        selectedIds.add(opt.id)
                                        selectedNames.add(opt.name)
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Text(opt.name, modifier = Modifier.weight(1f))
                            opt.priceTzs?.let {
                                Text(TanzaniaFormatters.formatTzs(it), style = TelemetryMonoStyle)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Kitchen note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selectedIds.toList(), selectedNames.toList(), note) }) {
                Text("Add to Order")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun PaymentConfirmDialog(
    bill: PosBill,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirmPay: (String, Double, String) -> Unit
) {
    val defaultAmt = (bill.balanceDueTzs ?: bill.serverTotalTzs ?: 0.0).toLong().toString()
    var amountText by remember { mutableStateOf(defaultAmt) }
    var method by remember { mutableStateOf("CASH") }
    var reference by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Collect Payment • Bill #${bill.billNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Server Balance Due: ${TanzaniaFormatters.formatTzs(bill.balanceDueTzs ?: bill.serverTotalTzs)}",
                    style = TelemetryMonoStyle,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("CASH", "CARD", "MOBILE_MONEY").forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(m.replace("_", " ")) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (TZS)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reference,
                    onValueChange = { reference = it },
                    label = { Text("Reference / Receipt (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val parsedAmount = amountText.toDoubleOrNull()
            Button(
                onClick = {
                    if (parsedAmount != null && parsedAmount > 0.0) {
                        onConfirmPay(method, parsedAmount, reference)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                enabled = !isSubmitting && parsedAmount != null && parsedAmount > 0.0
            ) {
                Text("Confirm Payment")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
