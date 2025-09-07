package io.github.retakesuramar.stepcraft

import io.klogging.Level
import io.klogging.noCoLogger
import io.klogging.config.loggingConfiguration

fun configureLogging() {
    loggingConfiguration {
        kloggingMinLogLevel(Level.ERROR)
        minDirectLogLevel(Level.DEBUG)
        sink("debug", eventSender = {
            for (event in it) {
                println(event.message)
            }
        })
        logging {
            fromMinLevel(Level.DEBUG) {toSink("debug")}
        }
    }
}

fun getLogger(customName: String) = noCoLogger(customName)
fun getLogger(obj: Any) = noCoLogger(obj::class.simpleName!!)
