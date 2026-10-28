package app.pulse.core.model

import java.util.concurrent.CopyOnWriteArraySet

/** What the phone is playing: the player, the track, and whether it is playing. */
data class MediaState(
    val player: String,
    val artist: String?,
    val album: String?,
    val title: String?,
    val durationSeconds: Long,
    /** 0 paused, 1 playing, 2 rewinding, 3 fast-forwarding (the numbers the watch's music protocol uses). */
    val playbackState: Int,
    val speed: Float,
    val positionSeconds: Float,
    /** 0.0 to 1.0. */
    val volume: Float,
)

/**
 * Where the phone's media playback meets the watch's music controls. The app's media-session reader publishes what is
 * playing here and carries out the commands the watch sends; the watch link, in another module, reads and calls them.
 */
object MediaBridge {
    @Volatile
    var latest: MediaState? = null
        private set

    private val listeners = CopyOnWriteArraySet<(MediaState?) -> Unit>()

    /** Runs a watch command by its protocol id: 0 play/pause, 1 next, 2 previous, 3 volume up, 4 volume down, 5 play, 6 pause, 7 skip forward, 8 skip back. */
    @Volatile
    var command: ((commandId: Int) -> Unit)? = null

    fun publish(state: MediaState?) {
        latest = state
        listeners.forEach { it(state) }
    }

    fun listen(listener: (MediaState?) -> Unit) {
        listeners += listener
    }

    fun stopListening(listener: (MediaState?) -> Unit) {
        listeners -= listener
    }
}
