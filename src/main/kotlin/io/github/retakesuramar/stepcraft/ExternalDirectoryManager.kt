package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.domain_model.SimfileSource
import io.github.retakesuramar.stepcraft.domain_model.VideoSource
import io.github.retakesuramar.stepcraft.domain_model.VideoSourceOrigin
import io.github.retakesuramar.stepcraft.json_model.VideoSourceDto
import java.nio.file.Files
import java.nio.file.Path

class ExternalDirectoryManager(
    songsOutputDirectoryPathString: String,
    stockVideoDirectoryPathString: String?
) {
    private val songsOutputDirectory = Path.of(songsOutputDirectoryPathString)
    private val stockVideoDirectory = stockVideoDirectoryPathString?.let{Path.of(it)}

    fun getStockVideo(videoSourceOrigin: VideoSourceOrigin.StockVideoSource)
        = stockVideoDirectory?.resolve(videoSourceOrigin.videoPack)?.resolve(videoSourceOrigin.videoName)

    fun firstExistingSongDirectory(
        songDirectoryPairs: List<Pair<String,String>> // (group,id)
    ) : String? {
        for ((group,id) in songDirectoryPairs) {
            val existingSongDirectory = songsOutputDirectory.resolve(group).resolve(id)
            if (Files.exists(existingSongDirectory)) {
                return id
            }
        }
        return null
    }

    fun firstExistingSongDirectory(
        songDirectoryStructure: Map<String,Pair<String, SimfileSource>>
    ) : String? {
        for ((group, idAndSource) in songDirectoryStructure) {
            val (id, _) = idAndSource
            val existingSongDirectory = songsOutputDirectory.resolve(group).resolve(id)
            if (Files.exists(existingSongDirectory)) {
                return id
            }
        }
        return null
    }
}
