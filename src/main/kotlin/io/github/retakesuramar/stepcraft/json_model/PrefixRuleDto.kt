package io.github.retakesuramar.stepcraft.json_model

import kotlinx.serialization.Serializable

@Serializable
data class PrefixRuleDto(
    val groupDimension: String,
    val group: String,
    val prefix: String
)
