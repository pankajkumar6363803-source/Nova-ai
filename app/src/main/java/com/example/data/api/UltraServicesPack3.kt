package com.example.data.api

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Calendar

private const val TAG = "UltraPack3"

/**
 * 25 real free APIs: Hindi/English Wikipedia, WordNet/Datamuse, Science,
 * NASA NEO Asteroids, FDA Health, Sacred Texts & Upcoming Launches.
 */
class UltraServicesPack3(private val client: OkHttpClient) {

    private fun getText(url: String): String? = try {
        val req = Request.Builder().url(url).addHeader("User-Agent", "NovaAndroidApp/1.0").get().build()
        client.newCall(req).execute().use { if (it.isSuccessful) it.body?.string() else null }
    } catch (e: Exception) {
        Log.w(TAG, "GET failed: $url", e)
        null
    }

    private fun enc(v: String) = URLEncoder.encode(v.trim(), "UTF-8")

    fun execute(key: String, input: String): LiveApiResult? {
        val arg = input.trim()
        val cal = Calendar.getInstance()
        val mm = String.format("%02d", cal.get(Calendar.MONTH) + 1)
        val dd = String.format("%02d", cal.get(Calendar.DAY_OF_MONTH))

        return when (key) {
            "wiki_random" -> {
                val raw = getText("https://en.wikipedia.org/api/rest_v1/page/random/summary") ?: return null
                val o = JSONObject(raw)
                LiveApiResult("Wikipedia Random", o.optString("title"), o.optString("extract").take(420), o.optString("title"))
            }
            "wiki_hindi" -> {
                val raw = getText("https://hi.wikipedia.org/api/rest_v1/page/summary/${enc(arg.ifBlank { "भारत" }.replace(" ", "_"))}") ?: return null
                val o = JSONObject(raw)
                LiveApiResult("Hindi Wikipedia", o.optString("title"), o.optString("extract").take(420), o.optString("title"))
            }
            "wiki_search" -> {
                val raw = getText("https://en.wikipedia.org/w/api.php?action=opensearch&search=${enc(arg.ifBlank { "Science" })}&limit=5&format=json") ?: return null
                val titles = JSONArray(raw).optJSONArray(1) ?: return null
                val list = (0 until titles.length()).map { "${it + 1}. ${titles.getString(it)}" }
                LiveApiResult("Wikipedia Search", "Matches for \"$arg\"", list.joinToString("\n"), list.firstOrNull().orEmpty())
            }
            "wiki_events_today" -> onThisDay("events", mm, dd, "Today in History")
            "wiki_births_today" -> onThisDay("births", mm, dd, "Born Today")
            "wiki_deaths_today" -> onThisDay("deaths", mm, dd, "Historical Memorials")
            "wiki_holidays_today" -> onThisDay("holidays", mm, dd, "World Observances Today")
            "dm_antonym" -> datamuse("rel_ant", arg.ifBlank { "happy" }, "Antonyms")
            "dm_sounds" -> datamuse("sl", arg.ifBlank { "elefant" }, "Sounds Like")
            "dm_spelled" -> datamuse("sp", arg.ifBlank { "prog*" }, "Spelled Like")
            "dm_adj" -> datamuse("rel_jjb", arg.ifBlank { "ocean" }, "Describing Words")
            "dm_noun" -> datamuse("rel_jja", arg.ifBlank { "bright" }, "Matching Nouns")
            "dm_trigger" -> datamuse("rel_trg", arg.ifBlank { "cow" }, "Associated Words")
            "dm_hypernym" -> datamuse("rel_spc", arg.ifBlank { "color" }, "Specific Kinds")
            "dm_part" -> datamuse("rel_par", arg.ifBlank { "car" }, "Part Of")
            "bible_random" -> {
                val raw = getText("https://bible-api.com/?random=verse") ?: return null
                val o = JSONObject(raw)
                LiveApiResult("Bible API", o.optString("reference"), o.optString("text").trim(), o.optString("text").trim())
            }
            "quran_ayah" -> {
                val ref = arg.ifBlank { "1:1" }
                val raw = getText("https://api.alquran.cloud/v1/ayah/${enc(ref)}/en.asad") ?: return null
                val d = JSONObject(raw).optJSONObject("data") ?: return null
                LiveApiResult("AlQuran Cloud", "Surah ${d.optJSONObject("surah")?.optString("englishName")} ($ref)", d.optString("text"), d.optString("text"))
            }
            "fda_drug" -> {
                val raw = getText("https://api.fda.gov/drug/label.json?search=openfda.brand_name:${enc(arg.ifBlank { "aspirin" })}&limit=1") ?: return null
                val res = JSONObject(raw).optJSONArray("results")?.optJSONObject(0) ?: return null
                val purpose = res.optJSONArray("purpose")?.optString(0) ?: res.optJSONArray("indications_and_usage")?.optString(0) ?: "See label."
                LiveApiResult("OpenFDA Drug Label", arg.replaceFirstChar { it.uppercase() }, purpose.take(380), "FDA drug summary ready.")
            }
            "fda_recalls" -> {
                val raw = getText("https://api.fda.gov/food/enforcement.json?limit=3&sort=report_date:desc") ?: return null
                val arr = JSONObject(raw).optJSONArray("results") ?: return null
                val lines = (0 until arr.length()).map { i ->
                    val r = arr.getJSONObject(i)
                    "${i + 1}. ${r.optString("product_description").take(90)} (${r.optString("classification")})"
                }
                LiveApiResult("OpenFDA Food Recalls", "Latest Alerts", lines.joinToString("\n"), lines.firstOrNull().orEmpty())
            }
            "nasa_apod" -> {
                val raw = getText("https://api.nasa.gov/planetary/apod?api_key=DEMO_KEY") ?: return null
                val o = JSONObject(raw)
                LiveApiResult("NASA APOD", o.optString("title"), "${o.optString("date")}\n${o.optString("explanation").take(360)}", o.optString("title"))
            }
            "nasa_neo" -> {
                val raw = getText("https://api.nasa.gov/neo/rest/v1/feed/today?api_key=DEMO_KEY") ?: return null
                val count = JSONObject(raw).optInt("element_count", 0)
                LiveApiResult("NASA Asteroids", "$count Near-Earth Asteroids Today", "Tracked live via NASA JPL NeoWs feed.", "Aaj $count asteroids track ho rahe hain.")
            }
            "launch_upcoming" -> {
                val raw = getText("https://lldev.thespacedevs.com/2.2.0/launch/upcoming/?limit=3") ?: return null
                val arr = JSONObject(raw).optJSONArray("results") ?: return null
                val lines = (0 until arr.length()).map { i ->
                    val l = arr.getJSONObject(i)
                    "${i + 1}. ${l.optString("name")} (${l.optString("net").take(10)})"
                }
                LiveApiResult("Launch Library 2", "Upcoming Rocket Launches", lines.joinToString("\n"), lines.firstOrNull().orEmpty())
            }
            "open_alex" -> {
                val raw = getText("https://api.openalex.org/works?search=${enc(arg.ifBlank { "machine learning" })}&per_page=3") ?: return null
                val arr = JSONObject(raw).optJSONArray("results") ?: return null
                val lines = (0 until arr.length()).map { i ->
                    val w = arr.getJSONObject(i)
                    "${i + 1}. ${w.optString("title")} (${w.optInt("publication_year")})"
                }
                LiveApiResult("OpenAlex Papers", "Research: $arg", lines.joinToString("\n"), lines.firstOrNull().orEmpty())
            }
            "dict_syn" -> {
                val raw = getText("https://api.dictionaryapi.dev/api/v2/entries/en/${enc(arg.ifBlank { "bright" })}") ?: return null
                val syns = JSONArray(raw).optJSONObject(0)?.optJSONArray("meanings")?.optJSONObject(0)?.optJSONArray("synonyms") ?: return null
                val list = (0 until minOf(10, syns.length())).map { syns.getString(it) }
                if (list.isEmpty()) null else LiveApiResult("Dictionary Synonyms", "Synonyms: $arg", list.joinToString(", "), list.joinToString(", "))
            }
            "dict_ant" -> {
                val raw = getText("https://api.dictionaryapi.dev/api/v2/entries/en/${enc(arg.ifBlank { "bright" })}") ?: return null
                val ants = JSONArray(raw).optJSONObject(0)?.optJSONArray("meanings")?.optJSONObject(0)?.optJSONArray("antonyms") ?: return null
                val list = (0 until minOf(10, ants.length())).map { ants.getString(it) }
                if (list.isEmpty()) null else LiveApiResult("Dictionary Antonyms", "Antonyms: $arg", list.joinToString(", "), list.joinToString(", "))
            }
            else -> null
        }
    }

    private fun onThisDay(type: String, mm: String, dd: String, heading: String): LiveApiResult? {
        val raw = getText("https://en.wikipedia.org/api/rest_v1/feed/onthisday/$type/$mm/$dd") ?: return null
        val arr = JSONObject(raw).optJSONArray(type) ?: return null
        val lines = (0 until minOf(4, arr.length())).map { i ->
            val e = arr.getJSONObject(i)
            val yr = e.optInt("year", 0)
            val txt = e.optString("text")
            if (yr > 0) "$yr: $txt" else txt
        }
        return if (lines.isEmpty()) null else LiveApiResult("Wikimedia OnThisDay", heading, lines.joinToString("\n"), lines.first())
    }

    private fun datamuse(rel: String, word: String, heading: String): LiveApiResult? {
        val raw = getText("https://api.datamuse.com/words?$rel=${enc(word)}&max=10") ?: return null
        val arr = JSONArray(raw)
        val list = (0 until arr.length()).map { arr.getJSONObject(it).getString("word") }
        return if (list.isEmpty()) null else LiveApiResult("Datamuse $heading", "$heading: $word", list.joinToString(", "), list.take(5).joinToString(", "))
    }
}
