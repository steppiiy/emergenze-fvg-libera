package it.liberafvg.emergenze.ui

import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

data class MapPoint(val id: String, val lat: Double, val lon: Double, val title: String, val color: Int, val star: Boolean = false)

private val FVG_CENTER = GeoPoint(46.06, 13.15)

private class MapHolder {
    var points: List<MapPoint>? = null
    var user: Pair<Double, Double>? = null
    var focus: String? = null
    var selected: String? = null
}

/**
 * Mappa OpenStreetMap (osmdroid). Le tile arrivano da tile.openstreetmap.org: il server non riceve la tua
 * posizione, solo le tile visualizzate. Toccando un segnaposto si chiama [onMarkerClick]; toccando la mappa [onMapTap].
 */
@Composable
fun OsmMap(
    points: List<MapPoint>,
    userLat: Double?,
    userLon: Double?,
    focusId: String?,
    onMarkerClick: (String) -> Unit,
    onMapTap: () -> Unit,
    modifier: Modifier = Modifier,
    focusSerial: Int = 0,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val clickCb by rememberUpdatedState(onMarkerClick)
    val tapCb by rememberUpdatedState(onMapTap)
    val holder = remember { MapHolder() }
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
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
    val focusKey = "$focusId#$focusSerial"
    AndroidView(factory = { mapView }, modifier = modifier.clipToBounds()) { map ->
        val user = if (userLat != null && userLon != null) userLat to userLon else null
        // Ricostruisce i segnaposto solo quando cambiano i dati (417 farmacie: evitare lavoro inutile)
        if (holder.points != points || holder.user != user || holder.selected != focusId) {
            holder.points = points
            holder.user = user
            holder.selected = focusId
            map.overlays.clear()
            map.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean { tapCb(); return true }
                override fun longPressHelper(p: GeoPoint?): Boolean = false
            }))
            val base = ContextCompat.getDrawable(context, org.osmdroid.library.R.drawable.marker_default)
            val density = context.resources.displayMetrics.density
            for (p in points.sortedBy { it.id == focusId }) {
                val m = Marker(map)
                m.position = GeoPoint(p.lat, p.lon)
                m.title = p.title
                m.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                base?.constantState?.newDrawable()?.mutate()?.let {
                    it.colorFilter = PorterDuffColorFilter(p.color, PorterDuff.Mode.MULTIPLY)
                    if (p.id == focusId) {
                        // segnaposto selezionato più grande
                        val w = (it.intrinsicWidth * 1.5f).toInt(); val h = (it.intrinsicHeight * 1.5f).toInt()
                        m.icon = android.graphics.drawable.BitmapDrawable(context.resources,
                            android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).also { bmp ->
                                val c = android.graphics.Canvas(bmp); it.setBounds(0, 0, w, h); it.draw(c)
                            })
                    } else m.icon = it
                }
                m.setOnMarkerClickListener { _, _ -> clickCb(p.id); true }
                map.overlays.add(m)
            }
            if (user != null) {
                val me = Marker(map)
                me.position = GeoPoint(user.first, user.second)
                me.title = "Tu sei qui"
                me.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                me.icon = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(Color.rgb(25, 118, 210))
                    setStroke((2 * density).toInt(), Color.WHITE)
                    setSize((16 * density).toInt(), (16 * density).toInt())
                }
                me.setOnMarkerClickListener { _, _ -> true }
                map.overlays.add(me)
            }
            map.overlays.add(CopyrightOverlay(context).apply { setTextSize(11) })
            map.invalidate()
        }
        if (holder.focus != focusKey) {
            holder.focus = focusKey
            points.firstOrNull { it.id == focusId }?.let { p ->
                map.controller.animateTo(GeoPoint(p.lat, p.lon), maxOf(map.zoomLevelDouble, 12.5), 500L)
            }
        }
    }
}
