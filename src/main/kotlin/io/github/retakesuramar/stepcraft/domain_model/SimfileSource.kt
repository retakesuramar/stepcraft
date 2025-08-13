package io.github.retakesuramar.stepcraft.domain_model

import java.nio.file.Path

sealed class SimfileSource {
    data class ZivSource(val zivId: Int) : SimfileSource()
    data class DdrukSource(val packName: String, val songName: String) : SimfileSource()

    fun getStockroomDirectoryRelativePath() = when (this) {
        is ZivSource -> Path.of(this.zivId.toString())
        is DdrukSource -> Path.of(this.packName).resolve(this.songName)
    }
}
