package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.LockPerson
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.HousekeepingRoom
import com.example.model.HousekeepingTask
import com.example.ui.HousekeepingUiState
import com.example.ui.theme.TelemetryMonoStyle
import com.example.util.TanzaniaFormatters

@Composable
fun HousekeepingScreen(
    state: HousekeepingUiState,
    canAccessDispatch: Boolean,
    canManageRooms: Boolean,
    timeZoneId: String,
    onRefresh: () -> Unit,
    onNoteChanged: (String) -> Unit,
    onWorkerTaskAction: (String, String, String) -> Unit,
    onUpdateRoom: (String, String, String?, String) -> Unit,
    modifier: Modifier = Modifier
) {
    // Always show "My Tasks" first; supervisor Dispatch & Summary only when authorized by server permissions.
    val visibleTabs = remember(canAccessDispatch, canManageRooms) {
        buildList {
            add("My Tasks")
            if (canAccessDispatch || canManageRooms) add("Dispatch")
            if (canAccessDispatch) add("Summary")
        }
    }
    var activeTab by remember(visibleTabs) { mutableIntStateOf(0) }
    var selectedRoomForAction by remember { mutableStateOf<HousekeepingRoom?>(null) }
    var selectedTaskForNote by remember { mutableStateOf<HousekeepingTask?>(null) }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (visibleTabs.size > 1) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    visibleTabs.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = activeTab == idx,
                            onClick = { activeTab = idx },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = visibleTabs.size),
                            modifier = Modifier.testTag("hk_tab_$idx")
                        ) {
                            Text(label, maxLines = 1)
                        }
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.hk_my_tasks),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
            }

            IconButton(
                onClick = onRefresh,
                modifier = Modifier.size(48.dp).testTag("hk_refresh_button")
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh))
                }
            }
        }

        state.permissionDeniedMessage?.let { permMsg ->
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.LockPerson, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text(
                        text = permMsg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        } ?: state.lastError?.let { err ->
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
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

        when (visibleTabs.getOrElse(activeTab) { "My Tasks" }) {
            "My Tasks" -> {
                if (state.workerQueue.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (state.isLoading) "Loading assigned tasks..." else "No tasks assigned in your queue.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(state.workerQueue, key = { it.id }) { task ->
                            WorkerTaskCard(
                                task = task,
                                timeZoneId = timeZoneId,
                                isMutating = state.isMutating,
                                onStart = { onWorkerTaskAction(task.id, "START", "") },
                                onComplete = { selectedTaskForNote = task }
                            )
                        }
                    }
                }
            }
            "Dispatch" -> {
                if (state.dispatchRooms.isEmpty() && state.dispatchTasks.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No dispatch rooms or tasks returned.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(state.dispatchRooms, key = { "room_${it.id}_${it.roomNumber}" }) { room ->
                            RoomDispatchCard(
                                room = room,
                                canManageRooms = canManageRooms,
                                onRoomActionClick = { selectedRoomForAction = room }
                            )
                        }
                    }
                }
            }
            "Summary" -> {
                val dash = state.dashboard
                if (dash == null || dash.metrics.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Housekeeping summary not loaded yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(dash.metrics) { (label, value) ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(label, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        text = value,
                                        style = TelemetryMonoStyle.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedTaskForNote?.let { task ->
        AlertDialog(
            onDismissRequest = { selectedTaskForNote = null },
            title = { Text("Complete Room ${task.roomNumber}") },
            text = {
                OutlinedTextField(
                    value = state.preservedNote,
                    onValueChange = onNoteChanged,
                    label = { Text("Completion or maintenance note (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onWorkerTaskAction(task.id, "COMPLETE", state.preservedNote)
                        selectedTaskForNote = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    enabled = !state.isMutating
                ) {
                    Text("Mark Complete")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedTaskForNote = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    selectedRoomForAction?.let { room ->
        RoomActionDialog(
            room = room,
            initialNote = state.preservedNote,
            onNoteChanged = onNoteChanged,
            isMutating = state.isMutating,
            onDismiss = { selectedRoomForAction = null },
            onSubmit = { action, condition, reason ->
                // Send roomNo (not roomId) per /api/essential/housekeeping/rooms route contract
                onUpdateRoom(room.roomNumber, action, condition, reason)
                selectedRoomForAction = null
            }
        )
    }
}

@Composable
private fun WorkerTaskCard(
    task: HousekeepingTask,
    timeZoneId: String,
    isMutating: Boolean,
    onStart: () -> Unit,
    onComplete: () -> Unit
) {
    val isInProgress = task.status == "IN_PROGRESS" || task.status == "STARTED"
    val isDone = task.status == "COMPLETED" || task.status == "DONE"

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().testTag("hk_task_${task.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CleaningServices,
                        contentDescription = null,
                        tint = if (isDone) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    )
                    Text("Room ${task.roomNumber}", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = task.status,
                    style = TelemetryMonoStyle,
                    color = when {
                        isDone -> MaterialTheme.colorScheme.secondary
                        isInProgress -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.tertiary
                    }
                )
            }
            Text(
                text = "${task.taskType}${task.priority?.let { " • Priority: $it" } ?: ""}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            task.notes?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            task.updatedAt?.let {
                Text(
                    text = TanzaniaFormatters.formatServerTimestamp(it, timeZoneId),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!isDone) {
                // Single obvious next action per task card
                if (!isInProgress) {
                    Button(
                        onClick = onStart,
                        enabled = !isMutating,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("hk_start_${task.id}")
                    ) {
                        Text("Start Task")
                    }
                } else {
                    Button(
                        onClick = onComplete,
                        enabled = !isMutating,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("hk_complete_${task.id}")
                    ) {
                        Text("Mark Complete")
                    }
                }
            }
        }
    }
}

@Composable
private fun RoomDispatchCard(
    room: HousekeepingRoom,
    canManageRooms: Boolean,
    onRoomActionClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().testTag("hk_room_${room.roomNumber}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Room ${room.roomNumber}${room.roomType?.let { " • $it" } ?: ""}",
                    style = MaterialTheme.typography.titleMedium
                )
                val statusLabel = if (room.outOfOrder) "OUT OF ORDER" else room.condition
                Text(
                    text = "$statusLabel${room.occupancyStatus?.let { " • $it" } ?: ""}",
                    style = TelemetryMonoStyle,
                    color = when {
                        room.outOfOrder -> MaterialTheme.colorScheme.error
                        room.condition == "CLEAN" || room.condition == "INSPECTED" -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.tertiary
                    }
                )
                room.assignedTo?.let {
                    Text("Assigned: $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (canManageRooms) {
                OutlinedButton(
                    onClick = onRoomActionClick,
                    modifier = Modifier.height(48.dp).testTag("hk_room_action_${room.roomNumber}")
                ) {
                    Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.hk_room_controls))
                }
            }
        }
    }
}

@Composable
private fun RoomActionDialog(
    room: HousekeepingRoom,
    initialNote: String,
    onNoteChanged: (String) -> Unit,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, String?, String) -> Unit
) {
    // Exact server action enums: SET_CONDITION, MARK_OOO, REOPEN_ROOM
    var selectedAction by remember { mutableStateOf(if (room.outOfOrder) "REOPEN_ROOM" else "SET_CONDITION") }
    var selectedCondition by remember { mutableStateOf("CLEAN") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Room ${room.roomNumber} Controls") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "SET_CONDITION" to "Condition",
                        "MARK_OOO" to "Out of Order",
                        "REOPEN_ROOM" to "Reopen"
                    ).forEach { (act, label) ->
                        FilterChip(
                            selected = selectedAction == act,
                            onClick = { selectedAction = act },
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }
                if (selectedAction == "SET_CONDITION") {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CLEAN", "DIRTY", "INSPECTED").forEach { cond ->
                            FilterChip(
                                selected = selectedCondition == cond,
                                onClick = { selectedCondition = cond },
                                label = { Text(cond) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = initialNote,
                    onValueChange = onNoteChanged,
                    label = { Text("Reason / note (required for Out of Order)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        selectedAction,
                        if (selectedAction == "SET_CONDITION") selectedCondition else null,
                        initialNote
                    )
                },
                colors = if (selectedAction == "MARK_OOO") {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                },
                enabled = !isMutating && (selectedAction != "MARK_OOO" || initialNote.isNotBlank())
            ) {
                Text("Update Room")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
