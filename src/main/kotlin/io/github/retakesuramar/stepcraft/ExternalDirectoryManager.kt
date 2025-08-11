package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.json_model.VideoSourceDto
import java.nio.file.Files
import java.nio.file.Path

class ExternalDirectoryManager(
    songsOutputDirectoryPathString: String,
    stockVideoDirectoryPathString: String?
) {
    private val songsOutputDirectory = Path.of(songsOutputDirectoryPathString)
    private val stockVideoDirectory = stockVideoDirectoryPathString?.let{Path.of(it)}

    fun getStockVideo(videoSourceDto: VideoSourceDto) = if ((stockVideoDirectory != null) && (videoSourceDto.videoPack != null) && (videoSourceDto.videoName != null)) {
        stockVideoDirectory.resolve(videoSourceDto.videoPack).resolve(videoSourceDto.videoName)
    } else null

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
}
