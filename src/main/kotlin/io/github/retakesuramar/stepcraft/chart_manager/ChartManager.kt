package io.github.retakesuramar.stepcraft.chart_manager

import io.github.retakesuramar.stepcraft.domain_model.SongManipulations
import io.github.retakesuramar.stepcraft.enums.ChartFormat
import io.github.retakesuramar.stepcraft.getLogger
import java.nio.file.Files
import java.nio.file.Path

class ChartManager {
    private val logger = getLogger(this)

    fun applyManipulations(
        songId: String,
        songDirectory: Path,
        songManipulations: SongManipulations
    ): Boolean {
        val bestChart = BestFileFinder.getBestChartFile(songDirectory)
        if (bestChart == null) {
            logger.error("Cannot proceed, as $songId has missing or duplicate chart")
            return false
        }
        val (chartFile, chartFormat) = bestChart.let {
            val (chartFile, chartFormat) = it
            if (chartFormat == ChartFormat.DWI) {
                val newChartFile = DwiToSmConverter.convertDwiToSm(chartFile)
                Pair(newChartFile, ChartFormat.SM)
            } else it
        }

        return false // FIXME
    }
}
