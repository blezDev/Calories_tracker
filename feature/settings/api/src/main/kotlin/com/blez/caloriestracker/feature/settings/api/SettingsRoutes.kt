package com.blez.caloriestracker.feature.settings.api

import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute

/** On-device AI: device check, model picker, downloads. */
@Serializable
data object SmartSuggestionsRoute

/** Voice picker: engine, voice, speed and pitch. */
@Serializable
data object VoiceSettingsRoute
