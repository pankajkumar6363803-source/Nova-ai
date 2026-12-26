package com.example.data.api

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

private const val TAG = "ExtendedServicesA"

/**
 * 25 real, free, zero-key public APIs covering Air Quality, Space, Science,
 * Knowledge, Books, Music, Movies, Recipes, Food, Anime, Art & StackOverflow.
 */
class ExtendedServicesA(private val client: OkHttpClient) {

    private fun getText(url: String): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .addHeader("User-Agent", "NovaAndroidApp/1.0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        } catch (e: Exception) {
            Log.w(TAG, "GET failed: $url", e)
            null
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value.trim(), "UTF-8")

    // 1. Air Quality (Open-Meteo AQI)
    fun fetchAirQuality(city: String): LiveApiResult? {
        val geoRaw = getText("https://geocoding-api.open-meteo.com/v1/search?name=${enc(city)}&count=1") ?: return null
        val place = JSONObject(geoRaw).optJSONArray("results")?.optJSONObject(0) ?: return null
        val lat = place.getDouble("latitude")
        val lon = place.getDouble("longitude")
        val name = place.optString("name", city)
        val raw = getText("https://air-quality-api.open-meteo.com/v1/air-quality?latitude=$lat&longitude=$lon&current=us_aqi,pm2_5,pm10") ?: return null
        val cur = JSONObject(raw).optJSONObject("current") ?: return null
        val aqi = cur.optInt("us_aqi")
        val pm25 = cur.optDouble("pm2_5")
        val pm10 = cur.optDouble("pm10")
        val quality = when {
            aqi <= 50 -> "Good"
            aqi <= 100 -> "Moderate"
            aqi <= 150 -> "Sensitive"
            aqi <= 200 -> "Unhealthy"
            else -> "Hazardous"
        }
        return LiveApiResult("Open-Meteo AQI", "$name Air Quality: $aqi ($quality)", "PM2.5: $pm25 µg/m³ · PM10: $pm10 µg/m³", "$name ka air quality index $aqi hai, jo $quality hai.")
    }

    // 2. Spaceflight News
    fun fetchSpaceNews(): LiveApiResult? {
        val raw = getText("https://api.spaceflightnewsapi.net/v4/articles/?limit=3") ?: return null
        val results = JSONObject(raw).optJSONArray("results") ?: return null
        val list = mutableListOf<String>()
        for (i in 0 until results.length()) {
            val a = results.getJSONObject(i)
            list.add("${i + 1}. ${a.optString("title")} (${a.optString("news_site")})")
        }
        return if (list.isEmpty()) null else LiveApiResult("Spaceflight News API", "Latest Space News", list.joinToString("\n"), list.first())
    }

    // 3. ISS Live Location
    fun fetchIssLocation(): LiveApiResult? {
        val raw = getText("https://api.wheretheiss.at/v1/satellites/25544") ?: return null
        val obj = JSONObject(raw)
        val lat = String.format(Locale.US, "%.2f", obj.optDouble("latitude"))
        val lon = String.format(Locale.US, "%.2f", obj.optDouble("longitude"))
        val alt = String.format(Locale.US, "%.0f", obj.optDouble("altitude"))
        val vel = String.format(Locale.US, "%.0f", obj.optDouble("velocity"))
        return LiveApiResult("WhereTheISS API", "ISS Live Position", "Lat: $lat°, Lon: $lon°\nAltitude: $alt km · Speed: $vel km/h", "ISS abhi latitude $lat aur longitude $lon par, $alt kilometer upar hai.")
    }

    // 4. SpaceX Latest Launch
    fun fetchSpaceXLatest(): LiveApiResult? {
        val raw = getText("https://api.spacexdata.com/v4/launches/latest") ?: return null
        val obj = JSONObject(raw)
        val name = obj.optString("name")
        val date = obj.optString("date_utc").take(10)
        val success = if (obj.optBoolean("success")) "Success" else "Completed"
        val details = obj.optString("details").takeIf { it.isNotBlank() && it != "null" } ?: "No extra notes."
        return LiveApiResult("SpaceX API", "Latest Launch: $name", "Date: $date · Status: $success\n${details.take(240)}", "SpaceX ka latest launch $name tha, date $date.")
    }

    // 5. Random Useless Fact
    fun fetchFunFact(): LiveApiResult? {
        val raw = getText("https://uselessfacts.jsph.pl/api/v2/facts/random") ?: return null
        val text = JSONObject(raw).optString("text").trim()
        return if (text.isBlank()) null else LiveApiResult("UselessFacts API", "Did You Know?", text, text)
    }

    // 6. Open Library Book Search
    fun fetchBooks(query: String): LiveApiResult? {
        val raw = getText("https://openlibrary.org/search.json?q=${enc(query)}&limit=3") ?: return null
        val docs = JSONObject(raw).optJSONArray("docs") ?: return null
        val list = mutableListOf<String>()
        for (i in 0 until minOf(3, docs.length())) {
            val d = docs.getJSONObject(i)
            val title = d.optString("title")
            val author = d.optJSONArray("author_name")?.optString(0) ?: "Unknown"
            val year = d.optInt("first_publish_year", 0)
            list.add("${i + 1}. $title — $author${if (year > 0) " ($year)" else ""}")
        }
        return if (list.isEmpty()) null else LiveApiResult("Open Library API", "Books for \"$query\"", list.joinToString("\n"), "Top book hai ${list.first()}")
    }

    // 7. Gutendex Free eBooks
    fun fetchFreeEbooks(query: String): LiveApiResult? {
        val raw = getText("https://gutendex.com/books/?search=${enc(query)}") ?: return null
        val results = JSONObject(raw).optJSONArray("results") ?: return null
        val list = mutableListOf<String>()
        for (i in 0 until minOf(3, results.length())) {
            val b = results.getJSONObject(i)
            val title = b.optString("title")
            val author = b.optJSONArray("authors")?.optJSONObject(0)?.optString("name") ?: "Classic"
            list.add("${i + 1}. $title — $author")
        }
        return if (list.isEmpty()) null else LiveApiResult("Gutendex eBooks API", "Free Classic Books", list.joinToString("\n"), list.first())
    }

    // 8. ArXiv Research Papers
    fun fetchArxiv(query: String): LiveApiResult? {
        val raw = getText("https://export.arxiv.org/api/query?search_query=all:${enc(query)}&max_results=3") ?: return null
        val titles = Regex("<title>([\\s\\S]*?)</title>").findAll(raw)
            .map { it.groupValues[1].replace(Regex("\\s+"), " ").trim() }
            .drop(1)
            .take(3)
            .mapIndexed { idx, t -> "${idx + 1}. $t" }
            .toList()
        return if (titles.isEmpty()) null else LiveApiResult("ArXiv Papers API", "Research: $query", titles.joinToString("\n"), titles.first())
    }

    // 9. TVMaze Show Search
    fun fetchTvShow(query: String): LiveApiResult? {
        val raw = getText("https://api.tvmaze.com/search/shows?q=${enc(query)}") ?: return null
        val arr = JSONArray(raw)
        if (arr.length() == 0) return null
        val show = arr.getJSONObject(0).optJSONObject("show") ?: return null
        val name = show.optString("name")
        val rating = show.optJSONObject("rating")?.optDouble("average", 0.0) ?: 0.0
        val status = show.optString("status")
        val summary = show.optString("summary").replace(Regex("<[^>]*>"), "").trim().take(260)
        return LiveApiResult("TVMaze API", "$name (Rating: ${if (rating > 0) rating else "N/A"})", "Status: $status\n$summary", "$name ka status $status hai.")
    }

    // 10. iTunes Song Search
    fun fetchSong(query: String): LiveApiResult? {
        val raw = getText("https://itunes.apple.com/search?term=${enc(query)}&entity=song&limit=3") ?: return null
        val results = JSONObject(raw).optJSONArray("results") ?: return null
        val list = mutableListOf<String>()
        for (i in 0 until results.length()) {
            val s = results.getJSONObject(i)
            list.add("${i + 1}. ${s.optString("trackName")} — ${s.optString("artistName")}")
        }
        return if (list.isEmpty()) null else LiveApiResult("iTunes Music API", "Songs for \"$query\"", list.joinToString("\n"), list.first())
    }

    // 11. iTunes Podcast Search
    fun fetchPodcast(query: String): LiveApiResult? {
        val raw = getText("https://itunes.apple.com/search?term=${enc(query)}&entity=podcast&limit=3") ?: return null
        val results = JSONObject(raw).optJSONArray("results") ?: return null
        val list = mutableListOf<String>()
        for (i in 0 until results.length()) {
            val p = results.getJSONObject(i)
            list.add("${i + 1}. ${p.optString("collectionName")} — ${p.optString("artistName")}")
        }
        return if (list.isEmpty()) null else LiveApiResult("iTunes Podcast API", "Podcasts for \"$query\"", list.joinToString("\n"), list.first())
    }

    // 12. Song Lyrics (Lyrics.ovh)
    fun fetchLyrics(artist: String, title: String): LiveApiResult? {
        val raw = getText("https://api.lyrics.ovh/v1/${enc(artist)}/${enc(title)}") ?: return null
        val lyrics = JSONObject(raw).optString("lyrics").trim().take(500)
        return if (lyrics.isBlank()) null else LiveApiResult("Lyrics.ovh API", "$title — $artist", lyrics, "$title ke lyrics screen par hain.")
    }

    // 13. MealDB Recipe Search
    fun fetchRecipe(dish: String): LiveApiResult? {
        val raw = getText("https://www.themealdb.com/api/json/v1/1/search.php?s=${enc(dish)}") ?: return null
        val meal = JSONObject(raw).optJSONArray("meals")?.optJSONObject(0) ?: return null
        val name = meal.optString("strMeal")
        val area = meal.optString("strArea")
        val cat = meal.optString("strCategory")
        val steps = meal.optString("strInstructions").replace(Regex("\\s+"), " ").take(360)
        return LiveApiResult("TheMealDB API", "$name ($area · $cat)", steps, "$name ki recipe screen par hai.")
    }

    // 14. Random Meal Idea
    fun fetchRandomMeal(): LiveApiResult? {
        val raw = getText("https://www.themealdb.com/api/json/v1/1/random.php") ?: return null
        val meal = JSONObject(raw).optJSONArray("meals")?.optJSONObject(0) ?: return null
        val name = meal.optString("strMeal")
        val area = meal.optString("strArea")
        val steps = meal.optString("strInstructions").replace(Regex("\\s+"), " ").take(260)
        return LiveApiResult("TheMealDB Random API", "Try Making: $name ($area)", steps, "Aaj aap $name bana sakte ho.")
    }

    // 15. Cocktail / Drink Recipe
    fun fetchDrink(name: String): LiveApiResult? {
        val raw = getText("https://www.thecocktaildb.com/api/json/v1/1/search.php?s=${enc(name)}") ?: return null
        val drink = JSONObject(raw).optJSONArray("drinks")?.optJSONObject(0) ?: return null
        val dName = drink.optString("strDrink")
        val glass = drink.optString("strGlass")
        val inst = drink.optString("strInstructions").take(260)
        return LiveApiResult("CocktailDB API", "$dName ($glass)", inst, "$dName ki drink recipe ready hai.")
    }

    // 16. Open Food Facts Product by Barcode
    fun fetchFoodBarcode(barcode: String): LiveApiResult? {
        val raw = getText("https://world.openfoodfacts.org/api/v2/product/${enc(barcode)}.json") ?: return null
        val prod = JSONObject(raw).optJSONObject("product") ?: return null
        val name = prod.optString("product_name", "Unknown product")
        val brand = prod.optString("brands", "N/A")
        val grade = prod.optString("nutriscore_grade", "N/A").uppercase(Locale.ROOT)
        return LiveApiResult("OpenFoodFacts API", name, "Brand: $brand · NutriScore: $grade", "$name, NutriScore grade $grade.")
    }

    // 17. Anime Search (Jikan)
    fun fetchAnime(query: String): LiveApiResult? {
        val raw = getText("https://api.jikan.moe/v4/anime?q=${enc(query)}&limit=3") ?: return null
        val data = JSONObject(raw).optJSONArray("data") ?: return null
        val list = mutableListOf<String>()
        for (i in 0 until data.length()) {
            val a = data.getJSONObject(i)
            val score = a.optDouble("score", 0.0)
            list.add("${i + 1}. ${a.optString("title")} (Score: ${if (score > 0) score else "N/A"}, Ep: ${a.optInt("episodes")})")
        }
        return if (list.isEmpty()) null else LiveApiResult("Jikan Anime API", "Anime: $query", list.joinToString("\n"), list.first())
    }

    // 18. Manga Search (Jikan)
    fun fetchManga(query: String): LiveApiResult? {
        val raw = getText("https://api.jikan.moe/v4/manga?q=${enc(query)}&limit=3") ?: return null
        val data = JSONObject(raw).optJSONArray("data") ?: return null
        val list = mutableListOf<String>()
        for (i in 0 until data.length()) {
            val m = data.getJSONObject(i)
            list.add("${i + 1}. ${m.optString("title")} (Score: ${m.optDouble("score", 0.0)})")
        }
        return if (list.isEmpty()) null else LiveApiResult("Jikan Manga API", "Manga: $query", list.joinToString("\n"), list.first())
    }

    // 19. Pokémon Lookup
    fun fetchPokemon(name: String): LiveApiResult? {
        val raw = getText("https://pokeapi.co/api/v2/pokemon/${enc(name.lowercase(Locale.ROOT))}") ?: return null
        val obj = JSONObject(raw)
        val pName = obj.optString("name").replaceFirstChar { it.uppercase() }
        val height = obj.optInt("height") / 10.0
        val weight = obj.optInt("weight") / 10.0
        val types = obj.optJSONArray("types")?.let { arr ->
            (0 until arr.length()).map { arr.getJSONObject(it).getJSONObject("type").getString("name") }
        }?.joinToString(", ").orEmpty()
        return LiveApiResult("PokéAPI", "$pName (#${obj.optInt("id")})", "Type: $types · Height: ${height}m · Weight: ${weight}kg", "$pName ek $types type pokemon hai.")
    }

    // 20. Rick & Morty Character
    fun fetchRickMorty(name: String): LiveApiResult? {
        val raw = getText("https://rickandmortyapi.com/api/character/?name=${enc(name)}") ?: return null
        val ch = JSONObject(raw).optJSONArray("results")?.optJSONObject(0) ?: return null
        return LiveApiResult(
            "Rick & Morty API",
            ch.optString("name"),
            "Status: ${ch.optString("status")} · Species: ${ch.optString("species")} · Origin: ${ch.optJSONObject("origin")?.optString("name")}",
            "${ch.optString("name")} ka status ${ch.optString("status")} hai."
        )
    }

    // 21. Art Institute of Chicago
    fun fetchArtwork(query: String): LiveApiResult? {
        val raw = getText("https://api.artic.edu/api/v1/artworks/search?q=${enc(query)}&limit=3") ?: return null
        val data = JSONObject(raw).optJSONArray("data") ?: return null
        val list = mutableListOf<String>()
        for (i in 0 until data.length()) {
            list.add("${i + 1}. ${data.getJSONObject(i).optString("title")}")
        }
        return if (list.isEmpty()) null else LiveApiResult("Art Institute API", "Artworks: $query", list.joinToString("\n"), list.first())
    }

    // 22. Met Museum Search
    fun fetchMetMuseum(query: String): LiveApiResult? {
        val raw = getText("https://collectionapi.metmuseum.org/public/collection/v1/search?q=${enc(query)}") ?: return null
        val obj = JSONObject(raw)
        val total = obj.optInt("total", 0)
        val firstId = obj.optJSONArray("objectIDs")?.optInt(0) ?: return null
        val detailRaw = getText("https://collectionapi.metmuseum.org/public/collection/v1/objects/$firstId") ?: return null
        val item = JSONObject(detailRaw)
        return LiveApiResult(
            "Met Museum API",
            item.optString("title", query),
            "Artist: ${item.optString("artistDisplayName", "Unknown")} · Date: ${item.optString("objectDate")} ($total matches)",
            item.optString("title", query)
        )
    }

    // 23. Crossref Academic Paper Search
    fun fetchPaper(query: String): LiveApiResult? {
        val raw = getText("https://api.crossref.org/works?query=${enc(query)}&rows=3") ?: return null
        val items = JSONObject(raw).optJSONObject("message")?.optJSONArray("items") ?: return null
        val list = mutableListOf<String>()
        for (i in 0 until items.length()) {
            val it = items.getJSONObject(i)
            val title = it.optJSONArray("title")?.optString(0) ?: "Untitled"
            val doi = it.optString("DOI")
            list.add("${i + 1}. $title\n   DOI: $doi")
        }
        return if (list.isEmpty()) null else LiveApiResult("Crossref API", "Papers: $query", list.joinToString("\n"), "Papers screen par aa gaye hain.")
    }

    // 24. StackOverflow Question Search
    fun fetchStackOverflow(query: String): LiveApiResult? {
        val raw = getText("https://api.stackexchange.com/2.3/search/advanced?order=desc&sort=relevance&site=stackoverflow&q=${enc(query)}&pagesize=3") ?: return null
        val items = JSONObject(raw).optJSONArray("items") ?: return null
        val list = mutableListOf<String>()
        for (i in 0 until items.length()) {
            val q = items.getJSONObject(i)
            list.add("${i + 1}. ${q.optString("title")} (Score: ${q.optInt("score")}, Ans: ${q.optInt("answer_count")})")
        }
        return if (list.isEmpty()) null else LiveApiResult("StackOverflow API", "Solutions: $query", list.joinToString("\n"), list.first())
    }

    // 25. Random Cocktail Idea
    fun fetchRandomDrink(): LiveApiResult? {
        val raw = getText("https://www.thecocktaildb.com/api/json/v1/1/random.php") ?: return null
        val drink = JSONObject(raw).optJSONArray("drinks")?.optJSONObject(0) ?: return null
        return LiveApiResult("CocktailDB Random", drink.optString("strDrink"), drink.optString("strInstructions").take(260), drink.optString("strDrink"))
    }
}
