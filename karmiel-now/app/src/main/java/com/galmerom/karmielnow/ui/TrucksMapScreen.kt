package com.galmerom.karmielnow.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.galmerom.karmielnow.domain.Truck
import com.galmerom.karmielnow.domain.truckPlaceLine
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.io.File

@Composable
fun TrucksMapScreen(trucks: List<Truck>, onPick: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val pick by rememberUpdatedState(onPick)
    val points = trucks.mapNotNull { truck ->
        val lat = truck.lat ?: return@mapNotNull null
        val lng = truck.lng ?: return@mapNotNull null
        truck to GeoPoint(lat, lng)
    }
    val map = remember(points.map { it.first.id }) {
        val config = Configuration.getInstance()
        config.userAgentValue = context.packageName
        config.osmdroidBasePath = context.cacheDir
        config.osmdroidTileCache = File(context.cacheDir, "osmdroid")
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            points.forEach { (truck, point) ->
                val marker = Marker(this)
                marker.position = point
                marker.title = truck.name
                marker.snippet = truckPlaceLine(truck)
                marker.setOnMarkerClickListener { clicked, _ ->
                    if (clicked.isInfoWindowShown) pick(truck.id) else clicked.showInfoWindow()
                    true
                }
                overlays.add(marker)
            }
            when (points.size) {
                0 -> Unit
                1 -> {
                    controller.setZoom(15.0)
                    controller.setCenter(points.first().second)
                }
                else -> zoomToBoundingBox(BoundingBox.fromGeoPoints(ArrayList(points.map { it.second })), false, 80)
            }
        }
    }
    DisposableEffect(map) {
        map.onResume()
        onDispose {
            map.onPause()
            map.onDetach()
        }
    }
    Column(Modifier.fillMaxSize()) {
        TextButton(onClick = onBack) { Text("חזרה") }
        Box(Modifier.weight(1f)) {
            AndroidView(factory = { map }, modifier = Modifier.fillMaxSize())
            Text("© OpenStreetMap", modifier = Modifier.align(Alignment.BottomStart))
        }
    }
}
