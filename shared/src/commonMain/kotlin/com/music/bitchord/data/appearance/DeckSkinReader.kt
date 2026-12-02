// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.data.appearance

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Outcome of parsing and validating a `.deckskin.json` v1 payload. */
sealed interface DeckSkinParseResult {
    data class Success(val skin: DeckSkin) : DeckSkinParseResult
    data class Error(val reason: String) : DeckSkinParseResult
}

/**
 * Strict reader, validator, and serializer for OpenDeck `.deckskin.json` (version 1) skins.
 *
 * Invalid, oversized, or unsupported skins never crash the player; callers can either inspect
 * [DeckSkinParseResult.Error] or use [parseOrFallback] to recover safely.
 */
object DeckSkinReader {
    private const val MAX_JSON_BYTES = 256 * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun parse(
        jsonText: String,
        isCustom: Boolean = true,
    ): DeckSkinParseResult {
        if (jsonText.isBlank()) {
            return DeckSkinParseResult.Error("Theme JSON is empty.")
        }
        if (jsonText.length > MAX_JSON_BYTES) {
            return DeckSkinParseResult.Error("Theme JSON exceeds 256 KB limit.")
        }

        val root = try {
            json.parseToJsonElement(jsonText)
        } catch (t: Throwable) {
            return DeckSkinParseResult.Error("Invalid JSON syntax: ${t.message ?: "parse failure"}")
        }

        val obj = root as? JsonObject
            ?: return DeckSkinParseResult.Error("Theme JSON root must be an object.")

        val versionElement = obj["version"] as? JsonPrimitive
        val version = if (versionElement != null && !versionElement.isString) {
            val dbl = versionElement.doubleOrNull
            val intVal = versionElement.intOrNull
            if (intVal != null && dbl != null && dbl == intVal.toDouble()) intVal else null
        } else {
            null
        }
        if (version != DeckSkin.SCHEMA_VERSION) {
            return DeckSkinParseResult.Error("Unsupported theme schema version: ${obj["version"]}")
        }

        val rawId = obj["id"].asStrictString()
            ?: return DeckSkinParseResult.Error("Theme \"id\" must be a string.")
        val id = rawId.trim()
        if (id.isEmpty() || id.length > DeckSkin.MAX_ID_LENGTH) {
            return DeckSkinParseResult.Error("Theme \"id\" must be 1..${DeckSkin.MAX_ID_LENGTH} characters.")
        }
        if (!isSafeIdentifier(id)) {
            return DeckSkinParseResult.Error("Theme \"id\" contains unsafe characters.")
        }

        val rawName = obj["name"].asStrictString()
            ?: return DeckSkinParseResult.Error("Theme \"name\" must be a string.")
        val name = rawName.trim()
        if (name.isEmpty() || name.length > DeckSkin.MAX_NAME_LENGTH) {
            return DeckSkinParseResult.Error("Theme \"name\" must be 1..${DeckSkin.MAX_NAME_LENGTH} characters.")
        }

        val familyEl = obj["family"]
        val familyName = if (familyEl == null || familyEl is JsonNull) {
            DeckFamilyId.WALKMAN.wireName
        } else {
            familyEl.asStrictString()
                ?: return DeckSkinParseResult.Error("Theme \"family\" must be a string.")
        }
        val family = DeckFamilyId.fromWireName(familyName)
            ?: return DeckSkinParseResult.Error("Unknown family \"$familyName\".")

        val labelStyle = obj["labelStyle"].asStrictString()
            ?.let { DeckLabelStyle.fromWireName(it) }
            ?: DeckLabelStyle.STRIPED_CLASSIC

        val keyStyle = obj["keyStyle"].asStrictString()
            ?.let { DeckKeyStyle.fromWireName(it) }
            ?: DeckKeyStyle.BEVELED_WALKMAN

        val cornerRadius = (obj["cornerRadius"] as? JsonPrimitive)
            ?.takeIf { !it.isString }
            ?.doubleOrNull
            ?.takeIf { it.isFinite() }
            ?.toFloat()
            ?.coerceIn(DeckSkin.MIN_CORNER_RADIUS, DeckSkin.MAX_CORNER_RADIUS)
            ?: DeckSkin.DEFAULT_CORNER_RADIUS

        val preferredLayout = obj["preferredLayout"].asStrictString()
            ?.let { DeckLayoutId.fromWireName(it) }

        val colorsObj = obj["colors"] as? JsonObject
            ?: return DeckSkinParseResult.Error("Theme \"colors\" object is required.")

        fun requiredColor(key: String): Result<Int> {
            val raw = colorsObj[key].asStrictString()
                ?: return Result.failure(IllegalArgumentException("Color \"$key\" must be a #RRGGBB or #AARRGGBB hex string."))
            return parseHexColor(key, raw)
        }

        fun optionalColor(key: String, fallback: Int): Result<Int> {
            val el = colorsObj[key]
            if (el == null || el is JsonNull) return Result.success(fallback)
            val raw = el.asStrictString()
                ?: return Result.failure(IllegalArgumentException("Color \"$key\" must be a #RRGGBB or #AARRGGBB hex string."))
            return parseHexColor(key, raw)
        }

        val colors = try {
            DeckSkinColors(
                pageBg = requiredColor("pageBg").getOrThrow(),
                panelBg = requiredColor("panelBg").getOrThrow(),
                bayBg = requiredColor("bayBg").getOrThrow(),
                speakerBg = requiredColor("speakerBg").getOrThrow(),
                speakerDots = requiredColor("speakerDots").getOrThrow(),
                accent = requiredColor("accent").getOrThrow(),
                accentDeep = requiredColor("accentDeep").getOrThrow(),
                keyTop = requiredColor("keyTop").getOrThrow(),
                keyBottom = requiredColor("keyBottom").getOrThrow(),
                keyEdge = requiredColor("keyEdge").getOrThrow(),
                keyLit = requiredColor("keyLit").getOrThrow(),
                keyLitEdge = requiredColor("keyLitEdge").getOrThrow(),
                shellBg = requiredColor("shellBg").getOrThrow(),
                labelBg = requiredColor("labelBg").getOrThrow(),
                labelStrip = requiredColor("labelStrip").getOrThrow(),
                labelStripe = requiredColor("labelStripe").getOrThrow(),
                caseSpine = requiredColor("caseSpine").getOrThrow(),
                paperBg = optionalColor("paperBg", DeckSkinColors.DEFAULT_PAPER_BG).getOrThrow(),
                paperRule = optionalColor("paperRule", DeckSkinColors.DEFAULT_PAPER_RULE).getOrThrow(),
                paperMargin = optionalColor("paperMargin", DeckSkinColors.DEFAULT_PAPER_MARGIN).getOrThrow(),
                meterFaceTop = optionalColor("meterFaceTop", DeckSkinColors.DEFAULT_METER_FACE_TOP).getOrThrow(),
                meterFaceBottom = optionalColor("meterFaceBottom", DeckSkinColors.DEFAULT_METER_FACE_BOTTOM).getOrThrow(),
                meterCasing = optionalColor("meterCasing", DeckSkinColors.DEFAULT_METER_CASING).getOrThrow(),
                vuRed = optionalColor("vuRed", DeckSkinColors.DEFAULT_VU_RED).getOrThrow(),
                segActive = optionalColor("segActive", DeckSkinColors.DEFAULT_SEG_ACTIVE).getOrThrow(),
                segBg = optionalColor("segBg", DeckSkinColors.DEFAULT_SEG_BG).getOrThrow(),
                rulerBg = optionalColor("rulerBg", DeckSkinColors.DEFAULT_RULER_BG).getOrThrow(),
                markerColor = optionalColor("markerColor", DeckSkinColors.DEFAULT_MARKER_COLOR).getOrThrow(),
                inkPrimary = optionalColor("inkPrimary", DeckSkinColors.DEFAULT_INK_PRIMARY).getOrThrow(),
                inkMuted = optionalColor("inkMuted", DeckSkinColors.DEFAULT_INK_MUTED).getOrThrow(),
            )
        } catch (t: Throwable) {
            return DeckSkinParseResult.Error(t.message ?: "Invalid color in theme.")
        }

        return DeckSkinParseResult.Success(
            DeckSkin(
                id = id,
                name = name,
                family = family,
                colors = colors,
                cornerRadius = cornerRadius,
                labelStyle = labelStyle,
                keyStyle = keyStyle,
                isCustom = isCustom,
                preferredLayout = preferredLayout,
            ),
        )
    }

    fun parseOrNull(jsonText: String, isCustom: Boolean = true): DeckSkin? =
        (parse(jsonText, isCustom) as? DeckSkinParseResult.Success)?.skin

    fun parseOrFallback(
        jsonText: String,
        fallback: DeckSkin = DeckSkin.FallbackCream,
        isCustom: Boolean = true,
    ): DeckSkin = parseOrNull(jsonText, isCustom) ?: fallback

    fun parseManifest(jsonText: String): DeckSkinManifest? {
        if (jsonText.isBlank() || jsonText.length > MAX_JSON_BYTES) return null
        val obj = runCatching { json.parseToJsonElement(jsonText) as? JsonObject }.getOrNull() ?: return null
        val version = (obj["version"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull ?: return null
        if (version != DeckSkin.SCHEMA_VERSION) return null

        val themes = (obj["themes"] as? JsonArray)?.mapNotNull { it.asStrictString()?.trim() }?.filter { it.isNotEmpty() }
            ?: return null
        val sections = obj["sections"] as? JsonObject
        fun sectionList(key: String): List<String> =
            (sections?.get(key) as? JsonArray)?.mapNotNull { it.asStrictString()?.trim() }?.filter { it.isNotEmpty() }.orEmpty()

        return DeckSkinManifest(
            version = version,
            themes = themes,
            primaryGrid = sectionList("primaryGrid"),
            diskCdVinyl = sectionList("diskCdVinyl"),
            specialCassette = sectionList("specialCassette"),
        )
    }

    fun toJson(skin: DeckSkin): String {
        val c = skin.colors
        val obj = buildJsonObject {
            put("version", DeckSkin.SCHEMA_VERSION)
            put("id", skin.id)
            put("name", skin.name)
            put("family", skin.family.wireName)
            skin.preferredLayout?.let { put("preferredLayout", it.wireName) }
            put("labelStyle", skin.labelStyle.wireName)
            put("keyStyle", skin.keyStyle.wireName)
            put("cornerRadius", skin.cornerRadius.toDouble())
            putJsonObject("colors") {
                put("pageBg", formatHex(c.pageBg))
                put("panelBg", formatHex(c.panelBg))
                put("bayBg", formatHex(c.bayBg))
                put("speakerBg", formatHex(c.speakerBg))
                put("speakerDots", formatHex(c.speakerDots))
                put("accent", formatHex(c.accent))
                put("accentDeep", formatHex(c.accentDeep))
                put("keyTop", formatHex(c.keyTop))
                put("keyBottom", formatHex(c.keyBottom))
                put("keyEdge", formatHex(c.keyEdge))
                put("keyLit", formatHex(c.keyLit))
                put("keyLitEdge", formatHex(c.keyLitEdge))
                put("shellBg", formatHex(c.shellBg))
                put("labelBg", formatHex(c.labelBg))
                put("labelStrip", formatHex(c.labelStrip))
                put("labelStripe", formatHex(c.labelStripe))
                put("caseSpine", formatHex(c.caseSpine))
                put("paperBg", formatHex(c.paperBg))
                put("paperRule", formatHex(c.paperRule))
                put("paperMargin", formatHex(c.paperMargin))
                put("meterFaceTop", formatHex(c.meterFaceTop))
                put("meterFaceBottom", formatHex(c.meterFaceBottom))
                put("meterCasing", formatHex(c.meterCasing))
                put("vuRed", formatHex(c.vuRed))
                put("segActive", formatHex(c.segActive))
                put("segBg", formatHex(c.segBg))
                put("rulerBg", formatHex(c.rulerBg))
                put("markerColor", formatHex(c.markerColor))
                put("inkPrimary", formatHex(c.inkPrimary))
                put("inkMuted", formatHex(c.inkMuted))
            }
        }
        return json.encodeToString(JsonObject.serializer(), obj)
    }

    internal fun parseHexColor(key: String, raw: String): Result<Int> {
        val trimmed = raw.trim().removePrefix("#")
        if (trimmed.length != 6 && trimmed.length != 8) {
            return Result.failure(IllegalArgumentException("Invalid hex color \"$raw\" for \"$key\"."))
        }
        val hex = if (trimmed.length == 6) "FF$trimmed" else trimmed
        val parsed = hex.toLongOrNull(16)
            ?: return Result.failure(IllegalArgumentException("Unparseable hex color \"$raw\" for \"$key\"."))
        return Result.success(parsed.toInt())
    }

    internal fun formatHex(argb: Int): String {
        val unsigned = argb.toLong() and 0xFFFFFFFFL
        return "#" + unsigned.toString(16).uppercase().padStart(8, '0')
    }

    private fun JsonElement?.asStrictString(): String? =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun isSafeIdentifier(id: String): Boolean {
        if (id.contains("..") || id.contains('/') || id.contains('\\')) return false
        return id.none { it.isISOControl() }
    }
}
