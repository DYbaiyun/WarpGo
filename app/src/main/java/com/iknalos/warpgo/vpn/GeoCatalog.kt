package com.iknalos.warpgo.vpn

import android.content.Context
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

data class GeoCity(val id: Long, val name: String, val population: Int)
data class GeoRegion(val code: String, val name: String, val cities: List<GeoCity>)
data class GeoCountry(val code: String, val englishName: String, val regions: List<GeoRegion>)

class GeoCatalog(
    val countries: List<GeoCountry>,
    val source: String,
) {
    private val byCode = countries.associateBy { it.code.uppercase(Locale.ROOT) }

    fun country(code: String): GeoCountry? = byCode[code.uppercase(Locale.ROOT)]

    fun region(countryCode: String, regionCode: String): GeoRegion? =
        country(countryCode)?.regions?.firstOrNull { it.code.equals(regionCode, ignoreCase = true) }

    /** Uses the platform's ICU data; falls back to GeoNames' English name. */
    fun displayCountryName(country: GeoCountry, displayLocale: Locale): String {
        val localized = runCatching {
            val loc = Locale.Builder().setRegion(country.code.uppercase(Locale.ROOT)).build()
            loc.getDisplayCountry(displayLocale)
        }.getOrNull()
        return if (localized.isNullOrBlank() || localized.equals(country.code, ignoreCase = true)) {
            country.englishName
        } else {
            localized
        }
    }

    companion object {
        @Volatile
        private var cached: GeoCatalog? = null
        private val lock = Any()

        fun load(context: Context): GeoCatalog {
            cached?.let { return it }
            synchronized(lock) {
                cached?.let { return it }
                val text = context.applicationContext.assets.open("geo/geo_catalog.json")
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
                return parse(text).also { cached = it }
            }
        }

        private val MARKS = Regex("\\p{M}+")

        fun normalize(value: String): String =
            Normalizer.normalize(value, Normalizer.Form.NFD)
                .replace(MARKS, "")
                .lowercase(Locale.ROOT)
                .trim()

        fun parse(json: String): GeoCatalog {
            val root = JSONObject(json)
            val arr = root.getJSONArray("countries")
            val countries = ArrayList<GeoCountry>(arr.length())
            for (i in 0 until arr.length()) {
                val c = arr.getJSONObject(i)
                val rArr = c.optJSONArray("regions") ?: org.json.JSONArray()
                val regions = ArrayList<GeoRegion>(rArr.length())
                for (j in 0 until rArr.length()) {
                    val r = rArr.getJSONObject(j)
                    val cArr = r.optJSONArray("cities") ?: org.json.JSONArray()
                    val cities = ArrayList<GeoCity>(cArr.length())
                    for (k in 0 until cArr.length()) {
                        val city = cArr.getJSONObject(k)
                        cities += GeoCity(
                            id = city.optLong("id"),
                            name = city.getString("name"),
                            population = city.optInt("pop"),
                        )
                    }
                    regions += GeoRegion(
                        code = r.getString("code").uppercase(Locale.ROOT),
                        name = r.getString("name"),
                        cities = cities,
                    )
                }
                countries += GeoCountry(
                    code = c.getString("code").uppercase(Locale.ROOT),
                    englishName = c.optString("name"),
                    regions = regions,
                )
            }
            return GeoCatalog(countries, root.optString("source"))
        }
    }
}
