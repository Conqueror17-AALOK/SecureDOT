package com.metawiz.securedot

import com.metawiz.securedot.data.Options
import com.metawiz.securedot.data.Protection
import com.metawiz.securedot.service.floatingState
import com.metawiz.securedot.ui.components.DotState.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FloatingStateTest {
    private val notifications = Options(mode = Protection.NOTIFICATIONS)
    private val screen = Options(mode = Protection.SCREEN)

    @Test fun idleOnLauncherInEitherMode() {
        for (options in listOf(notifications, screen)) {
            assertEquals(IDLE, floatingState(options, true, IDLE, IDLE))
            assertEquals(ANALYZING, floatingState(options, true, IDLE, ANALYZING))
            assertEquals(DANGER, floatingState(options, true, IDLE, DANGER))
        }
    }

    @Test fun lockPauseAndUnpinHideEvenDuringWarnings() {
        assertNull(floatingState(screen, false, DANGER, DANGER))
        assertNull(floatingState(notifications.copy(live = false), true, DANGER, IDLE))
        assertNull(floatingState(screen.copy(pinMascot = false), true, IDLE, IDLE))
        assertNull(floatingState(Options(mode = Protection.OFF), true, DANGER, IDLE))
    }

    @Test fun notificationColorsRespectModeAndWarningPriority() {
        assertEquals(ANALYZING, floatingState(notifications, true, ANALYZING, IDLE))
        assertEquals(DANGER, floatingState(notifications, true, DANGER, ANALYZING))
        assertEquals(DANGER, floatingState(notifications, true, ANALYZING, DANGER))
        assertEquals(IDLE, floatingState(screen, true, DANGER, IDLE))
    }
}
