package app.pulse.feature.settings

internal data class LanguageOption(val tag: String, val nativeName: String)

internal val languageOptions = listOf(
    LanguageOption("en", "English"),
    LanguageOption("de", "Deutsch"),
    LanguageOption("fr", "Français"),
    LanguageOption("ru", "Русский"),
    LanguageOption("uk", "Українська"),
    LanguageOption("tr", "Türkçe"),
)
