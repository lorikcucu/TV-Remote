package win.lorin.tvremote

import java.security.SecureRandom

/** Decides which phones may control the TV: a PIN once, then a saved token per phone. */
class Pairing(
    private val load: () -> Set<String>,
    private val save: (Set<String>) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val random = SecureRandom()
    private var failures = 0
    private var lockedUntil = 0L

    var pin: String = newPin()
        private set

    /** True while the TV shows the PIN. At any other time no PIN is accepted, so nobody can guess unnoticed. */
    @Volatile
    var showing = false

    sealed interface Result {
        data class Ok(val token: String) : Result
        data object Wrong : Result
        data object Locked : Result
        data object Hidden : Result
    }

    @Synchronized
    fun knows(token: String): Boolean = token.isNotEmpty() && token in load()

    @Synchronized
    fun tryPin(candidate: String): Result {
        if (!showing) return Result.Hidden
        if (now() < lockedUntil) return Result.Locked
        if (candidate != pin) {
            if (++failures >= MAX_FAILURES) {
                failures = 0
                lockedUntil = now() + LOCK_MS
                pin = newPin()
                return Result.Locked
            }
            return Result.Wrong
        }
        failures = 0
        pin = newPin() // each PIN pairs one phone
        val token = ByteArray(24).also(random::nextBytes).joinToString("") { "%02x".format(it) }
        save(load() + token)
        return Result.Ok(token)
    }

    @Synchronized
    fun forgetAll() = save(emptySet())

    private fun newPin() = "%06d".format(random.nextInt(1_000_000))

    companion object {
        const val MAX_FAILURES = 5
        const val LOCK_MS = 60_000L
    }
}
