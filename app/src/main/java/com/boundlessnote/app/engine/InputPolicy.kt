package com.boundlessnote.app.engine

import com.boundlessnote.app.model.EditorTool

enum class InputDeviceKind {
    STYLUS,
    STYLUS_ERASER,
    FINGER,
    MOUSE
}

enum class TouchIntent {
    IGNORE_PALM,
    DRAW_PEN,
    ERASE,
    DRAW_TAPE,
    LASSO,
    DRAW_FRAME,
    CONNECTOR,
    TEXT_TOOL,
    STICKY_TOOL,
    EYEDROPPER,
    FINGER_NAVIGATE_OR_INTERACT
}

/**
 * Pure input routing & stylus-first palm protection policy for Huawei Android tablets + M-Pencil.
 *
 * IMPORTANT: Never reject fingers based on raw MotionEvent.getSize() or getTouchMajor(),
 * because Huawei / Goodix touch sensors frequently report large or uncalibrated size values (>= 0.25)
 * for normal fingertips. Instead, palm protection relies strictly on:
 * 1) Active stylus pointer exclusivity (while stylus is down, all finger contacts are ignored)
 * 2) Fresh-timestamped stylus hover / lift proximity window (never an untimed boolean that can stick!)
 * 3) Palm-first mid-gesture stylus takeover with accidental pan rollback when stylus lands within 240ms
 */
object InputRoutingPolicy {

    const val STYLUS_HOVER_PALM_SUPPRESS_MS = 180L
    const val STYLUS_UP_PALM_SUPPRESS_MS = 150L
    const val PALM_TAKEOVER_ROLLBACK_WINDOW_MS = 240L

    fun shouldSuppressFingerForStylusProximity(
        device: InputDeviceKind,
        nowMs: Long,
        lastStylusHoverMs: Long,
        lastStylusUpMs: Long
    ): Boolean {
        if (device != InputDeviceKind.FINGER) return false
        if (lastStylusHoverMs > 0L && (nowMs - lastStylusHoverMs) in 0L..STYLUS_HOVER_PALM_SUPPRESS_MS) {
            return true
        }
        if (lastStylusUpMs > 0L && (nowMs - lastStylusUpMs) in 0L..STYLUS_UP_PALM_SUPPRESS_MS) {
            return true
        }
        return false
    }

    fun shouldRollbackPalmPanOnStylusTakeover(
        fingerDownMs: Long,
        stylusDownMs: Long,
        totalPanDistPx: Float
    ): Boolean {
        val dt = stylusDownMs - fingerDownMs
        return dt in 0L..PALM_TAKEOVER_ROLLBACK_WINDOW_MS && totalPanDistPx <= 140f
    }

    fun resolvePrimaryIntent(
        device: InputDeviceKind,
        activeTool: EditorTool,
        fingerWritingEnabled: Boolean,
        spaceBarHeld: Boolean,
        suppressFingerNearStylus: Boolean
    ): TouchIntent {
        if (spaceBarHeld && device != InputDeviceKind.STYLUS && device != InputDeviceKind.STYLUS_ERASER) {
            return TouchIntent.FINGER_NAVIGATE_OR_INTERACT
        }

        if (device == InputDeviceKind.STYLUS_ERASER) {
            return TouchIntent.ERASE
        }

        if (device == InputDeviceKind.STYLUS) {
            return when (activeTool) {
                EditorTool.PEN, EditorTool.SHAPE, EditorTool.HAND -> TouchIntent.DRAW_PEN
                EditorTool.ERASER -> TouchIntent.ERASE
                EditorTool.TAPE -> TouchIntent.DRAW_TAPE
                EditorTool.LASSO -> TouchIntent.LASSO
                EditorTool.FRAME -> TouchIntent.DRAW_FRAME
                EditorTool.CONNECTOR -> TouchIntent.CONNECTOR
                EditorTool.TEXT -> TouchIntent.TEXT_TOOL
                EditorTool.STICKY -> TouchIntent.STICKY_TOOL
                EditorTool.EYEDROPPER -> TouchIntent.EYEDROPPER
            }
        }

        if (device == InputDeviceKind.FINGER && suppressFingerNearStylus) {
            return TouchIntent.IGNORE_PALM
        }

        // Default "笔写手滑" mode: finger scrolls/pans canvas & pinches to zoom,
        // while explicit selection/placement tools (including Lasso box/circle select) work with both stylus and finger.
        if (!fingerWritingEnabled && device == InputDeviceKind.FINGER) {
            return when (activeTool) {
                EditorTool.EYEDROPPER -> TouchIntent.EYEDROPPER
                EditorTool.LASSO -> TouchIntent.LASSO
                EditorTool.CONNECTOR -> TouchIntent.CONNECTOR
                EditorTool.TEXT -> TouchIntent.TEXT_TOOL
                EditorTool.STICKY -> TouchIntent.STICKY_TOOL
                else -> TouchIntent.FINGER_NAVIGATE_OR_INTERACT
            }
        }

        return when (activeTool) {
            EditorTool.PEN, EditorTool.SHAPE -> TouchIntent.DRAW_PEN
            EditorTool.ERASER -> TouchIntent.ERASE
            EditorTool.TAPE -> TouchIntent.DRAW_TAPE
            EditorTool.LASSO -> TouchIntent.LASSO
            EditorTool.FRAME -> TouchIntent.DRAW_FRAME
            EditorTool.CONNECTOR -> TouchIntent.CONNECTOR
            EditorTool.TEXT -> TouchIntent.TEXT_TOOL
            EditorTool.STICKY -> TouchIntent.STICKY_TOOL
            EditorTool.EYEDROPPER -> TouchIntent.EYEDROPPER
            EditorTool.HAND -> TouchIntent.FINGER_NAVIGATE_OR_INTERACT
        }
    }
}
