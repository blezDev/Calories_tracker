@file:Suppress("UnusedImport")
@file:OptIn(ExperimentalLayoutApi::class)

package com.blez.caloriestracker.feature.recipes.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.model.ImageHit
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.model.Recipe
import com.blez.caloriestracker.core.model.RecipeCategory
import com.blez.caloriestracker.core.model.RecipeDiet
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.ProgressBar
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.core.ui.Stepper

@Composable
internal fun RecipeListScreen(
    vm: RecipeListViewModel,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onWhatCanICook: () -> Unit,
    onPantry: () -> Unit,
    onMealPrep: () -> Unit,
) {
    val s by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(Gb.spec.background)) {
        TopBar("Recipes", onBack)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToolTile("What can I cook?", GbIcons.Search, Modifier.weight(1f), onWhatCanICook)
                    ToolTile("Pantry", GbIcons.Food, Modifier.weight(1f), onPantry)
                    ToolTile("Meal prep", GbIcons.Calendar, Modifier.weight(1f), onMealPrep)
                }
            }
            item {
                OutlinedTextField(
                    value = s.query, onValueChange = vm::query, singleLine = true,
                    placeholder = { Text("Search recipes or ingredients", maxLines = 1) },
                    leadingIcon = { Icon(GbIcons.Search, null) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecipeFilter.entries.forEach { f -> ChoiceChip(f.label, f in s.filters, { vm.toggle(f) }) }
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RecipeCategory.entries) { c -> ChoiceChip(c.label, s.category == c, { vm.category(c) }) }
                }
            }
            item {
                Text(
                    if (s.loading) "Loading..." else "${s.recipes.size} air-fryer recipes",
                    style = Gb.type.label, color = Gb.spec.textMuted,
                )
            }
            items(s.recipes, key = { it.id }) { r ->
                RecipeRow(r, s.photos[r.id], r.id in s.favourites, onClick = { onOpen(r.id) }, onFavourite = { vm.favourite(r.id) })
            }
            if (!s.loading && s.recipes.isEmpty()) {
                item { Text("Nothing bundled matches. Try removing a filter, or discover more online below.", style = Gb.type.body, color = Gb.spec.textMuted) }
            }
            item(key = "discover-head") {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Overline("Discover more online")
                    Text(
                        "Indian recipes from RecipeAPI, converted to an air-fryer method by rules and marked \"adapted\". Only kcal and protein are known.",
                        style = Gb.type.label, color = Gb.spec.textMuted,
                    )
                }
            }
            items(s.discover, key = { "d-" + it.id }) { r ->
                RecipeRow(r, null, r.id in s.favourites, onClick = { onOpen(r.id) }, onFavourite = { vm.favourite(r.id) }, note = "Adapted · ${r.airFryer.tempC} °C · ${r.airFryer.minutes} min")
            }
            item(key = "discover-more") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    s.discoverMsg?.let { Text(it, style = Gb.type.label, color = Gb.spec.warning) }
                    if (s.discoverHasMore) {
                        SecondaryButton(
                            when {
                                s.discoverLoading -> "Loading..."
                                s.discover.isEmpty() -> if (s.query.isBlank()) "Discover Indian recipes" else "Search online for \"${s.query.trim()}\""
                                else -> "Load more"
                            },
                            vm::discover, Modifier.fillMaxWidth(),
                        )
                    }
                    s.callsLeft?.let { Text("$it online searches left this month (results are saved)", style = Gb.type.label, color = Gb.spec.textMuted) }
                }
            }
        }
    }
}

@Composable
private fun ToolTile(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(Gb.spec.surface).clickable(role = Role.Button, onClick = onClick).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Gb.spec.accent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Gb.spec.accent, modifier = Modifier.size(22.dp))
        }
        Text(label, style = Gb.type.label, color = Gb.spec.text, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
internal fun RecipeRow(r: Recipe, photo: ImageHit?, favourite: Boolean, onClick: () -> Unit, onFavourite: (() -> Unit)? = null, note: String? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Gb.spec.cornerRadius)).background(Gb.spec.surface)
            .clickable(role = Role.Button, onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RecipeArt(r, photo, Modifier.size(72.dp))
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DietDot(r.diet)
                Text(r.name, style = Gb.type.bodyStrong, color = Gb.spec.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp))
            }
            Text("${r.kcal} kcal · ${r.proteinG} g protein · ${mins(r.totalMin)}", style = Gb.type.label, color = Gb.spec.textMuted)
            Text(note ?: "${r.airFryer.tempC} °C · ${r.airFryer.minutes} min in the air fryer", style = Gb.type.label, color = if (note != null) Gb.spec.accent else Gb.spec.textMuted, maxLines = 2)
        }
        if (onFavourite != null) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onFavourite)
                    .semantics { contentDescription = if (favourite) "Remove favourite" else "Add favourite" },
                contentAlignment = Alignment.Center,
            ) { Icon(if (favourite) GbIcons.FavouriteFilled else GbIcons.Favourite, null, tint = if (favourite) Gb.spec.danger else Gb.spec.textMuted, modifier = Modifier.size(22.dp)) }
        }
    }
}
