package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ApiCallTrace
import com.example.model.ServerSession
import com.example.ui.theme.TelemetryMonoStyle

@Composable
fun SessionInspectorScreen(
    serverUrl: String,
    session: ServerSession,
    traces: List<ApiCallTrace>,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(session.displayName.ifBlank { session.username }, style = MaterialTheme.typography.titleLarge)
                            Text("Server Role: ${session.serverRole.ifBlank { "Assigned by session" }}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    HorizontalDivider()

                    SessionInfoRow("Server URL", serverUrl)
                    SessionInfoRow("Property", session.propertyName)
                    SessionInfoRow("Business Date", session.businessDate ?: "Not specified in login payload")
                    SessionInfoRow("Time Zone", session.timeZoneId)
                    SessionInfoRow("Training Mode", if (session.isTrainingMode) "ENABLED (Isolated)" else "Live Production")
                    SessionInfoRow(
                        "Allowed Modules",
                        if (session.allowedModules.isEmpty()) "None mapped (check server permissions below)"
                        else session.allowedModules.joinToString(", ") { it.label }
                    )
                    if (session.rawPermissions.isNotEmpty()) {
                        SessionInfoRow("Server Permissions", session.rawPermissions.joinToString(", "))
                    }

                    Button(
                        onClick = onLogout,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("logout_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.sign_out))
                    }
                }
            }
        }

        item {
            Text(
                text = "API CONTRACT INSPECTOR (${traces.size} RECENT CALLS)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(traces) { trace ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${trace.method} ${trace.route}", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                        Text(
                            text = "HTTP ${trace.statusCode}",
                            style = TelemetryMonoStyle,
                            color = if (trace.statusCode in 200..299) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                        )
                    }
                    Text(
                        text = trace.bodySnippet,
                        style = TelemetryMonoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 6
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionInfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = TelemetryMonoStyle)
    }
}
