package io.github.retakesuramar.stepcraft

import io.klogging.NoCoLogger

private fun getQuotedArg(originalArg: String): String {
    val argContent = originalArg.replace("\\", "\\\\").replace("\"", "\\\"")
    return "\"$argContent\""
}

fun commandToLoggableString(command: List<String>): String {
    val outputList = command.map {
        if (it.contains(" ") || it.startsWith("\"") || it.endsWith("\"")) {
            getQuotedArg(it)
        } else it
    }
    return outputList.joinToString(" ")
}
