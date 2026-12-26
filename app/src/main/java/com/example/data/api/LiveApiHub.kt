package com.example.data.api

import android.util.Log
import com.example.data.model.DeviceActionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val TAG = "LiveApiHub"
private val PIN_REGEX = Regex("\\b[1-9][0-9]{5}\\b")
private val CURRENCY_REGEX = Regex("(\\d+(?:\\.\\d+)?)\\s*([a-z]{3})\\s*(?:to|in|mein)\\s*([a-z]{3})")
private val CODING_INTENT_REGEX = Regex(
    "\\b(code|program|script|function|class|app banao|banao|likho|website|html|css|python|kotlin|java|javascript|typescript|react|flutter|sql|algorithm|debug|error fix|build|create|component|screen|widget|api)\\b"
)

data class LiveApiResult(
    val source: String,
    val title: String,
    val body: String,
    val spoken: String
)

/**
 * Real, free, no-API-key-required public REST services hub powered by OkHttp.
 * Provides instant live weather, currency, crypto, wiki, dictionary, translation,
 * Indian pincode lookup, country info, tech news, GitHub profiles, network info,
 * quotes, advice, jokes, and global holidays.
 */
class LiveApiHub {

    private data class CacheEntry(val body: String, val expiresAtMs: Long)

    private val client = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(8, 2, TimeUnit.MINUTES))
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .writeTimeout(3, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .build()

    private val responseCache = ConcurrentHashMap<String, CacheEntry>()
    private val staleCache = ConcurrentHashMap<String, String>()
    private val geoCache = ConcurrentHashMap<String, GeoPlace>()

    private data class GeoPlace(val lat: Double, val lon: Double, val name: String, val country: String)

    private val extA = ExtendedServicesA(client)
    private val extB = ExtendedServicesB(client)
    private val ultra1 = UltraServicesPack1(client)
    private val ultra2 = UltraServicesPack2(client)
    private val ultra3 = UltraServicesPack3(client)
    private val ultra4 = UltraServicesPack4(client)

    private fun getJson(url: String, ttlMs: Long = 120_000L): String? {
        val now = System.currentTimeMillis()
        responseCache[url]?.let { cached ->
            if (cached.expiresAtMs > now) return cached.body
        }
        return try {
            val req = Request.Builder()
                .url(url)
                .addHeader("User-Agent", "NovaAndroidApp/1.0")
                .addHeader("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return staleCache[url]
                val body = resp.body?.string() ?: return staleCache[url]
                if (ttlMs > 0 && responseCache.size < 250) {
                    responseCache[url] = CacheEntry(body, now + ttlMs)
                }
                if (staleCache.size < 250) {
                    staleCache[url] = body
                }
                body
            }
        } catch (e: Exception) {
            Log.w(TAG, "GET failed for $url; checking stale cache", e)
            staleCache[url]
        }
    }

    /**
     * Checks whether a user command maps to one of the 15 real free live APIs
     * and executes it directly for instant, accurate, zero-key results.
     */
    suspend fun tryHandleCommand(rawInput: String): DeviceActionResult? = withContext(Dispatchers.IO) {
        val q = rawInput.trim()
        val lower = q.lowercase(Locale.ROOT)

        // Direct keyed execution for all 103 UltraServicesPack entries ("svc:<key> <input>")
        if (lower.startsWith("svc:")) {
            val rest = q.substring(4).trim()
            val key = rest.substringBefore(" ").trim()
            val arg = if (rest.contains(" ")) rest.substringAfter(" ").trim() else ""
            val res = ultra1.execute(key, arg)
                ?: ultra2.execute(key, arg)
                ?: ultra3.execute(key, arg)
                ?: ultra4.execute(key, arg)
            return@withContext res?.let {
                DeviceActionResult(true, "live_api", it.source, "${it.title}\n${it.body}")
            }
        }

        // Avoid hijacking long prompts or coding prompts with slow HTTP lookups.
        if (q.length > 100 || CODING_INTENT_REGEX.containsMatchIn(lower)) {
            return@withContext null
        }

        val liveResult: LiveApiResult? = when {
            // 1. Weather
            lower.contains("weather") || lower.contains("mausam") || lower.contains("temperature") -> {
                val city = extractAfterKeywords(
                    q,
                    listOf("weather in", "weather of", "weather", "mausam in", "mausam", "temperature in", "temperature")
                ).ifBlank { "Delhi" }
                fetchWeather(city)
            }

            // 2. Indian Pincode lookup
            lower.contains("pincode") || lower.contains("pin code") || (PIN_REGEX.containsMatchIn(lower) && lower.contains("pin")) -> {
                val pin = PIN_REGEX.find(lower)?.value
                if (pin != null) fetchIndianPincode(pin) else null
            }

            // 3. Currency conversion e.g. "100 USD to INR"
            CURRENCY_REGEX.containsMatchIn(lower) -> {
                val m = CURRENCY_REGEX.find(lower)!!
                val amount = m.groupValues[1].toDoubleOrNull() ?: 1.0
                val from = m.groupValues[2].uppercase(Locale.ROOT)
                val to = m.groupValues[3].uppercase(Locale.ROOT)
                fetchCurrency(amount, from, to)
            }

            // 4. Crypto prices
            lower.contains("bitcoin") || lower.contains("btc") || lower.contains("ethereum") ||
                lower.contains("eth price") || lower.contains("solana") || lower.contains("dogecoin") ||
                lower.contains("crypto") -> {
                val coin = when {
                    lower.contains("ethereum") || lower.contains("eth") -> "ethereum"
                    lower.contains("solana") || lower.contains("sol") -> "solana"
                    lower.contains("doge") -> "dogecoin"
                    else -> "bitcoin"
                }
                fetchCryptoPrice(coin)
            }

            // 5. Dictionary / Word Meaning
            lower.startsWith("meaning of ") || lower.startsWith("define ") || lower.startsWith("dictionary ") -> {
                val word = extractAfterKeywords(q, listOf("meaning of", "define", "dictionary")).substringBefore(" ")
                if (word.isNotBlank()) fetchDictionary(word) else null
            }

            // 6. Wikipedia summary
            lower.startsWith("wiki ") || lower.startsWith("wikipedia ") -> {
                val topic = extractAfterKeywords(q, listOf("wikipedia", "wiki"))
                if (topic.isNotBlank()) fetchWikipedia(topic) else null
            }

            // 7. Translation (MyMemory)
            lower.startsWith("translate ") -> {
                val parsed = parseTranslateQuery(q)
                fetchTranslation(parsed.first, parsed.second, parsed.third)
            }

            // 8. Country Info
            lower.startsWith("country ") || lower.startsWith("country info ") -> {
                val country = extractAfterKeywords(q, listOf("country info", "country"))
                if (country.isNotBlank()) fetchCountry(country) else null
            }

            // 9. GitHub user lookup
            lower.startsWith("github ") -> {
                val username = extractAfterKeywords(q, listOf("github")).substringBefore(" ")
                if (username.isNotBlank()) fetchGithubUser(username) else null
            }

            // 10. Top Tech / Hacker News
            lower.contains("tech news") || lower.contains("hacker news") || lower == "news" || lower.contains("latest news") -> {
                fetchTechNews()
            }

            // 11. Public IP / Network info
            lower.contains("my ip") || lower.contains("ip address") || lower.contains("network info") -> {
                fetchIpInfo()
            }

            // 12. Random Joke
            lower.contains("joke") || lower.contains("chutkula") -> {
                fetchJoke()
            }

            // 13. Quote
            lower.contains("quote") || lower.contains("suvichar") -> {
                fetchQuote()
            }

            // 14. Advice
            lower.contains("advice") || lower.contains("salah") -> {
                fetchAdvice()
            }

            // 15. Upcoming Global Holidays
            lower.contains("holiday") || lower.contains("chhutti") -> {
                fetchUpcomingHolidays()
            }

            // --- 25 Extended Services A ---
            lower.startsWith("aqi ") || lower.contains("air quality") -> extA.fetchAirQuality(extractAfterKeywords(q, listOf("air quality in", "air quality", "aqi")).ifBlank { "Delhi" })
            lower.contains("space news") -> extA.fetchSpaceNews()
            lower.contains("iss location") || lower.contains("where is iss") -> extA.fetchIssLocation()
            lower.contains("spacex") -> extA.fetchSpaceXLatest()
            lower.contains("fun fact") || lower == "fact" -> extA.fetchFunFact()
            lower.startsWith("book ") -> extA.fetchBooks(extractAfterKeywords(q, listOf("book")))
            lower.startsWith("ebook ") -> extA.fetchFreeEbooks(extractAfterKeywords(q, listOf("ebook")))
            lower.startsWith("arxiv ") -> extA.fetchArxiv(extractAfterKeywords(q, listOf("arxiv")))
            lower.startsWith("tvshow ") -> extA.fetchTvShow(extractAfterKeywords(q, listOf("tvshow")))
            lower.startsWith("song ") -> extA.fetchSong(extractAfterKeywords(q, listOf("song")))
            lower.startsWith("podcast ") -> extA.fetchPodcast(extractAfterKeywords(q, listOf("podcast")))
            lower.startsWith("lyrics ") -> {
                val payload = extractAfterKeywords(q, listOf("lyrics"))
                val parts = payload.split("-", limit = 2)
                if (parts.size == 2) extA.fetchLyrics(parts[0].trim(), parts[1].trim()) else null
            }
            lower.startsWith("recipe ") -> extA.fetchRecipe(extractAfterKeywords(q, listOf("recipe")))
            lower.contains("random meal") -> extA.fetchRandomMeal()
            lower.startsWith("drink ") -> extA.fetchDrink(extractAfterKeywords(q, listOf("drink")))
            lower.contains("random drink") -> extA.fetchRandomDrink()
            lower.startsWith("barcode ") -> extA.fetchFoodBarcode(extractAfterKeywords(q, listOf("barcode")))
            lower.startsWith("anime ") -> extA.fetchAnime(extractAfterKeywords(q, listOf("anime")))
            lower.startsWith("manga ") -> extA.fetchManga(extractAfterKeywords(q, listOf("manga")))
            lower.startsWith("pokemon ") -> extA.fetchPokemon(extractAfterKeywords(q, listOf("pokemon")))
            lower.startsWith("rickmorty ") -> extA.fetchRickMorty(extractAfterKeywords(q, listOf("rickmorty")))
            lower.startsWith("artwork ") -> extA.fetchArtwork(extractAfterKeywords(q, listOf("artwork")))
            lower.startsWith("museum ") -> extA.fetchMetMuseum(extractAfterKeywords(q, listOf("museum")))
            lower.startsWith("paper ") -> extA.fetchPaper(extractAfterKeywords(q, listOf("paper")))
            lower.startsWith("stackoverflow ") -> extA.fetchStackOverflow(extractAfterKeywords(q, listOf("stackoverflow")))

            // --- 25 Extended Services B ---
            lower.startsWith("npm ") -> extB.fetchNpmPackage(extractAfterKeywords(q, listOf("npm")))
            lower.startsWith("pypi ") -> extB.fetchPypiPackage(extractAfterKeywords(q, listOf("pypi")))
            lower.startsWith("ghrepo ") -> extB.fetchGithubRepos(extractAfterKeywords(q, listOf("ghrepo")))
            lower.startsWith("maven ") -> extB.fetchMavenArtifact(extractAfterKeywords(q, listOf("maven")))
            lower.startsWith("reddit ") -> extB.fetchReddit(extractAfterKeywords(q, listOf("reddit")))
            lower.contains("earthquake") -> extB.fetchEarthquakes()
            lower.startsWith("sunrise ") || lower.startsWith("sunset ") -> extB.fetchSunriseSunset(extractAfterKeywords(q, listOf("sunrise", "sunset")).ifBlank { "Delhi" })
            lower.startsWith("timezone ") -> extB.fetchWorldTime(extractAfterKeywords(q, listOf("timezone")))
            lower.startsWith("universities ") -> extB.fetchUniversities(extractAfterKeywords(q, listOf("universities")))
            lower.startsWith("zip ") -> extB.fetchUsZip(extractAfterKeywords(q, listOf("zip")))
            lower.startsWith("age of ") -> extB.fetchAgify(extractAfterKeywords(q, listOf("age of")))
            lower.startsWith("gender of ") -> extB.fetchGenderize(extractAfterKeywords(q, listOf("gender of")))
            lower.startsWith("origin of ") -> extB.fetchNationalize(extractAfterKeywords(q, listOf("origin of")))
            lower.startsWith("rhyme ") -> extB.fetchRhymes(extractAfterKeywords(q, listOf("rhyme")))
            lower.startsWith("synonym ") -> extB.fetchSynonyms(extractAfterKeywords(q, listOf("synonym")))
            lower.startsWith("slang ") -> extB.fetchUrbanDictionary(extractAfterKeywords(q, listOf("slang")))
            lower.startsWith("dns ") -> extB.fetchDns(extractAfterKeywords(q, listOf("dns")))
            lower.startsWith("ipgeo ") -> extB.fetchTargetIpGeo(extractAfterKeywords(q, listOf("ipgeo")))
            lower.contains("random user") -> extB.fetchRandomUser()
            lower.contains("generate uuid") || lower == "uuid" -> extB.fetchUuid()
            lower.contains("chuck norris") -> extB.fetchChuckNorris()
            lower.contains("programming joke") || lower.contains("dev joke") -> extB.fetchDevJoke()
            lower.contains("cat fact") -> extB.fetchCatFact()
            lower.contains("dog fact") -> extB.fetchDogFact()
            lower.contains("trivia quiz") || lower == "trivia" -> extB.fetchTrivia()

            else -> null
        }

        liveResult?.let {
            DeviceActionResult(
                success = true,
                actionType = "live_api",
                summary = it.source,
                spokenReply = "${it.title}\n${it.body}"
            )
        }
    }

    suspend fun fetchWeather(city: String): LiveApiResult? = withContext(Dispatchers.IO) {
        val cityKey = city.trim().lowercase(Locale.ROOT)
        val place = geoCache[cityKey] ?: run {
            val enc = URLEncoder.encode(city.trim(), "UTF-8")
            val geoRaw = getJson("https://geocoding-api.open-meteo.com/v1/search?name=$enc&count=1", ttlMs = 86_400_000L)
                ?: return@withContext null
            val geoObj = JSONObject(geoRaw)
            val results = geoObj.optJSONArray("results") ?: return@withContext null
            if (results.length() == 0) return@withContext null
            val p = results.getJSONObject(0)
            GeoPlace(
                lat = p.getDouble("latitude"),
                lon = p.getDouble("longitude"),
                name = p.optString("name", city),
                country = p.optString("country", "")
            ).also { geoCache[cityKey] = it }
        }
        val lat = place.lat
        val lon = place.lon
        val name = place.name
        val country = place.country

        val wRaw = getJson(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,apparent_temperature,wind_speed_10m,weather_code",
            ttlMs = 180_000L
        ) ?: return@withContext null
        val current = JSONObject(wRaw).optJSONObject("current") ?: return@withContext null
        val temp = current.optDouble("temperature_2m")
        val feels = current.optDouble("apparent_temperature")
        val humidity = current.optInt("relative_humidity_2m")
        val wind = current.optDouble("wind_speed_10m")
        val desc = wmoDescription(current.optInt("weather_code"))

        LiveApiResult(
            source = "Open-Meteo Live Weather",
            title = "$name${if (country.isNotBlank()) ", $country" else ""}: $temp°C ($desc)",
            body = "Feels like: $feels°C · Humidity: $humidity% · Wind: $wind km/h",
            spoken = "$name mein abhi temperature $temp degree Celsius hai, $desc. Humidity $humidity percent hai."
        )
    }

    suspend fun fetchCurrency(amount: Double, from: String, to: String): LiveApiResult? = withContext(Dispatchers.IO) {
        val raw = getJson("https://open.er-api.com/v6/latest/$from") ?: return@withContext null
        val obj = JSONObject(raw)
        if (obj.optString("result") != "success") return@withContext null
        val rates = obj.optJSONObject("rates") ?: return@withContext null
        if (!rates.has(to)) return@withContext null
        val rate = rates.getDouble(to)
        val converted = amount * rate
        val amtStr = String.format(Locale.US, "%.2f", amount)
        val convStr = String.format(Locale.US, "%.2f", converted)
        val rateStr = String.format(Locale.US, "%.4f", rate)
        LiveApiResult(
            source = "ExchangeRate Live API",
            title = "$amtStr $from = $convStr $to",
            body = "Live rate: 1 $from = $rateStr $to",
            spoken = "$amtStr $from barabar $convStr $to hai."
        )
    }

    suspend fun fetchCryptoPrice(coinId: String): LiveApiResult? = withContext(Dispatchers.IO) {
        val raw = getJson(
            "https://api.coingecko.com/api/v3/simple/price?ids=$coinId&vs_currencies=inr,usd&include_24hr_change=true"
        ) ?: return@withContext null
        val obj = JSONObject(raw).optJSONObject(coinId) ?: return@withContext null
        val inr = obj.optDouble("inr")
        val usd = obj.optDouble("usd")
        val change = obj.optDouble("usd_24h_change")
        val changeStr = String.format(Locale.US, "%+.2f%%", change)
        val display = coinId.replaceFirstChar { it.uppercase() }
        LiveApiResult(
            source = "CoinGecko Live API",
            title = "$display: ₹${String.format(Locale.US, "%,.0f", inr)} ($${String.format(Locale.US, "%,.2f", usd)})",
            body = "24h change: $changeStr",
            spoken = "$display ka live price ₹${String.format(Locale.US, "%.0f", inr)} hai, 24 hour change $changeStr."
        )
    }

    suspend fun fetchDictionary(word: String): LiveApiResult? = withContext(Dispatchers.IO) {
        val enc = URLEncoder.encode(word.trim(), "UTF-8")
        val raw = getJson("https://api.dictionaryapi.dev/api/v2/entries/en/$enc") ?: return@withContext null
        val arr = JSONArray(raw)
        if (arr.length() == 0) return@withContext null
        val entry = arr.getJSONObject(0)
        val phonetic = entry.optString("phonetic", "")
        val meaning = entry.optJSONArray("meanings")?.optJSONObject(0) ?: return@withContext null
        val partOfSpeech = meaning.optString("partOfSpeech", "")
        val defObj = meaning.optJSONArray("definitions")?.optJSONObject(0) ?: return@withContext null
        val definition = defObj.optString("definition", "")
        val example = defObj.optString("example", "")

        LiveApiResult(
            source = "Free Dictionary API",
            title = "${entry.optString("word", word)} $phonetic ($partOfSpeech)".trim(),
            body = buildString {
                append(definition)
                if (example.isNotBlank()) append("\nExample: \"$example\"")
            },
            spoken = "$word ka matlab hai: $definition"
        )
    }

    suspend fun fetchWikipedia(topic: String): LiveApiResult? = withContext(Dispatchers.IO) {
        val clean = topic.trim().replace(" ", "_")
        val enc = URLEncoder.encode(clean, "UTF-8")
        val raw = getJson("https://en.wikipedia.org/api/rest_v1/page/summary/$enc") ?: return@withContext null
        val obj = JSONObject(raw)
        val title = obj.optString("title", topic)
        val extract = obj.optString("extract", "").trim()
        if (extract.isBlank()) return@withContext null
        LiveApiResult(
            source = "Wikipedia Live API",
            title = title,
            body = extract,
            spoken = extract.take(400)
        )
    }

    suspend fun fetchTranslation(text: String, fromLang: String, toLang: String): LiveApiResult? =
        withContext(Dispatchers.IO) {
            val enc = URLEncoder.encode(text.trim(), "UTF-8")
            val raw = getJson("https://api.mymemory.translated.net/get?q=$enc&langpair=$fromLang|$toLang")
                ?: return@withContext null
            val data = JSONObject(raw).optJSONObject("responseData") ?: return@withContext null
            val translated = data.optString("translatedText", "").trim()
            if (translated.isBlank()) return@withContext null
            LiveApiResult(
                source = "MyMemory Live Translation",
                title = "Translation (${fromLang.uppercase()} → ${toLang.uppercase()})",
                body = "$text\n→ $translated",
                spoken = translated
            )
        }

    suspend fun fetchIndianPincode(pincode: String): LiveApiResult? = withContext(Dispatchers.IO) {
        val raw = getJson("https://api.postalpincode.in/pincode/$pincode") ?: return@withContext null
        val arr = JSONArray(raw)
        if (arr.length() == 0) return@withContext null
        val first = arr.getJSONObject(0)
        if (first.optString("Status") != "Success") return@withContext null
        val offices = first.optJSONArray("PostOffice") ?: return@withContext null
        if (offices.length() == 0) return@withContext null
        val po = offices.getJSONObject(0)
        val name = po.optString("Name")
        val district = po.optString("District")
        val state = po.optString("State")
        val count = offices.length()
        LiveApiResult(
            source = "India Postal Pincode API",
            title = "PIN $pincode — $district, $state",
            body = "Post Office: $name ($count offices found)",
            spoken = "Pincode $pincode $district, $state ka hai. Main post office $name hai."
        )
    }

    suspend fun fetchCountry(name: String): LiveApiResult? = withContext(Dispatchers.IO) {
        val enc = URLEncoder.encode(name.trim(), "UTF-8")
        val raw = getJson("https://restcountries.com/v3.1/name/$enc") ?: return@withContext null
        val arr = JSONArray(raw)
        if (arr.length() == 0) return@withContext null
        val obj = arr.getJSONObject(0)
        val common = obj.optJSONObject("name")?.optString("common", name) ?: name
        val capital = obj.optJSONArray("capital")?.optString(0) ?: "N/A"
        val region = obj.optString("region", "N/A")
        val population = obj.optLong("population", 0L)
        val currencies = obj.optJSONObject("currencies")
        val currName = currencies?.keys()?.asSequence()?.firstOrNull()?.let { code ->
            "$code (${currencies.optJSONObject(code)?.optString("name", "")})"
        } ?: "N/A"

        LiveApiResult(
            source = "REST Countries API",
            title = "$common — Capital: $capital",
            body = "Region: $region · Population: ${String.format(Locale.US, "%,d", population)} · Currency: $currName",
            spoken = "$common ki capital $capital hai aur population lagbhag ${population / 1_000_000} million hai."
        )
    }

    suspend fun fetchGithubUser(username: String): LiveApiResult? = withContext(Dispatchers.IO) {
        val enc = URLEncoder.encode(username.trim(), "UTF-8")
        val raw = getJson("https://api.github.com/users/$enc") ?: return@withContext null
        val obj = JSONObject(raw)
        if (!obj.has("login")) return@withContext null
        val name = obj.optString("name").takeIf { it.isNotBlank() && it != "null" } ?: obj.optString("login")
        val repos = obj.optInt("public_repos")
        val followers = obj.optInt("followers")
        val bio = obj.optString("bio").takeIf { it.isNotBlank() && it != "null" } ?: "No bio"
        LiveApiResult(
            source = "GitHub Live API",
            title = "$name (@${obj.optString("login")})",
            body = "Repos: $repos · Followers: $followers\n$bio",
            spoken = "$name ke GitHub par $repos public repos aur $followers followers hain."
        )
    }

    suspend fun fetchTechNews(): LiveApiResult? = withContext(Dispatchers.IO) {
        val idsRaw = getJson("https://hacker-news.firebaseio.com/v0/topstories.json", ttlMs = 120_000L)
            ?: return@withContext null
        val arr = JSONArray(idsRaw)
        val count = minOf(5, arr.length())
        val headlines = coroutineScope {
            (0 until count).map { i ->
                val id = arr.getLong(i)
                async {
                    val itemRaw = getJson("https://hacker-news.firebaseio.com/v0/item/$id.json", ttlMs = 180_000L)
                        ?: return@async null
                    val title = JSONObject(itemRaw).optString("title", "")
                    if (title.isNotBlank()) "${i + 1}. $title" else null
                }
            }.awaitAll().filterNotNull()
        }
        if (headlines.isEmpty()) return@withContext null
        LiveApiResult(
            source = "Hacker News Live API",
            title = "Top Tech Headlines",
            body = headlines.joinToString("\n"),
            spoken = "Top headline hai: ${headlines.first().substringAfter(". ")}"
        )
    }

    suspend fun fetchIpInfo(): LiveApiResult? = withContext(Dispatchers.IO) {
        val raw = getJson("https://ipwho.is/") ?: return@withContext null
        val obj = JSONObject(raw)
        if (!obj.optBoolean("success", false)) return@withContext null
        val ip = obj.optString("ip")
        val city = obj.optString("city")
        val country = obj.optString("country")
        val isp = obj.optJSONObject("connection")?.optString("isp", "Unknown") ?: "Unknown"
        LiveApiResult(
            source = "IPWho Live Network API",
            title = "Public IP: $ip",
            body = "Location: $city, $country · ISP: $isp",
            spoken = "Aapka public IP $ip hai, location $city, $country."
        )
    }

    suspend fun fetchJoke(): LiveApiResult? = withContext(Dispatchers.IO) {
        val raw = getJson("https://official-joke-api.appspot.com/random_joke") ?: return@withContext null
        val obj = JSONObject(raw)
        val setup = obj.optString("setup")
        val punchline = obj.optString("punchline")
        LiveApiResult(
            source = "Official Joke API",
            title = setup,
            body = punchline,
            spoken = "$setup ... $punchline"
        )
    }

    suspend fun fetchQuote(): LiveApiResult? = withContext(Dispatchers.IO) {
        val raw = getJson("https://zenquotes.io/api/random") ?: return@withContext null
        val arr = JSONArray(raw)
        if (arr.length() == 0) return@withContext null
        val obj = arr.getJSONObject(0)
        val quote = obj.optString("q")
        val author = obj.optString("a")
        LiveApiResult(
            source = "ZenQuotes Live API",
            title = "“$quote”",
            body = "— $author",
            spoken = "$quote. By $author."
        )
    }

    suspend fun fetchAdvice(): LiveApiResult? = withContext(Dispatchers.IO) {
        val raw = getJson("https://api.adviceslip.com/advice") ?: return@withContext null
        val advice = JSONObject(raw).optJSONObject("slip")?.optString("advice").orEmpty()
        if (advice.isBlank()) return@withContext null
        LiveApiResult(
            source = "AdviceSlip Live API",
            title = "Daily Wisdom",
            body = advice,
            spoken = advice
        )
    }

    suspend fun fetchUpcomingHolidays(): LiveApiResult? = withContext(Dispatchers.IO) {
        val raw = getJson("https://date.nager.at/api/v3/NextPublicHolidaysWorldwide") ?: return@withContext null
        val arr = JSONArray(raw)
        val items = mutableListOf<String>()
        for (i in 0 until minOf(5, arr.length())) {
            val h = arr.getJSONObject(i)
            items.add("${h.optString("date")} — ${h.optString("name")} (${h.optString("countryCode")})")
        }
        if (items.isEmpty()) return@withContext null
        LiveApiResult(
            source = "Nager.Date Holidays API",
            title = "Next Public Holidays",
            body = items.joinToString("\n"),
            spoken = "Agla holiday hai ${items.first()}"
        )
    }

    private fun extractAfterKeywords(input: String, keywords: List<String>): String {
        val lower = input.lowercase(Locale.ROOT)
        for (k in keywords) {
            val idx = lower.indexOf(k)
            if (idx >= 0) {
                return input.substring(idx + k.length).trim().trim('?', '.', '!', ':')
            }
        }
        return input.trim()
    }

    private fun parseTranslateQuery(q: String): Triple<String, String, String> {
        val lower = q.lowercase(Locale.ROOT)
        val targetCode = when {
            lower.contains("to hindi") || lower.contains("in hindi") -> "hi"
            lower.contains("to english") || lower.contains("in english") -> "en"
            lower.contains("to spanish") -> "es"
            lower.contains("to french") -> "fr"
            lower.contains("to german") -> "de"
            lower.contains("to japanese") -> "ja"
            else -> "hi"
        }
        val cleaned = q
            .replace(Regex("^translate\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+(to|in)\\s+(hindi|english|spanish|french|german|japanese)$", RegexOption.IGNORE_CASE), "")
            .trim()
        val fromCode = if (cleaned.any { it in '\u0900'..'\u097F' }) "hi" else "en"
        return Triple(cleaned.ifBlank { q }, fromCode, targetCode)
    }

    private fun wmoDescription(code: Int): String = when (code) {
        0 -> "Clear Sky"
        1, 2, 3 -> "Partly Cloudy"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Light Drizzle"
        61, 63, 65 -> "Rain"
        71, 73, 75 -> "Snow"
        80, 81, 82 -> "Rain Showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Fair"
    }
}
