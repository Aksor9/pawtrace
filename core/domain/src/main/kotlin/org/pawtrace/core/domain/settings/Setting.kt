package org.pawtrace.core.domain.settings

/** Who can replace the global value of a setting (SDD Appendix A). */
public enum class OverrideLevel {
    NONE,
    ANIMAL,
    SPECIES,
}

/**
 * Declares one setting: its stable [key], its [default] and the values it accepts.
 *
 * The settings screen, the storage and the validation are all derived from these declarations, so a
 * new setting needs nothing more than one line in [Defaults].
 */
public sealed class Setting<T : Any>(
    public val key: String,
    public val default: T,
    public val overrideLevel: OverrideLevel,
) {
    public abstract fun accepts(value: T): Boolean

    /** Text form for storage and backups. It never depends on the language of the phone. */
    public open fun encode(value: T): String = value.toString()

    /** The value of a text form, or `null` if it is malformed or not accepted. */
    public fun decode(text: String): T? = parse(text)?.takeIf(::accepts)

    protected abstract fun parse(text: String): T?

    override fun toString(): String = key
}

public class IntSetting internal constructor(
    key: String,
    default: Int,
    public val range: IntRange,
    overrideLevel: OverrideLevel = OverrideLevel.NONE,
) : Setting<Int>(key, default, overrideLevel) {
    override fun accepts(value: Int): Boolean = value in range

    override fun parse(text: String): Int? = text.toIntOrNull()
}

public class DecimalSetting internal constructor(
    key: String,
    default: Double,
    public val range: ClosedFloatingPointRange<Double>,
) : Setting<Double>(key, default, OverrideLevel.NONE) {
    override fun accepts(value: Double): Boolean = value in range

    override fun parse(text: String): Double? = text.toDoubleOrNull()
}

public class ToggleSetting internal constructor(
    key: String,
    default: Boolean,
    overrideLevel: OverrideLevel = OverrideLevel.NONE,
) : Setting<Boolean>(key, default, overrideLevel) {
    override fun accepts(value: Boolean): Boolean = true

    override fun parse(text: String): Boolean? = text.toBooleanStrictOrNull()
}

/** One option out of a few. */
public class ChoiceSetting<E : Enum<E>> internal constructor(
    key: String,
    default: E,
    public val options: List<E>,
) : Setting<E>(key, default, OverrideLevel.NONE) {
    override fun accepts(value: E): Boolean = value in options

    override fun encode(value: E): String = value.name

    override fun parse(text: String): E? = options.find { it.name == text }
}

/** Any subset of some options. */
public class FlagsSetting<E : Enum<E>> internal constructor(
    key: String,
    default: Set<E>,
    public val options: List<E>,
) : Setting<Set<E>>(key, default, OverrideLevel.NONE) {
    override fun accepts(value: Set<E>): Boolean = options.containsAll(value)

    override fun encode(value: Set<E>): String = options.filter(value::contains).joinToString(",") { it.name }

    override fun parse(text: String): Set<E>? {
        val names = text.split(',').filter(String::isNotEmpty)
        val flags = names.mapNotNull { name -> options.find { it.name == name } }
        return if (flags.size == names.size) flags.toSet() else null
    }
}

/** An address on the internet. Only HTTPS is allowed (RNF-SEC-03). */
public class UrlSetting internal constructor(
    key: String,
    default: String,
) : Setting<String>(key, default, OverrideLevel.NONE) {
    override fun accepts(value: String): Boolean = HTTPS_URL.matches(value)

    override fun parse(text: String): String = text

    private companion object {
        val HTTPS_URL = Regex("""https://[^\s/]+(/\S*)?""")
    }
}

/** The identifier of something that comes with the app, such as a scenario. */
public class IdSetting internal constructor(
    key: String,
    default: String,
) : Setting<String>(key, default, OverrideLevel.NONE) {
    override fun accepts(value: String): Boolean = ID.matches(value)

    override fun parse(text: String): String = text

    private companion object {
        val ID = Regex("[a-z0-9-]{1,64}")
    }
}

/**
 * The tag of a language, such as `es`, or empty for that of the phone. The languages that the app has are in its
 * resources, so that a new one needs no code (RF-CFG-04).
 */
public class LanguageSetting internal constructor(
    key: String,
) : Setting<String>(key, default = "", OverrideLevel.NONE) {
    override fun accepts(value: String): Boolean = value.isEmpty() || TAG.matches(value)

    override fun parse(text: String): String = text

    private companion object {
        val TAG = Regex("[a-z]{2,3}(-[A-Za-z0-9]{2,8})*")
    }
}

/** Something that the app writes for itself. The user never sees it. */
public class MemoSetting internal constructor(
    key: String,
) : Setting<String>(key, default = "", OverrideLevel.NONE) {
    override fun accepts(value: String): Boolean = true

    override fun parse(text: String): String = text
}
