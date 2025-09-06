package io.github.retakesuramar.stepcraft.domain_model

sealed class SimfileSource {
    data class ZivSource(val zivId: Int) : SimfileSource()
    data class ZivCustomSource(val zivId: Int) : SimfileSource()
    data class DdrukSource(val packName: String, val songName: String) : SimfileSource()

    fun getStockroomDirectoryName() = when (this) {
        is ZivSource -> "ziv-${this.zivId}"
        is ZivCustomSource -> "zivcustom-${this.zivId}"
        is DdrukSource -> "ddruk-${this.packName.replace(" ","")}-${this.songName.replace(" ","")}"
    }
}
