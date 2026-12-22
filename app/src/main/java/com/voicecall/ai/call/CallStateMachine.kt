package com.voicecall.ai.call

/**
 * Small, UI-independent call state machine.
 *
 * Every operation is guarded by its source state. A false return means the event
 * was duplicate or invalid and no state change occurred.
 */
enum class CallState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    MUTED,
    ERROR
}

class CallStateMachine(
    initialState: CallState = CallState.IDLE
) {
    var state: CallState = initialState
        private set

    val isCallActive: Boolean
        get() = state != CallState.IDLE

    fun startCall(): Boolean = transition(
        allowedFrom = setOf(CallState.IDLE),
        destination = CallState.LISTENING
    )

    fun beginThinking(): Boolean = transition(
        allowedFrom = setOf(CallState.LISTENING),
        destination = CallState.THINKING
    )

    fun beginSpeaking(): Boolean = transition(
        allowedFrom = setOf(CallState.THINKING),
        destination = CallState.SPEAKING
    )

    fun finishSpeaking(): Boolean = transition(
        allowedFrom = setOf(CallState.SPEAKING),
        destination = CallState.LISTENING
    )

    fun mute(): Boolean = transition(
        allowedFrom = setOf(CallState.LISTENING),
        destination = CallState.MUTED
    )

    fun unmute(): Boolean = transition(
        allowedFrom = setOf(CallState.MUTED),
        destination = CallState.LISTENING
    )

    /** Stop current thinking/speech and return to the listening phase. */
    fun interrupt(): Boolean = transition(
        allowedFrom = setOf(CallState.THINKING, CallState.SPEAKING),
        destination = CallState.LISTENING
    )

    fun fail(): Boolean = transition(
        allowedFrom = setOf(
            CallState.LISTENING,
            CallState.THINKING,
            CallState.SPEAKING,
            CallState.MUTED
        ),
        destination = CallState.ERROR
    )

    fun recoverFromError(): Boolean = transition(
        allowedFrom = setOf(CallState.ERROR),
        destination = CallState.LISTENING
    )

    fun endCall(): Boolean = transition(
        allowedFrom = setOf(
            CallState.LISTENING,
            CallState.THINKING,
            CallState.SPEAKING,
            CallState.MUTED,
            CallState.ERROR
        ),
        destination = CallState.IDLE
    )

    private fun transition(
        allowedFrom: Set<CallState>,
        destination: CallState
    ): Boolean {
        if (state !in allowedFrom) return false
        state = destination
        return true
    }
}
