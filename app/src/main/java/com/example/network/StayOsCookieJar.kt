package com.example.network

import android.content.Context
import android.content.SharedPreferences
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent HTTP CookieJar for StayOS server-session authentication.
 * Stores server-issued cookies by host and attaches valid cookies to matching requests.
 * Never injects Bearer tokens.
 */
class StayOsCookieJar(context: Context) : CookieJar {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("stayos_session_cookies", Context.MODE_PRIVATE)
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
        val raw = prefs.getString("cookies_$host", null) ?: return emptyList()
        return try {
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
            emptyList()
        }
    }

    private fun saveCookiesForHost(host: String, cookies: List<Cookie>) {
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
        prefs.edit().putString("cookies_$host", arr.toString()).apply()
    }
}
