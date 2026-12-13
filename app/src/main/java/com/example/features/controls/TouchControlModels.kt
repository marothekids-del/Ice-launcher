package com.example.features.controls

import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject

enum class ControlActionType(val label: String, val defaultKeyLabel: String) {
    JOYSTICK("Virtual Joystick", "WASD"),
    FORWARD("Forward", "W"),
    BACKWARD("Backward", "S"),
    LEFT("Strafe Left", "A"),
    RIGHT("Strafe Right", "D"),
    JUMP("Jump", "SPACE"),
    SNEAK("Sneak", "SHIFT"),
    SPRINT("Sprint", "CTRL"),
    ATTACK("Attack / Break", "LMB"),
    USE_ITEM("Use / Place", "RMB"),
    INVENTORY("Inventory", "E"),
    DROP_ITEM("Drop Item", "Q"),
    CHAT("Chat", "T"),
    PAUSE("Pause / Esc", "ESC"),
    PERSPECTIVE("Perspective", "F5"),
    HOTBAR_NEXT("Hotbar Next", "SCROLL+"),
    CAMERA_PAD("Camera Pad", "LOOK")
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
    val sizeDp: Float,    // 48f..140f
    val opacity: Float,   // 0.15f..1f
    val colorHex: Long,
    val shape: ButtonShape,
    val tapBehavior: TapBehavior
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
                    ?: ButtonShape.CIRCLE
                val tap = TapBehavior.entries.firstOrNull { it.name == obj.optString("tap") }
                    ?: TapBehavior.TAP
                TouchButtonConfig(
                    id = obj.optString("id", "btn_$i"),
                    action = action,
                    label = obj.optString("label", action.defaultKeyLabel),
                    xFraction = obj.optDouble("x", 0.5).toFloat().coerceIn(0.05f, 0.95f),
                    yFraction = obj.optDouble("y", 0.5).toFloat().coerceIn(0.08f, 0.92f),
                    sizeDp = obj.optDouble("size", 60.0).toFloat().coerceIn(48f, 140f),
                    opacity = obj.optDouble("opacity", 0.8).toFloat().coerceIn(0.15f, 1f),
                    colorHex = obj.optLong("color", 0xFF38BDF8L),
                    shape = shape,
                    tapBehavior = tap
                )
            }
        } catch (_: Exception) {
            presetButtons(ControlPreset.DEFAULT, false)
        }
    }

    fun presetButtons(preset: ControlPreset, leftHanded: Boolean): List<TouchButtonConfig> {
        val base = when (preset) {
            ControlPreset.MINIMAL -> listOf(
                TouchButtonConfig("joy", ControlActionType.JOYSTICK, "MOVE", 0.16f, 0.72f, 110f, 0.72f, 0xFF38BDF8L, ButtonShape.CIRCLE, TapBehavior.HOLD),
                TouchButtonConfig("jmp", ControlActionType.JUMP, "JMP", 0.85f, 0.76f, 64f, 0.82f, 0xFF2DD4BFL, ButtonShape.CIRCLE, TapBehavior.TAP),
                TouchButtonConfig("atk", ControlActionType.ATTACK, "ATK", 0.84f, 0.52f, 60f, 0.82f, 0xFFFB7185L, ButtonShape.CIRCLE, TapBehavior.HOLD),
                TouchButtonConfig("use", ControlActionType.USE_ITEM, "USE", 0.72f, 0.68f, 56f, 0.82f, 0xFFFBBF24L, ButtonShape.CIRCLE, TapBehavior.TAP)
            )
            ControlPreset.PVP -> listOf(
                TouchButtonConfig("joy", ControlActionType.JOYSTICK, "MOVE", 0.15f, 0.72f, 114f, 0.78f, 0xFF38BDF8L, ButtonShape.CIRCLE, TapBehavior.HOLD),
                TouchButtonConfig("spr", ControlActionType.SPRINT, "SPR", 0.14f, 0.42f, 54f, 0.85f, 0xFF2DD4BFL, ButtonShape.ROUNDED, TapBehavior.HOLD),
                TouchButtonConfig("snk", ControlActionType.SNEAK, "SNK", 0.27f, 0.82f, 52f, 0.8f, 0xFF94A3B8L, ButtonShape.ROUNDED, TapBehavior.HOLD),
                TouchButtonConfig("atk", ControlActionType.ATTACK, "HIT", 0.84f, 0.56f, 72f, 0.9f, 0xFFFB7185L, ButtonShape.CIRCLE, TapBehavior.TAP),
                TouchButtonConfig("use", ControlActionType.USE_ITEM, "BLK", 0.72f, 0.64f, 64f, 0.85f, 0xFFFBBF24L, ButtonShape.CIRCLE, TapBehavior.TAP),
                TouchButtonConfig("jmp", ControlActionType.JUMP, "JMP", 0.86f, 0.80f, 64f, 0.85f, 0xFF38BDF8L, ButtonShape.CIRCLE, TapBehavior.TAP),
                TouchButtonConfig("inv", ControlActionType.INVENTORY, "INV", 0.50f, 0.14f, 50f, 0.7f, 0xFF7DD3FCL, ButtonShape.ROUNDED, TapBehavior.TAP)
            )
            ControlPreset.COMPACT -> listOf(
                TouchButtonConfig("joy", ControlActionType.JOYSTICK, "MOVE", 0.14f, 0.76f, 96f, 0.75f, 0xFF38BDF8L, ButtonShape.CIRCLE, TapBehavior.HOLD),
                TouchButtonConfig("jmp", ControlActionType.JUMP, "JMP", 0.86f, 0.78f, 54f, 0.8f, 0xFF2DD4BFL, ButtonShape.CIRCLE, TapBehavior.TAP),
                TouchButtonConfig("atk", ControlActionType.ATTACK, "ATK", 0.86f, 0.56f, 52f, 0.8f, 0xFFFB7185L, ButtonShape.CIRCLE, TapBehavior.HOLD),
                TouchButtonConfig("use", ControlActionType.USE_ITEM, "USE", 0.74f, 0.68f, 52f, 0.8f, 0xFFFBBF24L, ButtonShape.CIRCLE, TapBehavior.TAP),
                TouchButtonConfig("inv", ControlActionType.INVENTORY, "INV", 0.50f, 0.14f, 48f, 0.72f, 0xFF7DD3FCL, ButtonShape.ROUNDED, TapBehavior.TAP),
                TouchButtonConfig("cht", ControlActionType.CHAT, "CHAT", 0.88f, 0.16f, 48f, 0.72f, 0xFF94A3B8L, ButtonShape.ROUNDED, TapBehavior.TAP)
            )
            ControlPreset.SURVIVAL, ControlPreset.CREATIVE, ControlPreset.DEFAULT, ControlPreset.CUSTOM -> listOf(
                TouchButtonConfig("joy", ControlActionType.JOYSTICK, "MOVE", 0.16f, 0.72f, 114f, 0.78f, 0xFF38BDF8L, ButtonShape.CIRCLE, TapBehavior.HOLD),
                TouchButtonConfig("snk", ControlActionType.SNEAK, "SNK", 0.14f, 0.42f, 52f, 0.78f, 0xFF94A3B8L, ButtonShape.ROUNDED, TapBehavior.HOLD),
                TouchButtonConfig("jmp", ControlActionType.JUMP, "JMP", 0.86f, 0.78f, 64f, 0.84f, 0xFF2DD4BFL, ButtonShape.CIRCLE, TapBehavior.TAP),
                TouchButtonConfig("atk", ControlActionType.ATTACK, "ATK", 0.86f, 0.52f, 62f, 0.84f, 0xFFFB7185L, ButtonShape.CIRCLE, TapBehavior.HOLD),
                TouchButtonConfig("use", ControlActionType.USE_ITEM, "USE", 0.73f, 0.66f, 58f, 0.84f, 0xFFFBBF24L, ButtonShape.CIRCLE, TapBehavior.TAP),
                TouchButtonConfig("inv", ControlActionType.INVENTORY, "INV", 0.50f, 0.14f, 50f, 0.75f, 0xFF7DD3FCL, ButtonShape.ROUNDED, TapBehavior.TAP),
                TouchButtonConfig("cht", ControlActionType.CHAT, "CHAT", 0.84f, 0.16f, 50f, 0.75f, 0xFF94A3B8L, ButtonShape.ROUNDED, TapBehavior.TAP),
                TouchButtonConfig("esc", ControlActionType.PAUSE, "ESC", 0.12f, 0.16f, 50f, 0.75f, 0xFF94A3B8L, ButtonShape.ROUNDED, TapBehavior.TAP)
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
