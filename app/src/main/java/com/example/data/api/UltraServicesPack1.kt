package com.example.data.api

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

private const val TAG = "UltraPack1"

/**
 * 25 real free zero-key APIs: Finance, Crypto Markets, Weather Details,
 * Geo/Postal Lookup & World Country Data.
 */
class UltraServicesPack1(private val client: OkHttpClient) {

    private fun getText(url: String): String? = try {
        val req = Request.Builder().url(url).addHeader("User-Agent", "NovaAndroidApp/1.0").get().build()
        client.newCall(req).execute().use { if (it.isSuccessful) it.body?.string() else null }
    } catch (e: Exception) {
        Log.w(TAG, "GET failed: $url", e)
        null
    }

    private fun enc(v: String) = URLEncoder.encode(v.trim(), "UTF-8")

    private fun geocode(city: String): Triple<Double, Double, String>? {
        val raw = getText("https://geocoding-api.open-meteo.com/v1/search?name=${enc(city.ifBlank { "Delhi" })}&count=1") ?: return null
        val p = JSONObject(raw).optJSONArray("results")?.optJSONObject(0) ?: return null
        return Triple(p.getDouble("latitude"), p.getDouble("longitude"), p.optString("name", city))
    }

    fun execute(key: String, input: String): LiveApiResult? {
        val arg = input.trim()
        return when (key) {
            "fx_frankfurter" -> {
                val raw = getText("https://api.frankfurter.app/latest?from=USD&to=INR,EUR,GBP,JPY,AUD,CAD") ?: return null
                val r = JSONObject(raw).optJSONObject("rates") ?: return null
                LiveApiResult("Frankfurter ECB FX", "1 USD Live ECB Rates",
                    "INR: ${r.optDouble("INR")} · EUR: ${r.optDouble("EUR")} · GBP: ${r.optDouble("GBP")}\nJPY: ${r.optDouble("JPY")} · AUD: ${r.optDouble("AUD")} · CAD: ${r.optDouble("CAD")}",
                    "1 USD equals ${r.optDouble("INR")} INR.")
            }
            "fx_currencies" -> {
                val raw = getText("https://api.frankfurter.app/currencies") ?: return null
                val obj = JSONObject(raw)
                val list = obj.keys().asSequence().take(12).map { "$it: ${obj.getString(it)}" }.toList()
                LiveApiResult("Frankfurter Currencies", "Supported World Currencies", list.joinToString("\n"), "World currencies list ready.")
            }
            "crypto_trending" -> {
                val raw = getText("https://api.coingecko.com/api/v3/search/trending") ?: return null
                val coins = JSONObject(raw).optJSONArray("coins") ?: return null
                val lines = (0 until minOf(6, coins.length())).map { i ->
                    val c = coins.getJSONObject(i).getJSONObject("item")
                    "${i + 1}. ${c.optString("name")} (${c.optString("symbol")}) — Rank #${c.optInt("market_cap_rank")}"
                }
                LiveApiResult("CoinGecko Trending", "Trending Crypto Coins", lines.joinToString("\n"), lines.firstOrNull().orEmpty())
            }
            "crypto_global" -> {
                val raw = getText("https://api.coingecko.com/api/v3/global") ?: return null
                val d = JSONObject(raw).optJSONObject("data") ?: return null
                val active = d.optInt("active_cryptocurrencies")
                val markets = d.optInt("markets")
                val btcDom = String.format(Locale.US, "%.1f%%", d.optJSONObject("market_cap_percentage")?.optDouble("btc") ?: 0.0)
                LiveApiResult("CoinGecko Global", "Global Crypto Market", "Active Coins: $active · Markets: $markets\nBTC Dominance: $btcDom", "Bitcoin dominance $btcDom hai.")
            }
            "crypto_top5" -> {
                val raw = getText("https://api.coingecko.com/api/v3/coins/markets?vs_currency=inr&order=market_cap_desc&per_page=5&page=1") ?: return null
                val arr = JSONArray(raw)
                val lines = (0 until arr.length()).map { i ->
                    val c = arr.getJSONObject(i)
                    "${i + 1}. ${c.optString("name")}: ₹${String.format(Locale.US, "%,.0f", c.optDouble("current_price"))}"
                }
                LiveApiResult("CoinGecko Markets", "Top 5 Coins (INR)", lines.joinToString("\n"), lines.firstOrNull().orEmpty())
            }
            "crypto_exchanges" -> {
                val raw = getText("https://api.coingecko.com/api/v3/exchanges?per_page=5") ?: return null
                val arr = JSONArray(raw)
                val lines = (0 until arr.length()).map { i ->
                    val e = arr.getJSONObject(i)
                    "${i + 1}. ${e.optString("name")} (Trust: ${e.optInt("trust_score")}/10)"
                }
                LiveApiResult("CoinGecko Exchanges", "Top Crypto Exchanges", lines.joinToString("\n"), lines.firstOrNull().orEmpty())
            }
            "crypto_eth" -> fetchCoin("ethereum")
            "crypto_sol" -> fetchCoin("solana")
            "crypto_xrp" -> fetchCoin("ripple")
            "crypto_doge" -> fetchCoin("dogecoin")
            "weather_7day" -> {
                val (lat, lon, name) = geocode(arg) ?: return null
                val raw = getText("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&daily=temperature_2m_max,temperature_2m_min,precipitation_sum&timezone=auto") ?: return null
                val daily = JSONObject(raw).optJSONObject("daily") ?: return null
                val dates = daily.optJSONArray("time") ?: return null
                val highs = daily.optJSONArray("temperature_2m_max") ?: return null
                val lows = daily.optJSONArray("temperature_2m_min") ?: return null
                val lines = (0 until minOf(7, dates.length())).map { "${dates.getString(it)}: ${lows.getDouble(it)}°C – ${highs.getDouble(it)}°C" }
                LiveApiResult("Open-Meteo 7-Day", "$name 7-Day Forecast", lines.joinToString("\n"), "$name 7 day forecast ready.")
            }
            "weather_uv" -> {
                val (lat, lon, name) = geocode(arg) ?: return null
                val raw = getText("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&daily=uv_index_max&timezone=auto") ?: return null
                val uv = JSONObject(raw).optJSONObject("daily")?.optJSONArray("uv_index_max")?.optDouble(0) ?: return null
                val level = when { uv < 3 -> "Low"; uv < 6 -> "Moderate"; uv < 8 -> "High"; else -> "Very High" }
                LiveApiResult("Open-Meteo UV", "$name UV Index: $uv ($level)", "Sun protection advice based on peak UV today.", "$name ka UV index $uv hai.")
            }
            "weather_hourly" -> {
                val (lat, lon, name) = geocode(arg) ?: return null
                val raw = getText("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&hourly=temperature_2m,precipitation_probability&forecast_hours=6&timezone=auto") ?: return null
                val h = JSONObject(raw).optJSONObject("hourly") ?: return null
                val t = h.optJSONArray("time") ?: return null
                val temps = h.optJSONArray("temperature_2m") ?: return null
                val probs = h.optJSONArray("precipitation_probability") ?: return null
                val lines = (0 until minOf(6, t.length())).map { "${t.getString(it).substringAfter("T")}: ${temps.getDouble(it)}°C (Rain ${probs.getInt(it)}%)" }
                LiveApiResult("Open-Meteo Hourly", "$name Next 6 Hours", lines.joinToString("\n"), "$name hourly forecast ready.")
            }
            "geo_nominatim" -> {
                val raw = getText("https://nominatim.openstreetmap.org/search?q=${enc(arg.ifBlank { "Taj Mahal" })}&format=json&limit=1") ?: return null
                val obj = JSONArray(raw).optJSONObject(0) ?: return null
                LiveApiResult("OpenStreetMap", obj.optString("display_name").take(120), "Lat: ${obj.optString("lat")} · Lon: ${obj.optString("lon")}", "Coordinates mil gaye hain.")
            }
            "geo_elevation" -> {
                val (lat, lon, name) = geocode(arg) ?: return null
                val raw = getText("https://api.open-meteo.com/v1/elevation?latitude=$lat&longitude=$lon") ?: return null
                val elev = JSONObject(raw).optJSONArray("elevation")?.optDouble(0) ?: return null
                LiveApiResult("Open-Meteo Elevation", "$name Elevation: ${elev}m", "Latitude $lat · Longitude $lon", "$name sea level se $elev meter upar hai.")
            }
            "postal_city_in" -> {
                val raw = getText("https://api.postalpincode.in/postoffice/${enc(arg.ifBlank { "Delhi" })}") ?: return null
                val pos = JSONArray(raw).optJSONObject(0)?.optJSONArray("PostOffice") ?: return null
                val lines = (0 until minOf(5, pos.length())).map { i ->
                    val p = pos.getJSONObject(i)
                    "${p.optString("Name")} — PIN ${p.optString("Pincode")} (${p.optString("State")})"
                }
                LiveApiResult("India Post Search", "Post Offices: $arg", lines.joinToString("\n"), lines.firstOrNull().orEmpty())
            }
            "zip_uk" -> fetchZip("gb", arg.ifBlank { "SW1A" })
            "zip_de" -> fetchZip("de", arg.ifBlank { "10115" })
            "zip_fr" -> fetchZip("fr", arg.ifBlank { "75001" })
            "zip_ca" -> fetchZip("ca", arg.ifBlank { "M5V" })
            "zip_au" -> fetchZip("au", arg.ifBlank { "2000" })
            "country_region" -> {
                val raw = getText("https://restcountries.com/v3.1/region/${enc(arg.ifBlank { "asia" })}") ?: return null
                val arr = JSONArray(raw)
                val names = (0 until minOf(12, arr.length())).map { arr.getJSONObject(it).getJSONObject("name").getString("common") }
                LiveApiResult("REST Countries Region", "Countries in $arg (${arr.length()} total)", names.joinToString(", "), "${arr.length()} countries found.")
            }
            "country_capital" -> {
                val raw = getText("https://restcountries.com/v3.1/capital/${enc(arg.ifBlank { "Tokyo" })}") ?: return null
                val c = JSONArray(raw).optJSONObject(0) ?: return null
                LiveApiResult("REST Countries Capital", c.getJSONObject("name").getString("common"), "Capital: $arg · Region: ${c.optString("region")} · Pop: ${c.optLong("population")}", "$arg is the capital of ${c.getJSONObject("name").getString("common")}.")
            }
            "country_lang" -> {
                val raw = getText("https://restcountries.com/v3.1/lang/${enc(arg.ifBlank { "hindi" })}") ?: return null
                val arr = JSONArray(raw)
                val names = (0 until minOf(10, arr.length())).map { arr.getJSONObject(it).getJSONObject("name").getString("common") }
                LiveApiResult("REST Countries Lang", "Countries speaking $arg", names.joinToString(", "), names.firstOrNull().orEmpty())
            }
            "country_currency" -> {
                val raw = getText("https://restcountries.com/v3.1/currency/${enc(arg.ifBlank { "inr" })}") ?: return null
                val arr = JSONArray(raw)
                val names = (0 until minOf(10, arr.length())).map { arr.getJSONObject(it).getJSONObject("name").getString("common") }
                LiveApiResult("REST Countries FX", "Countries using $arg", names.joinToString(", "), names.firstOrNull().orEmpty())
            }
            else -> null
        }
    }

    private fun fetchCoin(coinId: String): LiveApiResult? {
        val raw = getText("https://api.coingecko.com/api/v3/simple/price?ids=$coinId&vs_currencies=inr,usd&include_24hr_change=true") ?: return null
        val o = JSONObject(raw).optJSONObject(coinId) ?: return null
        val inr = o.optDouble("inr")
        val usd = o.optDouble("usd")
        val ch = String.format(Locale.US, "%+.2f%%", o.optDouble("usd_24h_change"))
        val name = coinId.replaceFirstChar { it.uppercase() }
        return LiveApiResult("CoinGecko Live", "$name: ₹${String.format(Locale.US, "%,.0f", inr)}", "USD: $${String.format(Locale.US, "%,.2f", usd)} · 24h: $ch", "$name ₹${String.format(Locale.US, "%.0f", inr)} hai.")
    }

    private fun fetchZip(country: String, code: String): LiveApiResult? {
        val raw = getText("https://api.zippopotam.us/$country/${enc(code)}") ?: return null
        val obj = JSONObject(raw)
        val p = obj.optJSONArray("places")?.optJSONObject(0) ?: return null
        return LiveApiResult("Zippopotam ${country.uppercase()}", "$code — ${p.optString("place name")}", "State/Region: ${p.optString("state")} · Country: ${obj.optString("country")}", p.optString("place name"))
    }
}
