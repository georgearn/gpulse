package app.pulse.core.watch.notify

import android.util.Log
import app.pulse.core.model.MediaBridge
import app.pulse.core.model.MediaState
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * The watch's music controls, as the original app's music classes do them. The watch sends its capability flags (message
 * 5042) and the phone answers with the commands it can carry out and starts telling it what is playing; the watch then
 * sends commands (message 5041), which run on the phone's active media session. What is playing goes out as entity
 * updates (message 5049): for each attribute a short record of entity, attribute, flags and a text value.
 */
internal class MusicControl(private val send: suspend (type: Int, payload: ByteArray) -> Unit) {

    /** Which updates the watch wants: 1 track, 2 playback state, 4 volume, 8 player name. Zero when it is not subscribed. */
    @Volatile
    private var flags = 0

    private var lastSent: Map<Pair<Int, Int>, String> = emptyMap()

    private val listener: (MediaState?) -> Unit = { state -> pending?.invoke(state) }

    @Volatile
    private var pending: ((MediaState?) -> Unit)? = null

    private val lock = Mutex()

    /** Called with the flags the watch last asked for, so they can be kept across a restart of the app. */
    var onFlags: ((Int) -> Unit)? = null

    /**
     * Picks up an earlier subscription after a restart or a new link: the watch believes the phone still knows what it
     * asked for and does not ask again, so the flags kept from its last request are used and what is playing is sent.
     */
    fun resume(saved: Int, push: (suspend () -> Unit) -> Unit) {
        if (saved == 0 || flags != 0) return
        flags = saved
        Log.d(TAG, "Resuming the watch's music subscription: $saved")
        start(push)
    }

    /** Reads the watch's capability flags; the reply carries the ids of the commands this phone supports. */
    fun capabilities(payload: ByteArray): ByteArray {
        flags = if (payload.isEmpty()) DEFAULT_FLAGS else payload[0].toInt() and 0xFF
        onFlags?.invoke(flags)
        Log.d(TAG, "Watch music capabilities: $flags")
        return byteArrayOf(SUPPORTED_COMMANDS.size.toByte()) + SUPPORTED_COMMANDS
    }

    /**
     * Starts telling the watch what is playing, after the reply to its capability message went out. [push] runs a
     * piece of work in the background; every change of what plays is sent through it.
     */
    fun start(push: (suspend () -> Unit) -> Unit) {
        MediaBridge.stopListening(listener)
        lastSent = emptyMap()
        if (flags != 0) {
            pending = { state -> push { update(state) } }
            MediaBridge.listen(listener)
            push { update(MediaBridge.latest) }
        } else {
            pending = null
        }
    }

    /** Carries out a command the watch sent; false when the message has no command in it. */
    fun command(payload: ByteArray): Boolean {
        val id = payload.firstOrNull()?.toInt() ?: return false
        Log.d(TAG, "Watch music command $id")
        MediaBridge.command?.invoke(id)
        return true
    }

    fun stop() {
        MediaBridge.stopListening(listener)
        pending = null
        flags = 0
    }

    /** Sends what changed since the last update, limited to what the watch asked for. */
    private suspend fun update(state: MediaState?) = lock.withLock {
        if (flags == 0) return@withLock
        val wanted = LinkedHashMap<Pair<Int, Int>, String>()
        if (state != null) {
            if (flags and TRACK != 0) {
                wanted[ENTITY_TRACK to ARTIST] = state.artist.orEmpty()
                wanted[ENTITY_TRACK to ALBUM] = state.album.orEmpty()
                wanted[ENTITY_TRACK to TITLE] = state.title.orEmpty()
                wanted[ENTITY_TRACK to DURATION] = state.durationSeconds.toString()
            }
            if (flags and PLAYBACK != 0) {
                wanted[ENTITY_PLAYER to PLAYBACK_INFO] =
                    String.format(Locale.US, "%d,%s,%s", state.playbackState, state.speed.toString(), state.positionSeconds.toString())
            }
            if (flags and VOLUME != 0) wanted[ENTITY_PLAYER to VOLUME_ID] = state.volume.toString()
            if (flags and NAME != 0) wanted[ENTITY_PLAYER to NAME_ID] = state.player
        } else if (flags and PLAYBACK != 0) {
            // Nothing is playing: tell the watch it is paused instead of leaving the last track on its screen.
            wanted[ENTITY_PLAYER to PLAYBACK_INFO] = "0,0.0,0.0"
        }
        val changed = wanted.filter { (key, value) -> lastSent[key] != value }
        if (changed.isEmpty()) return@withLock
        val out = ByteArrayOutputStream()
        for ((key, value) in changed) {
            val bytes = value.toByteArray(Charsets.UTF_8)
            // A record is at most 255 bytes: three of header and the text, cut when it is longer.
            val truncated = bytes.size > MAX_VALUE
            val text = if (truncated) bytes.copyOf(MAX_VALUE) else bytes
            out.write(text.size + HEADER)
            out.write(key.first)
            out.write(key.second)
            out.write(if (truncated) TRUNCATED else 0)
            out.write(text)
        }
        lastSent = lastSent + changed
        send(MUSIC_ENTITY_UPDATE, out.toByteArray())
        Log.d(TAG, "Sent ${changed.size} music update(s) to the watch")
    }

    companion object {
        private const val TAG = "PulseWatch"
        const val MUSIC_CONTROL = 5041
        const val MUSIC_CAPABILITIES = 5042
        const val MUSIC_ENTITY_UPDATE = 5049

        private const val DEFAULT_FLAGS = 127
        private const val TRACK = 1
        private const val PLAYBACK = 2
        private const val VOLUME = 4
        private const val NAME = 8
        private const val ENTITY_PLAYER = 0
        private const val ENTITY_TRACK = 2
        private const val NAME_ID = 0
        private const val PLAYBACK_INFO = 1
        private const val VOLUME_ID = 2
        private const val ARTIST = 0
        private const val ALBUM = 1
        private const val TITLE = 2
        private const val DURATION = 3
        private const val HEADER = 3
        private const val MAX_VALUE = 252
        private const val TRUNCATED = 1

        /** The commands this phone can run: play or pause, next, previous, volume up and volume down. */
        private val SUPPORTED_COMMANDS = byteArrayOf(0, 1, 2, 3, 4)
    }
}
