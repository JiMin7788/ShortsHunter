// Minimal JUnit4-compatible shim so app/src/test compiles and runs with bare kotlinc
// in sandboxes without Maven access. NOT used by the real Gradle build.
// Supported: @Test, @Before, Assert.{assertEquals,assertTrue,assertFalse,assertNull,assertNotNull,assertSame,fail}.
package org.junit

@Target(AnnotationTarget.FUNCTION) @Retention(AnnotationRetention.RUNTIME) annotation class Test
@Target(AnnotationTarget.FUNCTION) @Retention(AnnotationRetention.RUNTIME) annotation class Before

object Assert {
    @JvmStatic fun fail(message: String? = null): Nothing = throw AssertionError(message ?: "fail")
    @JvmStatic fun assertTrue(condition: Boolean) { if (!condition) fail("expected true") }
    @JvmStatic fun assertTrue(message: String?, condition: Boolean) { if (!condition) fail(message) }
    @JvmStatic fun assertFalse(condition: Boolean) { if (condition) fail("expected false") }
    @JvmStatic fun assertFalse(message: String?, condition: Boolean) { if (condition) fail(message) }
    @JvmStatic fun assertNull(actual: Any?) { if (actual != null) fail("expected null, was <$actual>") }
    @JvmStatic fun assertNull(message: String?, actual: Any?) { if (actual != null) fail(message) }
    @JvmStatic fun assertNotNull(actual: Any?) { if (actual == null) fail("expected not null") }
    @JvmStatic fun assertNotNull(message: String?, actual: Any?) { if (actual == null) fail(message) }
    @JvmStatic fun assertSame(expected: Any?, actual: Any?) { if (expected !== actual) fail("expected same <$expected> was <$actual>") }
    @JvmStatic fun assertEquals(expected: Any?, actual: Any?) { if (expected != actual) fail("expected <$expected> but was <$actual>") }
    @JvmStatic fun assertEquals(message: String?, expected: Any?, actual: Any?) { if (expected != actual) fail("$message: expected <$expected> but was <$actual>") }
    @JvmStatic fun assertEquals(expected: Long, actual: Long) { if (expected != actual) fail("expected <$expected> but was <$actual>") }
    @JvmStatic fun assertEquals(message: String?, expected: Long, actual: Long) { if (expected != actual) fail("$message: expected <$expected> but was <$actual>") }
    @JvmStatic fun assertEquals(expected: Double, actual: Double, delta: Double) { if (kotlin.math.abs(expected - actual) > delta) fail("expected <$expected> but was <$actual>") }
    @JvmStatic fun assertEquals(expected: Float, actual: Float, delta: Float) { if (kotlin.math.abs(expected - actual) > delta) fail("expected <$expected> but was <$actual>") }
}
