package io.github.retakesuramar.stepcraft.json_model

import io.github.retakesuramar.stepcraft.json_model.SimfileSourceType
import kotlinx.serialization.Serializable

@Serializable
data class SimfileSourceDto(
    val sourceType: SimfileSourceType,
    val zivId: Int?,
    val ddrukPackName: String?,
    val ddrukSongName: String?
)
