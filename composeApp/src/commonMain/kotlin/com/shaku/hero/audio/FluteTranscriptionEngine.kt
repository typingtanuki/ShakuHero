package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.notation.ToneMapping
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

class FluteTranscriptionEngine(
  private val pitchDetector: PitchDetector = YinPitchDetector(),
  private val frameSize: Int = 2048,
  private val hopSize: Int = 512,
  private val minConfidence: Float = 0.35f,
  private val maxCentsDeviation: Float = 80f,
) {
  data class TranscriptionConfig(
    val length: ShakuhachiLength,
    val bpm: Int,
    val toneMapping: ToneMapping = ToneMapping.KINKO,
  )

  fun transcribe(
    samples: FloatArray,
    sampleRate: Int,
    config: TranscriptionConfig,
    onProgress: (Float) -> Unit = {},
  ): List<ShakuhachiNoteWithRegister> {
    if (samples.isEmpty() || sampleRate <= 0) return emptyList()
    val totalMs = (samples.size * 1000.0 / sampleRate.toDouble()).toLong()
    val session = createSession(config, sampleRate, totalMs)
    session.addSamples(samples)
    onProgress(1.0f)
    return session.finish()
  }

  fun createSession(
    config: TranscriptionConfig,
    sampleRate: Int,
    totalDurationMs: Long? = null,
  ): TranscriptionSession = TranscriptionSession(config, sampleRate, totalDurationMs)

  inner class TranscriptionSession(
    private val config: TranscriptionConfig,
    private val sampleRate: Int,
    totalDurationMs: Long?,
  ) {
    private val safeFrameSize = frameSize.coerceAtLeast(256)
    private val safeHopSize = hopSize.coerceAtLeast(128).coerceAtMost(safeFrameSize)
    private val pitchRange = ShakuhachiPitchDatabase.getPitchesWithRegister(config.length, config.toneMapping)
    private val minimumPitchFrequency = pitchRange.minOf { it.frequency }
    private val maximumPitchFrequency = pitchRange.maxOf { it.frequency }
    private val msPer16th = 60000.0 / config.bpm.toDouble() / 4.0
    private val blockTallies = mutableListOf<MutableMap<BlockNote, Int>>()
    private var processedSamples: Long = 0L

    private var buffer = FloatArray(safeFrameSize * 2)
    private val frame = FloatArray(safeFrameSize)
    private var head = 0
    private var count = 0

    init {
      pitchDetector.reset()
      if (totalDurationMs != null) {
        val totalBlocks = max(1, ceil(totalDurationMs / msPer16th).toInt())
        repeat(totalBlocks) { blockTallies.add(mutableMapOf()) }
      }
    }

    fun addSamples(samples: FloatArray) {
      if (samples.isEmpty()) return
      ensureCapacity(count + samples.size)
      appendSamples(samples)
      processFrames()
    }

    fun finish(): List<ShakuhachiNoteWithRegister> {
      processFrames()
      if (blockTallies.isEmpty()) return emptyList()
      val blocks = buildBlockSequence(blockTallies.toTypedArray())
      val merged = mergeBlocks(blocks)
      return trimRests(mergeBriefPitchExcursions(merged))
    }

    private fun processFrames() {
      while (count >= safeFrameSize) {
        for (i in 0 until safeFrameSize) {
          frame[i] = buffer[(head + i) % buffer.size]
        }

        val result =
          pitchDetector.detectPitch(
            frame,
            sampleRate,
            minimumPitchFrequency,
            maximumPitchFrequency,
          )
        val timeMs = ((processedSamples + (safeFrameSize / 2)) * 1000.0) / sampleRate.toDouble()
        val blockIndex = (timeMs / msPer16th).toInt()
        ensureBlock(blockIndex)

        val blockNote = classifyPitch(result.pitch, result.confidence, config.length, config.toneMapping)
        val tally = blockTallies[blockIndex]
        tally[blockNote] = (tally[blockNote] ?: 0) + 1

        head = (head + safeHopSize) % buffer.size
        count -= safeHopSize
        processedSamples += safeHopSize.toLong()
      }
    }

    private fun ensureBlock(index: Int) {
      while (blockTallies.size <= index) {
        blockTallies.add(mutableMapOf())
      }
    }

    private fun ensureCapacity(required: Int) {
      if (required <= buffer.size) return
      var newSize = buffer.size
      while (newSize < required) {
        newSize *= 2
      }
      val newBuffer = FloatArray(newSize)
      for (i in 0 until count) {
        newBuffer[i] = buffer[(head + i) % buffer.size]
      }
      buffer = newBuffer
      head = 0
    }

    private fun appendSamples(samples: FloatArray) {
      var tail = (head + count) % buffer.size
      var src = 0
      var remaining = samples.size
      while (remaining > 0) {
        val chunk = min(remaining, buffer.size - tail)
        samples.copyInto(buffer, tail, src, src + chunk)
        tail = (tail + chunk) % buffer.size
        src += chunk
        remaining -= chunk
      }
      count += samples.size
    }
  }

  private fun classifyPitch(
    pitch: Float?,
    confidence: Float,
    length: ShakuhachiLength,
    toneMapping: ToneMapping,
  ): BlockNote {
    if (pitch == null || confidence < minConfidence) {
      return BlockNote(ShakuhachiNote.REST, null)
    }

    val closest =
      ShakuhachiPitchDatabase.findClosestPitchWithRegister(pitch, length, toneMapping)
        ?: return BlockNote(ShakuhachiNote.REST, null)
    val cents = 1200.0 * log2(pitch / closest.pitch.frequency)
    return if (abs(cents) > maxCentsDeviation) {
      BlockNote(ShakuhachiNote.REST, null)
    } else {
      BlockNote(closest.pitch.note, closest.pitch.register)
    }
  }

  private fun buildBlockSequence(blockTallies: Array<MutableMap<BlockNote, Int>>): List<BlockNote> =
    blockTallies.map { tally ->
      if (tally.isEmpty()) {
        BlockNote(ShakuhachiNote.REST, null)
      } else {
        tally.entries
          .sortedWith(
            compareByDescending<Map.Entry<BlockNote, Int>> { it.value }
              .thenBy { if (it.key.note == ShakuhachiNote.REST) 1 else 0 },
          ).first()
          .key
      }
    }

  private fun mergeBlocks(blocks: List<BlockNote>): List<ShakuhachiNoteWithRegister> {
    if (blocks.isEmpty()) return emptyList()

    val merged = mutableListOf<ShakuhachiNoteWithRegister>()
    var lastRegister: ShakuhachiRegister? = null

    var current = normalizeBlock(blocks.first(), null)
    if (current.note != ShakuhachiNote.REST) {
      lastRegister = current.register
    }
    var duration = 1

    for (i in 1 until blocks.size) {
      val normalized = normalizeBlock(blocks[i], lastRegister)
      if (normalized.note != ShakuhachiNote.REST) {
        lastRegister = normalized.register
      }

      if (normalized == current) {
        duration += 1
      } else {
        merged.add(
          ShakuhachiNoteWithRegister(
            note = current.note,
            register = current.register ?: ShakuhachiRegister.OTSU,
            noteDuration = duration,
          ),
        )
        current = normalized
        duration = 1
      }
    }

    merged.add(
      ShakuhachiNoteWithRegister(
        note = current.note,
        register = current.register ?: ShakuhachiRegister.OTSU,
        noteDuration = duration,
      ),
    )

    return merged
  }

  private fun trimRests(notes: List<ShakuhachiNoteWithRegister>): List<ShakuhachiNoteWithRegister> {
    val firstNonRest = notes.indexOfFirst { it.note != ShakuhachiNote.REST }
    if (firstNonRest == -1) return emptyList()
    val lastNonRest = notes.indexOfLast { it.note != ShakuhachiNote.REST }
    return notes.subList(firstNonRest, lastNonRest + 1)
  }

  private fun normalizeBlock(
    block: BlockNote,
    lastRegister: ShakuhachiRegister?,
  ): BlockNote {
    if (block.note != ShakuhachiNote.REST) return block
    return BlockNote(ShakuhachiNote.REST, lastRegister ?: ShakuhachiRegister.OTSU)
  }

  private fun log2(value: Float): Double = ln(value.toDouble()) / ln(2.0)

  private data class BlockNote(
    val note: ShakuhachiNote,
    val register: ShakuhachiRegister?,
  )
}
