package com.blez.caloriestracker.feature.themes.impl

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.blez.caloriestracker.core.designsystem.ThemeSpec
import com.blez.caloriestracker.core.designsystem.Themes
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.usecase.ObserveGame
import com.blez.caloriestracker.feature.themes.api.ThemeStudioRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal data class ThemeItem(val id: String, val spec: ThemeSpec, val user: ThemeJson?, val unlock: Unlock?, val open: Boolean)

internal data class ThemesState(val items: List<ThemeItem> = emptyList(), val activeId: String = "buddy", val level: Int = 1, val prestige: Int = 0)

@HiltViewModel
internal class ThemesViewModel @Inject constructor(
    private val registry: ThemeRegistry,
    private val users: UserRepository,
    game: ObserveGame,
) : ViewModel() {
    private val levels = game().map { it.level to it.prestige }
    val state: StateFlow<ThemesState> = combine(registry.user, users.settings, levels) { user, s, (lv, pr) ->
        val built = Themes.all.map { t -> val u = unlocks[t.id]; ThemeItem(t.id, t, null, u, u?.open(lv, pr) ?: true) }
        val mine = user.map { j -> ThemeItem("user:${j.id}", runCatching { j.toSpec() }.getOrDefault(Themes.Buddy), j, null, true) }
        ThemesState(built + mine, s.themeId, lv, pr)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemesState())

    val message = MutableStateFlow<String?>(null)

    fun apply(id: String) = viewModelScope.launch { users.updateSettings { it.copy(themeId = id) } }

    fun delete(item: ThemeItem) = viewModelScope.launch {
        val j = item.user ?: return@launch
        if (state.value.activeId == item.id) users.updateSettings { it.copy(themeId = "buddy") }
        registry.delete(j.id)
    }

    fun export(item: ThemeItem, uri: Uri) = viewModelScope.launch {
        val j = item.user ?: item.spec.toJson(item.id.removePrefix("user:"))
        message.value = runCatching { registry.export(j, uri) }.fold({ "Saved ${j.name}.gbtheme" }, { "Couldn't save: ${it.message}" })
    }

    val packs = MutableStateFlow<List<PackInfo>?>(null)
    val packsLoading = MutableStateFlow(false)

    fun loadPacks() = viewModelScope.launch {
        packsLoading.value = true
        registry.catalog().onSuccess { packs.value = it }.onFailure { message.value = "Couldn't load themes: ${it.message}"; packs.value = emptyList() }
        packsLoading.value = false
    }

    fun install(p: PackInfo) = viewModelScope.launch {
        message.value = registry.install(p).fold({ "Installed ${p.name}" }, { "Couldn't install: ${it.message}" })
    }

    fun import(uri: Uri) = viewModelScope.launch {
        message.value = registry.import(uri).fold({ "Imported ${it.name}" }, { "Couldn't import: ${it.message}" })
    }
}

/** Studio draft with undo/redo; the live preview renders [draft] directly. */
@HiltViewModel
internal class ThemeStudioViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val registry: ThemeRegistry,
    private val users: UserRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val baseId = saved.toRoute<ThemeStudioRoute>().baseId
    private val existing: ThemeJson? = registry.user.value.firstOrNull { "user:${it.id}" == baseId }
    private val initial: ThemeJson = existing
        ?: registry.resolve(baseId).let { it.toJson("t" + System.currentTimeMillis().toString(36), "My ${it.name}") }

    private val undo = ArrayDeque<ThemeJson>()
    private val redo = ArrayDeque<ThemeJson>()
    private val _draft = MutableStateFlow(initial)
    val draft: StateFlow<ThemeJson> = _draft.asStateFlow()
    val canUndo = MutableStateFlow(false)
    val canRedo = MutableStateFlow(false)
    val isEdit: Boolean get() = existing != null

    fun edit(transform: (ThemeJson) -> ThemeJson) {
        val next = transform(_draft.value)
        if (next == _draft.value) return
        undo.addLast(_draft.value); if (undo.size > 60) undo.removeFirst()
        redo.clear()
        _draft.value = next
        sync()
    }

    fun undo() { undo.removeLastOrNull()?.let { redo.addLast(_draft.value); _draft.value = it }; sync() }
    fun redo() { redo.removeLastOrNull()?.let { undo.addLast(_draft.value); _draft.value = it }; sync() }
    fun reset() = edit { initial }
    private fun sync() { canUndo.update { undo.isNotEmpty() }; canRedo.update { redo.isNotEmpty() } }

    fun save(apply: Boolean, done: () -> Unit) = viewModelScope.launch {
        val t = _draft.value.copy(name = _draft.value.name.ifBlank { "My theme" })
        registry.save(t)
        if (apply) users.updateSettings { it.copy(themeId = "user:${t.id}") }
        done()
    }

    /** Palette from a photo: the darkest tone as background, the most vivid as accent. */
    fun fromImage(uri: Uri) = viewModelScope.launch {
        val colors = withContext(Dispatchers.Default) { runCatching { extract(uri) }.getOrNull() } ?: return@launch
        edit { it.copy(background = colors.first.hex(), surface = colors.second.hex(), accent = colors.third.hex(), surfaceHigh = null, outline = null, onAccent = null, navBar = null, textMuted = null) }
    }

    private fun extract(uri: Uri): Triple<Color, Color, Color> {
        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 16 }
        val raw = context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) } ?: error("no image")
        val src = Bitmap.createScaledBitmap(raw, 48, 48, true)
        val px = IntArray(src.width * src.height).also { src.getPixels(it, 0, src.width, 0, 0, src.width, src.height) }
        val hsv = FloatArray(3)
        // Bucket by hue/sat/value so one dominant colour wins over noise.
        val buckets = HashMap<Int, MutableList<Int>>()
        px.forEach { c -> android.graphics.Color.colorToHSV(c, hsv); buckets.getOrPut((hsv[0] / 30).toInt() * 100 + (hsv[1] * 4).toInt() * 10 + (hsv[2] * 4).toInt()) { mutableListOf() }.add(c) }
        fun avg(l: List<Int>) = Color(
            l.map { android.graphics.Color.red(it) }.average().toFloat() / 255f,
            l.map { android.graphics.Color.green(it) }.average().toFloat() / 255f,
            l.map { android.graphics.Color.blue(it) }.average().toFloat() / 255f,
        )
        fun score(c: Int): Float { android.graphics.Color.colorToHSV(c, hsv); return hsv[1] * hsv[2] }
        val vivid = buckets.values.filter { it.size >= 3 }.maxByOrNull { b -> b.size * 0.2f + b.map(::score).average().toFloat() * 10 } ?: px.toList()
        val accent = avg(vivid)
        // Background: a very dark tint of the dominant hue keeps text readable.
        val bg = androidx.compose.ui.graphics.lerp(Color.Black, accent, 0.08f)
        val surface = androidx.compose.ui.graphics.lerp(Color.Black, accent, 0.14f)
        return Triple(bg, surface, accent)
    }
}
