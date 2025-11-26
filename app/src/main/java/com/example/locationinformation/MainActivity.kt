package com.example.locationinformation

import android.Manifest
import android.content.pm.PackageManager
import android.location.Geocoder
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.*
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*
import androidx.activity.compose.rememberLauncherForActivityResult
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var fusedClient: FusedLocationProviderClient
    private lateinit var locationCallback: LocationCallback

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        fusedClient = LocationServices.getFusedLocationProviderClient(this)

        setContent {

            var userPosition by remember { mutableStateOf<LatLng?>(null) }

            // ⭐ 多个标记
            var customMarkers by remember { mutableStateOf(listOf<LatLng>()) }

            // ⭐ 当前选中要删除的标记
            var selectedMarker by remember { mutableStateOf<LatLng?>(null) }

            // 控制弹窗是否显示
            var showDeleteDialog by remember { mutableStateOf(false) }

            var address by remember { mutableStateOf("Retrieving location…") }

            val scope = rememberCoroutineScope()

            val cameraPositionState = rememberCameraPositionState {
                position = CameraPosition.fromLatLngZoom(
                    LatLng(42.35, -71.10),
                    14f
                )
            }

            // 权限请求
            val launcher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted)
                    startLocationUpdates { latLng ->
                        userPosition = latLng
                        address = getAddress(latLng)
                    }
            }

            // 页面启动检查权限
            LaunchedEffect(Unit) {
                if (ActivityCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    launcher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                } else {
                    startLocationUpdates { latLng ->
                        userPosition = latLng
                        address = getAddress(latLng)
                    }
                }
            }

            MaterialTheme {
                Box(Modifier.fillMaxSize()) {

                    Column(Modifier.fillMaxSize()) {

                        Text(
                            text = "📍 Current address：$address",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyLarge
                        )

                        GoogleMap(
                            modifier = Modifier.fillMaxSize(),
                            cameraPositionState = cameraPositionState,
                            properties = MapProperties(isMyLocationEnabled = true),
                            onMapClick = { latLng ->

                                customMarkers = customMarkers + latLng
                                address = getAddress(latLng)

                                scope.launch {
                                    cameraPositionState.animate(
                                        CameraUpdateFactory.newLatLngZoom(latLng, 16f),
                                        800
                                    )
                                }
                            }
                        ) {

                            // 显示用户位置
                            userPosition?.let {
                                Marker(
                                    state = MarkerState(position = it),
                                    title = "Current location"
                                )
                            }

                            // ⭐ 显示多个标记 + 点击每个标记可删除
                            customMarkers.forEach { markerLatLng ->
                                Marker(
                                    state = MarkerState(position = markerLatLng),
                                    title = "Custom Marker",
                                    onClick = {
                                        selectedMarker = markerLatLng
                                        showDeleteDialog = true
                                        true // 表示事件已处理
                                    }
                                )
                            }
                        }
                    }

                    // 删除所有标记按钮（可选）
                    IconButton(
                        onClick = { customMarkers = emptyList() },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete all markers",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    // ⭐ 删除单个标记弹窗
                    if (showDeleteDialog && selectedMarker != null) {
                        AlertDialog(
                            onDismissRequest = { showDeleteDialog = false },
                            title = { Text("Delete this marker?") },
                            text = { Text("Do you want to remove this marker from the map?") },
                            confirmButton = {
                                TextButton(onClick = {
                                    customMarkers = customMarkers - selectedMarker!!
                                    selectedMarker = null
                                    showDeleteDialog = false
                                }) {
                                    Text("Delete")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = {
                                    selectedMarker = null
                                    showDeleteDialog = false
                                }) {
                                    Text("Cancel")
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    private fun startLocationUpdates(onLocationChange: (LatLng) -> Unit) {
        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            30000
        ).build()

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                onLocationChange(LatLng(loc.latitude, loc.longitude))
            }
        }

        fusedClient.requestLocationUpdates(
            request,
            locationCallback,
            mainLooper
        )
    }

    private fun getAddress(latLng: LatLng): String {
        return try {
            val geocoder = Geocoder(this, Locale.getDefault())
            val list = geocoder.getFromLocation(latLng.latitude, latLng.longitude, 1)
            list?.firstOrNull()?.getAddressLine(0) ?: "Unable to obtain address"
        } catch (e: Exception) {
            "Address resolution failed."
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::locationCallback.isInitialized) {
            fusedClient.removeLocationUpdates(locationCallback)
        }
    }
}