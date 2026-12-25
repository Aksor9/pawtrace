package org.pawtrace.core.common

import org.junit.jupiter.api.Test
import java.lang.reflect.Constructor
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AppErrorTest {
    /** All of them, also those that nobody remembers to write in a test. */
    private val errors: List<AppError> =
        AppError::class.java.declaredClasses
            .filter { AppError::class.java.isAssignableFrom(it) }
            .map { type ->
                val single = type.declaredFields.find { it.name == "INSTANCE" }
                val error = single?.get(null) ?: type.constructors.single { it.parameterCount == 1 }.let(::create)
                error as AppError
            }

    private fun create(constructor: Constructor<*>): Any =
        constructor.newInstance(if (constructor.parameterTypes.single() == Int::class.java) 1 else "x")

    @Test
    fun `each error has a code of its own, with the shape that the messages use`() {
        val repeated = errors.groupBy { it.code }.filterValues { it.size > 1 }
        assertEquals(emptyMap(), repeated)
        assertEquals(emptyList(), errors.filterNot { it.code matches Regex("[A-Z]{3}-\\d{3}") })
        assertTrue(AppError.PublicChannel in errors, "The list has the errors")
    }

    @Test
    fun `the code gives the key of the message`() = assertEquals("error_con_001", AppError.NotConnected.messageKey)
}
