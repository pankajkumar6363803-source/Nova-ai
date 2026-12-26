package com.example.data.api

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

private const val TAG = "ExtendedServicesB"

/**
 * 25 more real, free, zero-key public APIs covering Dev Packages, GitHub Search,
 * Reddit, Earthquakes, World Time, Sunrise/Sunset, Universities, US ZIP, Name Insights,
 * Rhymes/Synonyms, Slang, DNS Lookup, Generators, Geek Jokes, Pet Facts & Trivia.
 */
class ExtendedServicesB(private val client: OkHttpClient) {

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

    // 26. NPM Package Info
    fun fetchNpmPackage(pkg: String): LiveApiResult? {
        val raw = getText("https://registry.npmjs.org/${enc(pkg.lowercase(Locale.ROOT))}") ?: return null
        val obj = JSONObject(raw)
        val latest = obj.optJSONObject("dist-tags")?.optString("latest") ?: return null
        val desc = obj.optString("description", "No description")
        return LiveApiResult("NPM Registry API", "$pkg @ v$latest", desc, "$pkg ka latest version $latest hai.")
    }

    // 27. PyPI Python Package Info
    fun fetchPypiPackage(pkg: String): LiveApiResult? {
        val raw = getText("https://pypi.org/pypi/${enc(pkg.lowercase(Locale.ROOT))}/json") ?: return null
        val info = JSONObject(raw).optJSONObject("info") ?: return null
        val version = info.optString("version")
        val summary = info.optString("summary", "No summary")
        return LiveApiResult("PyPI API", "${info.optString("name", pkg)} @ v$version", summary, "$pkg python package version $version.")
    }

    // 28. GitHub Repo Search
    fun fetchGithubRepos(query: String): LiveApiResult? {
        val raw = getText("https://api.github.com/search/repositories?q=${enc(query)}&sort=stars&per_page=3") ?: return null
        val items = JSONObject(raw).optJSONArray("items") ?: return null
        val list = mutableListOf<String>()
        for (i in 0 until items.length()) {
            val r = items.getJSONObject(i)
            list.add("${i + 1}. ${r.optString("full_name")} (★${r.optInt("stargazers_count")})")
        }
        return if (list.isEmpty()) null else LiveApiResult("GitHub Repos API", "Top Repos: $query", list.joinToString("\n"), list.first())
    }

    // 29. Maven Central Search
    fun fetchMavenArtifact(query: String): LiveApiResult? {
        val raw = getText("https://search.maven.org/solrsearch/select?q=${enc(query)}&rows=3&wt=json") ?: return null
        val docs = JSONObject(raw).optJSONObject("response")?.optJSONArray("docs") ?: return null
        val list = mutableListOf<String>()
        for (i in 0 until docs.length()) {
            val d = docs.getJSONObject(i)
            list.add("${i + 1}. ${d.optString("g")}:${d.optString("a")}:${d.optString("latestVersion")}")
        }
        return if (list.isEmpty()) null else LiveApiResult("Maven Central API", "Artifacts: $query", list.joinToString("\n"), list.first())
    }

    // 30. Reddit Hot Posts
    fun fetchReddit(subreddit: String): LiveApiResult? {
        val clean = subreddit.trim().removePrefix("r/").ifBlank { "technology" }
        val raw = getText("https://www.reddit.com/r/${enc(clean)}/hot.json?limit=3") ?: return null
        val children = JSONObject(raw).optJSONObject("data")?.optJSONArray("children") ?: return null
        val list = mutableListOf<String>()
        for (i in 0 until children.length()) {
            val p = children.getJSONObject(i).optJSONObject("data") ?: continue
            list.add("${i + 1}. ${p.optString("title")} (▲${p.optInt("ups")})")
        }
        return if (list.isEmpty()) null else LiveApiResult("Reddit Live API", "r/$clean Trending", list.joinToString("\n"), list.first())
    }

    // 31. USGS Live Earthquakes
    fun fetchEarthquakes(): LiveApiResult? {
        val raw = getText("https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/2.5_day.geojson") ?: return null
        val feats = JSONObject(raw).optJSONArray("features") ?: return null
        val list = mutableListOf<String>()
        for (i in 0 until minOf(4, feats.length())) {
            val props = feats.getJSONObject(i).optJSONObject("properties") ?: continue
            val mag = String.format(Locale.US, "%.1f", props.optDouble("mag"))
            list.add("M$mag — ${props.optString("place")}")
        }
        return if (list.isEmpty()) null else LiveApiResult("USGS Earthquake API", "Recent Earthquakes (24h)", list.joinToString("\n"), "Latest earthquake: ${list.first()}")
    }

    // 32. Sunrise & Sunset (Delhi default or city)
    fun fetchSunriseSunset(city: String): LiveApiResult? {
        val geoRaw = getText("https://geocoding-api.open-meteo.com/v1/search?name=${enc(city)}&count=1") ?: return null
        val place = JSONObject(geoRaw).optJSONArray("results")?.optJSONObject(0) ?: return null
        val lat = place.getDouble("latitude")
        val lon = place.getDouble("longitude")
        val raw = getText("https://api.sunrise-sunset.org/json?lat=$lat&lng=$lon&formatted=1") ?: return null
        val res = JSONObject(raw).optJSONObject("results") ?: return null
        return LiveApiResult(
            "Sunrise-Sunset API",
            "${place.optString("name", city)} Sun Times (UTC)",
            "Sunrise: ${res.optString("sunrise")} · Sunset: ${res.optString("sunset")}\nDay Length: ${res.optString("day_length")}",
            "Day length ${res.optString("day_length")} hai."
        )
    }

    // 33. World Timezone Clock
    fun fetchWorldTime(timezone: String): LiveApiResult? {
        val tz = timezone.trim().ifBlank { "Asia/Kolkata" }
        val raw = getText("https://timeapi.io/api/Time/current/zone?timeZone=${enc(tz)}") ?: return null
        val obj = JSONObject(raw)
        val time = obj.optString("time")
        val date = obj.optString("date")
        val day = obj.optString("dayOfWeek")
        return LiveApiResult("TimeAPI World Clock", "$tz: $time", "$day, $date", "$tz mein abhi $time hua hai.")
    }

    // 34. Universities Search
    fun fetchUniversities(country: String): LiveApiResult? {
        val raw = getText("https://universities.hipolabs.com/search?country=${enc(country.ifBlank { "India" })}") ?: return null
        val arr = JSONArray(raw)
        val list = mutableListOf<String>()
        for (i in 0 until minOf(5, arr.length())) {
            val u = arr.getJSONObject(i)
            list.add("${i + 1}. ${u.optString("name")}")
        }
        return if (list.isEmpty()) null else LiveApiResult("Hipolabs Universities", "Universities in $country", list.joinToString("\n"), list.first())
    }

    // 35. US ZIP Code Lookup
    fun fetchUsZip(zip: String): LiveApiResult? {
        val raw = getText("https://api.zippopotam.us/us/${enc(zip)}") ?: return null
        val obj = JSONObject(raw)
        val place = obj.optJSONArray("places")?.optJSONObject(0) ?: return null
        return LiveApiResult(
            "Zippopotam API",
            "ZIP $zip — ${place.optString("place name")}, ${place.optString("state abbreviation")}",
            "State: ${place.optString("state")} · Country: ${obj.optString("country")}",
            "${place.optString("place name")}, ${place.optString("state")}"
        )
    }

    // 36. Agify Name Age Predictor
    fun fetchAgify(name: String): LiveApiResult? {
        val raw = getText("https://api.agify.io/?name=${enc(name)}") ?: return null
        val obj = JSONObject(raw)
        return LiveApiResult("Agify API", "Predicted Age for \"$name\"", "Estimated age: ${obj.optInt("age")} yrs (sample: ${obj.optInt("count")})", "$name ki estimated age ${obj.optInt("age")} saal hai.")
    }

    // 37. Genderize Name Check
    fun fetchGenderize(name: String): LiveApiResult? {
        val raw = getText("https://api.genderize.io/?name=${enc(name)}") ?: return null
        val obj = JSONObject(raw)
        val prob = (obj.optDouble("probability") * 100).toInt()
        return LiveApiResult("Genderize API", "Name Analysis: $name", "Likely: ${obj.optString("gender")} ($prob% confidence)", "$name mostly $prob percent ${obj.optString("gender")} naam hai.")
    }

    // 38. Nationalize Name Origin
    fun fetchNationalize(name: String): LiveApiResult? {
        val raw = getText("https://api.nationalize.io/?name=${enc(name)}") ?: return null
        val countries = JSONObject(raw).optJSONArray("country") ?: return null
        val list = mutableListOf<String>()
        for (i in 0 until minOf(3, countries.length())) {
            val c = countries.getJSONObject(i)
            val pct = (c.optDouble("probability") * 100).toInt()
            list.add("${c.optString("country_id")}: $pct%")
        }
        return if (list.isEmpty()) null else LiveApiResult("Nationalize API", "Origins for \"$name\"", list.joinToString(" · "), list.first())
    }

    // 39. Rhymes Finder (Datamuse)
    fun fetchRhymes(word: String): LiveApiResult? {
        val raw = getText("https://api.datamuse.com/words?rel_rhy=${enc(word)}&max=10") ?: return null
        val arr = JSONArray(raw)
        val words = (0 until arr.length()).map { arr.getJSONObject(it).getString("word") }
        return if (words.isEmpty()) null else LiveApiResult("Datamuse Rhymes", "Rhymes with \"$word\"", words.joinToString(", "), words.take(5).joinToString(", "))
    }

    // 40. Synonyms Finder (Datamuse)
    fun fetchSynonyms(word: String): LiveApiResult? {
        val raw = getText("https://api.datamuse.com/words?rel_syn=${enc(word)}&max=10") ?: return null
        val arr = JSONArray(raw)
        val words = (0 until arr.length()).map { arr.getJSONObject(it).getString("word") }
        return if (words.isEmpty()) null else LiveApiResult("Datamuse Synonyms", "Synonyms for \"$word\"", words.joinToString(", "), words.take(5).joinToString(", "))
    }

    // 41. Urban Dictionary Slang
    fun fetchUrbanDictionary(term: String): LiveApiResult? {
        val raw = getText("https://api.urbandictionary.com/v0/define?term=${enc(term)}") ?: return null
        val first = JSONObject(raw).optJSONArray("list")?.optJSONObject(0) ?: return null
        val def = first.optString("definition").replace("[", "").replace("]", "").take(320)
        return LiveApiResult("Urban Dictionary", "Slang: $term", def, def.take(220))
    }

    // 42. Google DNS Lookup (DoH)
    fun fetchDns(domain: String): LiveApiResult? {
        val clean = domain.trim().removePrefix("https://").removePrefix("http://").substringBefore("/")
        val raw = getText("https://dns.google/resolve?name=${enc(clean)}&type=A") ?: return null
        val answers = JSONObject(raw).optJSONArray("Answer") ?: return null
        val ips = (0 until minOf(4, answers.length())).map { answers.getJSONObject(it).optString("data") }
        return if (ips.isEmpty()) null else LiveApiResult("Google DNS API", "DNS for $clean", "IPv4: ${ips.joinToString(", ")}", "$clean ka IP ${ips.first()} hai.")
    }

    // 43. Domain / IP Geolocation
    fun fetchTargetIpGeo(target: String): LiveApiResult? {
        val raw = getText("https://ipwho.is/${enc(target.trim())}") ?: return null
        val obj = JSONObject(raw)
        if (!obj.optBoolean("success", false)) return null
        return LiveApiResult(
            "IPWho Geo API",
            "${obj.optString("ip")} — ${obj.optString("city")}, ${obj.optString("country")}",
            "ISP: ${obj.optJSONObject("connection")?.optString("isp", "N/A")} · TZ: ${obj.optJSONObject("timezone")?.optString("id", "N/A")}",
            "${obj.optString("city")}, ${obj.optString("country")}"
        )
    }

    // 44. Random User Profile Generator
    fun fetchRandomUser(): LiveApiResult? {
        val raw = getText("https://randomuser.me/api/") ?: return null
        val u = JSONObject(raw).optJSONArray("results")?.optJSONObject(0) ?: return null
        val name = u.optJSONObject("name")
        val fullName = "${name?.optString("first")} ${name?.optString("last")}"
        val loc = u.optJSONObject("location")
        return LiveApiResult(
            "RandomUser API",
            fullName,
            "Email: ${u.optString("email")}\nPhone: ${u.optString("phone")}\nCity: ${loc?.optString("city")}, ${loc?.optString("country")}",
            "Random profile ready: $fullName"
        )
    }

    // 45. UUID v4 Generator
    fun fetchUuid(): LiveApiResult? {
        val raw = getText("https://www.uuidtools.com/api/generate/v4") ?: return null
        val uuid = JSONArray(raw).optString(0)
        return if (uuid.isBlank()) null else LiveApiResult("UUIDTools API", "Generated UUID v4", uuid, "Fresh UUID generated.")
    }

    // 46. Chuck Norris Fact/Joke
    fun fetchChuckNorris(): LiveApiResult? {
        val raw = getText("https://api.chucknorris.io/jokes/random") ?: return null
        val value = JSONObject(raw).optString("value")
        return if (value.isBlank()) null else LiveApiResult("Chuck Norris API", "Action Joke", value, value)
    }

    // 47. Programming / Geek Joke (JokeAPI)
    fun fetchDevJoke(): LiveApiResult? {
        val raw = getText("https://v2.jokeapi.dev/joke/Programming?safe-mode") ?: return null
        val obj = JSONObject(raw)
        val text = if (obj.optString("type") == "twopart") {
            "${obj.optString("setup")}\n${obj.optString("delivery")}"
        } else {
            obj.optString("joke")
        }
        return if (text.isBlank()) null else LiveApiResult("JokeAPI Programming", "Dev Humor", text, text)
    }

    // 48. Cat Fact
    fun fetchCatFact(): LiveApiResult? {
        val raw = getText("https://catfact.ninja/fact") ?: return null
        val fact = JSONObject(raw).optString("fact")
        return if (fact.isBlank()) null else LiveApiResult("CatFact API", "Cat Fact", fact, fact)
    }

    // 49. Dog Fact
    fun fetchDogFact(): LiveApiResult? {
        val raw = getText("https://dogapi.dog/api/v2/facts") ?: return null
        val fact = JSONObject(raw).optJSONArray("data")?.optJSONObject(0)
            ?.optJSONObject("attributes")?.optString("body").orEmpty()
        return if (fact.isBlank()) null else LiveApiResult("DogAPI Facts", "Dog Fact", fact, fact)
    }

    // 50. Live Trivia Question (OpenTDB)
    fun fetchTrivia(): LiveApiResult? {
        val raw = getText("https://opentdb.com/api.php?amount=1&type=multiple") ?: return null
        val q = JSONObject(raw).optJSONArray("results")?.optJSONObject(0) ?: return null
        val question = q.optString("question").replace("&quot;", "\"").replace("&#039;", "'").replace("&amp;", "&")
        val ans = q.optString("correct_answer").replace("&quot;", "\"").replace("&#039;", "'").replace("&amp;", "&")
        return LiveApiResult("OpenTDB Trivia", "[${q.optString("category")}] $question", "Answer: $ans", question)
    }
}
