package com.example.edu_kt_hw_12

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager as SystemLocationManager
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.example.edu_kt_hw_12.databinding.ActivityMainBinding
import com.example.edu_kt_hw_12.geo.Geo
import com.example.edu_kt_hw_12.geo.LatLon
import com.example.edu_kt_hw_12.map.MapRuler
import com.yandex.mapkit.MapKitFactory
import com.yandex.mapkit.geometry.Point
import com.yandex.mapkit.location.Location
import com.yandex.mapkit.location.LocationListener
import com.yandex.mapkit.location.LocationManager
import com.yandex.mapkit.location.LocationStatus
import com.yandex.mapkit.map.InputListener
import com.yandex.mapkit.map.Map
import com.yandex.mapkit.user_location.UserLocationLayer
import java.lang.ref.WeakReference

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var mapRuler: MapRuler
    private lateinit var locationManager: LocationManager
    private lateinit var userLocationLayer: UserLocationLayer

    private var myLocation: Point? = null
    private var tappedPoint: Point? = null
    private var pendingTap: Point? = null
    private var locationRequestInFlight = false
    private var locationUnavailable = false
    private var moveToUserOnNextFix = false
    // камера уже ставилась осознанно (по кэшу, по фиксу или по fitPoints) — значит дальше можно плавно перелетать
    private var cameraPositioned = false

    private val locationListener: LocationListener = object : LocationListener {
        override fun onLocationUpdated(location: Location) {
            locationRequestInFlight = false
            locationUnavailable = false
            val isFirstFix = myLocation == null
            myLocation = location.position
            pendingTap?.let { tapped ->
                tappedPoint = tapped
                pendingTap = null
            }

            when {
                tappedPoint != null -> syncMeasurement(fitCamera = true)
                moveToUserOnNextFix || isFirstFix -> {
                    // первая посадка камеры — всегда мгновенно, без перелёта с дефолтной позиции карты
                    mapRuler.moveTo(location.position, animate = cameraPositioned)
                    cameraPositioned = true
                }
            }
            moveToUserOnNextFix = false
            renderState()
        }

        override fun onLocationStatusUpdated(status: LocationStatus) {
            if (status == LocationStatus.NOT_AVAILABLE) {
                locationRequestInFlight = false
                locationUnavailable = true
                renderState()
            }
        }
    }
    private val locationListenerRef = WeakReference(locationListener)

    private val inputListener: InputListener = object : InputListener {
        override fun onMapTap(map: Map, point: Point) = onMapTapped(point)

        override fun onMapLongTap(map: Map, point: Point) = Unit
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grantResults ->
        val granted = grantResults.values.any { it } || hasLocationPermission()
        if (granted) {
            centerOnKnownLocation()
            requestMyLocation()
        } else {
            Toast.makeText(this, R.string.ruler_need_permission, Toast.LENGTH_LONG).show()
            renderState()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyWindowInsets()

        locationManager = MapKitFactory.getInstance().createLocationManager()
        mapRuler = MapRuler(this, binding.mapView)
        setupMap()
        setupButtons()

        restoreMeasurement(savedInstanceState)
        centerOnKnownLocation()
        renderState()
        when {
            hasLocationPermission() -> requestMyLocation()
            // диалог разрешений показываем только при первом запуске, а не после поворота экрна
            savedInstanceState == null -> requestLocationPermission()
        }
    }

    override fun onStart() {
        super.onStart()
        // по документации мапкит от яндекса,в onStart/onStop надо отправлять события и в MapKitFactory, и в MapView,
        // иначе SDK не отрисовывает карту и прекращает обрабатывать её
        MapKitFactory.getInstance().onStart()
        binding.mapView.onStart()
    }

    override fun onStop() {
        binding.mapView.onStop()
        MapKitFactory.getInstance().onStop()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        tappedPoint?.let { outState.putDoubleArray(KEY_TAPPED_POINT, it.toArray()) }
        myLocation?.let { outState.putDoubleArray(KEY_MY_LOCATION, it.toArray()) }
    }

    private fun applyWindowInsets() {
        val panelPaddingBottom = binding.panelContent.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // карта не залезает под статус-бар, а панель тянется до самого низа экрана,
            // поэтому отступ навигационной панели добавляем внутрь самой панели
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
            binding.panelContent.updatePadding(bottom = panelPaddingBottom + systemBars.bottom)
            insets
        }
    }

    /** карта открывается сразу на моей точке: берём сохранённую после поворота или последнюю известную системе */
    private fun centerOnKnownLocation() {
        if (tappedPoint != null) return
        val known = myLocation ?: lastKnownPoint() ?: return
        mapRuler.moveTo(known, animate = false)
        cameraPositioned = true
    }

    /** последняя известная координата из кэша системы — доступна мгновенно, без ожидания GPS */
    @SuppressLint("MissingPermission") // доступ уже проверен в hasLocationPermission(), плюс страховка runCatching
    private fun lastKnownPoint(): Point? {
        if (!hasLocationPermission()) return null
        val manager = getSystemService(Context.LOCATION_SERVICE) as? SystemLocationManager ?: return null
        return manager.getProviders(true)
            .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }
            ?.let { Point(it.latitude, it.longitude) }
    }

    private fun setupMap() {
        binding.mapView.mapWindow.map.addInputListener(WeakReference(inputListener))

        userLocationLayer = MapKitFactory.getInstance().createUserLocationLayer(binding.mapView.mapWindow)
        userLocationLayer.isVisible = true
        userLocationLayer.isHeadingModeActive = false
    }

    private fun setupButtons() {
        binding.buttonReset.setOnClickListener {
            tappedPoint = null
            pendingTap = null
            mapRuler.clear()
            renderState()
        }
        binding.buttonMyLocation.setOnClickListener {
            if (!hasLocationPermission()) {
                requestLocationPermission()
                return@setOnClickListener
            }
            val current = myLocation
            if (current != null) {
                mapRuler.moveTo(current)
            } else {
                moveToUserOnNextFix = true
                requestMyLocation()
            }
        }
        binding.buttonGrant.setOnClickListener { requestLocationPermission() }
    }

    private fun onMapTapped(point: Point) {
        if (!hasLocationPermission()) {
            requestLocationPermission()
            return
        }
        tappedPoint = point
        if (myLocation == null) {
            pendingTap = point
            requestMyLocation()
        } else {
            syncMeasurement(fitCamera = true)
        }
        renderState()
    }

    private fun syncMeasurement(fitCamera: Boolean) {
        val from = myLocation ?: return
        val to = tappedPoint ?: return
        mapRuler.draw(from, to)
        if (fitCamera) {
            mapRuler.fitPoints(from, to)
            cameraPositioned = true
        }
    }

    private fun restoreMeasurement(savedState: Bundle?) {
        savedState?.getDoubleArray(KEY_MY_LOCATION)?.let { myLocation = it.toPoint() }
        savedState?.getDoubleArray(KEY_TAPPED_POINT)?.let { tappedPoint = it.toPoint() }
        syncMeasurement(fitCamera = true)
    }

    private fun renderState() {
        val permissionGranted = hasLocationPermission()
        binding.buttonGrant.visibility = if (permissionGranted) View.GONE else View.VISIBLE

        val from = myLocation
        val to = tappedPoint
        when {
            !permissionGranted -> showMessage(getString(R.string.ruler_need_permission))
            to == null -> {
                val messageRes = if (locationUnavailable) R.string.ruler_no_location else R.string.ruler_idle
                showMessage(getString(messageRes))
            }
            from == null -> showMessage(getString(R.string.ruler_waiting_location))
            else -> {
                val fromLatLon = from.toLatLon()
                val toLatLon = to.toLatLon()
                val meters = Geo.distanceMeters(fromLatLon, toLatLon)
                binding.textDistance.text = getString(R.string.ruler_distance, Geo.formatDistance(meters))
                binding.textDetails.text = getString(
                    R.string.ruler_details,
                    Geo.formatCoordinates(fromLatLon),
                    Geo.formatCoordinates(toLatLon),
                )
                binding.textDetails.visibility = View.VISIBLE
            }
        }
    }

    private fun showMessage(text: String) {
        binding.textDistance.text = text
        binding.textDetails.visibility = View.GONE
    }

    private fun requestMyLocation() {
        if (!hasLocationPermission() || locationRequestInFlight) return
        locationRequestInFlight = true
        locationManager.requestSingleUpdate(locationListenerRef)
    }

    private fun requestLocationPermission() {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

    private fun Point.toLatLon(): LatLon = LatLon(latitude, longitude)

    private fun Point.toArray(): DoubleArray = doubleArrayOf(latitude, longitude)

    private fun DoubleArray.toPoint(): Point = Point(this[0], this[1])

    private companion object {
        const val KEY_TAPPED_POINT = "tapped_point"
        const val KEY_MY_LOCATION = "my_location"
    }
}