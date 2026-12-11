package dev.miniplay.recon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.miniplay.recon.core.AppState
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 天网地图：原生 MapView（osmdroid），底图用高德瓦片，不做 WebView。
 *
 * IP 归属地是 WGS-84，高德瓦片是 GCJ-02，标记落点前先做偏移换算。
 */
@Composable
fun MapScreen(state: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val points = state.mapPoints()
    val version = state.mapVersion
    var selected by remember { mutableStateOf<Map<String, Any?>?>(null) }
    var mapView by remember { mutableStateOf<MapView?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "落点 ${points.size}",
                        style = MiuixTheme.textStyles.title4,
                    )
                    Text(
                        text = "原生地图 · 高德瓦片 · GCJ-02 换算",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                MiuixButton(
                    text = "刷新",
                    onClick = { scope.launch { state.loadFriends() } },
                    enabled = !state.busy,
                    colors = ButtonDefaults.buttonColors(),
                )
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    Configuration.getInstance().load(
                        ctx,
                        ctx.getSharedPreferences("osmdroid", android.content.Context.MODE_PRIVATE),
                    )
                    Configuration.getInstance().userAgentValue = ctx.packageName
                    MapView(ctx).apply {
                        setTileSource(AMapTileSource())
                        setMultiTouchControls(true)
                        setUseDataConnection(true)
                        controller.setZoom(5.0)
                        controller.setCenter(GeoPoint(34.5, 108.9))
                        mapView = this
                    }
                },
                update = { view ->
                    renderMarkers(view, points, version) { selected = it }
                },
            )
        }

        DisposableEffect(Unit) {
            onDispose {
                mapView?.onDetach()
                mapView = null
            }
        }

        selected?.let { point ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .padding(16.dp),
                ) {
                    Text(
                        text = (point["nick"] as? String).orEmpty().ifBlank {
                            "迷你号 ${point["uin"]}"
                        },
                        style = MiuixTheme.textStyles.title4,
                    )
                    Spacer(Modifier.height(4.dp))
                    KeyValue("迷你号", (point["uin"] ?: "").toString())
                    KeyValue("IP", (point["ip"] as? String).orEmpty())
                    KeyValue("归属地", (point["area"] as? String).orEmpty())
                    KeyValue("运营商", (point["isp"] as? String).orEmpty())
                    KeyValue("机型", (point["model"] as? String).orEmpty() + " · " + (point["system"] as? String).orEmpty())
                    KeyValue("最后登录", (point["last"] as? String).orEmpty())
                }
            }
        }
    }
}

private fun renderMarkers(
    map: MapView,
    points: List<Map<String, Any?>>,
    version: Int,
    onSelect: (Map<String, Any?>) -> Unit,
) {
    val tag = "v$version"
    if (map.tag == tag) return
    map.tag = tag
    map.overlays.clear()
    for (point in points) {
        val lat = (point["lat"] as? Number)?.toDouble() ?: continue
        val lon = (point["lon"] as? Number)?.toDouble() ?: continue
        if (lat == 0.0 && lon == 0.0) continue
        val gcj = wgs2gcj(lat, lon)
        val marker = Marker(map).apply {
            position = GeoPoint(gcj.first, gcj.second)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            title = (point["nick"] as? String).orEmpty()
            setOnMarkerClickListener { _, _ ->
                onSelect(point)
                true
            }
        }
        map.overlays.add(marker)
    }
}

/** WGS-84 → GCJ-02，高德底图必须换算 */
private fun wgs2gcj(lat: Double, lon: Double): Pair<Double, Double> {
    val a = 6378245.0
    val ee = 0.00669342162296594323
    if (lon < 72.004 || lon > 137.8347 || lat < 0.8293 || lat > 55.8271) return lat to lon

    fun transformLat(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * Math.sqrt(Math.abs(x))
        ret += (20.0 * Math.sin(6.0 * x * Math.PI) + 20.0 * Math.sin(2.0 * x * Math.PI)) * 2.0 / 3.0
        ret += (20.0 * Math.sin(y * Math.PI) + 40.0 * Math.sin(y / 3.0 * Math.PI)) * 2.0 / 3.0
        ret += (160.0 * Math.sin(y / 12.0 * Math.PI) + 320 * Math.sin(y * Math.PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    fun transformLon(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * Math.sqrt(Math.abs(x))
        ret += (20.0 * Math.sin(6.0 * x * Math.PI) + 20.0 * Math.sin(2.0 * x * Math.PI)) * 2.0 / 3.0
        ret += (20.0 * Math.sin(x * Math.PI) + 40.0 * Math.sin(x / 3.0 * Math.PI)) * 2.0 / 3.0
        ret += (150.0 * Math.sin(x / 12.0 * Math.PI) + 300.0 * Math.sin(x / 30.0 * Math.PI)) * 2.0 / 3.0
        return ret
    }

    var dLat = transformLat(lon - 105.0, lat - 35.0)
    var dLon = transformLon(lon - 105.0, lat - 35.0)
    val radLat = lat / 180.0 * Math.PI
    var magic = Math.sin(radLat)
    magic = 1 - ee * magic * magic
    val sqrtMagic = Math.sqrt(magic)
    dLat = (dLat * 180.0) / ((a * (1 - ee)) / (magic * sqrtMagic) * Math.PI)
    dLon = (dLon * 180.0) / (a / sqrtMagic * Math.cos(radLat) * Math.PI)
    return (lat + dLat) to (lon + dLon)
}

/** 高德栅格瓦片（XYZ，与 OSM 同轴），中文标注 */
private class AMapTileSource : OnlineTileSourceBase(
    "AMap",
    3,
    18,
    256,
    "",
    arrayOf("https://webrd01.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8&"),
) {
    override fun getTileURLString(pMapTileIndex: Long): String =
        "https://webrd01.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8" +
            "&x=" + MapTileIndex.getX(pMapTileIndex) +
            "&y=" + MapTileIndex.getY(pMapTileIndex) +
            "&z=" + MapTileIndex.getZoom(pMapTileIndex)
}
