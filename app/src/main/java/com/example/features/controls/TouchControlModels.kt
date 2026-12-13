package com.example.features.controls

import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject

enum class ControlActionType(val label: String, val defaultKeyLabel: String) {
    JOYSTICK("Virtual Joystick", "Movement"),
    FORWARD("Forward", "W"),
    BACKWARD("Backward", "S"),
    LEFT("Strafe Left", "A"),
    RIGHT("Strafe Right", "D"),
    JUMP("Jump", "JUMP"),
    SNEAK("Sneak", "SNEAK"),
    SPRINT("Sprint", "SPRINT"),
    ATTACK("Attack / Primary", "PRI"),
    USE_ITEM("Use / Secondary", "SEC"),
    INVENTORY("Inventory", "INV"),
    DROP_ITEM("Drop Item", "DROP"),
    CHAT("Chat", "CHAT"),
    PAUSE("Pause / Debug", "DEBUG"),
    PERSPECTIVE("Perspective", "3RD"),
    HOTBAR_NEXT("Tab / Hotbar", "TAB"),
    CAMERA_PAD("Mouse / Look", "MOUSE")
}

enum class ButtonShape(val label: String) {
    CIRCLE("Circle"),
    ROUNDED("Rounded"),
    DIAMOND("Diamond")
}

enum class TapBehavior(val label: String) {
    TAP("Tap"),
    HOLD("Hold / Toggle"),
    DOUBLE_TAP("Double Tap")
}

enum class JoystickMode(val label: String) {
    FIXED("Fixed"),
    FLOATING("Floating"),
    DYNAMIC("Dynamic")
}

enum class ControlPreset(val label: String) {
    DEFAULT("Default"),
    COMPACT("Compact"),
    MINIMAL("Minimal"),
    PVP("PvP"),
    SURVIVAL("Survival"),
    CREATIVE("Creative"),
    CUSTOM("Custom")
}

data class TouchButtonConfig(
    val id: String,
    val action: ControlActionType,
    val label: String,
    val xFraction: Float, // 0f..1f
    val yFraction: Float, // 0f..1f
    val sizeDp: Float,    // 48f..160f
    val opacity: Float,   // 0.15f..1f
    val colorHex: Long,
    val shape: ButtonShape,
    val tapBehavior: TapBehavior,
    val widthDp: Float = sizeDp,
    val heightDp: Float = sizeDp
)

data class HardwareKeyBinding(
    val action: ControlActionType,
    val androidKeyCode: Int,
    val keyLabel: String
)

data class GamepadSettings(
    val deadZone: Float = 0.14f,
    val lookSensitivity: Float = 1.4f,
    val invertY: Boolean = false
)

object TouchControlCodec {
    fun encodeButtons(buttons: List<TouchButtonConfig>): String {
        val arr = JSONArray()
        buttons.forEach { b ->
            arr.put(
                JSONObject().apply {
                    put("id", b.id)
                    put("action", b.action.name)
                    put("label", b.label)
                    put("x", b.xFraction.toDouble())
                    put("y", b.yFraction.toDouble())
                    put("size", b.sizeDp.toDouble())
                    put("w", b.widthDp.toDouble())
                    put("h", b.heightDp.toDouble())
                    put("opacity", b.opacity.toDouble())
                    put("color", b.colorHex)
                    put("shape", b.shape.name)
                    put("tap", b.tapBehavior.name)
                }
            )
        }
        return arr.toString()
    }

    fun decodeButtons(json: String): List<TouchButtonConfig> {
        if (json.isBlank() || json == "[]") return presetButtons(ControlPreset.DEFAULT, false)
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                val action = ControlActionType.entries.firstOrNull { it.name == obj.optString("action") }
                    ?: ControlActionType.JUMP
                val shape = ButtonShape.entries.firstOrNull { it.name == obj.optString("shape") }
                    ?: ButtonShape.ROUNDED
                val tap = TapBehavior.entries.firstOrNull { it.name == obj.optString("tap") }
                    ?: TapBehavior.TAP
                val sz = obj.optDouble("size", 64.0).toFloat().coerceIn(44f, 160f)
                val w = obj.optDouble("w", sz.toDouble()).toFloat().coerceIn(44f, 180f)
                val h = obj.optDouble("h", sz.toDouble()).toFloat().coerceIn(40f, 160f)
                TouchButtonConfig(
                    id = obj.optString("id", "btn_$i"),
                    action = action,
                    label = obj.optString("label", action.defaultKeyLabel),
                    xFraction = obj.optDouble("x", 0.5).toFloat().coerceIn(0.05f, 0.95f),
                    yFraction = obj.optDouble("y", 0.5).toFloat().coerceIn(0.08f, 0.92f),
                    sizeDp = sz,
                    opacity = obj.optDouble("opacity", 0.85).toFloat().coerceIn(0.15f, 1f),
                    colorHex = obj.optLong("color", 0xFF9C78F7L),
                    shape = shape,
                    tapBehavior = tap,
                    widthDp = w,
                    heightDp = h
                )
            }
        } catch (_: Exception) {
            presetButtons(ControlPreset.DEFAULT, false)
        }
    }

    fun presetButtons(preset: ControlPreset, leftHanded: Boolean): List<TouchButtonConfig> {
        val base = when (preset) {
            ControlPreset.MINIMAL -> listOf(
                TouchButtonConfig("joy", ControlActionType.JOYSTICK, "Movement", 0.16f, 0.74f, 110f, 0.82f, 0xFF9C78F7L, ButtonShape.CIRCLE, TapBehavior.HOLD),
                TouchButtonConfig("jmp", ControlActionType.JUMP, "JUMP", 0.84f, 0.74f, 76f, 0.85f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 88f, heightDp = 76f),
                TouchButtonConfig("pri", ControlActionType.ATTACK, "PRI", 0.12f, 0.24f, 84f, 0.82f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.HOLD, widthDp = 92f, heightDp = 78f),
                TouchButtonConfig("sec", ControlActionType.USE_ITEM, "SEC", 0.26f, 0.24f, 84f, 0.82f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 92f, heightDp = 78f)
            )
            ControlPreset.PVP -> listOf(
                TouchButtonConfig("joy", ControlActionType.JOYSTICK, "Movement", 0.15f, 0.74f, 112f, 0.85f, 0xFF9C78F7L, ButtonShape.CIRCLE, TapBehavior.HOLD),
                TouchButtonConfig("spr", ControlActionType.SPRINT, "SPRINT", 0.74f, 0.54f, 62f, 0.85f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.HOLD, widthDp = 78f, heightDp = 48f),
                TouchButtonConfig("snk", ControlActionType.SNEAK, "SNEAK", 0.86f, 0.76f, 82f, 0.85f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.HOLD, widthDp = 92f, heightDp = 68f),
                TouchButtonConfig("pri", ControlActionType.ATTACK, "PRI", 0.10f, 0.23f, 88f, 0.9f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 96f, heightDp = 82f),
                TouchButtonConfig("sec", ControlActionType.USE_ITEM, "SEC", 0.25f, 0.23f, 88f, 0.88f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 96f, heightDp = 82f),
                TouchButtonConfig("jmp", ControlActionType.JUMP, "JUMP", 0.75f, 0.21f, 92f, 0.88f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 104f, heightDp = 82f),
                TouchButtonConfig("inv", ControlActionType.INVENTORY, "INV", 0.71f, 0.88f, 64f, 0.82f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 70f, heightDp = 56f)
            )
            ControlPreset.COMPACT -> listOf(
                TouchButtonConfig("joy", ControlActionType.JOYSTICK, "Movement", 0.15f, 0.76f, 98f, 0.82f, 0xFF9C78F7L, ButtonShape.CIRCLE, TapBehavior.HOLD),
                TouchButtonConfig("jmp", ControlActionType.JUMP, "JUMP", 0.84f, 0.76f, 70f, 0.84f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 82f, heightDp = 68f),
                TouchButtonConfig("pri", ControlActionType.ATTACK, "PRI", 0.12f, 0.23f, 80f, 0.82f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.HOLD, widthDp = 86f, heightDp = 74f),
                TouchButtonConfig("sec", ControlActionType.USE_ITEM, "SEC", 0.26f, 0.23f, 80f, 0.82f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 86f, heightDp = 74f),
                TouchButtonConfig("inv", ControlActionType.INVENTORY, "INV", 0.72f, 0.88f, 56f, 0.8f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 62f, heightDp = 50f),
                TouchButtonConfig("cht", ControlActionType.CHAT, "CHAT", 0.88f, 0.26f, 56f, 0.8f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 66f, heightDp = 50f)
            )
            ControlPreset.SURVIVAL, ControlPreset.CREATIVE, ControlPreset.DEFAULT, ControlPreset.CUSTOM -> listOf(
                TouchButtonConfig("joy", ControlActionType.JOYSTICK, "Movement", 0.16f, 0.77f, 108f, 0.86f, 0xFF9C78F7L, ButtonShape.CIRCLE, TapBehavior.HOLD),
                TouchButtonConfig("pri", ControlActionType.ATTACK, "PRI", 0.10f, 0.23f, 90f, 0.86f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.HOLD, widthDp = 96f, heightDp = 82f),
                TouchButtonConfig("sec", ControlActionType.USE_ITEM, "SEC", 0.25f, 0.23f, 90f, 0.86f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 96f, heightDp = 82f),
                TouchButtonConfig("jmp", ControlActionType.JUMP, "JUMP", 0.73f, 0.21f, 94f, 0.88f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 104f, heightDp = 82f),
                TouchButtonConfig("mouse", ControlActionType.CAMERA_PAD, "MOUSE", 0.87f, 0.14f, 54f, 0.84f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.HOLD, widthDp = 68f, heightDp = 46f),
                TouchButtonConfig("tab", ControlActionType.HOTBAR_NEXT, "TAB", 0.87f, 0.27f, 50f, 0.84f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 58f, heightDp = 46f),
                TouchButtonConfig("dbg", ControlActionType.PAUSE, "DEBUG", 0.79f, 0.40f, 54f, 0.84f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 64f, heightDp = 46f),
                TouchButtonConfig("cht", ControlActionType.CHAT, "CHAT", 0.88f, 0.40f, 58f, 0.84f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 70f, heightDp = 54f),
                TouchButtonConfig("drp", ControlActionType.DROP_ITEM, "DROP", 0.94f, 0.34f, 52f, 0.84f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 60f, heightDp = 46f),
                TouchButtonConfig("persp", ControlActionType.PERSPECTIVE, "3RD", 0.94f, 0.46f, 50f, 0.84f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 56f, heightDp = 46f),
                TouchButtonConfig("spr", ControlActionType.SPRINT, "SPRINT", 0.75f, 0.56f, 56f, 0.85f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.HOLD, widthDp = 72f, heightDp = 46f),
                TouchButtonConfig("snk", ControlActionType.SNEAK, "SNEAK", 0.85f, 0.77f, 82f, 0.86f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.HOLD, widthDp = 96f, heightDp = 68f),
                TouchButtonConfig("inv", ControlActionType.INVENTORY, "INV", 0.70f, 0.87f, 60f, 0.86f, 0xFF9C78F7L, ButtonShape.ROUNDED, TapBehavior.TAP, widthDp = 70f, heightDp = 54f)
            )
        }
        return if (!leftHanded) base else base.map { it.copy(xFraction = (1f - it.xFraction).coerceIn(0.05f, 0.95f)) }
    }

    fun defaultHardwareBindings(): List<HardwareKeyBinding> = listOf(
        HardwareKeyBinding(ControlActionType.FORWARD, KeyEvent.KEYCODE_W, "W"),
        HardwareKeyBinding(ControlActionType.BACKWARD, KeyEvent.KEYCODE_S, "S"),
        HardwareKeyBinding(ControlActionType.LEFT, KeyEvent.KEYCODE_A, "A"),
        HardwareKeyBinding(ControlActionType.RIGHT, KeyEvent.KEYCODE_D, "D"),
        HardwareKeyBinding(ControlActionType.JUMP, KeyEvent.KEYCODE_SPACE, "SPACE"),
        HardwareKeyBinding(ControlActionType.SNEAK, KeyEvent.KEYCODE_SHIFT_LEFT, "LSHIFT"),
        HardwareKeyBinding(ControlActionType.SPRINT, KeyEvent.KEYCODE_CTRL_LEFT, "LCTRL"),
        HardwareKeyBinding(ControlActionType.INVENTORY, KeyEvent.KEYCODE_E, "E"),
        HardwareKeyBinding(ControlActionType.DROP_ITEM, KeyEvent.KEYCODE_Q, "Q"),
        HardwareKeyBinding(ControlActionType.CHAT, KeyEvent.KEYCODE_T, "T"),
        HardwareKeyBinding(ControlActionType.PERSPECTIVE, KeyEvent.KEYCODE_F5, "F5"),
        HardwareKeyBinding(ControlActionType.PAUSE, KeyEvent.KEYCODE_ESCAPE, "ESC")
    )
}
