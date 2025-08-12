package io.github.retakesuramar.stepcraft.domain_model

import io.github.retakesuramar.stepcraft.enums.ChartFormat
import kotlinx.serialization.Serializable

@Serializable
data class ConvertChart(
    val convertFrom: ChartFormat,
    val convertTo: ChartFormat
)
