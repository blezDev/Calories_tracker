package com.blez.caloriestracker.feature.themes.impl

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.designsystem.GymBuddyTheme
import com.blez.caloriestracker.core.designsystem.ThemeSpec
import com.blez.caloriestracker.core.ui.ProgressBar

@Composable
internal fun ThemesScreen(vm: ThemesViewModel, onBack: () -> Unit, onStudio: (String) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val msg by vm.message.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var exporting by remember { mutableStateOf<ThemeItem?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val item = exporting
        if (uri != null && item != null) vm.export(item, uri)
        exporting = null
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::import) }
    LaunchedEffect(msg) {
        msg?.let { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show(); vm.message.value = null }
    }

    LazyVerticalGrid(
        GridCells.Fixed(2),
        Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(2) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface).clickable(role = Role.Button, onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) { Icon(GbIcons.Back, "Back", tint = Gb.spec.text, modifier = Modifier.size(22.dp)) }
                Text("Themes", style = Gb.type.headline, color = Gb.spec.text, modifier = Modifier.weight(1f).padding(start = 12.dp))
            }
        }
        item(span = { GridItemSpan(2) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionPill(GbIcons.Palette, "Create theme", Modifier.weight(1f)) { onStudio(s.activeId) }
                ActionPill(GbIcons.Download, "Import .gbtheme", Modifier.weight(1f)) { importLauncher.launch(arrayOf("*/*")) }
            }
        }
        items(s.items, key = { it.id }) { item ->
            ThemeCard(
                item, active = item.id == s.activeId,
                onApply = { vm.apply(item.id) },
                onEdit = { onStudio(item.id) },
                onExport = { exporting = item; exportLauncher.launch("${item.spec.name.replace(' ', '-')}.gbtheme") },
                onDelete = { vm.delete(item) },
                onLocked = { vm.message.value = item.unlock?.let { u -> "${item.spec.name} unlocks at level ${u.level}. You're level ${s.level}: ${(u.level - s.level).coerceAtLeast(0)} to go." } ?: "Locked" },
            )
        }
        item(span = { GridItemSpan(2) }) {
            val packs by vm.packs.collectAsStateWithLifecycle()
            val loading by vm.packsLoading.collectAsStateWithLifecycle()
            val installed = s.items.mapNotNull { it.user?.name }.toSet()
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Gb.spec.surface).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Get more themes", style = Gb.type.bodyStrong, color = Gb.spec.text)
                when {
                    loading -> Text("Loading from GitHub…", style = Gb.type.label, color = Gb.spec.textMuted)
                    packs == null -> ActionPill(GbIcons.Download, "Browse theme packs", Modifier.fillMaxWidth()) { vm.loadPacks() }
                    packs!!.isEmpty() -> Text("No packs available right now.", style = Gb.type.label, color = Gb.spec.textMuted)
                    else -> packs!!.forEach { p ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background(parseHex(p.background) ?: Gb.spec.background), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(parseHex(p.accent) ?: Gb.spec.accent))
                            }
                            Text(p.name, style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
                            if (p.name in installed) Text("Installed", style = Gb.type.label, color = Gb.spec.textMuted)
                            else Text("Get", style = Gb.type.bodyStrong, color = Gb.spec.accent, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { vm.install(p) }.padding(8.dp))
                        }
                    }
                }
                Text("Packs are checked against their SHA-256 and contain colours only.", style = Gb.type.label, color = Gb.spec.textMuted)
            }
        }
        item(span = { GridItemSpan(2) }) {
            Text(
                "Themes are colours, fonts and shapes only: packs never contain code. Tap a theme to use it, long-press for more.",
                style = Gb.type.label, color = Gb.spec.textMuted,
            )
        }
    }
}

@Composable
private fun ActionPill(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface).clickable(role = Role.Button, onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = Gb.spec.accent, modifier = Modifier.size(20.dp))
        Text(label, style = Gb.type.bodyStrong, color = Gb.spec.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ThemeCard(item: ThemeItem, active: Boolean, onApply: () -> Unit, onEdit: () -> Unit, onExport: () -> Unit, onDelete: () -> Unit, onLocked: () -> Unit = {}) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .border(if (active) 3.dp else 1.dp, if (active) Gb.spec.accent else Gb.spec.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .combinedClickable(onClick = { if (item.open) onApply() else onLocked() }, onLongClick = { menu = true }),
        ) {
            // Each card renders in its own theme: a true preview, not a swatch.
            GymBuddyTheme(item.spec) { MiniPreview(item.spec) }
            Row(Modifier.fillMaxWidth().background(Gb.spec.surface).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.spec.name, style = Gb.type.bodyStrong, color = Gb.spec.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when { active -> "In use"; !item.open -> item.unlock?.label ?: "Locked"; item.user != null -> "Yours"; else -> "Built-in" },
                        style = Gb.type.label, color = if (active) Gb.spec.accent else Gb.spec.textMuted,
                    )
                }
                if (!item.open) Icon(GbIcons.Lock, "Locked", tint = Gb.spec.textMuted, modifier = Modifier.size(18.dp))
            }
        }
        DropdownMenu(menu, { menu = false }) {
            if (item.open) DropdownMenuItem({ Text("Use this theme") }, { menu = false; onApply() })
            if (item.open) DropdownMenuItem({ Text(if (item.user != null) "Edit in studio" else "Duplicate & edit") }, { menu = false; onEdit() })
            DropdownMenuItem({ Text("Export .gbtheme") }, { menu = false; onExport() })
            if (item.user != null) DropdownMenuItem({ Text("Delete") }, { menu = false; onDelete() })
        }
    }
}

/** A tiny Home: header, kcal bar, a button and the nav bar, all in [spec]. */
@Composable
internal fun MiniPreview(spec: ThemeSpec, modifier: Modifier = Modifier, height: Int = 120) {
    Column(modifier.fillMaxWidth().height(height.dp).background(spec.background).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(18.dp).clip(CircleShape).background(spec.accent))
            Spacer(Modifier.width(6.dp))
            Text("1,240", style = Gb.type.number, color = spec.text)
            Text(" kcal", style = Gb.type.label, color = spec.textMuted)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(spec.cornerRadius / 2)).background(spec.surface).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ProgressBar(0.62f, spec.accent)
            ProgressBar(0.4f, spec.water)
            ProgressBar(0.8f, spec.warning)
        }
        Box(Modifier.clip(RoundedCornerShape(spec.cornerRadius / 2)).background(spec.accent).padding(horizontal = 10.dp, vertical = 3.dp)) {
            Text("Start", style = Gb.type.label, color = spec.onAccent)
        }
    }
}
