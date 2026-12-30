package com.blez.caloriestracker.feature.body.impl.timelapse

import androidx.core.content.FileProvider

/** Own subclass so its manifest entry doesn't clash with the updater's FileProvider. */
class BodyFileProvider : FileProvider()
