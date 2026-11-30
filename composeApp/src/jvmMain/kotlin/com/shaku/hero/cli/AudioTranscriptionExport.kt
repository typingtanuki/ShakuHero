package com.shaku.hero.cli

import com.shaku.hero.audio.AudioTranscription
import com.shaku.hero.audio.uncertainTranscriptionNoteNumbers
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongLibraryTaxonomy
import com.shaku.hero.data.TranscriptionDiagnostics
import java.io.File
import java.security.MessageDigest
import kotlin.math.abs

internal object AudioTranscriptionExport {
  fun song(
    transcription: AudioTranscription,
    options: TranscribeCli.ParsedArgs,
    source: File,
  ): ShakuhachiSong {
    val sourceHash = sha256(source)
    val codeLocation = TranscribeCli::class.java.protectionDomain.codeSource.location
    val executable = File(codeLocation.toURI())
    val generatorHash = executable.takeIf { file -> file.isFile }?.let(::sha256)
    val notes = TranscribeCli.notesForOutput(transcription.notes, options.disableVolume)
    var pitched = 0
    var rests = 0
    var meri = 0
    var daiMeri = 0
    var octaveTransitions = 0
    var repeatedEdges = 0
    var previousInterval: Int? = null
    for (note in notes) {
      if (note.note == ShakuhachiNote.REST || note.note == ShakuhachiNote.PHRASE_END) {
        if (note.note == ShakuhachiNote.REST) rests++
        previousInterval = null
        continue
      }
      pitched++
      if (note.note.isMeri()) meri++
      if (note.note.isDaiMeri()) daiMeri++
      val interval = note.note.intervalFromRo + note.register.registerShift
      previousInterval?.let { previous ->
        if (abs(interval - previous) >= 12) octaveTransitions++
        if (interval == previous) repeatedEdges++
      }
      previousInterval = interval
    }
    val diagnostics =
      TranscriptionDiagnostics(
        sourceFileName = source.name,
        sourceSha256 = sourceHash,
        generatorSha256 = generatorHash,
        preferredLength = options.length,
        lengthSelectionMode = options.lengthSelectionMode.name,
        bpmOverride = options.bpm,
        multiPass = options.multiPass,
        continuousMelody = options.continuousMelody,
        volumeDynamics = !options.disableVolume,
        leadingSilenceMs = transcription.leadingSilenceMs,
        cleanupMode = TranscribeCli.audioCleanupMode.name,
        notationTranspositionSemitones = transcription.notationTranspositionSemitones,
        lengthIsAmbiguous = transcription.lengthIsAmbiguous,
        plausibleLengths = transcription.lengthCandidates.map { candidate -> candidate.length },
        detectedSourceBpm = transcription.sourceTempoEstimate?.bpm,
        sourceTempoConfidence = transcription.sourceTempoEstimate?.confidence,
        recordingTuningCents = transcription.recordingTuning?.offsetCents,
        meanSupportedCandidateScore = transcription.meanSupportedCandidateScore,
        supportedPitchFrameCoverage = transcription.supportedPitchFrameCoverage,
        untransposedIntervalsFromRo =
          transcription.untransposedNotes.map { note ->
            if (note.note == ShakuhachiNote.REST || note.note == ShakuhachiNote.PHRASE_END) {
              null
            } else {
              note.note.intervalFromRo + note.register.registerShift
            }
          },
        pitchedEventCount = pitched,
        restEventCount = rests,
        meriEventCount = meri,
        daiMeriEventCount = daiMeri,
        octaveTransitionCount = octaveTransitions,
        repeatedPitchEdgeCount = repeatedEdges,
        uncertainEventNumbers = uncertainTranscriptionNoteNumbers(notes),
        audioPreparationReport = transcription.audioPreparationReport,
        audioChannelSelection = transcription.audioChannelSelection,
      )
    val metadata = options.metadata
    return SongLibraryTaxonomy.normalizeSongMetadata(
      ShakuhachiSong(
        id = "audio-transcription:$sourceHash",
        title = metadata?.englishTitle?.takeIf { title -> title.isNotBlank() } ?: source.nameWithoutExtension,
        notes = notes,
        difficulty = MidiShakuConverter.computeSongComplexity(notes),
        recommendedLength = transcription.length,
        initialTempoBpm = transcription.bpm.toFloat(),
        versionLabel = "audio-transcription",
        japaneseTitle = metadata?.japaneseTitle,
        school = metadata?.school,
        history = metadata?.history,
        catalog = metadata?.catalog,
        century = metadata?.century,
        artist = metadata?.artist,
        transcriptionDiagnostics = diagnostics,
      ),
    )
  }

  private fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { stream ->
      val buffer = ByteArray(8192)
      while (true) {
        val count = stream.read(buffer)
        if (count < 0) break
        digest.update(buffer, 0, count)
      }
    }
    val bytes = digest.digest()
    val alphabet = "0123456789abcdef"
    val hex = CharArray(bytes.size * 2)
    bytes.forEachIndexed { index, byte ->
      val value = byte.toInt() and 0xff
      hex[index * 2] = alphabet[value ushr 4]
      hex[index * 2 + 1] = alphabet[value and 15]
    }
    return hex.concatToString()
  }
}
