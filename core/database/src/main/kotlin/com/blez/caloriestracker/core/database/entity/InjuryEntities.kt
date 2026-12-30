package com.blez.caloriestracker.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "injury")
data class InjuryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    /** BodyArea.key, e.g. "J:KNEE". */
    val area: String,
    val pain: Int,
    val startEpochDay: Long,
    val expectedDays: Int,
    val notes: String,
    val closedEpochDay: Long?,
)

@Entity(
    tableName = "injury_checkin",
    foreignKeys = [ForeignKey(InjuryEntity::class, ["id"], ["injuryId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["injuryId", "epochDay"], unique = true)],
)
data class InjuryCheckInEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val injuryId: Long,
    val epochDay: Long,
    val pain: Int,
)
