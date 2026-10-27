package com.shaku.hero

import com.shaku.hero.audio.AudioCapture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.sound.sampled.DataLine
import javax.sound.sampled.TargetDataLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopAudioCaptureTest {
  @Test
  fun stopCaptureJoinsBlockedReadBeforeAllowingRestart() =
    runBlocking {
      val firstReadCount = AtomicInteger()
      val firstReadStarted = CountDownLatch(1)
      val releaseFirstRead = CountDownLatch(1)
      val firstLineClosed = CountDownLatch(1)
      val secondReadCount = AtomicInteger()
      val secondReadStarted = CountDownLatch(1)
      val releaseSecondRead = CountDownLatch(1)
      val firstLine =
        blockingLine(firstReadCount, firstReadStarted, releaseFirstRead) {
          firstLineClosed.countDown()
        }
      val secondLine =
        blockingLine(secondReadCount, secondReadStarted, releaseSecondRead) {
          releaseSecondRead.countDown()
        }
      val lineNumber = AtomicInteger()
      val capture = DesktopAudioCapture()
      capture.audioLineProvider = { _: DataLine.Info -> if (lineNumber.incrementAndGet() == 1) firstLine else secondLine }

      try {
        assertTrue(capture.startCapture(44100, 128))
        assertTrue(firstReadStarted.await(1, TimeUnit.SECONDS))

        val stopJob = async(Dispatchers.IO) { capture.stopCapture() }
        assertTrue(firstLineClosed.await(1, TimeUnit.SECONDS))
        val secondStopStarted = CountDownLatch(1)
        val secondStopJob =
          async(Dispatchers.IO) {
            secondStopStarted.countDown()
            capture.stopCapture()
          }
        assertTrue(secondStopStarted.await(1, TimeUnit.SECONDS))
        delay(50)
        assertEquals(AudioCapture.CaptureState.STOPPING, capture.captureState.value)
        assertFalse(stopJob.isCompleted)
        assertFalse(secondStopJob.isCompleted)

        releaseFirstRead.countDown()
        withTimeout(1000) { stopJob.await() }
        withTimeout(1000) { secondStopJob.await() }
        assertEquals(AudioCapture.CaptureState.IDLE, capture.captureState.value)

        assertTrue(capture.startCapture(44100, 128))
        assertTrue(secondReadStarted.await(1, TimeUnit.SECONDS))
        delay(50)
        assertEquals(1, secondReadCount.get())
      } finally {
        releaseFirstRead.countDown()
        releaseSecondRead.countDown()
        capture.stopCapture()
      }
    }

  private fun blockingLine(
    readCount: AtomicInteger,
    readStarted: CountDownLatch,
    releaseRead: CountDownLatch,
    onClose: () -> Unit,
  ): TargetDataLine {
    val running = AtomicBoolean(false)
    return Proxy
      .newProxyInstance(
        TargetDataLine::class.java.classLoader,
        arrayOf(TargetDataLine::class.java),
      ) { _, method, _ ->
        when (method.name) {
          "open" -> null
          "start" -> {
            running.set(true)
            null
          }

          "stop" -> {
            running.set(false)
            null
          }

          "close" -> {
            running.set(false)
            onClose()
            null
          }

          "isRunning" -> running.get()
          "isOpen" -> true
          "read" -> {
            readCount.incrementAndGet()
            readStarted.countDown()
            while (true) {
              try {
                releaseRead.await()
                break
              } catch (_: InterruptedException) {
              }
            }
            0
          }

          else ->
            when (method.returnType) {
              Boolean::class.javaPrimitiveType -> false
              Int::class.javaPrimitiveType -> 0
              Long::class.javaPrimitiveType -> 0L
              Float::class.javaPrimitiveType -> 0f
              Double::class.javaPrimitiveType -> 0.0
              else -> null
            }
        }
      } as TargetDataLine
  }
}
