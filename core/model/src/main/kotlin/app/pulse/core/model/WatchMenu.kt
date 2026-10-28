package app.pulse.core.model

/** One screen of the watch's own settings menu, as the watch describes it. */
data class MenuPage(val compositionId: Int, val title: String, val rows: List<MenuRow>)

/** A confirmation the watch wants shown before applying a change. */
data class MenuConfirmation(val title: String, val message: String, val positive: String, val negative: String)

sealed interface MenuRow {
    val rowId: Int

    data class Header(override val rowId: Int, val title: String) : MenuRow

    data class Text(override val rowId: Int, val text: String) : MenuRow

    data class Spacer(override val rowId: Int) : MenuRow

    data class Toggle(
        override val rowId: Int,
        val title: String,
        val subtext: String,
        val checked: Boolean,
        val enabled: Boolean,
        val confirmation: MenuConfirmation?,
        val icon: Int = 0,
    ) : MenuRow

    data class Action(
        override val rowId: Int,
        val title: String,
        val subtext: String,
        val enabled: Boolean,
        val confirmation: MenuConfirmation?,
        val icon: Int = 0,
    ) : MenuRow

    data class Info(override val rowId: Int, val title: String, val value: String) : MenuRow

    data class Slider(
        override val rowId: Int,
        val title: String,
        val value: Float,
        val minimum: Float,
        val maximum: Float,
        val granularity: Float,
        val enabled: Boolean,
    ) : MenuRow

    /** An ordered list the user can rearrange, remove from, or add to (Controls, Glances, app lists). */
    data class Reorder(
        override val rowId: Int,
        val action: ReorderAction,
        val items: List<ReorderItem>,
        val deleteConfirmation: MenuConfirmation?,
    ) : MenuRow

    /** A row whose value is typed in: a name, a number, a decimal. */
    data class EditText(
        override val rowId: Int,
        val title: String,
        val value: String,
        val keyboard: TextKeyboard,
        val maxLength: Int?,
        val minimum: Double?,
        val maximum: Double?,
        val enabled: Boolean,
        val icon: Int = 0,
    ) : MenuRow

    /** The watch's "Set up ECG app" row: asks the watch itself whether the ECG app is switched on. */
    data class EcgSetup(override val rowId: Int, val title: String) : MenuRow

    /** The watch's "find my watch" row: a button that makes the watch ring. */
    data class FindDevice(override val rowId: Int, val title: String) : MenuRow

    /** An entry beside a [Reorder] list that can be added to it. */
    data class Addable(
        override val rowId: Int,
        val title: String,
        val subtext: String,
        val enabled: Boolean,
        val confirmation: MenuConfirmation?,
        val icon: Int,
    ) : MenuRow

    /** A row that opens something: another menu, a list of choices, or a value picker. */
    data class Link(
        override val rowId: Int,
        val title: String,
        val subtext: String,
        val enabled: Boolean,
        val target: LinkTarget,
        val icon: Int = 0,
    ) : MenuRow
}

enum class TextKeyboard { Text, Integer, Decimal }

/** What the per-item button of a [MenuRow.Reorder] list does. */
enum class ReorderAction { Add, Delete, None }

data class ReorderItem(val itemId: Int, val title: String, val icon: Int, val actionEnabled: Boolean)

sealed interface LinkTarget {
    data class Menu(val compositionId: Int) : LinkTarget

    data class Choice(val options: List<String>, val selected: Set<Int>, val multiple: Boolean) : LinkTarget

    /** Seconds since midnight (time of day) or a duration in seconds. */
    data class Time(val seconds: Int, val minimum: Int, val maximum: Int, val granularity: Int, val timeOfDay: Boolean) : LinkTarget

    data class Number(
        val value: Double,
        val minimum: Double,
        val maximum: Double,
        val granularity: Double,
        val integer: Boolean,
        val input: Boolean,
    ) : LinkTarget

    /** Types of row this app cannot edit (date and height pickers, Connect IQ links, external pages). */
    data object Unsupported : LinkTarget
}

/** A change the user made to one row, sent back to the watch. */
sealed interface MenuChange {
    data class Toggle(val enabled: Boolean) : MenuChange

    data class Choice(val index: Int) : MenuChange

    data class Time(val seconds: Int, val timeOfDay: Boolean) : MenuChange

    data class Number(val value: Double, val integer: Boolean, val input: Boolean) : MenuChange

    data class Slider(val value: Float) : MenuChange

    data object Press : MenuChange

    /** A typed value; it goes to the watch as text, an integer or a decimal depending on [keyboard]. */
    data class Typed(val text: String, val keyboard: TextKeyboard) : MenuChange

    /**
     * Changes a reorderable list. Like the original app: a move sends only [position] (zero based); removing sends
     * only `delete = true`, and adding an available entry only `delete = false`.
     */
    data class Reorder(val position: Int? = null, val delete: Boolean? = null) : MenuChange
}
