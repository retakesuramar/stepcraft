package io.github.retakesuramar.stepcraft.domain_model

sealed class VideoSourceOrigin {
    data class HostedVideoSource(val url: String): VideoSourceOrigin()
    data class StockVideoSource(val videoPack: String, val videoName: String): VideoSourceOrigin()
    data class SimfileVideoSource(val simfileSource: SimfileSource): VideoSourceOrigin()
}
