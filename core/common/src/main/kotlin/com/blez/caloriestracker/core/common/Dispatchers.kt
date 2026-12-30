package com.blez.caloriestracker.core.common

import javax.inject.Qualifier

enum class GbDispatcher { IO, DEFAULT }

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class Dispatcher(val value: GbDispatcher)

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class ApplicationScope
