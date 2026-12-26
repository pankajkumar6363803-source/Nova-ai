package com.example.ui.components

import android.util.Base64
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalNeonAccent
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import kotlin.math.pow

private val SECURE_RANDOM = SecureRandom()

/**
 * 5 fast, real, 100% offline working utility tools:
 * 1) Expression Calculator
 * 2) Unit Converter (Length / Weight / Temp / Data)
 * 3) Secure Password Generator
 * 4) Hash & Base64/URL Encoder Lab
 * 5) JSON Formatter & Text Analyzer
 */
@Composable
fun QuickToolsPanel(
    onCopy: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalNeonAccent.current
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = accent.primary,
        unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = accent.primary,
        unfocusedLabelColor = TextSecondary
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 680.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Smart Calculator
        var expr by remember { mutableStateOf("(125 * 4) + 2^6") }
        val calcResult = remember(expr) { evalMath(expr) }
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTitle("Smart Calculator", Icons.Rounded.Calculate)
                OutlinedTextField(
                    value = expr,
                    onValueChange = { expr = it },
                    label = { Text("Expression (+ - * / ^ %)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "= $calcResult",
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = NeonEmerald
                    )
                    IconButton(onClick = { onCopy("Calculation", calcResult) }) {
                        Icon(Icons.Rounded.ContentCopy, "Copy", tint = accent.primary)
                    }
                }
            }
        }

        // 2. Unit Converter
        var unitMode by remember { mutableStateOf("Length") }
        var unitVal by remember { mutableStateOf("10") }
        val unitOutput = remember(unitMode, unitVal) {
            val v = unitVal.toDoubleOrNull() ?: 0.0
            when (unitMode) {
                "Length" -> "${fmt(v)} km = ${fmt(v * 1000)} m · ${fmt(v * 0.621371)} mi · ${fmt(v * 3280.84)} ft"
                "Weight" -> "${fmt(v)} kg = ${fmt(v * 1000)} g · ${fmt(v * 2.20462)} lb · ${fmt(v * 35.274)} oz"
                "Temp" -> "${fmt(v)}°C = ${fmt(v * 9 / 5 + 32)}°F · ${fmt(v + 273.15)} K"
                else -> "${fmt(v)} GB = ${fmt(v * 1024)} MB · ${fmt(v / 1024)} TB"
            }
        }
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTitle("Unit Converter", Icons.Rounded.SwapHoriz)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Length", "Weight", "Temp", "Data").forEach { mode ->
                        GlassPill(selected = unitMode == mode, onClick = { unitMode = mode }) {
                            Text(mode, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        }
                    }
                }
                OutlinedTextField(
                    value = unitVal,
                    onValueChange = { unitVal = it },
                    label = { Text("Value") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = unitOutput,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = JetBrainsMonoFamily,
                    color = accent.primary
                )
            }
        }

        // 3. Password Generator
        var pwLen by remember { mutableFloatStateOf(16f) }
        var useSymbols by remember { mutableStateOf(true) }
        var password by remember { mutableStateOf(genPassword(16, true)) }
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTitle("Password Generator", Icons.Rounded.Lock)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = password,
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.titleMedium,
                        color = NeonEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { password = genPassword(pwLen.toInt(), useSymbols) }) {
                        Icon(Icons.Rounded.Refresh, "Regenerate", tint = TextSecondary)
                    }
                    IconButton(onClick = { onCopy("Password", password) }) {
                        Icon(Icons.Rounded.ContentCopy, "Copy", tint = accent.primary)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Length: ${pwLen.toInt()}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Symbols", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Switch(checked = useSymbols, onCheckedChange = {
                            useSymbols = it
                            password = genPassword(pwLen.toInt(), it)
                        })
                    }
                }
                Slider(
                    value = pwLen,
                    onValueChange = { pwLen = it },
                    onValueChangeFinished = { password = genPassword(pwLen.toInt(), useSymbols) },
                    valueRange = 8f..32f,
                    colors = SliderDefaults.colors(thumbColor = accent.primary, activeTrackColor = accent.primary)
                )
            }
        }

        // 4. Hash & Encoding Lab
        var labInput by remember { mutableStateOf("Nova") }
        var labOutput by remember { mutableStateOf("") }
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTitle("Hash & Encoder Lab", Icons.Rounded.DataObject)
                OutlinedTextField(
                    value = labInput,
                    onValueChange = { labInput = it },
                    label = { Text("Input text or JSON") },
                    maxLines = 3,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassPill(onClick = { labOutput = hashOf(labInput, "SHA-256") }) {
                        Text("SHA-256", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                    GlassPill(onClick = { labOutput = hashOf(labInput, "MD5") }) {
                        Text("MD5", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                    GlassPill(onClick = { labOutput = Base64.encodeToString(labInput.toByteArray(), Base64.NO_WRAP) }) {
                        Text("B64 Enc", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                    GlassPill(onClick = {
                        labOutput = try { String(Base64.decode(labInput, Base64.DEFAULT)) } catch (_: Exception) { "Invalid Base64" }
                    }) {
                        Text("B64 Dec", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                    GlassPill(onClick = { labOutput = URLEncoder.encode(labInput, "UTF-8") }) {
                        Text("URL Enc", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                    GlassPill(onClick = { labOutput = try { URLDecoder.decode(labInput, "UTF-8") } catch (_: Exception) { "Invalid URL" } }) {
                        Text("URL Dec", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                    GlassPill(onClick = { labOutput = formatJson(labInput) }) {
                        Text("Format JSON", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                }
                if (labOutput.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = labOutput,
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.bodySmall,
                            color = accent.primary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onCopy("Output", labOutput) }) {
                            Icon(Icons.Rounded.ContentCopy, "Copy", tint = accent.primary)
                        }
                    }
                }
            }
        }

        // 5. Text Analyzer & Case Converter
        var textInput by remember { mutableStateOf("") }
        val words = remember(textInput) { textInput.trim().split(Regex("\\s+")).count { it.isNotBlank() } }
        val readSec = remember(words) { (words / 3.3).toInt().coerceAtLeast(if (words > 0) 1 else 0) }
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTitle("Text Analyzer & Case", Icons.Rounded.TextFields)
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    label = { Text("Paste any text…") },
                    maxLines = 4,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Words: $words · Chars: ${textInput.length} · Read: ~${readSec}s",
                    style = MaterialTheme.typography.labelMedium,
                    color = NeonEmerald
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { textInput = textInput.uppercase(Locale.getDefault()) },
                        colors = ButtonDefaults.buttonColors(containerColor = accent.primary, contentColor = ObsidianDeep),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("UPPER", style = MaterialTheme.typography.labelMedium) }
                    GlassPill(onClick = { textInput = textInput.lowercase(Locale.getDefault()) }) {
                        Text("lower", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                    GlassPill(onClick = {
                        textInput = textInput.split(" ").joinToString(" ") { w ->
                            w.lowercase().replaceFirstChar { it.uppercase() }
                        }
                    }) {
                        Text("Title", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                    GlassPill(onClick = { textInput = textInput.trim().lowercase().replace(Regex("\\s+"), "_") }) {
                        Text("snake_case", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolTitle(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(bottom = 2.dp)
    ) {
        Icon(icon, null, tint = LocalNeonAccent.current.primary, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
    }
}

private fun fmt(v: Double): String = String.format(Locale.US, "%.2f", v)

private fun hashOf(text: String, algo: String): String =
    MessageDigest.getInstance(algo).digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

private fun genPassword(length: Int, symbols: Boolean): String {
    val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789" +
        if (symbols) "!@#\$%^&*()-_=+?" else ""
    return (0 until length).map { chars[SECURE_RANDOM.nextInt(chars.length)] }.joinToString("")
}

private fun formatJson(raw: String): String = try {
    val t = raw.trim()
    when {
        t.startsWith("{") -> JSONObject(t).toString(2)
        t.startsWith("[") -> JSONArray(t).toString(2)
        else -> "Enter valid JSON starting with { or ["
    }
} catch (e: Exception) {
    "Invalid JSON: ${e.message}"
}

private fun evalMath(expression: String): String {
    return try {
        val cleaned = expression.replace(" ", "")
        var pos = -1
        var ch = 0

        fun nextChar() { ch = if (++pos < cleaned.length) cleaned[pos].code else -1 }
        fun eat(target: Int): Boolean {
            if (ch == target) { nextChar(); return true }
            return false
        }

        lateinit var parseExpr: () -> Double
        lateinit var parseTerm: () -> Double
        lateinit var parseFactor: () -> Double

        parseFactor = {
            when {
                eat('+'.code) -> parseFactor()
                eat('-'.code) -> -parseFactor()
                else -> {
                    var x: Double
                    val startPos = pos
                    if (eat('('.code)) {
                        x = parseExpr()
                        eat(')'.code)
                    } else if (ch in '0'.code..'9'.code || ch == '.'.code) {
                        while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
                        x = cleaned.substring(startPos, pos).toDouble()
                    } else {
                        throw IllegalArgumentException("Unexpected char")
                    }
                    if (eat('^'.code)) x = x.pow(parseFactor())
                    x
                }
            }
        }
        parseTerm = {
            var x = parseFactor()
            while (true) {
                x = when {
                    eat('*'.code) -> x * parseFactor()
                    eat('/'.code) -> x / parseFactor()
                    eat('%'.code) -> x % parseFactor()
                    else -> break
                }
            }
            x
        }
        parseExpr = {
            var x = parseTerm()
            while (true) {
                x = when {
                    eat('+'.code) -> x + parseTerm()
                    eat('-'.code) -> x - parseTerm()
                    else -> break
                }
            }
            x
        }

        nextChar()
        val value = parseExpr()
        if (value == value.toLong().toDouble()) value.toLong().toString()
        else String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
    } catch (_: Exception) {
        "Invalid expression"
    }
}
