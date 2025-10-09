import java.lang.foreign.*
import java.lang.invoke.MethodHandle

@dylib
interface stdlib {
    fun strlen(str: String): Long
}

@dylib("out/lib.dylib")
interface c3lib {
    fun add(a: Int, b: Int): Int
}

fun main () {
    val stdlib = bind<stdlib>()
    println(stdlib.strlen("hello"))

    val c3lib = bind<c3lib>()
    println(c3lib.add(34, 35))
}

