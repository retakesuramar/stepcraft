package io.github.retakesuramar.stepcraft.json_model

import kotlinx.serialization.Serializable

@Serializable
data class LibraryConfigDto(
    val schemaVersion: Int,
    val songs: List<SongDto>,
    val stockVideoPackDependencies: Map<String,String> = emptyMap(),
    val prefixRules: List<PrefixRuleDto> = emptyList(),
    val defaultGroupDimension: String
)
