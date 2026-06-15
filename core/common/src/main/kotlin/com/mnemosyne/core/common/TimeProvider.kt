package com.mnemosyne.core.common

/**
 * Abstraction over the system clock so that domain logic and tests
 * never depend on [System.currentTimeMillis] directly.
 */
interface TimeProvider {
    fun nowMillis(): Long
}

class SystemTimeProvider : TimeProvider {
    override fun nowMillis(): Long = System.currentTimeMillis()
}
