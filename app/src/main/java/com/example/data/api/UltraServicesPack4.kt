package com.example.data.api

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

private const val TAG = "UltraPack4"

/**
 * 25 real free APIs: Sports, Food/Drink filters, Anime/Manga rankings,
 * PokéAPI deep info, Star Wars, Deck of Cards, Pets, Quotes, Colors & Fun.
 */
class UltraServicesPack4(private val client: OkHttpClient) {

    private fun getText(url: String): String? = try {
        val req = Request.Builder().url(url).addHeader("User-Agent", "NovaAndroidApp/1.0").addHeader("Accept", "application/json").get().build()
        client.newCall(req).execute().use { if (it.isSuccessful) it.body?.string() else null }
    } catch (e: Exception) {
        Log.w(TAG, "GET failed: $url", e)
        null
    }

    private fun enc(v: String) = URLEncoder.encode(v.trim(), "UTF-8")

    fun execute(key: String, input: String): LiveApiResult? {
        val arg = input.trim()
        return when (key) {
            "sports_team" -> {
                val raw = getText("https://www.thesportsdb.com/api/v1/json/3/searchteams.php?t=${enc(arg.ifBlank { "Arsenal" })}") ?: return null
                val t = JSONObject(raw).optJSONArray("teams")?.optJSONObject(0) ?: return null
                LiveApiResult("TheSportsDB", "${t.optString("strTeam")} (${t.optString("strSport")})", "League: ${t.optString("strLeague")} · Stadium: ${t.optString("strStadium")}\n${t.optString("strDescriptionEN").take(220)}", t.optString("strTeam"))
            }
            "sports_player" -> {
                val raw = getText("https://www.thesportsdb.com/api/v1/json/3/searchplayers.php?p=${enc(arg.ifBlank { "Messi" })}") ?: return null
                val p = JSONObject(raw).optJSONArray("player")?.optJSONObject(0) ?: return null
                LiveApiResult("TheSportsDB Player", p.optString("strPlayer"), "Team: ${p.optString("strTeam")} · Nationality: ${p.optString("strNationality")} · Position: ${p.optString("strPosition")}", p.optString("strPlayer"))
            }
            "meal_by_ing" -> {
                val raw = getText("https://www.themealdb.com/api/json/v1/1/filter.php?i=${enc(arg.ifBlank { "chicken" })}") ?: return null
                val arr = JSONObject(raw).optJSONArray("meals") ?: return null
                val list = (0 until minOf(6, arr.length())).map { arr.getJSONObject(it).getString("strMeal") }
                LiveApiResult("TheMealDB Ingredient", "Dishes with $arg", list.joinToString("\n"), list.firstOrNull().orEmpty())
            }
            "meal_by_area" -> {
                val raw = getText("https://www.themealdb.com/api/json/v1/1/filter.php?a=${enc(arg.ifBlank { "Indian" })}") ?: return null
                val arr = JSONObject(raw).optJSONArray("meals") ?: return null
                val list = (0 until minOf(6, arr.length())).map { arr.getJSONObject(it).getString("strMeal") }
                LiveApiResult("TheMealDB Cuisine", "$arg Cuisine Dishes", list.joinToString("\n"), list.firstOrNull().orEmpty())
            }
            "meal_cats" -> {
                val raw = getText("https://www.themealdb.com/api/json/v1/1/categories.php") ?: return null
                val arr = JSONObject(raw).optJSONArray("categories") ?: return null
                val list = (0 until minOf(12, arr.length())).map { arr.getJSONObject(it).getString("strCategory") }
                LiveApiResult("TheMealDB Categories", "Food Categories", list.joinToString(", "), list.take(5).joinToString(", "))
            }
            "drink_nonalc" -> {
                val raw = getText("https://www.thecocktaildb.com/api/json/v1/1/filter.php?a=Non_Alcoholic") ?: return null
                val arr = JSONObject(raw).optJSONArray("drinks") ?: return null
                val list = (0 until minOf(8, arr.length())).map { arr.getJSONObject(it).getString("strDrink") }
                LiveApiResult("CocktailDB Mocktails", "Non-Alcoholic Drinks", list.joinToString("\n"), list.firstOrNull().orEmpty())
            }
            "anime_top" -> {
                val raw = getText("https://api.jikan.moe/v4/top/anime?limit=5") ?: return null
                val arr = JSONObject(raw).optJSONArray("data") ?: return null
                val list = (0 until arr.length()).map { i ->
                    val a = arr.getJSONObject(i)
                    "${i + 1}. ${a.optString("title")} (★${a.optDouble("score")})"
                }
                LiveApiResult("Jikan Top Anime", "Top Rated Anime", list.joinToString("\n"), list.firstOrNull().orEmpty())
            }
            "manga_top" -> {
                val raw = getText("https://api.jikan.moe/v4/top/manga?limit=5") ?: return null
                val arr = JSONObject(raw).optJSONArray("data") ?: return null
                val list = (0 until arr.length()).map { i ->
                    val m = arr.getJSONObject(i)
                    "${i + 1}. ${m.optString("title")} (★${m.optDouble("score")})"
                }
                LiveApiResult("Jikan Top Manga", "Top Rated Manga", list.joinToString("\n"), list.firstOrNull().orEmpty())
            }
            "anime_season" -> {
                val raw = getText("https://api.jikan.moe/v4/seasons/now?limit=5") ?: return null
                val arr = JSONObject(raw).optJSONArray("data") ?: return null
                val list = (0 until arr.length()).map { "${it + 1}. ${arr.getJSONObject(it).optString("title")}" }
                LiveApiResult("Jikan Airing Now", "Current Season Anime", list.joinToString("\n"), list.firstOrNull().orEmpty())
            }
            "anime_random" -> {
                val raw = getText("https://api.jikan.moe/v4/random/anime") ?: return null
                val a = JSONObject(raw).optJSONObject("data") ?: return null
                LiveApiResult("Jikan Random Anime", a.optString("title"), "Episodes: ${a.optInt("episodes")} · Score: ${a.optDouble("score")}\n${a.optString("synopsis").take(240)}", a.optString("title"))
            }
            "poke_ability" -> {
                val raw = getText("https://pokeapi.co/api/v2/ability/${enc(arg.ifBlank { "blaze" }.lowercase())}") ?: return null
                val eff = JSONObject(raw).optJSONArray("effect_entries") ?: return null
                val desc = (0 until eff.length()).map { eff.getJSONObject(it) }
                    .firstOrNull { it.getJSONObject("language").getString("name") == "en" }
                    ?.optString("short_effect") ?: "No description"
                LiveApiResult("PokéAPI Ability", arg.replaceFirstChar { it.uppercase() }, desc, desc)
            }
            "poke_move" -> {
                val raw = getText("https://pokeapi.co/api/v2/move/${enc(arg.ifBlank { "thunderbolt" }.lowercase())}") ?: return null
                val o = JSONObject(raw)
                LiveApiResult("PokéAPI Move", o.optString("name").replaceFirstChar { it.uppercase() }, "Power: ${o.optInt("power")} · Accuracy: ${o.optInt("accuracy")}% · PP: ${o.optInt("pp")}", o.optString("name"))
            }
            "poke_berry" -> {
                val raw = getText("https://pokeapi.co/api/v2/berry/${enc(arg.ifBlank { "cheri" }.lowercase())}") ?: return null
                val o = JSONObject(raw)
                LiveApiResult("PokéAPI Berry", "${o.optString("name")} Berry", "Growth Time: ${o.optInt("growth_time")}h · Size: ${o.optInt("size")}mm · Max Harvest: ${o.optInt("max_harvest")}", o.optString("name"))
            }
            "tv_schedule" -> {
                val raw = getText("https://api.tvmaze.com/schedule?country=US") ?: return null
                val arr = JSONArray(raw)
                val list = (0 until minOf(5, arr.length())).map { i ->
                    val ep = arr.getJSONObject(i)
                    "${ep.optString("airtime")} — ${ep.optJSONObject("show")?.optString("name")}: ${ep.optString("name")}"
                }
                LiveApiResult("TVMaze Schedule", "Airing Today", list.joinToString("\n"), list.firstOrNull().orEmpty())
            }
            "sw_person" -> {
                val raw = getText("https://swapi.py4e.com/api/people/?search=${enc(arg.ifBlank { "Luke" })}") ?: return null
                val p = JSONObject(raw).optJSONArray("results")?.optJSONObject(0) ?: return null
                LiveApiResult("Star Wars API", p.optString("name"), "Height: ${p.optString("height")}cm · Mass: ${p.optString("mass")}kg · Birth Year: ${p.optString("birth_year")}", p.optString("name"))
            }
            "sw_planet" -> {
                val raw = getText("https://swapi.py4e.com/api/planets/?search=${enc(arg.ifBlank { "Tatooine" })}") ?: return null
                val p = JSONObject(raw).optJSONArray("results")?.optJSONObject(0) ?: return null
                LiveApiResult("Star Wars Planet", p.optString("name"), "Climate: ${p.optString("climate")} · Terrain: ${p.optString("terrain")} · Pop: ${p.optString("population")}", p.optString("name"))
            }
            "draw_card" -> {
                val raw = getText("https://deckofcardsapi.com/api/deck/new/draw/?count=3") ?: return null
                val cards = JSONObject(raw).optJSONArray("cards") ?: return null
                val list = (0 until cards.length()).map { c ->
                    val o = cards.getJSONObject(c)
                    "${o.optString("value")} of ${o.optString("suit")}"
                }
                LiveApiResult("Deck of Cards", "Drawn 3 Cards", list.joinToString(", "), list.joinToString(", "))
            }
            "activity_idea" -> {
                val raw = getText("https://bored-api.appbrewery.com/random") ?: return null
                val o = JSONObject(raw)
                LiveApiResult("Activity Idea", o.optString("activity"), "Type: ${o.optString("type")} · Participants: ${o.optInt("participants")}", o.optString("activity"))
            }
            "quote_kanye" -> {
                val raw = getText("https://api.kanye.rest/") ?: return null
                val q = JSONObject(raw).optString("quote")
                LiveApiResult("Kanye Rest Quote", "Quote", "“$q”", q)
            }
            "quote_bb" -> {
                val raw = getText("https://api.breakingbadquotes.xyz/v1/quotes") ?: return null
                val o = JSONArray(raw).optJSONObject(0) ?: return null
                LiveApiResult("Breaking Bad Quote", o.optString("author"), "“${o.optString("quote")}”", o.optString("quote"))
            }
            "quote_got" -> {
                val raw = getText("https://api.gameofthronesquotes.xyz/v1/random") ?: return null
                val o = JSONObject(raw)
                val who = o.optJSONObject("character")?.optString("name").orEmpty()
                LiveApiResult("GoT Quote", who, "“${o.optString("sentence")}”", o.optString("sentence"))
            }
            "dad_joke" -> {
                val raw = getText("https://icanhazdadjoke.com/") ?: return null
                val j = JSONObject(raw).optString("joke")
                LiveApiResult("Dad Joke API", "Classic Dad Joke", j, j)
            }
            "dog_breeds" -> {
                val raw = getText("https://dog.ceo/api/breeds/list/all") ?: return null
                val msg = JSONObject(raw).optJSONObject("message") ?: return null
                val breeds = msg.keys().asSequence().take(15).joinToString(", ") { it.replaceFirstChar { c -> c.uppercase() } }
                LiveApiResult("Dog.ceo API", "Dog Breeds", breeds, "Top dog breeds ready.")
            }
            "color_name" -> {
                val hex = arg.removePrefix("#").ifBlank { "00F0FF" }
                val raw = getText("https://www.thecolorapi.com/id?hex=${enc(hex)}") ?: return null
                val o = JSONObject(raw)
                val name = o.optJSONObject("name")?.optString("value", hex) ?: hex
                val rgb = o.optJSONObject("rgb")?.optString("value", "") ?: ""
                LiveApiResult("TheColorAPI", "#$hex → $name", rgb, "Color #$hex ka naam $name hai.")
            }
            "random_emoji" -> {
                val raw = getText("https://emojihub.yurace.pro/api/random") ?: return null
                val o = JSONObject(raw)
                LiveApiResult("EmojiHub API", o.optString("name"), "Category: ${o.optString("category")} · Group: ${o.optString("group")}", o.optString("name"))
            }
            else -> null
        }
    }
}
