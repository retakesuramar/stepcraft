package io.github.retakesuramar.stepcraft.json_model

import kotlinx.serialization.Serializable

@Serializable
data class LibraryConfigDto(
    val schemaVersion: Int,
    val fileStructureVersion: Int,
    val songs: List<SongDto>,
    val defaultGroupDimension: String
)
