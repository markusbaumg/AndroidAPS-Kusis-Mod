package app.aaps.kusi.whatif.engine.fakes

import java.lang.reflect.Proxy

/**
 * A stand-in for an interface that must never be called. Any call fails loudly with the interface and
 * method name, so a dependency the AAPS code starts to use in a later version shows up at once instead of
 * returning a silent default (DESIGN 4.2). Used with Kotlin delegation: `object : X by strict<X>() { ... }`.
 */
inline fun <reified T : Any> strict(): T = strict(T::class.java)

fun <T : Any> strict(c: Class<T>): T = c.cast(Proxy.newProxyInstance(c.classLoader, arrayOf(c)) { proxy, m, args ->
    when (m.name) {
        "toString" -> "strict ${c.simpleName}"
        "hashCode" -> System.identityHashCode(proxy)
        "equals"   -> proxy === args?.getOrNull(0)
        else       -> throw StrictCallException("what-if: unexpected call ${c.simpleName}.${m.name}")
    }
})

/** Thrown by a strict fake: the AAPS code asked for an input the replay does not provide. */
class StrictCallException(message: String) : UnsupportedOperationException(message)
