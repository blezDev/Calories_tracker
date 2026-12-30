package com.blez.caloriestracker.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "pantry_item", indices = [Index(value = ["key"])])
data class PantryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String,
    val key: String,
    val quantity: String?,
    val expiresEpochDay: Long?,
    val addedEpochDay: Long,
)
