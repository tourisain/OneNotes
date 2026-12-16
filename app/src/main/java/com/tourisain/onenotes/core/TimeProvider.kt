package com.tourisain.onenotes.core

import javax.inject.Inject

class TimeProvider @Inject constructor() {
    fun now(): Long = System.currentTimeMillis()
}
