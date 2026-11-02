package app.pulse.feature.home

import app.pulse.core.model.HealthFeature

internal const val BLOCK_HERO = "hero"
internal const val BLOCK_WEEK = "week"
internal const val BLOCK_RECENT = "recent"
private const val TILE_PREFIX = "tile:"

internal fun tileKey(feature: HealthFeature) = TILE_PREFIX + feature.name

internal fun featureOfBlock(key: String): HealthFeature? =
    key.takeIf { it.startsWith(TILE_PREFIX) }?.removePrefix(TILE_PREFIX)?.let { name -> HealthFeature.entries.firstOrNull { it.name == name } }

/** The blocks of Home in their usual order: the hero, a tile for each switched-on feature, the week, recent workouts. */
internal fun defaultBlocks(features: Set<HealthFeature>): List<String> =
    listOf(BLOCK_HERO) + HealthFeature.entries.filter { it in features }.map(::tileKey) + listOf(BLOCK_WEEK, BLOCK_RECENT)

/** The user's order applied to the blocks that exist now: unknown keys drop out, new ones follow at the end. */
internal fun orderedBlocks(features: Set<HealthFeature>, stored: List<String>): List<String> {
    val available = defaultBlocks(features)
    val kept = stored.filter { it in available }.distinct()
    return kept + available.filter { it !in kept }
}
