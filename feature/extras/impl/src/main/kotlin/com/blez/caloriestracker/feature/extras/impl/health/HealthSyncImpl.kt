package com.blez.caloriestracker.feature.extras.impl.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Volume
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.repository.HealthSync
import com.blez.caloriestracker.core.domain.repository.MealRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WaterRepository
import com.blez.caloriestracker.core.domain.repository.WeightRepository
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.model.HealthSnapshot
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.model.WeighIn
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt
import kotlin.reflect.KClass

@Singleton
internal class HealthSyncImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val users: UserRepository,
    private val meals: MealRepository,
    private val water: WaterRepository,
    private val workouts: WorkoutRepository,
    private val weights: WeightRepository,
    private val time: TimeProvider,
) : HealthSync {
    private val state = MutableStateFlow(HealthSnapshot())
    override val snapshot: Flow<HealthSnapshot> = state
    private val lock = Mutex()

    private val reads = listOf(StepsRecord::class, ActiveCaloriesBurnedRecord::class, SleepSessionRecord::class, WeightRecord::class, HeartRateRecord::class, ExerciseSessionRecord::class)
    private val writes = listOf(ExerciseSessionRecord::class, NutritionRecord::class, HydrationRecord::class)

    override val permissions: Set<String> =
        reads.map { HealthPermission.getReadPermission(it) }.toSet() + writes.map { HealthPermission.getWritePermission(it) }

    override fun available(): Boolean = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    private fun client(): HealthConnectClient? = if (available()) runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull() else null

    override suspend fun granted(): Set<String> = client()?.let { runCatching { it.permissionController.getGrantedPermissions() }.getOrNull() } ?: emptySet()

    override suspend fun sync(): String? = lock.withLock {
        if (!users.settings.first().healthConnect) return@withLock null
        val c = client() ?: return@withLock "Health Connect isn't available on this phone."
        val ok = granted()
        if (ok.isEmpty()) return@withLock "No Health Connect permissions yet."
        fun canRead(k: KClass<out Record>) = HealthPermission.getReadPermission(k) in ok
        fun canWrite(k: KClass<out Record>) = HealthPermission.getWritePermission(k) in ok
        runCatching {
            val zone = time.zone()
            val today = time.today()
            val dayStart = today.atStartOfDay(zone).toInstant()
            val now = Instant.ofEpochMilli(time.nowMs())

            // Reads (today)
            val metrics = buildSet {
                if (canRead(StepsRecord::class)) add(StepsRecord.COUNT_TOTAL)
                if (canRead(ActiveCaloriesBurnedRecord::class)) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
                if (canRead(HeartRateRecord::class)) add(HeartRateRecord.BPM_AVG)
            }
            val agg = if (metrics.isNotEmpty()) c.aggregate(AggregateRequest(metrics, TimeRangeFilter.between(dayStart, now))) else null
            val sleep = if (canRead(SleepSessionRecord::class)) {
                val recs = c.readRecords(ReadRecordsRequest(SleepSessionRecord::class, TimeRangeFilter.between(now.minusSeconds(20 * 3600), now))).records
                recs.sumOf { java.time.Duration.between(it.startTime, it.endTime).toMinutes() }.takeIf { it > 0 }?.let { it / 60.0 }
            } else null
            val weight = if (canRead(WeightRecord::class)) {
                c.readRecords(ReadRecordsRequest(WeightRecord::class, TimeRangeFilter.between(now.minusSeconds(30L * 86400), now), ascendingOrder = false, pageSize = 1)).records.firstOrNull()
            } else null
            val others = if (canRead(ExerciseSessionRecord::class)) {
                c.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, TimeRangeFilter.between(dayStart, now))).records.count { it.metadata.dataOrigin.packageName != context.packageName }
            } else null

            // A weigh-in from a smart scale or another app fills a missing day in the weight trend.
            if (weight != null && weight.metadata.dataOrigin.packageName != context.packageName) {
                val date = weight.time.atZone(zone).toLocalDate()
                if (weights.weighIns.first().none { it.date == date }) weights.log(WeighIn(date, (weight.weight.inKilograms * 10).roundToInt() / 10.0))
            }

            // Writes (last 7 days). Each record has a stable client id, so re-syncing updates instead of duplicating.
            val from = today.minusDays(6)
            if (canWrite(NutritionRecord::class)) {
                val recs = (0..6L).flatMap { meals.entriesFor(from.plusDays(it)).first() }.map { e ->
                    val start = Instant.ofEpochMilli(e.loggedAtEpochMs)
                    NutritionRecord(
                        startTime = start, startZoneOffset = offset(start), endTime = start.plusSeconds(60), endZoneOffset = offset(start),
                        metadata = Metadata.manualEntry(clientRecordId = "gb-meal-${e.id}", clientRecordVersion = 1),
                        name = e.foodName,
                        energy = Energy.kilocalories(e.kcal), protein = Mass.grams(e.proteinG),
                        totalCarbohydrate = Mass.grams(e.carbsG), totalFat = Mass.grams(e.fatG),
                        mealType = when (e.mealType) {
                            MealType.BREAKFAST -> androidx.health.connect.client.records.MealType.MEAL_TYPE_BREAKFAST
                            MealType.LUNCH -> androidx.health.connect.client.records.MealType.MEAL_TYPE_LUNCH
                            MealType.DINNER -> androidx.health.connect.client.records.MealType.MEAL_TYPE_DINNER
                            MealType.SNACK -> androidx.health.connect.client.records.MealType.MEAL_TYPE_SNACK
                        },
                    )
                }
                recs.chunked(100).forEach { c.insertRecords(it) }
            }
            if (canWrite(HydrationRecord::class)) {
                val recs = water.dayTotals(from, today).first().filterValues { it > 0 }.map { (date, ml) ->
                    val start = date.atStartOfDay(zone).toInstant()
                    val end = minOf(date.plusDays(1).atStartOfDay(zone).toInstant(), now).coerceAtLeast(start.plusSeconds(60))
                    HydrationRecord(
                        startTime = start, startZoneOffset = offset(start), endTime = end, endZoneOffset = offset(end),
                        volume = Volume.milliliters(ml.toDouble()),
                        // The day's total grows: the version follows it so Health Connect keeps the latest.
                        metadata = Metadata.manualEntry(clientRecordId = "gb-water-$date", clientRecordVersion = ml.toLong()),
                    )
                }
                if (recs.isNotEmpty()) c.insertRecords(recs)
            }
            if (canWrite(ExerciseSessionRecord::class)) {
                val fromMs = from.atStartOfDay(zone).toInstant().toEpochMilli()
                val recs = workouts.history.first().filter { it.endedAtMs != null && it.startedAtMs >= fromMs && it.endedAtMs!! > it.startedAtMs }.map { w ->
                    val start = Instant.ofEpochMilli(w.startedAtMs)
                    val end = Instant.ofEpochMilli(w.endedAtMs!!)
                    ExerciseSessionRecord(
                        startTime = start, startZoneOffset = offset(start), endTime = end, endZoneOffset = offset(end),
                        metadata = Metadata.manualEntry(clientRecordId = "gb-workout-${w.id}", clientRecordVersion = 1),
                        exerciseType = exerciseType(w.name), title = w.name,
                    )
                }
                if (recs.isNotEmpty()) c.insertRecords(recs)
            }

            state.value = HealthSnapshot(
                steps = agg?.get(StepsRecord.COUNT_TOTAL),
                activeKcal = agg?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories?.roundToInt(),
                sleepHours = sleep,
                weightKg = weight?.weight?.inKilograms,
                avgHeartRate = agg?.get(HeartRateRecord.BPM_AVG)?.toInt(),
                otherWorkouts = others,
                lastSyncMs = time.nowMs(),
            )
        }.exceptionOrNull()?.let { "Sync failed: ${it.message ?: it::class.simpleName}" }
    }

    private fun offset(i: Instant): ZoneOffset = time.zone().rules.getOffset(i)

    private fun exerciseType(name: String): Int {
        val n = name.lowercase()
        return when {
            "run" in n || "jog" in n -> ExerciseSessionRecord.EXERCISE_TYPE_RUNNING
            "walk" in n -> ExerciseSessionRecord.EXERCISE_TYPE_WALKING
            "cycl" in n || "bike" in n -> ExerciseSessionRecord.EXERCISE_TYPE_BIKING
            "row" in n -> ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE
            "stair" in n -> ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING
            "hiit" in n || "tabata" in n -> ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING
            "mobility" in n || "stretch" in n -> ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING
            "skip" in n -> ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
            else -> ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class HealthModule {
    @Binds abstract fun sync(impl: HealthSyncImpl): HealthSync
}
