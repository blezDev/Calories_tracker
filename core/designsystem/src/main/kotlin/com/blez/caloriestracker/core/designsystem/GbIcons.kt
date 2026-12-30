package com.blez.caloriestracker.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Original line icons (24dp grid, 2px stroke) matching the design artboards. */
object GbIcons {
    private fun icon(name: String, vararg paths: String, filled: Boolean = false): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { d ->
                addPath(
                    pathData = addPathNodes(d),
                    fill = if (filled) SolidColor(Color.Black) else null,
                    stroke = if (filled) null else SolidColor(Color.Black),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    val Home = icon("home", "M3 11l9-7 9 7", "M5 10v10h14V10", "M10 20v-6h4v6")
    val Food = icon("food", "M3 11h18", "M4 11a8 8 0 0 0 16 0", "M9 7c0-2 2-2 2-4", "M13 7c0-2 2-2 2-4")
    val Water = icon("water", "M12 3c4 5 6 8 6 11a6 6 0 0 1-12 0c0-3 2-6 6-11z")
    val Settings = icon(
        "settings",
        "M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6z",
        "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z",
    )
    val Plus = icon("plus", "M12 5v14", "M5 12h14")
    val Minus = icon("minus", "M5 12h14")
    val Back = icon("back", "M15 18l-6-6 6-6")
    val Close = icon("close", "M6 6l12 12", "M18 6L6 18")
    val Search = icon("search", "M11 18a7 7 0 1 0 0-14 7 7 0 0 0 0 14z", "M20 20l-4-4")
    val Flame = icon("flame", "M12 3c1 4 5 5 5 10a5 5 0 0 1-10 0c0-2 1-3 2-4 0 2 1 3 2 3 0-3-1-5 1-9z")
    val Bell = icon("bell", "M6 16V11a6 6 0 0 1 12 0v5l2 2H4z", "M10 20a2 2 0 0 0 4 0")
    val Update = icon("update", "M12 4v11", "M7 10l5 5 5-5", "M5 20h14")
    val Thali = icon("thali", "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18z", "M9 10a2 2 0 1 0 0-4 2 2 0 0 0 0 4z", "M15.5 12a2 2 0 1 0 0-4 2 2 0 0 0 0 4z")
    val Check = icon("check", "M5 12l5 5 9-10")
    val Trash = icon("trash", "M4 7h16", "M9 7V4h6v3", "M6 7l1 13h10l1-13")
    val Undo = icon("undo", "M9 14L4 9l5-5", "M4 9h10a6 6 0 0 1 0 12h-3")

    val Play = icon("play", "M8 5v14l11-7z", filled = true)
    val Pause = icon("pause", "M7 5h3v14H7z", "M14 5h3v14h-3z", filled = true)
    val SkipNext = icon("skip_next", "M6 6v12l8.5-6z", "M16 6h2v12h-2z", filled = true)
    val SkipPrevious = icon("skip_previous", "M18 6v12l-8.5-6z", "M6 6h2v12H6z", filled = true)
    val Music = icon("music", "M9 18V5l11-2v13", "M6 21a3 3 0 1 0 0-6 3 3 0 0 0 0 6z", "M17 19a3 3 0 1 0 0-6 3 3 0 0 0 0 6z")
    val Camera = icon("camera", "M4 8h3l2-3h6l2 3h3v11H4z", "M12 16a3 3 0 1 0 0-6 3 3 0 0 0 0 6z")
    val Calendar = icon("calendar", "M4 6h16v14H4z", "M4 10h16", "M8 3v4", "M16 3v4")
    val Heart = icon("heart", "M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.5-7 10-7 10z", "M3 12h4l2-3 3 6 2-3h7")
    /** Plain heart for favourites (Heart has a pulse line and means health). */
    val Favourite = icon("favourite", "M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.5-7 10-7 10z")
    val FavouriteFilled = icon("favourite_filled", "M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.5-7 10-7 10z", filled = true)
    val Sparkle = icon("sparkle", "M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z", "M19 16l.7 2 2 .7-2 .7-.7 2-.7-2-2-.7 2-.7z")
    val Timer = icon("timer", "M12 21a8 8 0 1 0 0-16 8 8 0 0 0 0 16z", "M12 9v4l2.5 2", "M9 2h6")
    val Share = icon("share", "M18 8a3 3 0 1 0-3-3", "M6 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6z", "M18 22a3 3 0 1 0 0-6 3 3 0 0 0 0 6z", "M8.6 13.5l6.8 4", "M15.4 6.5l-6.8 4", "M15 5a3 3 0 0 0 3 3")
    val Star = icon("star", "M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1-4.4-4.3 6.1-.9z")
    val Palette = icon("palette", "M12 3a9 9 0 0 0 0 18c1 0 1.5-.7 1.5-1.5 0-.4-.2-.8-.4-1.1-.3-.3-.4-.7-.4-1.1 0-.8.7-1.5 1.5-1.5H16a5 5 0 0 0 5-5c0-4.3-4-7.8-9-7.8z", "M7.5 11.5h.01", "M10 7.5h.01", "M15 7.5h.01")
    val Download = icon("download", "M12 4v11", "M7 10l5 5 5-5", "M5 20h14")
    val Upload = icon("upload", "M12 15V4", "M7 9l5-5 5 5", "M5 20h14")
    val Lock = icon("lock", "M6 11h12v9H6z", "M8 11V8a4 4 0 0 1 8 0v3")
    val Grid = icon("grid", "M4 4h6v6H4z", "M14 4h6v6h-6z", "M4 14h6v6H4z", "M14 14h6v6h-6z")
    val User = icon("user", "M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8z", "M4 21a8 8 0 0 1 16 0")
    val Trophy = icon("trophy", "M8 4h8v5a4 4 0 0 1-8 0z", "M8 6H5a3 3 0 0 0 3 4", "M16 6h3a3 3 0 0 1-3 4", "M12 13v4", "M8 20h8")
    val Dumbbell = icon("dumbbell", "M3 10v4", "M6 7v10", "M18 7v10", "M21 10v4", "M6 12h12")
    val Clock = icon("clock", "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18z", "M12 7v5l3 2")
    val Chat = icon("chat", "M4 5h16v11H9l-5 4z", "M8 9.5h8", "M8 12.5h5")
    val Mic = icon("mic", "M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3z", "M5.5 11a6.5 6.5 0 0 0 13 0", "M12 17.5V21")
    val Send = icon("send", "M4 12l16-8-6 16-2.5-6.5z", "M11.5 13.5L20 4")
    val Speaker = icon("speaker", "M4 9.5h3.5L12 5.5v13l-4.5-4H4z", "M15.5 9a4 4 0 0 1 0 6", "M18 6.5a7.5 7.5 0 0 1 0 11")
    val SpeakerOff = icon("speaker_off", "M4 9.5h3.5L12 5.5v13l-4.5-4H4z", "M16 9.5l5 5", "M21 9.5l-5 5")
    val Stop = icon("stop", "M7 7h10v10H7z")
    val Headset = icon("headset", "M4 15v-3a8 8 0 0 1 16 0v3", "M4 14h3v6H5a1 1 0 0 1-1-1z", "M20 14h-3v6h2a1 1 0 0 0 1-1z")
    val Swap = icon("swap", "M4 8h14", "M15 5l3 3-3 3", "M20 16H6", "M9 13l-3 3 3 3")
}
