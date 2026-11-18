package it.liberafvg.emergenze.ui

import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker

data class MapPoint(val id: String, val lat: Double, val lon: Double, val title: String, val snippet: String, val color: Int)

private val FVG_CENTER = GeoPoint(46.06, 13.15)

/** Mappa OpenStreetMap (osmdroid). Le tile arrivano da tile.openstreetmap.org: non riceve la tua posizione, solo le tile visualizzate. */
@Composable
fun OsmMap(
    points: List<MapPoint>,
    userLat: Double?,
    userLon: Double?,
    focusId: String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
            minZoomLevel = 7.0
            maxZoomLevel = 19.0
            controller.setZoom(8.6)
            controller.setCenter(FVG_CENTER)
            isTilesScaledToDpi = true
        }
    }
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        mapView.onResume()
        onDispose {
            lifecycle.removeObserver(obs)
            mapView.onPause()
            mapView.onDetach()
        }
    }
    AndroidView(factory = { mapView }, modifier = modifier.clipToBounds()) { map ->
        map.overlays.clear()
        val base = ContextCompat.getDrawable(context, org.osmdroid.library.R.drawable.marker_default)
        var focus: Marker? = null
        for (p in points) {
            val m = Marker(map)
            m.position = GeoPoint(p.lat, p.lon)
            m.title = p.title
            m.snippet = p.snippet
            m.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            base?.constantState?.newDrawable()?.mutate()?.let {
                it.colorFilter = PorterDuffColorFilter(p.color, PorterDuff.Mode.MULTIPLY)
                m.icon = it
            }
            map.overlays.add(m)
            if (p.id == focusId) focus = m
        }
        if (userLat != null && userLon != null) {
            val me = Marker(map)
            me.position = GeoPoint(userLat, userLon)
            me.title = "Tu sei qui"
            me.snippet = "Posizione calcolata sul telefono, non inviata a nessuno"
            me.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            me.icon = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.rgb(25, 118, 210))
                setStroke(6, Color.WHITE)
                setSize(44, 44)
            }
            map.overlays.add(me)
        }
        map.overlays.add(CopyrightOverlay(context).apply { setTextSize(11) })
        val f = focus
        if (f != null) {
            map.controller.animateTo(f.position, 13.0, 600L)
            f.showInfoWindow()
        }
        map.invalidate()
    }
}
