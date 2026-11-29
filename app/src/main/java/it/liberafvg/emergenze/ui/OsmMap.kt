package it.liberafvg.emergenze.ui

import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.simplefastpoint.LabelledGeoPoint
import org.osmdroid.views.overlay.simplefastpoint.SimpleFastPointOverlay
import org.osmdroid.views.overlay.simplefastpoint.SimpleFastPointOverlayOptions
import org.osmdroid.views.overlay.simplefastpoint.SimplePointTheme
import org.osmdroid.views.overlay.simplefastpoint.StyledLabelledGeoPoint

data class MapPoint(
    val id: String,
    val lat: Double,
    val lon: Double,
    val title: String,
    val color: Int,
    val star: Boolean = false,
    /** Testo accanto al segnaposto (es. il prezzo). Nascosto con lo zoom basso. */
    val label: String? = null,
)

private val MAP_CENTER = GeoPoint(46.06, 13.15)
private const val LABEL_MIN_ZOOM = 12.0
private const val SIMPLE_MAX_ZOOM = 9.0

private class MapHolder {
    var points: List<MapPoint> = emptyList()
    var user: Pair<Double, Double>? = null
    var focus: String? = null
    var selected: String? = null
    var viewKey: String? = null
    var pending: Runnable? = null
    var click: (String) -> Unit = {}
    var tap: () -> Unit = {}
    var limitaSegnaposto: Boolean = true
}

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
    /** Se vero (farmacie e sanità) si disegnano al massimo 80 marker. Se falso (distributori) restano tutti visibili. */
    limitaSegnaposto: Boolean = true,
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
            controller.setCenter(MAP_CENTER)
            isTilesScaledToDpi = true
            addMapListener(object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean {
                    scheduleOverlaySync(this@apply, holder)
                    return false
                }
                override fun onZoom(event: ZoomEvent?): Boolean {
                    scheduleOverlaySync(this@apply, holder)
                    return false
                }
            })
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
            holder.pending?.let { mapView.removeCallbacks(it) }
            lifecycle.removeObserver(obs)
            mapView.onPause()
            mapView.onDetach()
        }
    }
    val focusKey = "$focusId#$focusSerial"
    AndroidView(factory = { mapView }, modifier = modifier.clipToBounds()) { map ->
        holder.points = points
        holder.user = if (userLat != null && userLon != null) userLat to userLon else null
        holder.selected = focusId
        holder.click = clickCb
        holder.tap = tapCb
        holder.limitaSegnaposto = limitaSegnaposto
        syncOverlays(map, holder, context)
        if (holder.focus != focusKey) {
            holder.focus = focusKey
            points.firstOrNull { it.id == focusId }?.let { p ->
                map.controller.animateTo(GeoPoint(p.lat, p.lon), maxOf(map.zoomLevelDouble, 12.5), 500L)
            }
        }
    }
}

private fun scheduleOverlaySync(map: MapView, holder: MapHolder) {
    holder.pending?.let { map.removeCallbacks(it) }
    val r = Runnable { syncOverlays(map, holder, map.context) }
    holder.pending = r
    map.postDelayed(r, 60)
}

private fun syncOverlays(map: MapView, holder: MapHolder, context: android.content.Context) {
    val points = holder.points
    val user = holder.user
    val selected = holder.selected
    val zoom = map.zoomLevelDouble
    val showLabels = zoom >= LABEL_MIN_ZOOM
    val simple = zoom < SIMPLE_MAX_ZOOM
    val bbox = map.boundingBox ?: return
    val limita = holder.limitaSegnaposto
    val padLat = (bbox.latNorth - bbox.latSouth).coerceAtLeast(0.01) * 0.15
    val padLon = (bbox.lonEast - bbox.lonWest).coerceAtLeast(0.01) * 0.15
    val inView = points.filter { p ->
        p.id == selected || inPadded(p.lat, p.lon, bbox, padLat, padLon)
    }
    val visible = if (limita) MarkerLimite.scegli(inView, selected) else inView
    // Chiave arrotondata: non ricostruire i marker a ogni pixel di scorrimento.
    val slat = ((bbox.latNorth - bbox.latSouth) * 0.2).coerceAtLeast(0.02)
    val slon = ((bbox.lonEast - bbox.lonWest) * 0.2).coerceAtLeast(0.02)
    fun bucket(v: Double, s: Double) = (Math.round(v / s) * 1000).toLong()
    val content = points.sumOf { (it.id + (it.label ?: "") + it.color).hashCode() }
    val key = if (limita) listOf(
        points.size, content, selected, user, showLabels, simple, "cap",
        bucket(bbox.latSouth, slat), bucket(bbox.latNorth, slat),
        bucket(bbox.lonWest, slon), bucket(bbox.lonEast, slon),
        visible.size,
    ).joinToString("|") else listOf(
        // Overlay veloce + etichette disegnate a ogni frame: non ricostruire a ogni scorrimento o zoom.
        points.size, content, selected, user, "fast",
    ).joinToString("|")
    if (holder.viewKey == key) return
    holder.viewKey = key

    try {
    map.overlays.clear()
    map.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
        override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean { holder.tap(); return true }
        override fun longPressHelper(p: GeoPoint?): Boolean = false
    }))
    val base = ContextCompat.getDrawable(context, org.osmdroid.library.R.drawable.marker_default)
    val density = context.resources.displayMetrics.density
    val daMarker = if (limita) visible else visible.filter { it.star || it.id == selected }
    if (!limita) {
        val rest = points.filter { !it.star && it.id != selected }
        if (rest.isNotEmpty()) {
            val paints = HashMap<Int, Paint>()
            fun paintOf(color: Int): Paint = paints.getOrPut(color) {
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = color
                    style = Paint.Style.FILL
                }
            }
            val geo = rest.map { p ->
                StyledLabelledGeoPoint(p.lat, p.lon, "", paintOf(p.color), null)
            }
            val theme = SimplePointTheme(geo, false, true)
            val opts = SimpleFastPointOverlayOptions.getDefaultStyle()
                .setAlgorithm(SimpleFastPointOverlayOptions.RenderingAlgorithm.MAXIMUM_OPTIMIZATION)
                .setRadius(8f * density / 2.5f)
                .setSelectedRadius(12f)
                .setIsClickable(true)
                .setMinZoomShowLabels(Int.MAX_VALUE)
                .setSymbol(SimpleFastPointOverlayOptions.Shape.CIRCLE)
            val fast = SimpleFastPointOverlay(theme, opts)
            fast.setOnClickListener { _, index ->
                val i = index?.toInt() ?: return@setOnClickListener
                if (i in rest.indices) holder.click(rest[i].id)
            }
            map.overlays.add(fast)
            // Etichette come prima (sfondo scuro, testo bianco), solo sui punti in vista e con zoom sufficiente.
            map.overlays.add(PrezzoEtichettaOverlay(rest, density))
        }
    }
    for (p in daMarker.sortedBy { it.id == selected }) {
        val m = Marker(map)
        m.position = GeoPoint(p.lat, p.lon)
        m.title = p.title
        val label = if (showLabels) p.label else null
        if (simple && p.id != selected) {
            m.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            m.icon = dotIcon(p.color, density, selected = false)
        } else {
            m.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            m.icon = buildMarkerIcon(context, base, p.color, label, p.id == selected, density)
        }
        m.setOnMarkerClickListener { _, _ -> holder.click(p.id); true }
        map.overlays.add(m)
    }
    if (user != null) {
        val me = Marker(map)
        me.position = GeoPoint(user.first, user.second)
        me.title = "Tu sei qui"
        me.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        me.icon = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.rgb(25, 118, 210))
            setStroke((2 * density).toInt(), Color.WHITE)
            setSize((16 * density).toInt(), (16 * density).toInt())
        }
        me.setOnMarkerClickListener { _, _ -> true }
        map.overlays.add(me)
    }
    map.overlays.add(CopyrightOverlay(context).apply { setTextSize(11) })
    map.invalidate()
    } catch (_: Exception) {
        // Meglio una mappa vuota o parziale che un crash (es. troppi segnaposto in memoria).
        runCatching { map.invalidate() }
    }
}

private fun inPadded(lat: Double, lon: Double, bbox: BoundingBox, padLat: Double, padLon: Double): Boolean =
    lat >= bbox.latSouth - padLat && lat <= bbox.latNorth + padLat &&
        lon >= bbox.lonWest - padLon && lon <= bbox.lonEast + padLon

private fun dotIcon(color: Int, density: Float, selected: Boolean): GradientDrawable {
    val s = ((if (selected) 16 else 10) * density).toInt().coerceAtLeast(8)
    return GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setStroke((1.5f * density).toInt(), Color.WHITE)
        setSize(s, s)
    }
}

private fun buildMarkerIcon(
    context: android.content.Context,
    base: android.graphics.drawable.Drawable?,
    color: Int,
    label: String?,
    selected: Boolean,
    density: Float,
): android.graphics.drawable.Drawable? {
    val pin = base?.constantState?.newDrawable()?.mutate() ?: return null
    pin.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.MULTIPLY)
    val scale = if (selected) 1.5f else 1f
    val pw = (pin.intrinsicWidth * scale).toInt().coerceAtLeast(1)
    val ph = (pin.intrinsicHeight * scale).toInt().coerceAtLeast(1)
    if (label.isNullOrBlank()) {
        val bmp = android.graphics.Bitmap.createBitmap(pw, ph, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        pin.setBounds(0, 0, pw, ph)
        pin.draw(c)
        return android.graphics.drawable.BitmapDrawable(context.resources, bmp)
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = Color.WHITE
        textSize = 11f * density
        typeface = Typeface.DEFAULT_BOLD
        setShadowLayer(2f * density, 0f, 1f * density, Color.argb(180, 0, 0, 0))
    }
    val tw = paint.measureText(label)
    val th = paint.fontMetrics.let { it.bottom - it.top }
    val padX = 4f * density
    val padY = 2f * density
    val lw = (tw + padX * 2).toInt()
    val lh = (th + padY * 2).toInt()
    val w = maxOf(pw, lw)
    val h = ph + lh + (2 * density).toInt()
    val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.argb(220, 20, 20, 20) }
    val rx = 4f * density
    val left = (w - lw) / 2f
    c.drawRoundRect(left, 0f, left + lw, lh.toFloat(), rx, rx, bg)
    val fm = paint.fontMetrics
    c.drawText(label, left + padX, padY - fm.top, paint)
    val px = (w - pw) / 2
    pin.setBounds(px, lh + (2 * density).toInt(), px + pw, lh + (2 * density).toInt() + ph)
    pin.draw(c)
    return android.graphics.drawable.BitmapDrawable(context.resources, bmp)
}


/**
 * Prezzo accanto ai pallini della mappa distributori: stesso aspetto dei preferiti
 * (sfondo scuro arrotondato, testo bianco, dimensioni in dp), solo se lo zoom è alto
 * e il punto è nella zona visibile.
 */
internal class PrezzoEtichettaOverlay(
    private val punti: List<MapPoint>,
    private val density: Float,
    private val maxEtichette: Int = 120,
) : Overlay() {
    override fun draw(c: android.graphics.Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        if (mapView.zoomLevelDouble < LABEL_MIN_ZOOM) return
        val bbox = mapView.boundingBox ?: return
        val visibili = ArrayList<MapPoint>()
        for (p in punti) {
            if (p.label.isNullOrBlank()) continue
            if (p.lat < bbox.latSouth || p.lat > bbox.latNorth || p.lon < bbox.lonWest || p.lon > bbox.lonEast) continue
            visibili += p
        }
        if (visibili.isEmpty()) return
        val scelti = if (visibili.size <= maxEtichette) visibili else {
            val cx = (bbox.latNorth + bbox.latSouth) / 2.0
            val cy = (bbox.lonEast + bbox.lonWest) / 2.0
            visibili.sortedBy { (it.lat - cx) * (it.lat - cx) + (it.lon - cy) * (it.lon - cy) }.take(maxEtichette)
        }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f * density
            typeface = Typeface.DEFAULT_BOLD
        }
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(220, 20, 20, 20) }
        val padX = 4f * density
        val padY = 2f * density
        val rx = 4f * density
        val gap = 8f * density
        val fm = text.fontMetrics
        val th = fm.bottom - fm.top
        val lh = th + padY * 2
        val screen = android.graphics.Point()
        val proj = mapView.projection
        for (p in scelti) {
            val label = p.label ?: continue
            proj.toPixels(GeoPoint(p.lat, p.lon), screen)
            val tw = text.measureText(label)
            val lw = tw + padX * 2
            val left = screen.x - lw / 2f
            val top = screen.y - gap - lh
            c.drawRoundRect(left, top, left + lw, top + lh, rx, rx, bg)
            c.drawText(label, left + padX, top + padY - fm.top, text)
        }
    }
}
