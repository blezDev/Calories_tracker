package com.blez.caloriestracker.feature.themes.impl

import android.content.Context
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.blez.caloriestracker.core.common.ApplicationScope
import com.blez.caloriestracker.core.designsystem.HudStyle
import com.blez.caloriestracker.core.designsystem.ThemeSource
import com.blez.caloriestracker.core.designsystem.ThemeSpec
import com.blez.caloriestracker.core.designsystem.Themes
import com.blez.caloriestracker.core.domain.repository.UserRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A theme as data (schema-versioned JSON). Only a few colours are required; the rest are derived,
 * so a hand-written or studio theme always has a complete, readable palette.
 */
@Serializable
data class ThemeJson(
    val schema: Int = 1,
    val id: String,
    val name: String,
    val background: String,
    val surface: String,
    val accent: String,
    val warning: String,
    val text: String,
    val surfaceHigh: String? = null,
    val outline: String? = null,
    val onAccent: String? = null,
    val danger: String? = null,
    val water: String? = null,
    val textMuted: String? = null,
    val navBar: String? = null,
    val bodyFont: String = "inter",
    val displayFont: String = "grotesk",
    val radius: Int = 18,
    val hud: String = "RING",
)

internal fun Color.hex(): String = "#%06X".format(toArgb() and 0xFFFFFF)
internal fun parseHex(s: String?): Color? = s?.trim()?.removePrefix("#")?.takeIf { it.length == 6 && it.all { c -> c.isLetterOrDigit() } }
    ?.toLongOrNull(16)?.let { Color(0xFF000000 or it) }

/** WCAG contrast ratio between two colours (1–21). */
internal fun contrast(a: Color, b: Color): Double {
    val l1 = a.luminance() + 0.05; val l2 = b.luminance() + 0.05
    return (maxOf(l1, l2) / minOf(l1, l2)).toDouble()
}

internal fun ThemeJson.toSpec(): ThemeSpec {
    val bg = parseHex(background) ?: Themes.Buddy.background
    val sf = parseHex(surface) ?: Themes.Buddy.surface
    val ac = parseHex(accent) ?: Themes.Buddy.accent
    val tx = parseHex(text) ?: Themes.Buddy.text
    val onAc = parseHex(onAccent) ?: if (contrast(ac, Color.Black) >= contrast(ac, Color.White)) lerp(bg, Color.Black, 0.3f) else Color.White
    return ThemeSpec(
        id = "user:$id", name = name.take(40),
        background = bg, surface = sf,
        surfaceHigh = parseHex(surfaceHigh) ?: lerp(sf, tx, 0.06f),
        outline = parseHex(outline) ?: lerp(sf, tx, 0.25f),
        accent = ac, onAccent = onAc,
        warning = parseHex(warning) ?: Themes.Buddy.warning,
        danger = parseHex(danger) ?: Themes.Buddy.danger,
        water = parseHex(water) ?: Themes.Buddy.water,
        text = tx, textMuted = parseHex(textMuted) ?: lerp(tx, bg, 0.4f),
        navBar = parseHex(navBar) ?: lerp(bg, Color.Black, 0.25f),
        bodyFont = Themes.fonts[bodyFont] ?: Themes.Buddy.bodyFont,
        displayFont = Themes.fonts[displayFont] ?: Themes.Buddy.displayFont,
        cornerRadius = radius.coerceIn(0, 28).dp,
        hud = runCatching { HudStyle.valueOf(hud) }.getOrDefault(HudStyle.RING),
    )
}

internal fun ThemeSpec.toJson(newId: String, newName: String = name) = ThemeJson(
    id = newId, name = newName,
    background = background.hex(), surface = surface.hex(), accent = accent.hex(), warning = warning.hex(), text = text.hex(),
    surfaceHigh = surfaceHigh.hex(), outline = outline.hex(), onAccent = onAccent.hex(), danger = danger.hex(), water = water.hex(),
    textMuted = textMuted.hex(), navBar = navBar.hex(),
    bodyFont = Themes.fontKey(bodyFont), displayFont = Themes.fontKey(displayFont), radius = cornerRadius.value.toInt(), hud = hud.name,
)

@Serializable
data class PackInfo(val id: String, val name: String, val file: String, val sha256: String, val size: Int, val accent: String = "#C6F432", val background: String = "#121412")

@Serializable
internal data class PackIndex(val schema: Int = 1, val themes: List<PackInfo> = emptyList())

/** How built-ins unlock: by level, or a Prestige star for the exclusive variant. */
data class Unlock(val level: Int = 1, val prestige: Int = 0) {
    fun open(lv: Int, pr: Int) = pr >= prestige && (lv >= level || pr > 0)
    val label get() = if (prestige > 0) "Prestige ${prestige} exclusive" else "Unlocks at level $level"
}

/** The original 8 themes are free; these unlock as you level up. */
internal val unlocks = mapOf(
    "ocean" to Unlock(level = 3), "sakura" to Unlock(level = 5), "forest" to Unlock(level = 8),
    "sunset" to Unlock(level = 12), "arctic" to Unlock(level = 15), "volcano" to Unlock(level = 20),
    "royal" to Unlock(level = 25), "desert" to Unlock(level = 30), "aurora" to Unlock(level = 40),
    "titan" to Unlock(level = 50),
)

/** Built-in themes, plus user-made/imported ones in filesDir/themes. A broken theme falls back to Buddy. */
@Singleton
class ThemeRegistry @Inject constructor(
    @ApplicationContext private val context: Context,
    users: UserRepository,
    @ApplicationScope scope: CoroutineScope,
) : ThemeSource {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
    private val dir get() = File(context.filesDir, "themes").apply { mkdirs() }
    private val _user = MutableStateFlow<List<ThemeJson>>(emptyList())
    val user: StateFlow<List<ThemeJson>> = _user

    init { scope.launch(Dispatchers.IO) { reload() } }

    override val current: StateFlow<ThemeSpec> = combine(users.settings, _user) { s, list -> resolve(s.themeId, list) }
        .stateIn(scope, SharingStarted.Eagerly, Themes.Buddy)

    fun resolve(id: String, list: List<ThemeJson> = _user.value): ThemeSpec =
        if (id.startsWith("user:")) list.firstOrNull { "user:${it.id}" == id }?.let { runCatching { it.toSpec() }.getOrNull() } ?: Themes.Buddy
        else Themes.byId(id)

    private fun reload() {
        _user.value = dir.listFiles { f -> f.extension == "json" }.orEmpty().sortedBy { it.lastModified() }
            .mapNotNull { f -> runCatching { json.decodeFromString(ThemeJson.serializer(), f.readText()) }.getOrNull() }
    }

    suspend fun save(t: ThemeJson) = withContext(Dispatchers.IO) {
        File(dir, "${t.id}.json").writeText(json.encodeToString(ThemeJson.serializer(), t)); reload()
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) { File(dir, "$id.json").delete(); reload() }

    /** A .gbtheme is a zip with theme.json (data only, never code). */
    suspend fun export(t: ThemeJson, out: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(out)?.use { os ->
            ZipOutputStream(os).use { z ->
                z.putNextEntry(ZipEntry("theme.json"))
                z.write(json.encodeToString(ThemeJson.serializer(), t).toByteArray())
                z.closeEntry()
            }
        } ?: error("Couldn't write the file")
    }

    /** Imports a .gbtheme (or bare theme .json): size-capped, path-checked, schema-checked. */
    suspend fun import(uri: Uri): Result<ThemeJson> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readNBytesCapped(MAX_PACK) } ?: error("Couldn't open the file")
            val text = if (bytes.size > 1 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
                var found: String? = null
                ZipInputStream(bytes.inputStream()).use { z ->
                    var e = z.nextEntry
                    var total = 0L
                    while (e != null) {
                        val name = e.name
                        // Zip-slip and junk guard: flat names only, JSON only.
                        require(!name.contains("..") && !name.startsWith("/") && !name.contains('\\')) { "Unsafe file in pack" }
                        if (name == "theme.json") {
                            val b = z.readNBytesCapped(256 * 1024); total += b.size
                            found = b.decodeToString()
                        }
                        require(total <= MAX_PACK) { "Pack is too big" }
                        e = z.nextEntry
                    }
                }
                found ?: error("No theme.json in this pack")
            } else bytes.decodeToString()
            val t = json.decodeFromString(ThemeJson.serializer(), text)
            require(t.schema in 1..1) { "This theme needs a newer Gym Buddy" }
            require(parseHex(t.background) != null && parseHex(t.accent) != null && parseHex(t.text) != null) { "Theme colours are invalid" }
            // New id so an import never overwrites one of yours.
            val fresh = t.copy(id = "imp" + System.currentTimeMillis().toString(36), name = t.name.ifBlank { "Imported" }.take(40))
            save(fresh)
            fresh
        }
    }

    /** Theme packs published in the GitHub repo's themes/ folder. */
    suspend fun catalog(): Result<List<PackInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val text = fetch("$PACKS/index.json", 256 * 1024).decodeToString()
            json.decodeFromString(PackIndex.serializer(), text).themes
        }
    }

    /** Downloads a pack, checks size and SHA-256 against the catalogue, then imports it like a file. */
    suspend fun install(p: PackInfo): Result<ThemeJson> = withContext(Dispatchers.IO) {
        runCatching {
            require(p.size in 1..MAX_PACK) { "Pack is too big" }
            require(!p.file.contains('/') && !p.file.contains("..")) { "Bad pack name" }
            val bytes = fetch("$PACKS/${p.file}", MAX_PACK)
            val sha = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            require(sha.equals(p.sha256, ignoreCase = true)) { "Download didn't match its checksum" }
            val tmp = File(context.cacheDir, "pack-${p.id}.gbtheme").apply { writeBytes(bytes) }
            try { import(Uri.fromFile(tmp)).getOrThrow().also { t -> save(t.copy(name = p.name)) } } finally { tmp.delete() }
        }
    }

    private fun fetch(url: String, max: Int): ByteArray {
        val c = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 15_000; setRequestProperty("User-Agent", "GymBuddy-Android")
        }
        try {
            require(c.responseCode == 200) { "Server said ${c.responseCode}" }
            return c.inputStream.use { it.readNBytesCapped(max) }
        } finally { c.disconnect() }
    }

    private companion object {
        const val MAX_PACK = 10 * 1024 * 1024
        const val PACKS = "https://raw.githubusercontent.com/blezDev/Calories_tracker/master/themes"
    }
}

private fun java.io.InputStream.readNBytesCapped(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(16 * 1024)
    var total = 0
    while (true) {
        val n = read(buf); if (n < 0) break
        total += n; require(total <= max) { "File is too big" }
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}
