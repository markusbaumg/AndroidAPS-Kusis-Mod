package app.aaps.kusi.whatif.engine.fakes

import app.aaps.core.interfaces.logging.AAPSLogger
import java.lang.reflect.Proxy

/** Logger that drops everything (the plugin logs on every run). Answers every call with nothing. */
fun quietLogger(): AAPSLogger = AAPSLogger::class.java.cast(Proxy.newProxyInstance(AAPSLogger::class.java.classLoader, arrayOf(AAPSLogger::class.java)) { proxy, m, args ->
    when (m.name) {
        "toString" -> "quiet logger"
        "hashCode" -> System.identityHashCode(proxy)
        "equals"   -> proxy === args?.getOrNull(0)
        else       -> null
    }
})
