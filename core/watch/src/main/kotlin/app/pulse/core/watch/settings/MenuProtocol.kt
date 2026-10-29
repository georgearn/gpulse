package app.pulse.core.watch.settings

import android.util.Log
import app.pulse.core.model.LinkTarget
import app.pulse.core.model.MenuChange
import app.pulse.core.model.MenuConfirmation
import app.pulse.core.model.MenuPage
import app.pulse.core.model.MenuRow
import app.pulse.core.model.ReorderAction
import app.pulse.core.model.ReorderItem
import app.pulse.core.model.TextKeyboard
import app.pulse.core.watch.protocol.PbMessage
import app.pulse.core.watch.protocol.PbWriter

/**
 * Builds and reads the watch's real-time settings protocol (GDIRealtimeSettings), carried inside the `Smart`
 * envelope as extension field 42. Field numbers come from the descriptors shipped in the Garmin Connect app.
 */
internal object MenuProtocol {
    const val ROOT_COMPOSITION = 36_352
    private const val SMART_REALTIME_SETTINGS = 42

    // RealtimeSettingsService fields
    private const val COMPOSITION_REQUEST = 1
    const val COMPOSITION_RESPONSE = 2
    private const val SETTINGS_REQUEST = 3
    const val SETTINGS_RESPONSE = 4
    private const val SETTINGS_CHANGE_REQUEST = 5
    const val SETTINGS_CHANGE_RESPONSE = 6
    private const val START_UP_REQUEST = 8
    const val START_UP_RESPONSE = 9

    /** True when [smart] is a settings-service message carrying the given response field. */
    fun carries(smart: ByteArray, responseField: Int): Boolean = service(smart)?.has(responseField) == true

    fun startUpRequest(locale: String): ByteArray = smart { message(START_UP_REQUEST) { string(1, locale) } }

    fun compositionRequest(id: Int, locale: String): ByteArray = smart {
        message(COMPOSITION_REQUEST) {
            uint(1, id)
            int(2, 1)
            string(3, locale)
            bool(4, false)
            uint(5, 0)
        }
    }

    fun settingsRequest(id: Int, locale: String): ByteArray = smart {
        message(SETTINGS_REQUEST) {
            uint(1, id)
            string(2, locale)
        }
    }

    fun changeRequest(compositionId: Int, rowId: Int, change: MenuChange): ByteArray = smart {
        message(SETTINGS_CHANGE_REQUEST) {
            uint(1, compositionId)
            uint(2, rowId)
            when (change) {
                is MenuChange.Toggle -> message(3) { bool(1, change.enabled) }
                is MenuChange.Choice -> message(4) { uint(1, change.index) }
                is MenuChange.Time -> message(if (change.timeOfDay) 6 else 5) { uint(1, change.seconds) }
                is MenuChange.Number -> when {
                    change.input -> message(9) { int(1, change.value.toInt()) }
                    change.integer -> message(8) { int(1, change.value.toInt()) }
                    else -> message(7) { float(1, change.value.toFloat()) }
                }
                is MenuChange.Slider -> message(17) { float(1, change.value) }
                MenuChange.Press -> Unit
                is MenuChange.Typed -> message(14) {
                    when (change.keyboard) {
                        TextKeyboard.Text -> string(1, change.text)
                        TextKeyboard.Integer -> change.text.trim().toIntOrNull()?.let { int(2, it) }
                        TextKeyboard.Decimal -> change.text.trim().replace(',', '.').toFloatOrNull()?.let { float(3, it) }
                    }
                }
                is MenuChange.Reorder -> message(11) {
                    change.position?.let { uint(1, it) }
                    change.delete?.let { bool(2, it) }
                }
            }
        }
    }

    private fun smart(build: PbWriter.() -> Unit): ByteArray =
        PbWriter().message(SMART_REALTIME_SETTINGS, build).toByteArray()

    /** The service message inside a `Smart` envelope, or null when the envelope carries something else. */
    fun service(smart: ByteArray): PbMessage? = PbMessage.parse(smart).message(SMART_REALTIME_SETTINGS)

    fun compositionResponse(service: PbMessage): List<PbMessage> =
        service.message(COMPOSITION_RESPONSE)?.messages(2).orEmpty()

    fun settingsResponse(service: PbMessage): PbMessage? = service.message(SETTINGS_RESPONSE)?.message(2)

    fun changeResponse(service: PbMessage): PbMessage? = service.message(SETTINGS_CHANGE_RESPONSE)

    fun hasStartUpResponse(service: PbMessage): Boolean = service.has(START_UP_RESPONSE)

    // ---- reading a menu page -------------------------------------------------------------------------------

    fun page(composition: PbMessage, settings: PbMessage?): MenuPage {
        val values = settings?.messages(4).orEmpty().associateBy { it.int(1) }
        val rows = composition.messages(5).mapNotNull { row ->
            val platform = row.int(4) ?: 0
            if (platform == PLATFORM_IOS || platform == PLATFORM_DEVICE) null else row(row, values[row.int(1)])
        }
        // Entries with an action icon are "add to the list" buttons beside a reorder list; without one they are plain actions.
        val hasList = rows.any { it is MenuRow.Reorder }
        val resolved = rows.map { row ->
            when {
                row !is MenuRow.Addable -> row
                hasList -> row
                else -> MenuRow.Action(row.rowId, row.title, row.subtext, row.enabled, row.confirmation, row.icon)
            }
        }
        return MenuPage(composition.int(1) ?: 0, text(composition.message(4)), resolved)
    }

    private fun row(row: PbMessage, value: PbMessage?): MenuRow? {
        val id = row.int(1) ?: return null
        val title = text(row.message(3))
        if (value?.int(2) == VIEW_HIDDEN) return null
        val enabled = value?.int(2) != VIEW_DISABLED
        val double = value?.message(4)
        val subtext = text(double?.message(1))
        val icon = row.int(5) ?: 0
        val type = row.int(2) ?: 0
        val linkOptions = row.message(9)
        Log.d(
            TAG,
            "Row $id type=$type \"$title\" enabled=$enabled link=${linkOptions?.int(1)} dest=${linkOptions?.int(2)} page=${linkOptions?.int(3)} " +
                "reorder=${row.message(12)?.messages(5)?.size} reorderAction=${row.message(12)?.int(3)} hasValue=${value != null}",
        )
        // The watch's own onboarding prompt; it leads into Garmin's account setup, which this app does not use.
        if (title.trim().equals("Finish setup", ignoreCase = true)) {
            Log.d(TAG, "Hidden row $id \"$title\": Garmin account setup")
            return null
        }
        // Garmin-account and phone-side rows (device view, feature setup, preferred tracker, help, accessories): nothing to set on the watch.
        if (type in ACCOUNT_ROW_TYPES) {
            Log.d(TAG, "Hidden row $id \"$title\" type=$type: account or phone-side row")
            return null
        }
        // A row without a label is a layout artefact (a banner the watch draws itself); nothing to show or tap.
        if (title.isEmpty() && type != ROW_SPACER && type != ROW_TEXT && type != ROW_REORDER && type != ROW_EMPTY_STATE) {
            Log.d(TAG, "Hidden row $id type=$type: no title")
            return null
        }
        return when (type) {
            ROW_TEXT -> MenuRow.Text(id, title.ifEmpty { text(value?.message(11)?.message(1)) })
            ROW_HEADER -> MenuRow.Header(id, title)
            ROW_SPACER -> MenuRow.Spacer(id)
            ROW_TOGGLE -> {
                val toggle = value?.message(3)
                MenuRow.Toggle(
                    rowId = id,
                    title = title,
                    subtext = text(toggle?.message(2)),
                    checked = toggle?.bool(1) ?: false,
                    enabled = enabled,
                    confirmation = confirmation(row.message(8)?.message(1)),
                    icon = icon,
                )
            }
            ROW_ACTION_ICON, ROW_ACTION_ICON_DOUBLE -> MenuRow.Addable(
                rowId = id,
                title = title,
                subtext = text(value?.message(9)?.message(1)).ifEmpty { subtext },
                enabled = enabled,
                confirmation = confirmation(row.message(10)?.message(1)),
                icon = icon,
            )
            ROW_ACTION -> MenuRow.Action(
                rowId = id,
                title = title,
                subtext = text(value?.message(9)?.message(1)).ifEmpty { subtext },
                enabled = enabled,
                confirmation = confirmation(row.message(10)?.message(1)),
                icon = icon,
            )
            ROW_REORDER -> reorder(id, row.message(12))
            ROW_FIND_MY_DEVICE -> MenuRow.FindDevice(id, title)
            ROW_EMPTY_STATE -> MenuRow.Text(id, text(row.message(15)?.message(1)))
            ROW_EDIT_TEXT -> editText(row, value, id, title, enabled, icon)
            ROW_BATTERY ->MenuRow.Info(id, title, value?.message(12)?.int(1)?.let { "$it%" }.orEmpty())
            ROW_SLIDER -> {
                val options = row.message(20)
                MenuRow.Slider(
                    rowId = id,
                    title = title,
                    value = value?.message(13)?.float(2) ?: options?.float(6) ?: 0f,
                    minimum = options?.float(1) ?: 0f,
                    maximum = options?.float(3) ?: 1f,
                    granularity = options?.float(5) ?: 0f,
                    enabled = enabled,
                )
            }
            else -> link(row, value, id, title, subtext, enabled, icon)
        }
    }

    private fun editText(row: PbMessage, value: PbMessage?, id: Int, title: String, enabled: Boolean, icon: Int): MenuRow {
        val options = row.message(13)
        val keyboard = when (options?.int(2)) {
            1 -> TextKeyboard.Integer
            2 -> TextKeyboard.Decimal
            else -> TextKeyboard.Text
        }
        val integer = options?.message(3)
        val decimal = options?.message(4)
        val settings = value?.message(7)
        return MenuRow.EditText(
            rowId = id,
            title = title,
            value = text(settings?.message(2)).ifEmpty { text(settings?.message(1)) },
            keyboard = keyboard,
            maxLength = options?.message(1)?.int(1),
            minimum = integer?.int(1)?.toDouble() ?: decimal?.float(1)?.toDouble(),
            maximum = integer?.int(2)?.toDouble() ?: decimal?.float(2)?.toDouble(),
            enabled = enabled,
            icon = icon,
        )
    }

    private fun reorder(id: Int, options: PbMessage?): MenuRow? {
        options ?: return null
        val action = when (options.int(3)) {
            0 -> ReorderAction.Add
            1 -> ReorderAction.Delete
            else -> ReorderAction.None
        }
        val items = options.messages(5).mapNotNull { item ->
            val itemId = item.int(1) ?: return@mapNotNull null
            ReorderItem(itemId, text(item.message(2)), item.int(3) ?: 0, item.bool(5) ?: false)
        }
        return MenuRow.Reorder(id, action, items, confirmation(options.message(4)))
    }

    private fun link(row: PbMessage, value: PbMessage?, id: Int, title: String, subtext: String, enabled: Boolean, icon: Int): MenuRow? {
        val options = row.message(9) ?: return MenuRow.Info(id, title, subtext)
        val double = value?.message(4)
        // The ECG setup page is an external page of the original app; here it becomes a status check against the watch.
        if (options.int(1) == LINK_EXTERNAL && options.int(3) == PAGE_ECG_SETUP) return MenuRow.EcgSetup(id, title)
        // Music providers are Connect IQ apps installed from Garmin's store; the phone has nothing to pick from.
        if (options.int(1) == LINK_EXTERNAL && options.int(3) == PAGE_MUSIC_PROVIDERS) return MenuRow.Info(id, title, ON_WATCH)
        // Device-only rows (calibrate, preview, custom...) can only be done on the watch itself.
        if (options.int(1) == LINK_DEVICE_ONLY) return MenuRow.Info(id, title, subtext.ifEmpty { ON_WATCH })
        val target: LinkTarget = when (options.int(1) ?: 0) {
            LINK_INTERNAL, LINK_INTERNAL_REINSTANTIATE, LINK_INTERNAL_APP -> {
                val destination = options.int(2) ?: return MenuRow.Info(id, title, subtext)
                LinkTarget.Menu(destination)
            }
            LINK_SELECTION, LINK_SELECTION_CONFIRM -> {
                val items = options.message(4)?.messages(1).orEmpty()
                val selected = double?.message(2)?.int(1) ?: value?.message(8)?.int(1)
                LinkTarget.Choice(items.map { text(it.message(3)) }, setOfNotNull(selected), multiple = false)
            }
            LINK_MULTI_SELECTION -> {
                val items = options.message(4)?.messages(1).orEmpty()
                val selected = double?.message(9)?.longs(1).orEmpty().map { it.toInt() }.toSet()
                LinkTarget.Choice(items.map { text(it.message(3)) }, selected, multiple = true)
            }
            LINK_TIME_PICKER -> {
                val picker = options.message(5)
                LinkTarget.Time(
                    seconds = double?.message(3)?.int(1) ?: 0,
                    minimum = picker?.int(1) ?: 0,
                    maximum = picker?.int(2) ?: SECONDS_PER_DAY,
                    granularity = picker?.int(3) ?: SECONDS_PER_MINUTE,
                    timeOfDay = false,
                )
            }
            LINK_TOD_PICKER -> LinkTarget.Time(double?.message(4)?.int(1) ?: 0, 0, SECONDS_PER_DAY, SECONDS_PER_MINUTE, timeOfDay = true)
            LINK_FLOAT_PICKER -> {
                val picker = options.message(7)
                LinkTarget.Number(
                    value = double?.message(5)?.float(1)?.toDouble() ?: 0.0,
                    minimum = picker?.float(1)?.toDouble() ?: 0.0,
                    maximum = picker?.float(2)?.toDouble() ?: MAX_NUMBER,
                    granularity = picker?.float(4)?.toDouble() ?: 0.0,
                    integer = false,
                    input = false,
                )
            }
            LINK_INTEGER_PICKER -> {
                val picker = options.message(8)
                LinkTarget.Number(
                    value = double?.message(6)?.int(1)?.toDouble() ?: 0.0,
                    minimum = picker?.int(1)?.toDouble() ?: 0.0,
                    maximum = picker?.int(2)?.toDouble() ?: MAX_NUMBER,
                    granularity = picker?.int(3)?.toDouble() ?: 1.0,
                    integer = true,
                    input = false,
                )
            }
            LINK_INTEGER_INPUT -> {
                val input = options.message(9)
                LinkTarget.Number(
                    value = double?.message(7)?.int(1)?.toDouble() ?: input?.int(3)?.toDouble() ?: 0.0,
                    minimum = input?.int(4)?.toDouble() ?: 0.0,
                    maximum = input?.int(5)?.toDouble() ?: MAX_NUMBER,
                    granularity = 1.0,
                    integer = true,
                    input = true,
                )
            }
            else -> LinkTarget.Unsupported
        }
        if (target == LinkTarget.Unsupported) {
            // Logged so the next round of work can see which row kinds the watch really uses.
            Log.d(TAG, "Hidden row $id \"$title\" rowType=${row.int(2)} linkType=${options.int(1)}")
            return null
        }
        val shown = subtext.ifEmpty { valueText(double, target) }
        return MenuRow.Link(id, title, shown, enabled, target, icon)
    }

    /** The watch usually sends a ready-made label; fall back to the raw value when it does not. */
    private fun valueText(double: PbMessage?, target: LinkTarget): String = when (target) {
        is LinkTarget.Choice -> target.selected.joinToString { target.options.getOrNull(it).orEmpty() }
        is LinkTarget.Number -> double?.let { text(it.message(5)?.message(2) ?: it.message(6)?.message(2) ?: it.message(7)?.message(2)) }.orEmpty()
        is LinkTarget.Time -> double?.let { text(it.message(3)?.message(2) ?: it.message(4)?.message(2)) }.orEmpty()
        else -> ""
    }

    private fun confirmation(message: PbMessage?): MenuConfirmation? = message?.let {
        MenuConfirmation(text(it.message(1)), text(it.message(2)), text(it.message(3)), text(it.message(4)))
    }

    /** A FormattableString: plain text with optional `%s`-style or `{n}` placeholders. */
    fun text(string: PbMessage?): String {
        string ?: return ""
        var result = string.string(2).orEmpty()
        string.strings(3).forEachIndexed { index, arg ->
            result = result.replace("%${index + 1}\$s", arg).replace("{$index}", arg)
            if (result.contains("%s")) result = result.replaceFirst("%s", arg)
        }
        return result
    }

    private const val TAG = "PulseWatch"
    private const val PLATFORM_IOS = 2
    private const val PLATFORM_DEVICE = 3
    private const val VIEW_HIDDEN = 1
    private const val VIEW_DISABLED = 2
    private const val ROW_TEXT = 0
    private const val ROW_HEADER = 1
    private const val ROW_SPACER = 2
    private const val ROW_TOGGLE = 3
    private const val ROW_ACTION = 7
    private const val ROW_FIND_MY_DEVICE = 10
    private const val ROW_EDIT_TEXT = 16
    private const val ROW_EMPTY_STATE = 19

    // DEVICE_VIEW, FEATURE_SETUP, PREFERRED_ACTIVITY_TRACKER, HELP_AND_INFO, PRIMARY_TRAINING_DEVICE, AVAILABLE_ACCESSORIES
    private val ACCOUNT_ROW_TYPES = setOf(8, 9, 11, 13, 22, 24)
    private const val ROW_REORDER = 15
    private const val ROW_ACTION_ICON = 18
    private const val ROW_ACTION_ICON_DOUBLE = 20
    private const val ROW_BATTERY = 26
    private const val ROW_SLIDER = 27
    private const val LINK_INTERNAL = 0
    private const val LINK_SELECTION = 1
    private const val LINK_TIME_PICKER = 2
    private const val LINK_TOD_PICKER = 3
    private const val LINK_FLOAT_PICKER = 4
    private const val LINK_INTEGER_PICKER = 5
    private const val LINK_EXTERNAL = 6
    private const val PAGE_ECG_SETUP = 29
    private const val PAGE_MUSIC_PROVIDERS = 8
    private const val LINK_DEVICE_ONLY = 7
    private const val ON_WATCH = "On the watch"
    private const val LINK_INTEGER_INPUT = 8
    private const val LINK_INTERNAL_REINSTANTIATE = 9
    private const val LINK_MULTI_SELECTION = 11
    private const val LINK_INTERNAL_APP = 14
    private const val LINK_SELECTION_CONFIRM = 15
    private const val SECONDS_PER_DAY = 86_400
    private const val SECONDS_PER_MINUTE = 60
    private const val MAX_NUMBER = 1_000_000.0
}
