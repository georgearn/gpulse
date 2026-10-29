package app.pulse.core.model

/** Settings for the map behind a run's route; the app sets the token at start-up (it comes from local.properties). */
object MapConfig {
    @Volatile
    var token: String = ""
}
