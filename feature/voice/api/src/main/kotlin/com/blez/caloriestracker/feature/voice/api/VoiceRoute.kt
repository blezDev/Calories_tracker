package com.blez.caloriestracker.feature.voice.api

import kotlinx.serialization.Serializable

/** "Talk to Buddy": listens, understands, confirms. [context] is a VoiceContext name (GENERAL, FOOD, COOK). */
@Serializable data class VoiceRoute(val context: String = "GENERAL", val meal: String? = null)
