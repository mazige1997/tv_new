/*
 * 逐行对齐 tv-samples/JetStreamCompose 的 presentation/utils/ModifierUtils.kt:34-71：
 * handleDPadKeyEvents(onLeft/onRight/onEnter) 用 onPreviewKeyEvent + ACTION_UP。
 */
package com.newtv.ui.component

import android.view.KeyEvent
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent

/** 处理左右 D-Pad 与确认键，消费事件避免焦点意外移动。 */
fun Modifier.handleDPadKeyEvents(
    onLeft: (() -> Unit)? = null,
    onRight: (() -> Unit)? = null,
    onEnter: (() -> Unit)? = null,
) = onPreviewKeyEvent {
    fun onActionUp(block: () -> Unit) {
        if (it.nativeKeyEvent.action == KeyEvent.ACTION_UP) block()
    }
    when (it.nativeKeyEvent.keyCode) {
        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_SYSTEM_NAVIGATION_LEFT -> {
            onLeft?.apply { onActionUp(::invoke); return@onPreviewKeyEvent true }
        }
        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_SYSTEM_NAVIGATION_RIGHT -> {
            onRight?.apply { onActionUp(::invoke); return@onPreviewKeyEvent true }
        }
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
            onEnter?.apply { onActionUp(::invoke); return@onPreviewKeyEvent true }
        }
    }
    false
}
