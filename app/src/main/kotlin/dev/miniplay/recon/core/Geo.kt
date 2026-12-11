package dev.miniplay.recon.core

import android.content.Context
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * IP 归属地：ip-api 在线解析（中文），进程内 + 磁盘缓存。
 *
 * 游戏下发的 IP 粒度只到市，这里也只补到市级；经纬度用于天网地图。
 */
object Geo {

    data class Area(
        val province: String = "",
        val city: String = "",
        val isp: String = "",
        val lat: Double = 0.0,
        val lon: Double = 0.0,
    ) {
        val text: String
            get() = listOf(province, city).filter { it.isNotBlank() }.joinToString(" ")
    }

    private val cache = ConcurrentHashMap<String, Area>()
    private var prefs: android.content.SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences("geo_cache", Context.MODE_PRIVATE)
        prefs = p
        for (key in p.all.keys) {
            val raw = p.getString(key, null) ?: continue
            try {
                val o = JSONObject(raw)
                cache[key] = Area(
                    province = o.optString("p", ""),
                    city = o.optString("c", ""),
                    isp = o.optString("i", ""),
                    lat = o.optDouble("lat", 0.0),
                    lon = o.optDouble("lon", 0.0),
                )
            } catch (_: Exception) {
            }
        }
    }

    fun cached(ip: String): Area? = cache[ip]

    fun cachedArea(ip: String): String = cache[ip]?.text ?: ""

    fun cachedIsp(ip: String): String = cache[ip]?.isp ?: ""

    /** 查一个 IP；命中缓存直接回，否则打 ip-api */
    fun lookup(ip: String, force: Boolean = false): Area? {
        if (!force) cache[ip]?.let { if (it.text.isNotBlank()) return it }
        val url = "http://ip-api.com/json/$ip?lang=zh-CN&fields=" +
            "status,country,regionName,city,isp,lat,lon"
        val area = try {
            val text = Net.get(url, mapOf("User-Agent" to "Mozilla/5.0"), timeoutSec = 10)
            val o = JSONObject(text)
            if (o.optString("status") != "success") return null
            Area(
                province = o.optString("regionName", ""),
                city = o.optString("city", ""),
                isp = o.optString("isp", ""),
                lat = o.optDouble("lat", 0.0),
                lon = o.optDouble("lon", 0.0),
            )
        } catch (_: Exception) {
            return null
        }
        cache[ip] = area
        prefs?.edit()?.putString(
            ip,
            JSONObject().apply {
                put("p", area.province)
                put("c", area.city)
                put("i", area.isp)
                put("lat", area.lat)
                put("lon", area.lon)
            }.toString(),
        )?.apply()
        return area
    }
}
