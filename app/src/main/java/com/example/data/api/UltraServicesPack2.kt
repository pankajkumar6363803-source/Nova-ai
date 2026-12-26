package com.example.data.api

import android.util.Base64
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private const val TAG = "UltraPack2"

/**
 * 25 real working Developer, Network, DNS, Package Registry, GitHub,
 * Wikimedia & Instant Crypto/Encoding Services.
 */
class UltraServicesPack2(private val client: OkHttpClient) {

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
        return when (key) {
            "dns_mx" -> queryDns(arg.ifBlank { "gmail.com" }, "MX")
            "dns_txt" -> queryDns(arg.ifBlank { "google.com" }, "TXT")
            "dns_ns" -> queryDns(arg.ifBlank { "github.com" }, "NS")
            "dns_aaaa" -> queryDns(arg.ifBlank { "cloudflare.com" }, "AAAA")
            "dns_cname" -> queryDns(arg.ifBlank { "www.github.com" }, "CNAME")
            "rdap_domain" -> {
                val dom = arg.ifBlank { "example.com" }.removePrefix("https://").removePrefix("http://").substringBefore("/")
                val raw = getText("https://rdap.org/domain/${enc(dom)}") ?: return null
                val obj = JSONObject(raw)
                val status = obj.optJSONArray("status")?.let { a -> (0 until a.length()).joinToString(", ") { a.getString(it) } } ?: "Active"
                LiveApiResult("RDAP WHOIS", "Domain: ${obj.optString("ldhName", dom)}", "Status: $status", "$dom domain status $status.")
            }
            "crates_rust" -> {
                val raw = getText("https://crates.io/api/v1/crates/${enc(arg.ifBlank { "serde" })}") ?: return null
                val c = JSONObject(raw).optJSONObject("crate") ?: return null
                LiveApiResult("Crates.io (Rust)", "${c.optString("name")} v${c.optString("max_version")}", "Downloads: ${c.optLong("downloads")}\n${c.optString("description")}", "${c.optString("name")} version ${c.optString("max_version")}.")
            }
            "rubygems_info" -> {
                val raw = getText("https://rubygems.org/api/v1/gems/${enc(arg.ifBlank { "rails" })}.json") ?: return null
                val o = JSONObject(raw)
                LiveApiResult("RubyGems API", "${o.optString("name")} v${o.optString("version")}", "Downloads: ${o.optLong("downloads")}\n${o.optString("info").take(220)}", "${o.optString("name")} version ${o.optString("version")}.")
            }
            "packagist_php" -> {
                val raw = getText("https://packagist.org/search.json?q=${enc(arg.ifBlank { "laravel" })}&per_page=3") ?: return null
                val arr = JSONObject(raw).optJSONArray("results") ?: return null
                val lines = (0 until arr.length()).map { i ->
                    val r = arr.getJSONObject(i)
                    "${i + 1}. ${r.optString("name")} (↓${r.optLong("downloads")})"
                }
                LiveApiResult("Packagist (PHP)", "PHP Packages: $arg", lines.joinToString("\n"), lines.firstOrNull().orEmpty())
            }
            "nuget_dotnet" -> {
                val raw = getText("https://azuresearch-usnc.nuget.org/query?q=${enc(arg.ifBlank { "newtonsoft" })}&take=3") ?: return null
                val arr = JSONObject(raw).optJSONArray("data") ?: return null
                val lines = (0 until arr.length()).map { i ->
                    val d = arr.getJSONObject(i)
                    "${i + 1}. ${d.optString("id")} v${d.optString("version")}"
                }
                LiveApiResult("NuGet (.NET)", ".NET Packages: $arg", lines.joinToString("\n"), lines.firstOrNull().orEmpty())
            }
            "cdnjs_search" -> {
                val raw = getText("https://api.cdnjs.com/libraries?search=${enc(arg.ifBlank { "jquery" })}&limit=4") ?: return null
                val arr = JSONObject(raw).optJSONArray("results") ?: return null
                val lines = (0 until arr.length()).map { i ->
                    val l = arr.getJSONObject(i)
                    "${i + 1}. ${l.optString("name")}: ${l.optString("latest")}"
                }
                LiveApiResult("CDNJS API", "JS Libraries: $arg", lines.joinToString("\n"), lines.firstOrNull().orEmpty())
            }
            "gh_status" -> {
                val raw = getText("https://www.githubstatus.com/api/v2/status.json") ?: return null
                val s = JSONObject(raw).optJSONObject("status") ?: return null
                LiveApiResult("GitHub Status", s.optString("description"), "Indicator: ${s.optString("indicator")}", s.optString("description"))
            }
            "gh_repo_info" -> {
                val repo = arg.ifBlank { "JetBrains/kotlin" }
                val raw = getText("https://api.github.com/repos/$repo") ?: return null
                val o = JSONObject(raw)
                LiveApiResult("GitHub Repo Info", o.optString("full_name", repo), "★${o.optInt("stargazers_count")} · Forks: ${o.optInt("forks_count")} · Lang: ${o.optString("language")}\n${o.optString("description")}", "${o.optString("full_name")} has ${o.optInt("stargazers_count")} stars.")
            }
            "gh_events" -> {
                val raw = getText("https://api.github.com/users/${enc(arg.ifBlank { "torvalds" })}/events/public?per_page=3") ?: return null
                val arr = JSONArray(raw)
                val lines = (0 until arr.length()).map { i ->
                    val e = arr.getJSONObject(i)
                    "${e.optString("type")} → ${e.optJSONObject("repo")?.optString("name")}"
                }
                LiveApiResult("GitHub Activity", "Recent Activity: $arg", lines.joinToString("\n"), lines.firstOrNull().orEmpty())
            }
            "gh_license" -> {
                val raw = getText("https://api.github.com/licenses/${enc(arg.ifBlank { "mit" }.lowercase())}") ?: return null
                val o = JSONObject(raw)
                LiveApiResult("GitHub Licenses", o.optString("name", arg), o.optString("description").take(320), o.optString("name", arg))
            }
            "httpbin_headers" -> {
                val raw = getText("https://httpbin.org/headers") ?: return null
                val h = JSONObject(raw).optJSONObject("headers") ?: return null
                LiveApiResult("HTTPBin Headers", "Echo Request Headers", h.toString(2).take(360), "Headers fetched.")
            }
            "httpbin_ip" -> {
                val raw = getText("https://httpbin.org/ip") ?: return null
                val ip = JSONObject(raw).optString("origin")
                LiveApiResult("HTTPBin Origin IP", "Origin IP: $ip", "Verified live via HTTPS.", "Origin IP $ip.")
            }
            "devto_articles" -> {
                val raw = getText("https://dev.to/api/articles?tag=${enc(arg.ifBlank { "android" }.lowercase())}&per_page=4") ?: return null
                val arr = JSONArray(raw)
                val lines = (0 until arr.length()).map { i ->
                    val a = arr.getJSONObject(i)
                    "${i + 1}. ${a.optString("title")} (❤${a.optInt("public_reactions_count")})"
                }
                LiveApiResult("DEV.to API", "Dev Articles: $arg", lines.joinToString("\n"), lines.firstOrNull().orEmpty())
            }
            "hash_sha256" -> hashResult("SHA-256", arg.ifBlank { "nova" }, "SHA-256")
            "hash_md5" -> hashResult("MD5", arg.ifBlank { "nova" }, "MD5")
            "hash_sha512" -> hashResult("SHA-512", arg.ifBlank { "nova" }, "SHA-512")
            "base64_enc" -> {
                val out = Base64.encodeToString(arg.toByteArray(), Base64.NO_WRAP)
                LiveApiResult("Base64 Encoder", "Encoded Output", out, "Base64 ready.")
            }
            "base64_dec" -> try {
                val out = String(Base64.decode(arg, Base64.DEFAULT))
                LiveApiResult("Base64 Decoder", "Decoded Output", out, "Decoded ready.")
            } catch (_: Exception) {
                LiveApiResult("Base64 Decoder", "Invalid Base64", "Please provide valid Base64 text.", "Invalid Base64.")
            }
            "url_enc" -> LiveApiResult("URL Encoder", "Encoded", URLEncoder.encode(arg, "UTF-8"), "URL encoded.")
            "url_dec" -> LiveApiResult("URL Decoder", "Decoded", URLDecoder.decode(arg, "UTF-8"), "URL decoded.")
            "qr_link" -> {
                val qrUrl = "https://api.qrserver.com/v1/create-qr-code/?size=300x300&data=${enc(arg.ifBlank { "https://google.com" })}"
                LiveApiResult("QRServer API", "QR Code Generated", "Direct QR Image URL:\n$qrUrl", "QR code link ready.")
            }
            "uuid_local" -> LiveApiResult("UUID Engine", "Fresh UUID v4", UUID.randomUUID().toString(), "New UUID generated.")
            "epoch_now" -> {
                val now = System.currentTimeMillis()
                val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.getDefault()).format(Date(now))
                LiveApiResult("Epoch Clock", "Unix: ${now / 1000}", "Millis: $now\nLocal: $fmt", "Current epoch ${now / 1000}.")
            }
            else -> null
        }
    }

    private fun queryDns(domain: String, type: String): LiveApiResult? {
        val clean = domain.removePrefix("https://").removePrefix("http://").substringBefore("/")
        val raw = getText("https://dns.google/resolve?name=${enc(clean)}&type=$type") ?: return null
        val ans = JSONObject(raw).optJSONArray("Answer") ?: return null
        val lines = (0 until minOf(5, ans.length())).map { ans.getJSONObject(it).optString("data") }
        return LiveApiResult("Google DNS ($type)", "$clean — $type Records", lines.joinToString("\n"), "${lines.size} records found.")
    }

    private fun hashResult(label: String, text: String, algo: String): LiveApiResult {
        val digest = MessageDigest.getInstance(algo).digest(text.toByteArray())
        val hex = digest.joinToString("") { "%02x".format(it) }
        return LiveApiResult("$label Engine", "$label Hash", hex, "$label hash generated.")
    }
}
