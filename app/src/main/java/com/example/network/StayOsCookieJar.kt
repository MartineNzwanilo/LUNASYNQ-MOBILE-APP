package com.example.network

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface CookieCipher {
    fun encrypt(plaintext: String): String
    fun decrypt(encoded: String): String
}

/**
 * Encrypts persisted cookie JSON at rest using an Android Keystore AES-256-GCM key.
 */
class AndroidKeyStoreCookieCipher(
    private val keyAlias: String = "lunasynq_session_cookie_key"
) : CookieCipher {

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    override fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    override fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        require(combined.size > 2) { "Corrupt encrypted cookie payload" }
        val ivLen = combined[0].toInt() and 0xFF
        require(ivLen in 12..16 && combined.size > 1 + ivLen) { "Invalid GCM IV length" }
        val iv = combined.copyOfRange(1, 1 + ivLen)
        val ciphertext = combined.copyOfRange(1 + ivLen, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        val plain = cipher.doFinal(ciphertext)
        return String(plain, StandardCharsets.UTF_8)
    }
}

/**
 * Persistent HTTP CookieJar for LunaSynq server-session authentication.
 * Stores Keystore-encrypted server-issued cookies by host and attaches valid cookies to matching requests.
 * Never injects Bearer tokens.
 */
class StayOsCookieJar(
    context: Context,
    private val cipher: CookieCipher = AndroidKeyStoreCookieCipher()
) : CookieJar {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("lunasynq_session_cookies", Context.MODE_PRIVATE)
    private val lock = Any()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        synchronized(lock) {
            val host = url.host
            val existing = loadCookiesForHost(host).toMutableList()
            val now = System.currentTimeMillis()

            for (incoming in cookies) {
                existing.removeAll {
                    it.name == incoming.name && it.domain == incoming.domain && it.path == incoming.path
                }
                if (incoming.expiresAt > now) {
                    existing.add(incoming)
                }
            }
            saveCookiesForHost(host, existing)
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        synchronized(lock) {
            val host = url.host
            val now = System.currentTimeMillis()
            val all = loadCookiesForHost(host)
            val valid = all.filter { it.expiresAt > now }
            if (valid.size != all.size) {
                saveCookiesForHost(host, valid)
            }
            return valid.filter { it.matches(url) }
        }
    }

    fun hasActiveCookies(url: HttpUrl): Boolean {
        return loadForRequest(url).isNotEmpty()
    }

    fun clearAll() {
        synchronized(lock) {
            prefs.edit().clear().apply()
        }
    }

    private fun loadCookiesForHost(host: String): List<Cookie> {
        val encrypted = prefs.getString("enc_cookies_$host", null) ?: return emptyList()
        return try {
            val raw = cipher.decrypt(encrypted)
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val builder = Cookie.Builder()
                        .name(obj.getString("name"))
                        .value(obj.getString("value"))
                        .expiresAt(obj.getLong("expiresAt"))
                        .path(obj.optString("path", "/"))
                    val domain = obj.getString("domain")
                    if (obj.optBoolean("hostOnly", false)) {
                        builder.hostOnlyDomain(domain)
                    } else {
                        builder.domain(domain)
                    }
                    if (obj.optBoolean("secure", false)) builder.secure()
                    if (obj.optBoolean("httpOnly", false)) builder.httpOnly()
                    add(builder.build())
                }
            }
        } catch (_: Exception) {
            // Wipe unreadable/invalidated ciphertext rather than failing closed into a crash loop
            prefs.edit().remove("enc_cookies_$host").apply()
            emptyList()
        }
    }

    private fun saveCookiesForHost(host: String, cookies: List<Cookie>) {
        if (cookies.isEmpty()) {
            prefs.edit().remove("enc_cookies_$host").apply()
            return
        }
        val arr = JSONArray()
        for (c in cookies) {
            arr.put(
                JSONObject().apply {
                    put("name", c.name)
                    put("value", c.value)
                    put("expiresAt", c.expiresAt)
                    put("domain", c.domain)
                    put("path", c.path)
                    put("secure", c.secure)
                    put("httpOnly", c.httpOnly)
                    put("hostOnly", c.hostOnly)
                }
            )
        }
        val encrypted = cipher.encrypt(arr.toString())
        prefs.edit().putString("enc_cookies_$host", encrypted).apply()
    }
}
