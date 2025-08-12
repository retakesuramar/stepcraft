package io.github.retakesuramar.stepcraft.domain_model

sealed class SimfileSource {
    data class ZivSource(val zivId: Int) : SimfileSource()
    data class DdrukSource(val packName: String, val songName: String) : SimfileSource()
}