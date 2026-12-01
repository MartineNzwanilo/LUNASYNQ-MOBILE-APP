package com.example

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.example.data.StayOsRepository
import com.example.model.StayOsModule
import com.example.network.CookieCipher
import com.example.network.StayOsCookieJar
import com.example.network.StayOsHttpClient
import com.example.network.StayOsJsonParser
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("LunaSynq", appName)
    }

    @Test
    fun `parser does not infer permissions from role name text`() {
        val raw = """
            {
              "user": {
                "id": "u_99",
                "username": "alice",
                "name": "Alice Boss Admin",
                "role": "General Manager Admin Boss POS"
              },
              "permissions": []
            }
        """.trimIndent()

        val session = StayOsJsonParser.parseSession(raw)
        assertTrue(session.allowedModules.isEmpty())
        assertFalse(session.canAccessHkDispatch)
        assertFalse(session.canManageHkRooms)
        assertFalse(session.canAccessAdminSetup)
    }

    @Test
    fun `parser grants exact modules and supervisor flags from explicit permissions`() {
        val workerJson = """
            {
              "user": { "id": "u_1", "username": "hk1", "role": "Attendant" },
              "permissions": ["housekeeping:worker"]
            }
        """.trimIndent()
        val worker = StayOsJsonParser.parseSession(workerJson)
        assertEquals(setOf(StayOsModule.HOUSEKEEPING), worker.allowedModules)
        assertFalse(worker.canAccessHkDispatch)
        assertFalse(worker.canManageHkRooms)
        assertFalse(worker.canAccessAdminSetup)

        val supJson = """
            {
              "user": { "id": "u_2", "username": "sup1", "role": "Staff" },
              "permissions": ["housekeeping:worker", "housekeeping:dispatch", "housekeeping:rooms", "pos:order", "reports:read", "admin:diagnostics"]
            }
        """.trimIndent()
        val sup = StayOsJsonParser.parseSession(supJson)
        assertEquals(
            setOf(StayOsModule.HOUSEKEEPING, StayOsModule.WAITER_POS, StayOsModule.BOSS_REPORTING),
            sup.allowedModules
        )
        assertTrue(sup.canAccessHkDispatch)
        assertTrue(sup.canManageHkRooms)
        assertTrue(sup.canAccessAdminSetup)
    }

    @Test
    fun `repository builds exact KOT, Bill, Payment, and Room payloads`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakeCipher = object : CookieCipher {
            override fun encrypt(plaintext: String) = plaintext
            override fun decrypt(encoded: String) = encoded
        }
        val repo = StayOsRepository(StayOsHttpClient(StayOsCookieJar(context, fakeCipher)))

        val kot = repo.buildKotPayload(
            orderId = "ord_10",
            itemIds = listOf("item_1", "item_2"),
            mode = "SEND",
            idempotencyKey = "idem_kot",
            actorId = "u_waiter"
        )
        assertEquals("ord_10", kot.getString("orderId"))
        assertEquals("SEND", kot.getString("mode"))
        assertFalse(kot.has("action"))
        assertEquals(2, kot.getJSONArray("itemIds").length())
        assertEquals("item_1", kot.getJSONArray("itemIds").getString(0))

        val bill = repo.buildCreateBillPayload(
            orderId = "ord_10",
            actorId = "u_waiter",
            idempotencyKey = "idem_bill"
        )
        assertEquals("ord_10", bill.getString("orderId"))
        assertEquals("u_waiter", bill.getString("actorId"))

        val payment = repo.buildPaymentPayload(
            billId = "bill_20",
            actorId = "u_waiter",
            method = "CASH",
            amountTzs = 25000.0,
            reference = "RCPT-1",
            idempotencyKey = "idem_pay"
        )
        assertEquals("bill_20", payment.getString("billId"))
        assertEquals("u_waiter", payment.getString("actorId"))
        assertEquals("idem_pay", payment.getString("idempotencyKey"))
        assertEquals(25000.0, payment.getDouble("amount"), 0.01)

        val room = repo.buildRoomUpdatePayload(
            roomNo = "304",
            action = "MARK_OOO",
            condition = null,
            reason = "AC repair",
            idempotencyKey = "idem_room"
        )
        assertEquals("304", room.getString("roomNo"))
        assertFalse(room.has("roomId"))
        assertEquals("MARK_OOO", room.getString("action"))
    }

    @Test
    fun `cookie jar encrypts stored cookie data via cipher and clears cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val base64Cipher = object : CookieCipher {
            override fun encrypt(plaintext: String): String =
                "ENC:" + Base64.encodeToString(plaintext.toByteArray(), Base64.NO_WRAP)

            override fun decrypt(encoded: String): String =
                String(Base64.decode(encoded.removePrefix("ENC:"), Base64.NO_WRAP))
        }
        val jar = StayOsCookieJar(context, base64Cipher)
        jar.clearAll()

        val url = "https://hotel.lunasynq.com/api/auth/login".toHttpUrl()
        val cookie = Cookie.Builder()
            .name("sid")
            .value("secret-session-token")
            .domain("hotel.lunasynq.com")
            .path("/")
            .expiresAt(System.currentTimeMillis() + 60_000L)
            .httpOnly()
            .secure()
            .build()

        jar.saveFromResponse(url, listOf(cookie))
        val loaded = jar.loadForRequest(url)
        assertEquals(1, loaded.size)
        assertEquals("secret-session-token", loaded.first().value)

        val prefs = context.getSharedPreferences("lunasynq_session_cookies", Context.MODE_PRIVATE)
        val rawStored = prefs.getString("enc_cookies_hotel.lunasynq.com", null)
        assertTrue(rawStored != null && rawStored.startsWith("ENC:") && !rawStored.contains("secret-session-token"))

        jar.clearAll()
        assertTrue(jar.loadForRequest(url).isEmpty())
    }
}
