package com.metawiz.securedot

import com.metawiz.securedot.service.NotificationSignal
import com.metawiz.securedot.ui.components.DotState
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationSignalTest {
    private val signal = NotificationSignal()

    @Test fun warningTakesPriorityUntilCleared() {
        assertEquals(DotState.IDLE, signal.state.value)
        signal.busy("a", true)
        signal.busy("b", true)
        signal.busy("a", false)
        assertEquals(DotState.ANALYZING, signal.state.value)
        signal.warning(true)
        signal.busy("b", false)
        signal.busy("c", true)
        assertEquals(DotState.DANGER, signal.state.value)
        signal.warning(false)
        assertEquals(DotState.ANALYZING, signal.state.value)
        signal.busy("c", false)
        assertEquals(DotState.IDLE, signal.state.value)
    }

    @Test fun disablingChecksClearsOutstandingWorkAndAlerts() {
        signal.busy("a", true)
        signal.warning(true)
        signal.clear()
        signal.warning(false)
        assertEquals(DotState.IDLE, signal.state.value)
    }
}
