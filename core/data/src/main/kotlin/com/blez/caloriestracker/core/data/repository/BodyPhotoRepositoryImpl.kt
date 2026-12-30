package com.blez.caloriestracker.core.data.repository

import android.content.Context
import com.blez.caloriestracker.core.common.Dispatcher
import com.blez.caloriestracker.core.common.GbDispatcher
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.database.dao.BodyPhotoDao
import com.blez.caloriestracker.core.database.entity.BodyPhotoEntity
import com.blez.caloriestracker.core.domain.repository.BodyPhotoRepository
import com.blez.caloriestracker.core.domain.repository.WeightRepository
import com.blez.caloriestracker.core.model.BodyPhoto
import com.blez.caloriestracker.core.model.EyePair
import com.blez.caloriestracker.core.model.PhotoSeries
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import javax.inject.Inject

/** Photos go to filesDir/body_photos: private to the app, not scanned by the gallery, removed on uninstall. */
internal class BodyPhotoRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: BodyPhotoDao,
    private val weights: WeightRepository,
    private val time: TimeProvider,
    @Dispatcher(GbDispatcher.IO) private val io: CoroutineDispatcher,
) : BodyPhotoRepository {
    private val dir get() = File(context.filesDir, "body_photos").apply { mkdirs() }

    override fun photos(series: PhotoSeries): Flow<List<BodyPhoto>> = dao.observe(series.name).map { list -> list.map { it.toModel() } }

    override val counts: Flow<Map<PhotoSeries, Int>> = dao.observeCounts().map { rows ->
        rows.mapNotNull { r -> runCatching { PhotoSeries.valueOf(r.series) }.getOrNull()?.let { it to r.count } }.toMap()
    }

    override suspend fun latest(series: PhotoSeries) = dao.latest(series.name)?.toModel()
    override suspend fun byId(id: Long) = dao.byId(id)?.toModel()
    override suspend fun oldestFirst(series: PhotoSeries) = dao.allOldestFirst(series.name).map { it.toModel() }

    override suspend fun save(series: PhotoSeries, jpeg: ByteArray, width: Int, height: Int, eyes: EyePair?): BodyPhoto = withContext(io) {
        val now = time.nowMs()
        val name = "${series.name.lowercase()}_$now.jpg"
        File(dir, name).writeBytes(jpeg)
        val today = time.today()
        // Tag with the most recent weigh-in from the last 3 days, if any.
        val weight = weights.weighIns.first().filter { !it.date.isAfter(today) && it.date >= today.minusDays(3) }
            .maxByOrNull { it.date }?.weightKg
        val entity = BodyPhotoEntity(
            series = series.name, takenAtMs = now, epochDay = today.toEpochDay(), fileName = name,
            width = width, height = height, weightKg = weight,
            leftEyeX = eyes?.leftX, leftEyeY = eyes?.leftY, rightEyeX = eyes?.rightX, rightEyeY = eyes?.rightY,
        )
        entity.copy(id = dao.insert(entity)).toModel()
    }

    override suspend fun delete(photo: BodyPhoto) = withContext(io) {
        dao.delete(photo.id)
        File(photo.path).delete()
        Unit
    }

    private fun BodyPhotoEntity.toModel() = BodyPhoto(
        id = id,
        series = runCatching { PhotoSeries.valueOf(series) }.getOrDefault(PhotoSeries.FRONT),
        takenAtMs = takenAtMs,
        date = LocalDate.ofEpochDay(epochDay),
        path = File(dir, fileName).absolutePath,
        width = width,
        height = height,
        weightKg = weightKg,
        eyes = run {
            val lx = leftEyeX; val ly = leftEyeY; val rx = rightEyeX; val ry = rightEyeY
            if (lx != null && ly != null && rx != null && ry != null) EyePair(lx, ly, rx, ry) else null
        },
    )
}
