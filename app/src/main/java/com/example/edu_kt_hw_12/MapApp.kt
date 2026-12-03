package com.example.edu_kt_hw_12

import android.app.Application
import com.yandex.mapkit.MapKitFactory

/**
 * MapKit требует, чтобы ключ был задан до инициализации SDK и до создания MapView,
 * поэтому делаем это один раз в Application (до докам яндекса).
 */
class MapApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val apiKey = BuildConfig.MAPKIT_API_KEY.trim()
        MapKitFactory.setApiKey(apiKey.ifBlank { PLACEHOLDER_API_KEY })
        MapKitFactory.initialize(this)
    }

    private companion object {
        /** Ключ-заглушка, если MAPKIT_API_KEY не заполнен в local.properties. карта не грузится, но приложение не падает. */
        const val PLACEHOLDER_API_KEY = "00000000-0000-0000-0000-000000000000"
    }
}
