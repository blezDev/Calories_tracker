package com.blez.caloriestracker.feature.workout.impl.music

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import javax.inject.Inject
import javax.inject.Singleton

sealed interface MusicState {
    /** Notification access not granted yet. */
    data object NeedsAccess : MusicState
    /** Access granted, but nothing is playing or paused. */
    data class Idle(val ytMusicInstalled: Boolean) : MusicState
    data class Playing(
        val title: String,
        val artist: String?,
        val art: Bitmap?,
        val isPlaying: Boolean,
        val appLabel: String,
        val isYtMusic: Boolean,
    ) : MusicState
}

/** Reads and controls the phone's active media session, preferring YouTube Music. Listens only while collected. */
@Singleton
class MusicController @Inject constructor(@ApplicationContext private val context: Context) {
    private val sessions = context.getSystemService(MediaSessionManager::class.java)
    private val listener = ComponentName(context, MusicListenerService::class.java)
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var current: MediaController? = null

    fun hasAccess(): Boolean = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

    fun ytMusicInstalled(): Boolean = context.packageManager.getLaunchIntentForPackage(YT_MUSIC) != null

    /** Emits the current state and every change. Call again after returning from Settings to recheck access. */
    fun observe(): Flow<MusicState> = callbackFlow {
        if (!hasAccess()) {
            trySend(MusicState.NeedsAccess)
            awaitClose { }
            return@callbackFlow
        }
        var watched: MediaController? = null
        val callback = object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) { trySend(stateOf(watched)) }
            override fun onMetadataChanged(metadata: MediaMetadata?) { trySend(stateOf(watched)) }
            override fun onSessionDestroyed() { watch(null) }
            fun watch(c: MediaController?) {
                watched?.unregisterCallback(this)
                watched = c
                current = c
                c?.registerCallback(this, main)
                trySend(stateOf(c))
            }
        }
        val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { list -> callback.watch(pick(list.orEmpty())) }
        try {
            sessions.addOnActiveSessionsChangedListener(sessionsChanged, listener, main)
            callback.watch(pick(sessions.getActiveSessions(listener)))
        } catch (_: SecurityException) {
            trySend(MusicState.NeedsAccess) // access was revoked between the check and the call
        }
        awaitClose {
            runCatching { sessions.removeOnActiveSessionsChangedListener(sessionsChanged) }
            watched?.unregisterCallback(callback)
            current = null
        }
    }.conflate()

    fun playPause() {
        val c = current ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
    }
    fun next() { current?.transportControls?.skipToNext() }
    fun previous() { current?.transportControls?.skipToPrevious() }

    fun openPlayer() {
        val pkg = current?.packageName ?: YT_MUSIC
        context.packageManager.getLaunchIntentForPackage(pkg)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?.let(context::startActivity)
    }

    /** Opens the screen where the user can grant notification access to this app. */
    fun accessSettingsIntent(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener.flattenToString())
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }

    /** YouTube Music if it has a session, else whatever is playing, else the most recent session. */
    private fun pick(list: List<MediaController>): MediaController? =
        list.firstOrNull { it.packageName == YT_MUSIC }
            ?: list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: list.firstOrNull()

    private fun stateOf(c: MediaController?): MusicState {
        val meta = c?.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
        if (c == null || title.isNullOrBlank()) return MusicState.Idle(ytMusicInstalled())
        val label = runCatching {
            context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(c.packageName, 0)).toString()
        }.getOrDefault("Music")
        return MusicState.Playing(
            title = title,
            artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            art = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART),
            isPlaying = c.playbackState?.state == PlaybackState.STATE_PLAYING,
            appLabel = label,
            isYtMusic = c.packageName == YT_MUSIC,
        )
    }

    companion object { const val YT_MUSIC = "com.google.android.apps.youtube.music" }
}
