package org.pawtrace.core.testing.contract

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * What every implementation of a port must do, checked by the same cases on the fake and on the real
 * adapter. It depends on no test runner, because the JVM modules use JUnit Jupiter and Robolectric
 * needs JUnit 4:
 *
 * ```
 * @TestFactory
 * fun contract() = SubjectRepositoryContract.cases { RoomSubjectRepository(database()) }
 *     .map { dynamicTest(it.name) { it.run() } }
 * ```
 */
public class PortContract<P : Any> internal constructor(
    define: Builder<P>.() -> Unit,
) {
    private val checks = Builder<P>().apply(define).checks

    /** The cases of the contract. Each one runs on its own implementation, made by [create]. */
    public fun cases(create: suspend TestScope.() -> P): List<ContractCase> =
        checks.map { (name, check) -> ContractCase(name) { runTest { check(create()) } } }

    internal class Builder<P> {
        val checks = LinkedHashMap<String, suspend TestScope.(P) -> Unit>()

        fun case(
            name: String,
            check: suspend TestScope.(P) -> Unit,
        ) {
            check(checks.put(name, check) == null) { "Repeated case: $name" }
        }
    }
}

public class ContractCase internal constructor(
    public val name: String,
    private val body: () -> Unit,
) {
    public fun run(): Unit = body()
}

internal fun <T> AppResult<T>.assertOk(): T = assertIs<AppResult.Ok<T>>(this).value

internal fun AppResult<*>.assertFails(expected: AppError) = assertEquals(AppResult.Err(expected), this)

/** The text of the error is free, but not its type. */
internal fun AppResult<*>.assertNotFound() = assertIs<AppError.NotFound>(assertIs<AppResult.Err>(this).error)
