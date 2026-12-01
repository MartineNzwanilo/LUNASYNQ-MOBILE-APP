package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.model.DraftOrder
import com.example.model.DraftOrderLine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.stayOsDataStore: DataStore<Preferences> by preferencesDataStore(name = "lunasynq_prefs")

data class StayOsLocalPrefs(
    val serverBaseUrl: String = BuildConfig.DEFAULT_SERVER_URL,
    val isCustomServerUrl: Boolean = false,
    val lastUsername: String = "",
    val preservedDraftOrder: DraftOrder? = null
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val SERVER_BASE_URL = stringPreferencesKey("server_base_url")
        val LAST_USERNAME = stringPreferencesKey("last_username")
        val PRESERVED_DRAFT_ORDER = stringPreferencesKey("preserved_draft_order")
    }

    val preferences: Flow<StayOsLocalPrefs> = context.stayOsDataStore.data.map { prefs ->
        val storedUrl = prefs[Keys.SERVER_BASE_URL].orEmpty().trim().trimEnd('/')
        StayOsLocalPrefs(
            serverBaseUrl = storedUrl.ifBlank { BuildConfig.DEFAULT_SERVER_URL },
            isCustomServerUrl = storedUrl.isNotBlank() && storedUrl != BuildConfig.DEFAULT_SERVER_URL,
            lastUsername = prefs[Keys.LAST_USERNAME].orEmpty(),
            preservedDraftOrder = prefs[Keys.PRESERVED_DRAFT_ORDER]?.let(::deserializeDraftOrder)
        )
    }

    suspend fun saveServerBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        context.stayOsDataStore.edit {
            if (clean.isBlank() || clean == BuildConfig.DEFAULT_SERVER_URL) {
                it.remove(Keys.SERVER_BASE_URL)
            } else {
                it[Keys.SERVER_BASE_URL] = clean
            }
        }
    }

    suspend fun resetServerBaseUrl() {
        context.stayOsDataStore.edit { it.remove(Keys.SERVER_BASE_URL) }
    }

    suspend fun saveLastUsername(username: String) {
        context.stayOsDataStore.edit { it[Keys.LAST_USERNAME] = username.trim() }
    }

    suspend fun savePreservedDraftOrder(draft: DraftOrder?) {
        context.stayOsDataStore.edit { prefs ->
            if (draft == null || draft.lines.isEmpty()) {
                prefs.remove(Keys.PRESERVED_DRAFT_ORDER)
            } else {
                prefs[Keys.PRESERVED_DRAFT_ORDER] = serializeDraftOrder(draft)
            }
        }
    }

    private fun serializeDraftOrder(draft: DraftOrder): String {
        val linesArr = JSONArray()
        for (line in draft.lines) {
            linesArr.put(
                JSONObject().apply {
                    put("productId", line.productId)
                    put("itemCode", line.itemCode)
                    put("productName", line.productName)
                    put("quantity", line.quantity)
                    put("modifierIds", JSONArray(line.modifierIds))
                    put("modifierNames", JSONArray(line.modifierNames))
                    put("note", line.note)
                    if (line.catalogUnitPriceTzs != null) put("catalogUnitPriceTzs", line.catalogUnitPriceTzs)
                }
            )
        }
        return JSONObject().apply {
            put("clientRequestId", draft.clientRequestId)
            put("outletId", draft.outletId)
            put("serviceMode", draft.serviceMode)
            put("tableId", draft.tableId ?: "")
            put("tableName", draft.tableName ?: "")
            put("tableNo", draft.tableNo ?: "")
            put("guestNote", draft.guestNote)
            put("lines", linesArr)
        }.toString()
    }

    private fun deserializeDraftOrder(raw: String): DraftOrder? {
        return try {
            val obj = JSONObject(raw)
            val arr = obj.optJSONArray("lines") ?: JSONArray()
            val lines = buildList {
                for (i in 0 until arr.length()) {
                    val l = arr.getJSONObject(i)
                    val modIds = mutableListOf<String>()
                    val modNames = mutableListOf<String>()
                    l.optJSONArray("modifierIds")?.let { m ->
                        for (j in 0 until m.length()) modIds.add(m.getString(j))
                    }
                    l.optJSONArray("modifierNames")?.let { m ->
                        for (j in 0 until m.length()) modNames.add(m.getString(j))
                    }
                    add(
                        DraftOrderLine(
                            productId = l.getString("productId"),
                            itemCode = l.optString("itemCode", l.optString("productId", "")),
                            productName = l.getString("productName"),
                            quantity = l.getInt("quantity"),
                            modifierIds = modIds,
                            modifierNames = modNames,
                            note = l.optString("note", ""),
                            catalogUnitPriceTzs = if (l.has("catalogUnitPriceTzs")) l.optDouble("catalogUnitPriceTzs") else null
                        )
                    )
                }
            }
            DraftOrder(
                clientRequestId = obj.getString("clientRequestId"),
                outletId = obj.optString("outletId", ""),
                serviceMode = obj.optString(
                    "serviceMode",
                    if (obj.optString("tableId").isNotBlank() || obj.optString("tableName").isNotBlank()) "TABLE_SERVICE" else "WALK_IN"
                ),
                tableId = obj.optString("tableId", "").ifBlank { null },
                tableName = obj.optString("tableName", "").ifBlank { null },
                tableNo = obj.optString("tableNo", obj.optString("tableName", "")).ifBlank { null },
                guestNote = obj.optString("guestNote", ""),
                lines = lines
            )
        } catch (_: Exception) {
            null
        }
    }
}
