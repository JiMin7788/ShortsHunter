// Reflection test runner for the JUnit shim. Usage: kotlin -cp <classes> RunnerKt <TestClass>...
import java.lang.reflect.InvocationTargetException

fun main(args: Array<String>) {
    var passed = 0
    val failures = mutableListOf<String>()
    for (name in args) {
        val cls = Class.forName(name)
        val tests = cls.methods.filter { it.isAnnotationPresent(org.junit.Test::class.java) }.sortedBy { it.name }
        val befores = cls.methods.filter { it.isAnnotationPresent(org.junit.Before::class.java) }
        for (m in tests) {
            val inst = cls.getDeclaredConstructor().newInstance()
            try {
                befores.forEach { it.invoke(inst) }
                m.invoke(inst)
                passed++
            } catch (e: InvocationTargetException) {
                failures += "${cls.simpleName}.${m.name}: ${e.targetException}"
            }
        }
    }
    println("TESTS passed=$passed failed=${failures.size}")
    failures.forEach { println("  FAIL $it") }
    if (failures.isNotEmpty()) kotlin.system.exitProcess(1)
}
