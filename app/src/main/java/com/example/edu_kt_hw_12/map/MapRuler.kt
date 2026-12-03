package com.example.edu_kt_hw_12.map

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import com.example.edu_kt_hw_12.R
import com.yandex.mapkit.Animation
import com.yandex.mapkit.geometry.Point
import com.yandex.mapkit.geometry.Polyline
import com.yandex.mapkit.map.CameraPosition
import com.yandex.mapkit.map.LineStyle
import com.yandex.mapkit.map.Map
import com.yandex.mapkit.map.PlacemarkMapObject
import com.yandex.mapkit.map.PolylineMapObject
import com.yandex.mapkit.mapview.MapView
import com.yandex.runtime.image.ImageProvider
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min

class MapRuler(
    private val context: Context,
    private val mapView: MapView,
) {
    private val pointIcon: ImageProvider by lazy { createPointIcon() }

    private var line: PolylineMapObject? = null
    private var pointMark: PlacemarkMapObject? = null

    private val map: Map get() = mapView.mapWindow.map

    /** рисуем метку конечного пункта и линейку, а если уже было измерение - заменяем его. */
    fun draw(from: Point, to: Point) {
        clear()
        line = map.mapObjects.addPolyline(Polyline(listOf(from, to))).apply {
            setStyle(LineStyle().apply { strokeWidth = STROKE_WIDTH })
            setStrokeColor(ContextCompat.getColor(context, R.color.ruler_line))
        }
        pointMark = map.mapObjects.addPlacemark().apply {
            geometry = to
            setIcon(pointIcon)
        }
    }

    /** чистим линейку */
    fun clear() {
        line?.let(map.mapObjects::remove)
        pointMark?.let(map.mapObjects::remove)
        line = null
        pointMark = null
    }

    /** также честно найдена реализация в интернете, сам не справился. это установка камеры и масштаба,
     * чтобы начальная и конечная точки влезли в экран */
    fun fitPoints(from: Point, to: Point) {
        val center = Point(
            (from.latitude + to.latitude) / 2,
            (from.longitude + to.longitude) / 2,
        )
        val latitudeSpan = max(abs(from.latitude - to.latitude), MIN_SPAN)
        val longitudeSpan = max(abs(from.longitude - to.longitude), MIN_SPAN)
        val zoomByLongitude = log2(360.0 / (longitudeSpan * SPAN_PADDING))
        val zoomByLatitude = log2(180.0 / (latitudeSpan * SPAN_PADDING))
        val zoom = min(zoomByLongitude, zoomByLatitude)
            .coerceIn(MIN_ZOOM, MAX_ZOOM)
            .toFloat()
        moveTo(center, zoom)
    }

    /** плаааавно перемещаемся к точке; animate = false — мгновенно, без перелёта (при открытии карты) */
    fun moveTo(point: Point, zoom: Float = USER_ZOOM, animate: Boolean = true) {
        val cameraPosition = CameraPosition(point, zoom, 0f, 0f)
        if (animate) {
            map.move(cameraPosition, Animation(Animation.Type.SMOOTH, CAMERA_ANIMATION_SECONDS), null)
        } else {
            map.move(cameraPosition)
        }
    }

    private fun createPointIcon(): ImageProvider {
        val size = (ICON_SIZE_DP * context.resources.displayMetrics.density).toInt()
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val center = size / 2f

        paint.color = ContextCompat.getColor(context, R.color.ruler_point)
        canvas.drawCircle(center, center, center - OUTLINE_WIDTH_PX, paint)
        paint.color = Color.WHITE
        canvas.drawCircle(center, center, center * INNER_CIRCLE_RATIO, paint)

        return ImageProvider.fromBitmap(bitmap)
    }

    private companion object {
        const val STROKE_WIDTH = 5f
        const val ICON_SIZE_DP = 28f
        const val OUTLINE_WIDTH_PX = 1f
        const val INNER_CIRCLE_RATIO = 0.42f
        const val MIN_SPAN = 0.0005
        const val SPAN_PADDING = 1.8
        const val MIN_ZOOM = 2.0
        const val MAX_ZOOM = 18.0
        const val USER_ZOOM = 16f
        const val CAMERA_ANIMATION_SECONDS = 0.4f
    }
}
