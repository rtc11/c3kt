import java.lang.foreign.*
import java.lang.invoke.MethodHandle

fun main () {
    strlen("hello world")
    add(34, 35)
}

// call strlen from C stdlib
fun strlen(s: String) {
    val linker = Linker.nativeLinker()
    val stdlib = linker.defaultLookup()
    val strlen_symbol = stdlib.find("strlen").get()
    val strlen_desc = FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    val strlen = linker.downcallHandle(strlen_symbol, strlen_desc)
    val arena = Arena.ofConfined()
    val str = arena.allocateUtf8String(s)
    val len =  strlen.invoke(str)
    println("String length: $len")
}

// call add from the custom c3 "lib"
fun add(a: Int, b: Int) {
    val arena = Arena.ofConfined()
    val lib = SymbolLookup.libraryLookup(nob.path("out/lib.dylib"), arena)
    val add = lib.find("add").get()
    val add_desc = FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT)
    val linker = Linker.nativeLinker()
    val add_handle = linker.downcallHandle(add, add_desc)
    val res = add_handle.invoke(a, b)
    println("Result from c: $res")
}

