package scratchpad.shared.settings

/** Body font size in sp, with the limits and steps used by the zoom shortcuts. */
object FontSize {
    const val DEFAULT = 14
    const val MIN = 8
    const val MAX = 48

    fun clamp(n: Int): Int = n.coerceIn(MIN, MAX)

    fun bigger(n: Int): Int = clamp(n + 1)

    fun smaller(n: Int): Int = clamp(n - 1)

    fun reset(): Int = DEFAULT
}
