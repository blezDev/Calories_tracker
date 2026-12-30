package com.blez.caloriestracker.core.ui

/** 250 → "0.25", 2750 → "2.75", 2000 → "2". */
fun litres(ml: Int): String = "%.2f".format(ml / 1000.0).trimEnd('0').trimEnd('.')
