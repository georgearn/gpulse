package app.pulse.core.model

data class NearbyWatch(
    val id: String,
    val name: String,
    val alreadyPaired: Boolean,
)

enum class PairingStage { Idle, Scanning, Bonding, Connected, Failed }

data class PairingState(
    val stage: PairingStage = PairingStage.Idle,
    val nearby: List<NearbyWatch> = emptyList(),
    val selected: NearbyWatch? = null,
    val error: String? = null,
)
