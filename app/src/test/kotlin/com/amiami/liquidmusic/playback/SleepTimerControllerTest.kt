package com.amiami.liquidmusic.playback

import com.amiami.liquidmusic.domain.model.SleepTimerMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SleepTimerControllerTest {

    @Test
    fun minuteTimerFadesVolumeSmoothlyAndFinishes() = runTest {
        val volumes = mutableListOf<Float>()
        var finished = 0
        val controller = SleepTimerController(
            scope = backgroundScope,
            onFadeVolume = { volumes.add(it) },
            onTimerFinished = { finished++ },
        )

        controller.setMode(SleepTimerMode.Minutes(1))
        runCurrent()
        assertEquals(60_000L, controller.remainingMs.value)

        // Advance right up to fade start (57s)
        advanceTimeBy(57_000L)
        runCurrent()
        assertEquals(0, finished)
        assertTrue(volumes.isEmpty())

        // Complete 3s fade-out (30 steps)
        advanceTimeBy(3_000L)
        runCurrent()
        assertEquals(1, finished)
        assertEquals(SleepTimerMode.Off, controller.mode.value)
        assertNull(controller.remainingMs.value)
        assertTrue(volumes.size >= SleepTimerController.FADE_STEPS)
        // Final call restores volume to 1.0f after pause
        assertEquals(1.0f, volumes.last(), 0.001f)
    }

    @Test
    fun endOfTrackConsumesSingleTransitionAndOffCancelsCountdown() = runTest {
        var finished = 0
        val controller = SleepTimerController(
            scope = backgroundScope,
            onFadeVolume = {},
            onTimerFinished = { finished++ },
        )

        controller.setMode(SleepTimerMode.EndOfTrack)
        assertTrue(controller.onTrackEnded())
        assertFalse(controller.onTrackEnded())
        assertEquals(SleepTimerMode.Off, controller.mode.value)

        controller.setMode(SleepTimerMode.Minutes(1))
        advanceTimeBy(10_000L)
        controller.setMode(SleepTimerMode.Off)
        advanceTimeBy(60_000L)
        runCurrent()
        assertEquals(0, finished)
        assertNull(controller.remainingMs.value)
    }
}
