package com.example.icecore

import android.content.Context
import com.example.features.controls.ControlPreset
import com.example.features.controls.TouchButtonConfig
import com.example.features.controls.TouchControlCodec
import com.example.features.controls.TouchInputBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared process-level coordinator bridging [com.example.MainActivity] and
 * [com.example.ui.game.GameSurfaceActivity] to the same [IceCoreEngine],
 * [TouchInputBridge], active overlay button layout, and [AndroidSurfaceBridge].
 */
object IceCoreSessionHost {

    @Volatile
    private var engineInstance: IceCoreEngine? = null

    val touchInputBridge = TouchInputBridge()
    val surfaceBridge = AndroidSurfaceBridge()

    private val _overlayButtons = MutableStateFlow(
        TouchControlCodec.presetButtons(ControlPreset.DEFAULT, leftHanded = false)
    )
    val overlayButtons: StateFlow<List<TouchButtonConfig>> = _overlayButtons.asStateFlow()

    private val _activeLaunchPlan = MutableStateFlow<LaunchPlan?>(null)
    val activeLaunchPlan: StateFlow<LaunchPlan?> = _activeLaunchPlan.asStateFlow()

    fun getEngine(context: Context): IceCoreEngine {
        val existing = engineInstance
        if (existing != null) return existing
        return synchronized(this) {
            engineInstance ?: IceCoreEngine(context.applicationContext).also {
                engineInstance = it
            }
        }
    }

    fun updateOverlayButtons(buttons: List<TouchButtonConfig>) {
        _overlayButtons.value = buttons
    }

    fun updateActiveLaunchPlan(plan: LaunchPlan?) {
        _activeLaunchPlan.value = plan
    }
}
