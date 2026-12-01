package com.example

import android.app.Application
import com.example.data.StayOsRepository
import com.example.data.preferences.UserPreferencesRepository
import com.example.network.StayOsCookieJar
import com.example.network.StayOsHttpClient

class StayOsApp : Application() {
    val cookieJar: StayOsCookieJar by lazy { StayOsCookieJar(this) }
    val httpClient: StayOsHttpClient by lazy { StayOsHttpClient(cookieJar) }
    val repository: StayOsRepository by lazy { StayOsRepository(httpClient) }
    val preferencesRepository: UserPreferencesRepository by lazy { UserPreferencesRepository(this) }
}
