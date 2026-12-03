package com.example.edu_kt_hw_12.geo

import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 *  расчет расстояния на основании двух координат - начальной и конечной.
 *  реализация формулы расчета расстояния по дуге большого круга (Земли)
 *  честно найдена в интернете и чудесным образом показывает правильные значения
 */
data class LatLon(val latitude: Double, val longitude: Double)

object Geo {
    private const val EARTH_RADIUS_METERS = 6_371_008.8
    private const val METERS_IN_KILOMETER = 1_000.0
    private const val SMALL_DISTANCE_KILOMETERS = 10.0

    /**
     * Расстояние по дуге большого круга в метрах (формула гаверсинусов).
     * Работает для любых двух точек на Земле
     */
    fun distanceMeters(from: LatLon, to: LatLon): Double {
        val latFrom = Math.toRadians(from.latitude)
        val latTo = Math.toRadians(to.latitude)
        val deltaLat = latTo - latFrom
        val deltaLon = Math.toRadians(to.longitude - from.longitude)

        val sinHalfLat = sin(deltaLat / 2)
        val sinHalfLon = sin(deltaLon / 2)
        val a = sinHalfLat * sinHalfLat + cos(latFrom) * cos(latTo) * sinHalfLon * sinHalfLon
        val angularDistance = 2 * asin(min(1.0, sqrt(a)))

        return EARTH_RADIUS_METERS * angularDistance
    }

    /**
     * в зависимости от вычисленного расстояния, по-разному подписываем его
     */
    fun formatDistance(meters: Double): String {
        if (meters < METERS_IN_KILOMETER) {
            return "${meters.roundToInt()} м"
        }
        val kilometers = meters / METERS_IN_KILOMETER
        val pattern = if (kilometers < SMALL_DISTANCE_KILOMETERS) "%.2f" else "%.1f"
        val text = String.format(Locale.US, pattern, kilometers).replace('.', ',')
        return "$text км"
    }

    /** подпись координат для нижней панели */
    fun formatCoordinates(point: LatLon): String =
        String.format(Locale.US, "%.6f, %.6f", point.latitude, point.longitude)
}
