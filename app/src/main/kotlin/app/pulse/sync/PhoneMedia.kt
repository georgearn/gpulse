package app.pulse.sync

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.util.Log
import android.view.KeyEvent
import app.pulse.core.model.MediaBridge
import app.pulse.core.model.MediaState

/**
 * Reads what the phone is playing for the watch's music controls and carries out the watch's commands, the way the
 * original app's media controller callback and command runner do. It uses the phone's active media session, which
 * Android only shows to an app with notification access (the app's notification listener has it).
 */
internal class PhoneMedia(private val context: Context) {
    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val listener = ComponentName(context, PulseNotificationListener::class.java)
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var controllers: List<MediaController> = emptyList()
    private var watched: MediaController? = null

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onAudioInfoChanged(info: MediaController.PlaybackInfo) = publish()
        override fun onSessionDestroyed() = refresh()
    }

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        controllers = list.orEmpty()
        refresh()
    }

    /** The phone's own volume buttons: the watch is told the new level, as the original does with the system's volume broadcast. */
    private val volumeChanged = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: android.content.Intent) {
            if (intent.getIntExtra(EXTRA_STREAM_TYPE, -1) == AudioManager.STREAM_MUSIC) publish()
        }
    }

    fun start() {
        MediaBridge.command = ::run
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            volumeChanged,
            android.content.IntentFilter(ACTION_VOLUME_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_EXPORTED,
        )
        try {
            manager.addOnActiveSessionsChangedListener(sessionsChanged, listener)
            controllers = manager.getActiveSessions(listener)
        } catch (e: SecurityException) {
            Log.w(TAG, "No notification access, so the phone's player cannot be read for the watch")
            return
        }
        refresh()
    }

    fun stop() {
        MediaBridge.command = null
        runCatching { manager.removeOnActiveSessionsChangedListener(sessionsChanged) }
        runCatching { context.unregisterReceiver(volumeChanged) }
        watched?.unregisterCallback(callback)
        watched = null
        MediaBridge.publish(null)
    }

    /**
     * Follows the first session the system lists, as the original does (the system puts the most recently active one
     * first), unless it belongs to an app that is no music player.
     */
    private fun refresh() {
        val chosen = controllers.firstOrNull()?.takeIf { it.packageName !in NOT_MUSIC_PLAYERS }
        if (chosen?.sessionToken != watched?.sessionToken) {
            watched?.unregisterCallback(callback)
            watched = chosen
            chosen?.registerCallback(callback)
        }
        publish()
    }

    private fun publish() {
        val controller = watched
        if (controller == null) {
            MediaBridge.publish(null)
            return
        }
        val metadata = controller.metadata
        val playback = controller.playbackState
        val info = controller.playbackInfo
        val player = runCatching {
            context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(controller.packageName, 0)).toString()
        }.getOrDefault(controller.packageName)
        // The player to open for a later play from the watch is the last one that really played, not whichever session
        // happens to be listed first (a paused player can take that place after the music stopped).
        if (playback?.state == PlaybackState.STATE_PLAYING) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(LAST_PLAYER_KEY, controller.packageName).apply()
        }
        val state = when (playback?.state) {
            PlaybackState.STATE_PLAYING -> 1
            PlaybackState.STATE_FAST_FORWARDING -> 3
            PlaybackState.STATE_REWINDING -> 2
            else -> 0
        }
        MediaBridge.publish(
            MediaState(
                player = player,
                artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
                album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM),
                title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE),
                durationSeconds = (metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L) / MILLIS,
                playbackState = state,
                speed = if (state == 0) 0f else playback?.playbackSpeed ?: 1f,
                positionSeconds = (playback?.position ?: 0L) / MILLIS.toFloat(),
                volume = if (info != null && info.maxVolume > 0) info.currentVolume / info.maxVolume.toFloat() else 0f,
            ),
        )
    }

    /** The watch's command ids: 0 play/pause, 1 next, 2 previous, 3 volume up, 4 volume down, 5 play, 6 pause, 7 skip forward, 8 skip back. */
    private fun run(id: Int, mayLaunch: Boolean = true) {
        // Re-read the sessions first: the player may have started since the last change was reported.
        if (watched == null) {
            controllers = runCatching { manager.getActiveSessions(listener) }.getOrDefault(controllers)
            refresh()
        }
        val controller = watched
        // Play, or play/pause, with no player running or no playback state: open the last-used player, wait, then press play.
        if ((id == PLAY_PAUSE || id == PLAY) && (controller == null || controller.playbackState == null)) {
            if (mayLaunch) launchPlayer() else Log.d(TAG, "Play asked after launching the player, but nothing is ready; giving up")
            return
        }
        when (id) {
            VOLUME_UP -> adjustVolume(controller, up = true)
            VOLUME_DOWN -> adjustVolume(controller, up = false)
            else -> {
                if (controller == null) {
                    // No player to talk to: send the media key to whichever app takes media buttons, as the original does.
                    val key = KEY_CODES[id] ?: return
                    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
                    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
                    return
                }
                val transport = controller.transportControls
                when (id) {
                    // Play or pause: pause when it is playing, otherwise play.
                    0 -> if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) transport.pause() else transport.play()
                    1 -> transport.skipToNext()
                    2 -> transport.skipToPrevious()
                    5 -> transport.play()
                    6 -> transport.pause()
                    7 -> transport.fastForward()
                    8 -> transport.rewind()
                }
            }
        }
    }

    /**
     * Starts the player the user used last (kept when a session was followed), then presses play five seconds later,
     * as the original does. Players that resume on the play/pause media key are sent that key instead of being opened.
     */
    private fun launchPlayer() {
        val player = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(LAST_PLAYER_KEY, null)
        if (player.isNullOrEmpty()) {
            Log.w(TAG, "Play asked from the watch, but no music player is known yet")
            return
        }
        val launch = context.packageManager.getLaunchIntentForPackage(player)
        if (launch == null) {
            Log.w(TAG, "Cannot open $player")
            return
        }
        Log.d(TAG, "Opening $player, then pressing play")
        try {
            context.startActivity(launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: RuntimeException) {
            // Android may refuse to open an app from the background; the media key still reaches the player.
            Log.w(TAG, "Could not open $player: ${e.message}")
            for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
                context.sendBroadcast(
                    android.content.Intent(android.content.Intent.ACTION_MEDIA_BUTTON)
                        .putExtra(android.content.Intent.EXTRA_KEY_EVENT, KeyEvent(action, KeyEvent.KEYCODE_MEDIA_PLAY))
                        .setPackage(player),
                )
            }
        }
        handler.postDelayed({ run(PLAY, mayLaunch = false) }, LAUNCH_WAIT_MS)
    }

    /** Volume goes up or down by 4 % of the player's range (at least one step), on the player when it has a volume, else on the music stream. */
    private fun adjustVolume(controller: MediaController?, up: Boolean) {
        val info = controller?.playbackInfo
        val current = info?.currentVolume ?: audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = info?.maxVolume ?: audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (max == 0 || (up && current >= max) || (!up && current <= 0)) return
        val step = maxOf(1, (VOLUME_STEP * max).toInt())
        val target = if (up) current + step else current - step
        if (info != null) controller.setVolumeTo(target, 0) else audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
    }

    private companion object {
        const val TAG = "PulseWatch"
        const val MILLIS = 1_000L
        const val VOLUME_UP = 3
        const val VOLUME_DOWN = 4
        const val PLAY_PAUSE = 0
        const val PLAY = 5
        const val PREFS = "MusicControlSettings"
        const val LAST_PLAYER_KEY = "last_music_player_package"
        const val LAUNCH_WAIT_MS = 5_000L
        const val VOLUME_STEP = 0.04
        const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        const val EXTRA_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        val NOT_MUSIC_PLAYERS = setOf("com.microsoft.teams")
        val KEY_CODES = mapOf(
            0 to KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            1 to KeyEvent.KEYCODE_MEDIA_NEXT,
            2 to KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            5 to KeyEvent.KEYCODE_MEDIA_PLAY,
            6 to KeyEvent.KEYCODE_MEDIA_PAUSE,
            7 to KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD,
            8 to KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD,
        )
    }
}
