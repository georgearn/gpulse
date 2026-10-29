package app.pulse.core.watch.settings

import android.util.Log
import app.pulse.core.model.MenuChange
import app.pulse.core.model.MenuPage
import app.pulse.core.watch.protocol.PbMessage
import app.pulse.core.watch.protocol.PbWriter
import app.pulse.core.watch.sync.GfdiSession

/** An open connection to the watch for browsing and changing its own settings menu. */
class WatchMenuLink internal constructor(
    private val session: GfdiSession,
    private val onClose: () -> Unit,
) {
    private var introduced = false
    private val layouts = HashMap<Int, PbMessage>()

    /** Fetches one menu screen together with the current value of every row on it. */
    suspend fun page(compositionId: Int = MenuProtocol.ROOT_COMPOSITION): MenuPage {
        introduce()
        val settingsAsk = MenuProtocol.settingsRequest(compositionId, LOCALE) to accepts(MenuProtocol.SETTINGS_RESPONSE)
        val known = layouts[compositionId]
        val (composition, settingsReply) = if (known != null) {
            // The layout of a menu does not change, only its values do: one small request is enough.
            known to session.requestProtobuf(settingsAsk.first, settingsAsk.second)
        } else {
            val compositionAsk = MenuProtocol.compositionRequest(compositionId, LOCALE) to accepts(MenuProtocol.COMPOSITION_RESPONSE)
            val (compositionReply, values) = session.requestProtobufs(listOf(compositionAsk, settingsAsk))
            val all = MenuProtocol.compositionResponse(service(compositionReply))
            val found = all.firstOrNull { it.int(1) == compositionId } ?: all.firstOrNull()
                ?: error("The watch did not describe menu $compositionId")
            all.forEach { c -> c.int(1)?.let { layouts[it] = c } }
            found to values
        }
        return MenuProtocol.page(composition, MenuProtocol.settingsResponse(service(settingsReply)))
    }

    /** Applies one change on the watch. Returns false when the watch refuses it. */
    suspend fun change(compositionId: Int, rowId: Int, change: MenuChange): Boolean {
        val response = request(MenuProtocol.changeRequest(compositionId, rowId, change), MenuProtocol.SETTINGS_CHANGE_RESPONSE)
            .let(MenuProtocol::changeResponse)
        val status = response?.int(1) ?: 0
        if (status != 0) Log.w(TAG, "Watch refused change on row $rowId (status $status)")
        // A list's contents live in its layout, so a rearranged list must be fetched afresh.
        if (change is MenuChange.Reorder) layouts.remove(compositionId)
        return status == 0
    }

    /** Makes the watch ring and show its "find my watch" screen ([start]), or stops it. True when the watch confirmed. */
    suspend fun findWatch(start: Boolean): Boolean {
        val message = PbWriter().message(FIND_MY_WATCH_SERVICE) {
            if (start) message(FIND_REQUEST) { int(1, FIND_TIMEOUT_SECONDS) } else message(CANCEL_REQUEST) {}
        }.toByteArray()
        val responseField = if (start) FIND_RESPONSE else CANCEL_RESPONSE
        val reply = session.requestProtobuf(message) { PbMessage.parse(it).message(FIND_MY_WATCH_SERVICE)?.has(responseField) == true }
        val status = PbMessage.parse(reply).message(FIND_MY_WATCH_SERVICE)?.message(responseField)?.int(1) ?: 0
        return status == FIND_OK
    }

    /**
     * Asks the watch whether its ECG app is enabled (GDI SaMD ECG service inside the Smart envelope, field 39).
     * Returns 1 for enabled, 0 for disabled, or null when the watch gave no usable answer.
     */
    suspend fun ecgStatus(): Int? {
        val request = PbWriter().message(SAMD_SERVICE) {
            bytes(SAMD_ECG_SERVICE, PbWriter().message(ECG_APP_STATUS_REQUEST) {}.toByteArray())
        }.toByteArray()
        val reply = session.requestProtobuf(request) { PbMessage.parse(it).message(SAMD_SERVICE)?.bytes(SAMD_ECG_SERVICE) != null }
        val ecg = PbMessage.parse(reply).message(SAMD_SERVICE)?.bytes(SAMD_ECG_SERVICE)?.let(PbMessage::parse)
        Log.d(TAG, "ECG reply: appStatus=${ecg?.message(ECG_APP_STATUS_RESPONSE)?.int(1)} enable=${ecg?.message(ECG_ENABLE_RESPONSE)?.int(1)}")
        return ecg?.message(ECG_APP_STATUS_RESPONSE)?.int(1) ?: ecg?.message(ECG_APP_STATUS_RESPONSE)?.let { 0 }
    }

    /**
     * Asks the watch to switch its ECG app on. The original app sends an ID issued by Garmin's servers; without one the
     * watch may refuse. Returns the watch's status (0 success, 1 failure), or null when it did not answer.
     */
    suspend fun enableEcg(samdId: String = ""): Int? {
        val request = PbWriter().message(SAMD_SERVICE) {
            bytes(SAMD_ECG_SERVICE, PbWriter().message(ECG_ENABLE_REQUEST) { string(1, samdId) }.toByteArray())
        }.toByteArray()
        val reply = session.requestProtobuf(request) { PbMessage.parse(it).message(SAMD_SERVICE)?.bytes(SAMD_ECG_SERVICE) != null }
        val ecg = PbMessage.parse(reply).message(SAMD_SERVICE)?.bytes(SAMD_ECG_SERVICE)?.let(PbMessage::parse)
        val response = ecg?.message(ECG_ENABLE_RESPONSE)
        Log.d(TAG, "ECG enable reply: status=${response?.int(1)} present=${response != null}")
        return response?.let { it.int(1) ?: 0 }
    }

    fun close() = onClose()

    private suspend fun introduce() {
        if (introduced) return
        introduced = true
        runCatching { request(MenuProtocol.startUpRequest(LOCALE), MenuProtocol.START_UP_RESPONSE) }
            .onFailure { Log.w(TAG, "Start-up request failed", it) }
    }

    private suspend fun request(message: ByteArray, responseField: Int): PbMessage {
        val reply = session.requestProtobuf(message, accepts(responseField))
        return service(reply)
    }

    private fun accepts(responseField: Int): (ByteArray) -> Boolean = { MenuProtocol.carries(it, responseField) }

    private fun service(reply: ByteArray): PbMessage = MenuProtocol.service(reply) ?: error("Unexpected reply from the watch")

    private companion object {
        const val TAG = "PulseWatch"
        const val LOCALE = "en"

        // GDIFindMyWatch: field 12 of the Smart envelope.
        const val FIND_MY_WATCH_SERVICE = 12
        const val FIND_REQUEST = 1
        const val FIND_RESPONSE = 2
        const val CANCEL_REQUEST = 3
        const val CANCEL_RESPONSE = 4
        const val FIND_OK = 100
        const val FIND_TIMEOUT_SECONDS = 60

        // GDISaMD: field 39 of the Smart envelope; ecg_service holds a serialized GDI.Proto.SaMD.Ecg.Service.
        const val SAMD_SERVICE = 39
        const val SAMD_ECG_SERVICE = 2
        const val ECG_ENABLE_REQUEST = 1
        const val ECG_ENABLE_RESPONSE = 2
        const val ECG_APP_STATUS_REQUEST = 6
        const val ECG_APP_STATUS_RESPONSE = 7
    }
}
