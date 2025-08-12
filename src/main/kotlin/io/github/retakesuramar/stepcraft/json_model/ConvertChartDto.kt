package io.github.retakesuramar.stepcraft.json_model

import io.github.retakesuramar.stepcraft.enums.ChartFormat
import kotlinx.serialization.Serializable

@Serializable
data class ConvertChartDto(
    val convertFrom: ChartFormat,
    val convertTo: ChartFormat
)
