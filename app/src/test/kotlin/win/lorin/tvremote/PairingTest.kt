package win.lorin.tvremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingTest {
    private var saved = emptySet<String>()
    private var time = 0L
    private val pairing = Pairing({ saved }, { saved = it }, { time }).apply { showing = true }
    private fun wrong() = if (pairing.pin == "000000") "111111" else "000000"

    @Test
    fun aPinPairsOnePhone() {
        val pin = pairing.pin
        val result = pairing.tryPin(pin) as Pairing.Result.Ok
        assertTrue(pairing.knows(result.token))
        assertNotEquals(pin, pairing.pin)
        pairing.forgetAll()
        assertFalse(pairing.knows(result.token))
        assertFalse(pairing.knows(""))
    }

    @Test
    fun noPinWorksWhileTheTvDoesNotShowIt() {
        val pin = pairing.pin
        pairing.showing = false
        repeat(Pairing.MAX_FAILURES + 1) { assertEquals(Pairing.Result.Hidden, pairing.tryPin(pin)) }
        assertEquals(emptySet<String>(), saved)
        pairing.showing = true
        assertTrue(pairing.tryPin(pin) is Pairing.Result.Ok)
    }

    @Test
    fun guessingLocksPairing() {
        repeat(Pairing.MAX_FAILURES - 1) { assertEquals(Pairing.Result.Wrong, pairing.tryPin(wrong())) }
        assertEquals(Pairing.Result.Locked, pairing.tryPin(wrong()))
        assertEquals(Pairing.Result.Locked, pairing.tryPin(pairing.pin))
        time += Pairing.LOCK_MS
        assertTrue(pairing.tryPin(pairing.pin) is Pairing.Result.Ok)
    }
}
