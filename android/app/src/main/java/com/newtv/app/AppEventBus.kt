package com.newtv.app

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 全局事件总线：原生服务(远程搜索/配置变更)与 Compose UI 之间的通信通道。
 *
 * 区分两类语义（修复"事件丢失"bug）：
 * - 远程搜索是一次性事件：用 SharedFlow，UI 订阅期间投递。
 * - 配置变更是状态：用 StateFlow 保存最新一次变更，UI 订阅时可立即读到，
 *   即使 App 重建间隙发出也不会丢最新值。
 */
object AppEventBus {
    private const val EVENT_REMOTE_SEARCH = "remoteSearch"
    private const val EVENT_REMOTE_CONFIG = "remoteConfigChanged"

    data class Event(val name: String, val args: List<String>)

    // 一次性事件：搜索。缓冲满时丢弃最旧的（保留最新）。
    private val _events = MutableSharedFlow<Event>(
        extraBufferCapacity = 64,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST,
    )
    val events: SharedFlow<Event> = _events.asSharedFlow()

    // 状态型事件：配置变更（key, value）。StateFlow 保留最新值，订阅即读。
    private val _configChange = MutableStateFlow<Pair<String, String>?>(null)
    val configChange: StateFlow<Pair<String, String>?> = _configChange.asStateFlow()

    /** ServerBridge 收到远程指令时调用。 */
    fun emit(name: String, vararg args: String) {
        _events.tryEmit(Event(name, args.toList()))
    }

    fun emitRemoteSearch(word: String) = emit(EVENT_REMOTE_SEARCH, word)

    fun emitRemoteConfig(key: String, value: String) {
        _configChange.value = key to value
        emit(EVENT_REMOTE_CONFIG, key, value)
    }

    const val REMOTE_SEARCH = EVENT_REMOTE_SEARCH
    const val REMOTE_CONFIG = EVENT_REMOTE_CONFIG
}
