package com.metawiz.securedot.service

import com.metawiz.securedot.ui.components.DotState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Main-thread only. A warning takes priority over concurrent notification checks. */
class NotificationSignal {
    private val pending = mutableSetOf<String>()
    private val current = MutableStateFlow(DotState.IDLE)
    val state = current.asStateFlow()

    fun busy(key: String, analyzing: Boolean) {
        if (analyzing) pending.add(key) else pending.remove(key)
        if (current.value != DotState.DANGER) warning(false)
    }

    fun warning(visible: Boolean) {
        current.value = when {
            visible -> DotState.DANGER
            pending.isNotEmpty() -> DotState.ANALYZING
            else -> DotState.IDLE
        }
    }

    fun clear() {
        pending.clear()
        warning(false)
    }
}
