package com.metawiz.securedot.service

import com.metawiz.securedot.data.Options
import com.metawiz.securedot.data.Protection
import com.metawiz.securedot.ui.components.DotState

/** The pinned window only needs a color. It never needs the foreground app or its text. */
fun floatingState(
    options: Options?,
    unlocked: Boolean,
    notification: DotState,
    manual: DotState,
): DotState? {
    if (!unlocked || options == null || !options.live || !options.pinMascot ||
        options.mode == Protection.OFF) return null
    if (options.mode != Protection.NOTIFICATIONS) return manual
    return when {
        notification == DotState.DANGER || manual == DotState.DANGER -> DotState.DANGER
        notification == DotState.ANALYZING -> DotState.ANALYZING
        else -> manual
    }
}
