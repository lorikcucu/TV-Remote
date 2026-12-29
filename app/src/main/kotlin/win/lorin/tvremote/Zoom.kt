package win.lorin.tvremote

/** The zoom levels the phone's − and + go through, in percent. 100 is how the page first opens. */
object Zoom {
    private val steps = listOf(50, 67, 75, 80, 90, 100, 110, 125, 150, 175, 200, 250, 300, 400)

    fun up(from: Int) = steps.firstOrNull { it > from } ?: from

    fun down(from: Int) = steps.lastOrNull { it < from } ?: from
}
