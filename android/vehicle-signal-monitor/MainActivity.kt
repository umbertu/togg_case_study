package com.togg.trux.vehicle

import android.Manifest
import android.app.Activity
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.location.LocationListener
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.window.OnBackInvokedDispatcher
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var dashboard: IviDashboardView
    private var repository: VehicleSignalRepository? = null
    private var locationManager: LocationManager? = null
    private val locationListener = LocationListener { location -> resolveLocationLabel(location) }
    private var locationUpdatesStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(23, 28, 31)
        window.navigationBarColor = Color.rgb(23, 28, 31)
        dashboard = IviDashboardView(this)
        dashboard.setLocationRequestHandler(::requestCurrentLocation)
        setContentView(dashboard)
        dashboard.postInvalidate()
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {
                if (!dashboard.closeCameraPage()) finish()
            }
        }

        requestCarPermissions()
        if (Build.HARDWARE == "ranchu") dashboard.startAutomaticDrive()
    }

    private fun requestCarPermissions() {
        val missingPermissions = REQUESTED_CAR_PERMISSIONS.filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (missingPermissions.isEmpty()) {
            startVehicleRepository()
            if (hasLocationPermission()) fetchCurrentLocation()
        } else {
            requestPermissions(missingPermissions.toTypedArray(), CAR_PERMISSION_REQUEST)
        }
    }

    private fun startVehicleRepository() {
        if (repository != null) return

        repository = VehicleSignalRepository(this) { state ->
            dashboard.showState(state)
        }.also { it.start() }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAR_PERMISSION_REQUEST) {
            if (checkSelfPermission(CAR_SPEED_PERMISSION) == PackageManager.PERMISSION_GRANTED) {
                startVehicleRepository()
                if (hasLocationPermission()) fetchCurrentLocation()
            } else {
                dashboard.showState(VehicleSignalRepository.SpeedState(unavailable = true))
            }
        } else if (requestCode == LOCATION_PERMISSION_REQUEST) {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            ) {
                fetchCurrentLocation()
            } else {
                dashboard.setLocationUnavailable()
            }
        }
    }

    private fun requestCurrentLocation() {
        if (!hasLocationPermission()) {
            requestPermissions(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                LOCATION_PERMISSION_REQUEST,
            )
            return
        }
        fetchCurrentLocation()
    }

    private fun hasLocationPermission(): Boolean {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    private fun fetchCurrentLocation() {
        val locationManager = getSystemService(LocationManager::class.java)
        this.locationManager = locationManager
        val hasFineLocation = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val providers = listOfNotNull(
            if (hasFineLocation) LocationManager.GPS_PROVIDER else null,
            LocationManager.NETWORK_PROVIDER,
        ).filter { provider -> runCatching { locationManager.isProviderEnabled(provider) }.getOrDefault(false) }
        val provider = providers.firstOrNull()
        if (provider == null) {
            dashboard.setLocationUnavailable()
            return
        }

        val lastKnown = providers.firstNotNullOfOrNull { name ->
            runCatching { locationManager.getLastKnownLocation(name) }.getOrNull()
        }
        lastKnown?.let(::resolveLocationLabel)
        if (!locationUpdatesStarted) {
            runCatching {
                locationManager.requestLocationUpdates(provider, 10_000L, 50f, mainExecutor, locationListener)
                locationUpdatesStarted = true
            }
        }
        locationManager.getCurrentLocation(provider, null, mainExecutor) { location ->
            if (location != null) resolveLocationLabel(location)
            else if (lastKnown == null) dashboard.setLocationUnavailable()
        }
    }

    private fun resolveLocationLabel(location: Location) {
        val coordinates = String.format(Locale.US, "GPS %.3f, %.3f", location.latitude, location.longitude)
        if (!Geocoder.isPresent()) {
            dashboard.setCurrentLocationLabel(coordinates, location.latitude, location.longitude)
            return
        }

        Geocoder(this, Locale.getDefault()).getFromLocation(
            location.latitude,
            location.longitude,
            1,
            object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) {
                    val address = addresses.firstOrNull()
                    val locality = listOfNotNull(address?.subLocality, address?.locality).distinct().joinToString(", ")
                    val displayName = locality.ifBlank { coordinates }
                    runOnUiThread {
                        dashboard.setCurrentLocationLabel(displayName, location.latitude, location.longitude)
                    }
                }

                override fun onError(errorMessage: String?) {
                    runOnUiThread {
                        dashboard.setCurrentLocationLabel(coordinates, location.latitude, location.longitude)
                    }
                }
            },
        )
    }

    override fun onBackPressed() {
        if (!dashboard.closeCameraPage()) super.onBackPressed()
    }

    override fun onDestroy() {
        repository?.stop()
        repository = null
        if (locationUpdatesStarted) {
            runCatching { locationManager?.removeUpdates(locationListener) }
            locationUpdatesStarted = false
        }
        super.onDestroy()
    }

    companion object {
        private const val CAR_SPEED_PERMISSION = "android.car.permission.CAR_SPEED"
        private const val CAR_ENERGY_PERMISSION = "android.car.permission.CAR_ENERGY"
        private const val CAR_INFO_PERMISSION = "android.car.permission.CAR_INFO"
        private const val CAR_PERMISSION_REQUEST = 1001
        private const val LOCATION_PERMISSION_REQUEST = 1002
        private val REQUESTED_CAR_PERMISSIONS = arrayOf(
            CAR_SPEED_PERMISSION,
            CAR_ENERGY_PERMISSION,
            CAR_INFO_PERMISSION,
        )
    }
}

