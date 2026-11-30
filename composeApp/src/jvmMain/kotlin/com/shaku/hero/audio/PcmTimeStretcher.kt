package com.shaku.hero.audio

import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal class PcmTimeStretcher(
  private val pcm: ByteArray,
  private val frameSize: Int,
  sampleRate: Float,
) {
  private val frameCount: Int
  private val windowFrames: Int
  private val hopFrames: Int
  private val searchRadius: Int
  private val searchStep: Int
  private var activeWindowFrames = 0
  private var activeHopFrames = 0
  private var activeSearchRadius = 0
  private val candidateWindow: ByteArray
  private val tail: ByteArray
  private val pending: ByteArray
  private var tailEnergy = 0.0
  private var sourceCursor = 0.0
  private var speed = 1.0
  private var outputFrameLimit = 0L
  private var outputFrames = 0L
  private var pendingIndex = 0
  private var pendingCount = 0
  private var initialized = false

  init {
    require(frameSize >= 2 && frameSize % 2 == 0)
    require(sampleRate.isFinite() && sampleRate > 0f)
    frameCount = pcm.size / frameSize
    val requestedWindow = (sampleRate * WINDOW_SECONDS).roundToInt().coerceAtLeast(MIN_WINDOW_FRAMES)
    windowFrames = if (requestedWindow % 2 == 0) requestedWindow else requestedWindow + 1
    hopFrames = windowFrames / 2
    searchRadius = (sampleRate * SEARCH_SECONDS).roundToInt().coerceAtLeast(1)
    searchStep = (sampleRate / CORRELATION_SAMPLE_RATE).roundToInt().coerceAtLeast(1)
    candidateWindow = ByteArray(windowFrames * frameSize)
    tail = ByteArray(hopFrames * frameSize)
    pending = ByteArray(hopFrames * frameSize)
  }

  fun reset(
    startFrame: Double,
    speed: Double,
  ) {
    require(startFrame.isFinite())
    require(speed.isFinite() && speed > 0.0)
    sourceCursor = startFrame.coerceIn(0.0, frameCount.toDouble())
    this.speed = speed
    val remainingSourceFrames = (frameCount - sourceCursor).coerceAtLeast(0.0)
    outputFrameLimit = ceil(remainingSourceFrames / speed).toLong()
    val remainingInputFrames = ceil(remainingSourceFrames).toInt()
    val maxOutputHop = ((outputFrameLimit + 1L) / 2L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt().coerceAtLeast(1)
    val maxInputHop = ((remainingInputFrames + 1) / 2).coerceAtLeast(1)
    activeHopFrames = minOf(hopFrames, maxOutputHop, maxInputHop)
    activeWindowFrames = activeHopFrames * 2
    activeSearchRadius = minOf(searchRadius, (activeHopFrames / 2).coerceAtLeast(1))
    outputFrames = 0L
    pendingIndex = 0
    pendingCount = 0
    initialized = false
  }

  fun render(
    output: ByteArray,
    frameLimit: Int,
  ): Int {
    require(frameLimit >= 0)
    require(frameLimit.toLong() * frameSize <= output.size)
    var writtenFrames = 0
    while (writtenFrames < frameLimit) {
      if (pendingIndex == pendingCount) {
        if (outputFrames >= outputFrameLimit || !createSegment()) break
      }
      val count = minOf(pendingCount - pendingIndex, frameLimit - writtenFrames)
      val sourceOffset = pendingIndex * frameSize
      val destinationOffset = writtenFrames * frameSize
      pending.copyInto(
        output,
        destinationOffset = destinationOffset,
        startIndex = sourceOffset,
        endIndex = sourceOffset + count * frameSize,
      )
      pendingIndex += count
      writtenFrames += count
      outputFrames += count
    }
    return writtenFrames * frameSize
  }

  private fun createSegment(): Boolean {
    val remainingFrames = (outputFrameLimit - outputFrames).coerceAtLeast(0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    if (remainingFrames == 0) return false
    pendingIndex = 0
    pendingCount = minOf(activeHopFrames, remainingFrames)

    if (!initialized) {
      readWindow(sourceCursor.roundToInt())
      candidateWindow.copyInto(pending, endIndex = pendingCount * frameSize)
      copyTailFromWindow()
      initialized = true
      sourceCursor += speed * activeHopFrames
      return true
    }

    val candidateStart =
      if (remainingFrames <= activeHopFrames) {
        (frameCount - pendingCount).coerceAtLeast(0)
      } else {
        bestCandidateStart()
      }
    readWindow(candidateStart)
    for (frame in 0 until pendingCount) {
      val mix = (frame + 1.0) / activeHopFrames
      val frameOffset = frame * frameSize
      for (channelOffset in 0 until frameSize step SAMPLE_BYTES) {
        val oldSample = tail.readSample(frameOffset + channelOffset)
        val newSample = candidateWindow.readSample(frameOffset + channelOffset)
        val sample = (oldSample * (1.0 - mix) + newSample * mix).roundToInt().coerceIn(MIN_SAMPLE, MAX_SAMPLE)
        pending.writeSample(frameOffset + channelOffset, sample)
      }
    }
    copyTailFromWindow()
    sourceCursor += speed * activeHopFrames
    return true
  }

  private fun bestCandidateStart(): Int {
    val expectedStart = sourceCursor.roundToInt()
    val maxStart = (frameCount - activeHopFrames).coerceAtLeast(0)
    val lowerBound = (expectedStart - activeSearchRadius).coerceAtLeast(0)
    val upperBound = (expectedStart + activeSearchRadius).coerceAtMost(maxStart)
    if (lowerBound >= upperBound) return expectedStart.coerceIn(0, maxStart)

    var bestStart = expectedStart.coerceIn(lowerBound, upperBound)
    var bestScore = correlation(bestStart)
    var candidateStart = lowerBound
    while (candidateStart <= upperBound) {
      val score = correlation(candidateStart)
      if (score > bestScore) {
        bestScore = score
        bestStart = candidateStart
      }
      candidateStart += searchStep
    }
    return bestStart
  }

  private fun correlation(candidateStart: Int): Double {
    if (tailEnergy == 0.0) return Double.NEGATIVE_INFINITY
    var dotProduct = 0.0
    var candidateEnergy = 0.0
    var frame = 0
    while (frame < activeHopFrames) {
      val byteOffset = frame * frameSize
      val sourceFrame = candidateStart + frame
      for (channelOffset in 0 until frameSize step SAMPLE_BYTES) {
        val previous = tail.readSample(byteOffset + channelOffset)
        val current = readSourceSample(sourceFrame, channelOffset)
        dotProduct += previous * current
        candidateEnergy += current * current
      }
      frame += searchStep
    }
    if (candidateEnergy == 0.0) return Double.NEGATIVE_INFINITY
    return dotProduct / sqrt(tailEnergy * candidateEnergy)
  }

  private fun readWindow(startFrame: Int) {
    candidateWindow.fill(0)
    val sourceStart = startFrame.coerceIn(0, frameCount)
    val copiedFrames = minOf(activeWindowFrames, frameCount - sourceStart)
    if (copiedFrames > 0) {
      pcm.copyInto(
        candidateWindow,
        destinationOffset = 0,
        startIndex = sourceStart * frameSize,
        endIndex = (sourceStart + copiedFrames) * frameSize,
      )
    }
  }

  private fun copyTailFromWindow() {
    candidateWindow.copyInto(
      tail,
      destinationOffset = 0,
      startIndex = activeHopFrames * frameSize,
      endIndex = activeWindowFrames * frameSize,
    )
    updateTailEnergy()
  }

  private fun updateTailEnergy() {
    var energy = 0.0
    var frame = 0
    while (frame < activeHopFrames) {
      val byteOffset = frame * frameSize
      for (channelOffset in 0 until frameSize step SAMPLE_BYTES) {
        val sample = tail.readSample(byteOffset + channelOffset)
        energy += sample * sample
      }
      frame += searchStep
    }
    tailEnergy = energy
  }

  private fun readSourceSample(
    frame: Int,
    channelOffset: Int,
  ): Double {
    if (frame !in 0 until frameCount) return 0.0
    return pcm.readSample(frame * frameSize + channelOffset)
  }

  private fun ByteArray.readSample(byteOffset: Int): Double {
    val value = (this[byteOffset].toInt() and 0xff) or (this[byteOffset + 1].toInt() shl 8)
    return value.toShort().toDouble()
  }

  private fun ByteArray.writeSample(
    byteOffset: Int,
    sample: Int,
  ) {
    this[byteOffset] = sample.toByte()
    this[byteOffset + 1] = (sample shr 8).toByte()
  }

  private companion object {
    const val SAMPLE_BYTES = 2
    const val MIN_WINDOW_FRAMES = 128
    const val WINDOW_SECONDS = 0.02f
    const val SEARCH_SECONDS = 0.005f
    const val CORRELATION_SAMPLE_RATE = 8_000f
    const val MIN_SAMPLE = Short.MIN_VALUE.toInt()
    const val MAX_SAMPLE = Short.MAX_VALUE.toInt()
  }
}
