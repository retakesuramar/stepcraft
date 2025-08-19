package io.github.retakesuramar.stepcraft.domain_model

data class LibraryConfigDO(
    val fileStructureVersion: Int,
    val songs: List<Song>,
    val stockVideoPackDependencies: Map<String,String>,
    val defaultGroupDimension: String
)
