package win.lorin.tvremote

/** How far the TV remote's arrows move the cursor, in dp: one short step at first, then faster the longer they are held. */
object Glide {
    const val STEP = 12f
    const val SCROLL_STEP = 60f // a page needs a bigger one: it ignores the start of every scroll

    private const val WAIT_MS = 200L // so that a short press is a single step
    private const val SPEED_UP_MS = 1_000f
    private const val SLOW = 200f
    private const val FAST = 900f

    /** In dp per second. */
    fun speed(heldMs: Long): Float {
        if (heldMs < WAIT_MS) return 0f
        return SLOW + (FAST - SLOW) * ((heldMs - WAIT_MS) / SPEED_UP_MS).coerceAtMost(1f)
    }
}
