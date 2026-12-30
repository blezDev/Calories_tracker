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
internal fun TopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onBack)
                .semantics { contentDescription = "Back" },
            contentAlignment = Alignment.Center,
        ) { Icon(GbIcons.Back, null, tint = Gb.spec.text) }
        Text(title, style = Gb.type.headline, color = Gb.spec.text, modifier = Modifier.weight(1f).padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

/** Colour per category so the illustrated fallback tiles are easy to tell apart. */
internal fun RecipeCategory.hue(): Color = when (this) {
    RecipeCategory.STARTER -> Color(0xFFE0803A)
    RecipeCategory.SNACK -> Color(0xFFD4A93C)
    RecipeCategory.MAIN -> Color(0xFFC85A4A)
    RecipeCategory.CURRY -> Color(0xFFB8463A)
    RecipeCategory.SIDE -> Color(0xFF6FA35A)
    RecipeCategory.BREAD -> Color(0xFFB98A55)
    RecipeCategory.BREAKFAST -> Color(0xFF5A9BC0)
    RecipeCategory.DESSERT -> Color(0xFFB0679A)
}

internal fun RecipeDiet.dot(): Color = when (this) {
    RecipeDiet.VEGAN, RecipeDiet.VEG -> Color(0xFF2E9E4F)
    RecipeDiet.EGG -> Color(0xFFE0A030)
    RecipeDiet.NONVEG -> Color(0xFFC0392B)
}

/** Photo when one is cached, otherwise an illustrated tile (category colour + initials). */
@Composable
internal fun RecipeArt(recipe: Recipe, photo: ImageHit?, modifier: Modifier = Modifier, big: Boolean = false) {
    val hue = recipe.category.hue()
    Box(
        modifier.clip(RoundedCornerShape(if (big) 0.dp else 14.dp))
            .background(Brush.linearGradient(listOf(hue, hue.copy(alpha = 0.55f)))),
        contentAlignment = Alignment.Center,
    ) {
        val initials = recipe.name.split(' ', '-').filter { it.firstOrNull()?.isLetter() == true }.take(2).joinToString("") { it.take(1).uppercase() }
        Text(initials, color = Color.White.copy(alpha = 0.9f), fontSize = if (big) 56.sp else 22.sp, style = Gb.type.title)
        if (photo != null) {
            AsyncImage(model = photo.url, contentDescription = recipe.name, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        }
    }
}

@Composable
internal fun DietDot(diet: RecipeDiet) {
    Box(Modifier.size(10.dp).clip(CircleShape).background(diet.dot()).semantics { contentDescription = diet.label })
}

internal fun mins(m: Int) = if (m < 60) "$m min" else "${m / 60} h ${m % 60} min"
internal fun clock(sec: Int) = "%d:%02d".format(sec / 60, sec % 60)
internal fun servingsLabel(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(v)
