import java.lang.foreign.*
import java.lang.invoke.MethodHandle
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import kotlin.reflect.KClass

@Target(AnnotationTarget.CLASS)
annotation class dylib(val lib_path: String = "")

@Target(AnnotationTarget.FUNCTION)
annotation class extern(val function_name: String)

val linker = Linker.nativeLinker()

inline fun <reified T: Any> bind(): T {
    val klass = T::class.java
    val dynlib_annotation = klass.getAnnotation(dylib::class.java) ?: error("interface ${klass.simpleName} must be annotated with @dylib(lib_path)")
    val dynlib_path = dynlib_annotation.lib_path
    val arena = Arena.ofAuto()
    val symbol_lookup = when (dynlib_path) {
        "" ->  linker.defaultLookup() // lookup in standard c libraries like libc
        else -> SymbolLookup.libraryLookup(dynlib_path, arena)
    }
    return Proxy.newProxyInstance(
        klass.classLoader,
        arrayOf(klass),
        InvocationHandler { proxy, method, args -> 
            val extern_function_name = when (val extern_annotation = method.getAnnotation(extern::class.java))  {
                null -> method.name
                else -> extern_annotation.function_name
            }
            val symbol = symbol_lookup.find(extern_function_name).orElseThrow { error("extern function '$extern_function_name' not found in $dynlib_path") }
            val return_layout = value_layout(method.returnType)
            val arg_layouts = method.parameterTypes.map(::value_layout).toTypedArray()
            val descriptor = FunctionDescriptor.of(return_layout, *arg_layouts)
            val handle = linker.downcallHandle(symbol, descriptor)
            Arena.ofConfined().use { temp_arena ->
                val args = native_args(method, args ?: emptyArray(), temp_arena)
                return@InvocationHandler handle.invokeWithArguments(*args)
            }
        }
    ) as T
}

fun value_layout(type: Class<*>): ValueLayout = when (type) {
    Boolean::class.java -> ValueLayout.JAVA_BOOLEAN
    Char::class.java -> ValueLayout.JAVA_BYTE
    Short::class.java -> ValueLayout.JAVA_SHORT
    Int::class.java -> ValueLayout.JAVA_INT
    Long::class.java -> ValueLayout.JAVA_LONG // long, long long, size_t
    Float::class.java -> ValueLayout.JAVA_FLOAT
    Double::class.java -> ValueLayout.JAVA_DOUBLE
    String::class.java -> ValueLayout.ADDRESS // char*, int**, struct Point*
    else -> error("unsupported kotlin type for FFM binding ${type.simpleName}")
}

fun native_args(
    method: Method,
    args: Array<Any?>,
    arena: Arena,
): Array<Any> = args.mapIndexed { idx, arg -> 
    val param_type = method.parameterTypes[idx]
    when (param_type) {
        Boolean::class.java,
        Char::class.java,
        Short::class.java,
        Int::class.java,
        Long::class.java,
        Float::class.java,
        Double::class.java -> arg as Any
        String::class.java -> {
            val s = arg as? String
            if (s == null) error("arg for C string in function ${method.name} at index $idx cannot be null")
            arena.allocateUtf8String(arg)
        }
        else -> error("unsupported arg type '${param_type.simpleName}'")
    }
}.toTypedArray()
