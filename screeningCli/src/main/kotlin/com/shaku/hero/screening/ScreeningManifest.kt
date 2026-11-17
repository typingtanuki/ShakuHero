package com.shaku.hero.screening

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.Instant

internal data class ScreeningManifestItem(
  val path: String,
  val contentHash: String?,
  val result: AudioScreeningResult?,
  val error: String?,
)

internal object ScreeningManifest {
  private const val SCHEMA_VERSION = 1
  private val json = Json { prettyPrint = true }

  fun readExisting(path: Path): List<JsonObject> {
    if (!Files.exists(path)) return emptyList()
    val root = json.parseToJsonElement(Files.readString(path)).jsonObject
    val schemaVersion = root["schemaVersion"]?.jsonPrimitive?.intOrNull
    require(schemaVersion == SCHEMA_VERSION) {
      "Manifest must use schemaVersion $SCHEMA_VERSION; refusing to replace an unknown manifest format."
    }
    return root["entries"]?.jsonArray?.map(JsonElement::jsonObject)
      ?: throw IllegalArgumentException("Manifest is missing its entries array.")
  }

  fun write(
    path: Path,
    existingEntries: List<JsonObject>,
    updates: List<ScreeningManifestItem>,
  ): Int {
    val entriesByKey = LinkedHashMap<Pair<String, String>, JsonObject>()
    for (entry in existingEntries) entriesByKey[keyOf(entry)] = entry
    for (item in updates) {
      val entry = toJson(item)
      entriesByKey[keyOf(entry)] = entry
    }

    val output =
      buildJsonObject {
        put("schemaVersion", JsonPrimitive(SCHEMA_VERSION))
        put("updatedAt", JsonPrimitive(Instant.now().toString()))
        put(
          "entries",
          buildJsonArray {
            entriesByKey.values.forEach(::add)
          },
        )
      }
    val absolutePath = path.toAbsolutePath().normalize()
    val parent = absolutePath.parent ?: throw IllegalArgumentException("Manifest path has no parent directory.")
    Files.createDirectories(parent)
    val temporaryPath = Files.createTempFile(parent, "screening-manifest-", ".tmp")
    try {
      Files.newBufferedWriter(temporaryPath, StandardCharsets.UTF_8).use { writer ->
        writer.write(json.encodeToString(output))
        writer.write("\n")
      }
      try {
        Files.move(temporaryPath, absolutePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
      } catch (_: AtomicMoveNotSupportedException) {
        Files.move(temporaryPath, absolutePath, StandardCopyOption.REPLACE_EXISTING)
      }
    } finally {
      Files.deleteIfExists(temporaryPath)
    }
    return entriesByKey.size
  }

  private fun keyOf(entry: JsonObject): Pair<String, String> {
    val path =
      entry["path"]?.jsonPrimitive?.content
        ?: throw IllegalArgumentException("Manifest entry is missing its path key.")
    val hash =
      entry["contentHash"]?.let { element -> if (element == JsonNull) "" else element.jsonPrimitive.content }
        ?: ""
    return Pair(path, hash)
  }

  private fun toJson(item: ScreeningManifestItem): JsonObject =
    buildJsonObject {
      put("path", JsonPrimitive(item.path))
      put("contentHash", item.contentHash?.let(::JsonPrimitive) ?: JsonNull)
      if (item.result == null) {
        put("status", JsonPrimitive("error"))
        put("error", JsonPrimitive(item.error ?: "Unknown screening error."))
      } else {
        put("status", JsonPrimitive("screened"))
        put("durationMs", JsonPrimitive(item.result.durationMs))
        put("modelVersion", JsonPrimitive(item.result.modelVersion))
        put("policyVersion", JsonPrimitive(item.result.policyVersion))
        put("decision", JsonPrimitive(item.result.decision.toOutputLabel()))
        put("reasonCodes", stringsToJson(item.result.reasonCodes))
        put("meanActiveEventScores", item.result.meanActiveEventScores?.let(::scoresToJson) ?: JsonNull)
        put("activeWindowCount", JsonPrimitive(item.result.activeWindowCount))
        put(
          "activeSpans",
          buildJsonArray {
            item.result.activeSpans.forEach { span ->
              add(
                buildJsonObject {
                  put("startMs", JsonPrimitive(span.startMs))
                  put("endMs", JsonPrimitive(span.endMs))
                },
              )
            }
          },
        )
        put(
          "windows",
          buildJsonArray {
            item.result.windows.forEach { window ->
              add(
                buildJsonObject {
                  put("startMs", JsonPrimitive(window.startMs))
                  put("active", JsonPrimitive(window.active))
                  put("rms", JsonPrimitive(window.rms))
                  put("eventScores", scoresToJson(window.eventScores))
                  put("voicedFrameFraction", JsonPrimitive(window.voicedFrameFraction))
                  put("multiPitchFrameFraction", JsonPrimitive(window.multiPitchFrameFraction))
                  put("reasonCodes", stringsToJson(window.reasonCodes))
                },
              )
            }
          },
        )
      }
    }

  private fun scoresToJson(scores: AudioEventScores): JsonObject =
    buildJsonObject {
      put("flute", JsonPrimitive(scores.flute))
      put("windInstrument", JsonPrimitive(scores.windInstrument))
      put("singing", JsonPrimitive(scores.singing))
      put("speech", JsonPrimitive(scores.speech))
      put("pluckedStringInstrument", JsonPrimitive(scores.pluckedStringInstrument))
      put("percussion", JsonPrimitive(scores.percussion))
      put("music", JsonPrimitive(scores.music))
    }

  private fun stringsToJson(values: List<String>): JsonArray =
    buildJsonArray {
      values.forEach { value -> add(JsonPrimitive(value)) }
    }
}

internal fun ScreeningDecision.toOutputLabel(): String = name.lowercase().replace('_', '-')
