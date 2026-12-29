package com.kakao.taxi

internal object RustCore {
    val available by lazy {
        if (!BuildConfig.USE_RUST) return@lazy false
        try {
            System.loadLibrary("brief_core")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    private external fun heartRate(samples: LongArray): IntArray?
    private external fun sleepTotals(pairs: LongArray): LongArray?
    private external fun cardOrder(priorities: IntArray): IntArray?

    private inline fun <T> attempt(call: () -> T?): T? {
        if (!available) return null
        return try {
            call()
        } catch (_: UnsatisfiedLinkError) {
            null
        }
    }

    fun heart(samples: LongArray) = attempt { heartRate(samples) }
    fun sleep(pairs: LongArray) = attempt { sleepTotals(pairs) }
    fun rank(priorities: IntArray) = attempt { cardOrder(priorities) }
}
