package com.voicecall.ai

import com.voicecall.ai.call.CallState
import com.voicecall.ai.call.CallStateMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallStateMachineTest {

    @Test
    fun followsCompleteListeningThinkingSpeakingLoop() {
        val machine = CallStateMachine()

        assertTrue(machine.startCall())
        assertEquals(CallState.LISTENING, machine.state)
        assertTrue(machine.beginThinking())
        assertEquals(CallState.THINKING, machine.state)
        assertTrue(machine.beginSpeaking())
        assertEquals(CallState.SPEAKING, machine.state)
        assertTrue(machine.finishSpeaking())
        assertEquals(CallState.LISTENING, machine.state)
    }

    @Test
    fun rejectsDuplicateAndOutOfOrderTriggers() {
        val machine = CallStateMachine()

        assertFalse(machine.beginThinking())
        assertTrue(machine.startCall())
        assertFalse(machine.startCall())
        assertTrue(machine.beginThinking())
        assertFalse(machine.beginThinking())
        assertFalse(machine.finishSpeaking())
    }

    @Test
    fun interruptStopsThinkingOrSpeakingAndReturnsToListening() {
        val machine = CallStateMachine()
        machine.startCall()
        machine.beginThinking()
        assertTrue(machine.interrupt())
        assertEquals(CallState.LISTENING, machine.state)
        machine.beginThinking()
        machine.beginSpeaking()
        assertTrue(machine.interrupt())
        assertEquals(CallState.LISTENING, machine.state)
        assertFalse(machine.interrupt())
    }

    @Test
    fun muteAndUnmuteAreGuarded() {
        val machine = CallStateMachine()
        assertFalse(machine.mute())
        machine.startCall()
        assertTrue(machine.mute())
        assertEquals(CallState.MUTED, machine.state)
        assertFalse(machine.beginThinking())
        assertTrue(machine.unmute())
        assertEquals(CallState.LISTENING, machine.state)
        assertFalse(machine.unmute())
    }

    @Test
    fun endCallReturnsEveryActivePhaseToIdle() {
        val machine = CallStateMachine()
        machine.startCall()
        machine.beginThinking()
        assertTrue(machine.endCall())
        assertEquals(CallState.IDLE, machine.state)
        assertFalse(machine.isCallActive)
        assertFalse(machine.endCall())
    }

    @Test
    fun errorCanRecoverToListeningOrEndCleanly() {
        val machine = CallStateMachine()
        machine.startCall()
        assertTrue(machine.fail())
        assertEquals(CallState.ERROR, machine.state)
        assertTrue(machine.isCallActive)
        assertTrue(machine.recoverFromError())
        assertEquals(CallState.LISTENING, machine.state)
        assertTrue(machine.fail())
        assertTrue(machine.endCall())
        assertEquals(CallState.IDLE, machine.state)
    }
}
