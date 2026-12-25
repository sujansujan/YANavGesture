// Copyright (C) 2026  Sujan (YANavGesture)
//
// This file is part of YANavGesture.
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with this program.  If not, see <https://www.gnu.org/licenses/>.

package com.vijayyaso.navgesture.settings

import com.vijayyaso.navgesture.gesture.AppListStyle
import com.vijayyaso.navgesture.gesture.BubbleColor
import com.vijayyaso.navgesture.gesture.GestureConfiguration
import com.vijayyaso.navgesture.gesture.HapticStyle
import com.vijayyaso.navgesture.gesture.SwipeAction
import com.vijayyaso.navgesture.gesture.SwipeSlots

/** Complete portable snapshot of YANavGesture's user-configured settings. */
data class SettingsSnapshot(
    val configuration: GestureConfiguration,
    val favourites: List<String> = emptyList(),
    val bankApps: List<String> = emptyList(),
)

/**
 * Pure-Kotlin JSON backup & restore serializer (no org.json dependency, so JVM unit tests run
 * the exact same code path as the app).
 */
object SettingsBackup {

    const val FORMAT_VERSION = 1
    const val DEFAULT_FILE_NAME = "yanavgesture-backup.json"

    fun encode(snapshot: SettingsSnapshot): String {
        val c = snapshot.configuration
        val slotsMap = c.slots.encode().toSortedMap()
        val root = linkedMapOf<String, Any?>(
            "app" to "YANavGesture",
            "formatVersion" to FORMAT_VERSION,
            "configuration" to linkedMapOf<String, Any?>(
                "edgeWidthDp" to c.edgeWidthDp,
                "leftSideHeightPercent" to c.leftSideHeightPercent,
                "leftSidePositionPercent" to c.leftSidePositionPercent,
                "rightSideHeightPercent" to c.rightSideHeightPercent,
                "rightSidePositionPercent" to c.rightSidePositionPercent,
                "sideMinimumSwipeDistanceDp" to c.sideMinimumSwipeDistanceDp,
                "bottomMinimumSwipeDistanceDp" to c.bottomMinimumSwipeDistanceDp,
                "maximumArmDurationMs" to c.maximumArmDurationMs,
                "recentsLinePercent" to c.recentsLinePercent,
                "offAxisToleranceRatio" to c.offAxisToleranceRatio,
                "edgeAppListEnabled" to c.edgeAppListEnabled,
                "swapAppLists" to c.swapAppLists,
                "appListStyle" to c.appListStyle.name,
                "switcherStepDp" to c.switcherStepDp,
                "switcherAdaptiveSpeed" to c.switcherAdaptiveSpeed,
                "leftCornerShortcut" to c.leftCornerShortcut.id,
                "rightCornerShortcut" to c.rightCornerShortcut.id,
                "leftSplit" to c.slots.leftSplit,
                "rightSplit" to c.slots.rightSplit,
                "slots" to slotsMap,
                "longSwipeDp" to c.longSwipeDp,
                "waitMs" to c.waitMs,
                "hapticFeedbackEnabled" to c.hapticFeedbackEnabled,
                "hapticStyle" to c.hapticStyle.name,
                "bubbleColor" to c.bubbleColor.name,
                "bubbleOpacity" to c.bubbleOpacity,
                "bubbleShowLabel" to c.bubbleShowLabel,
                "keyboardAwareStrips" to c.keyboardAwareStrips,
                "hideGestureBar" to c.hideGestureBar,
                "landscapeConfirmEnabled" to c.landscapeConfirmEnabled,
                "circleToSearchEnabled" to c.circleToSearchEnabled,
                "circleToSearchFollowsSystemTiming" to c.circleToSearchFollowsSystemTiming,
                "circleToSearchHoldMs" to c.circleToSearchHoldMs,
            ),
            "favourites" to snapshot.favourites,
            "bankApps" to snapshot.bankApps,
        )
        return writeJson(root)
    }

    fun decode(json: String): Result<SettingsSnapshot> = runCatching {
        val parsed = parseJson(json)
        @Suppress("UNCHECKED_CAST")
        val root = parsed as? Map<String, Any?> ?: error("Backup must be a JSON object")
        @Suppress("UNCHECKED_CAST")
        val cfg = root["configuration"] as? Map<String, Any?> ?: error("Missing configuration section")
        val d = GestureConfiguration()

        @Suppress("UNCHECKED_CAST")
        val slotsObj = cfg["slots"] as? Map<String, Any?>
        val slots = SwipeSlots.decode(
            leftSplit = cfg.bool("leftSplit", d.slots.leftSplit),
            rightSplit = cfg.bool("rightSplit", d.slots.rightSplit),
        ) { key -> slotsObj?.get(key) as? String }

        val configuration = GestureConfiguration(
            edgeWidthDp = cfg.float("edgeWidthDp", d.edgeWidthDp).coerceIn(8f, 64f),
            leftSideHeightPercent = cfg.int("leftSideHeightPercent", d.leftSideHeightPercent)
                .coerceIn(GestureConfiguration.MIN_SIDE_HEIGHT_PERCENT, GestureConfiguration.MAX_SIDE_HEIGHT_PERCENT),
            leftSidePositionPercent = cfg.int("leftSidePositionPercent", d.leftSidePositionPercent)
                .coerceIn(GestureConfiguration.MIN_SIDE_POSITION_PERCENT, GestureConfiguration.MAX_SIDE_POSITION_PERCENT),
            rightSideHeightPercent = cfg.int("rightSideHeightPercent", d.rightSideHeightPercent)
                .coerceIn(GestureConfiguration.MIN_SIDE_HEIGHT_PERCENT, GestureConfiguration.MAX_SIDE_HEIGHT_PERCENT),
            rightSidePositionPercent = cfg.int("rightSidePositionPercent", d.rightSidePositionPercent)
                .coerceIn(GestureConfiguration.MIN_SIDE_POSITION_PERCENT, GestureConfiguration.MAX_SIDE_POSITION_PERCENT),
            sideMinimumSwipeDistanceDp = cfg.float("sideMinimumSwipeDistanceDp", d.sideMinimumSwipeDistanceDp).coerceIn(8f, 80f),
            bottomMinimumSwipeDistanceDp = cfg.float("bottomMinimumSwipeDistanceDp", d.bottomMinimumSwipeDistanceDp).coerceIn(4f, 60f),
            maximumArmDurationMs = cfg.long("maximumArmDurationMs", d.maximumArmDurationMs).coerceIn(300L, 3000L),
            recentsLinePercent = cfg.float("recentsLinePercent", d.recentsLinePercent).coerceIn(5f, 30f),
            offAxisToleranceRatio = cfg.float("offAxisToleranceRatio", d.offAxisToleranceRatio).coerceIn(0.2f, 3.0f),
            edgeAppListEnabled = cfg.bool("edgeAppListEnabled", d.edgeAppListEnabled),
            swapAppLists = cfg.bool("swapAppLists", d.swapAppLists),
            appListStyle = AppListStyle.decode(cfg.str("appListStyle")),
            switcherStepDp = cfg.float("switcherStepDp", d.switcherStepDp).coerceIn(12f, 120f),
            switcherAdaptiveSpeed = cfg.bool("switcherAdaptiveSpeed", d.switcherAdaptiveSpeed),
            leftCornerShortcut = SwipeAction.decode(cfg.str("leftCornerShortcut")),
            rightCornerShortcut = SwipeAction.decode(cfg.str("rightCornerShortcut")),
            slots = slots,
            longSwipeDp = cfg.float("longSwipeDp", d.longSwipeDp).coerceIn(80f, 240f),
            waitMs = cfg.long("waitMs", d.waitMs).coerceIn(200L, 800L),
            hapticFeedbackEnabled = cfg.bool("hapticFeedbackEnabled", d.hapticFeedbackEnabled),
            hapticStyle = HapticStyle.decode(cfg.str("hapticStyle")),
            bubbleColor = BubbleColor.decode(cfg.str("bubbleColor")),
            bubbleOpacity = cfg.float("bubbleOpacity", d.bubbleOpacity).coerceIn(0.3f, 1.0f),
            bubbleShowLabel = cfg.bool("bubbleShowLabel", d.bubbleShowLabel),
            keyboardAwareStrips = cfg.bool("keyboardAwareStrips", d.keyboardAwareStrips),
            hideGestureBar = cfg.bool("hideGestureBar", d.hideGestureBar),
            landscapeConfirmEnabled = cfg.bool("landscapeConfirmEnabled", d.landscapeConfirmEnabled),
            circleToSearchEnabled = cfg.bool("circleToSearchEnabled", d.circleToSearchEnabled),
            circleToSearchFollowsSystemTiming = cfg.bool("circleToSearchFollowsSystemTiming", d.circleToSearchFollowsSystemTiming),
            circleToSearchHoldMs = cfg.long("circleToSearchHoldMs", d.circleToSearchHoldMs).coerceIn(200L, 2000L),
        )
        val favourites = root.stringList("favourites")
        val bankApps = root.stringList("bankApps")
        SettingsSnapshot(configuration = configuration, favourites = favourites, bankApps = bankApps)
    }

    private fun Map<String, Any?>.bool(key: String, default: Boolean): Boolean =
        (this[key] as? Boolean) ?: default

    private fun Map<String, Any?>.str(key: String): String? = this[key] as? String

    private fun Map<String, Any?>.int(key: String, default: Int): Int =
        (this[key] as? Number)?.toInt() ?: default

    private fun Map<String, Any?>.float(key: String, default: Float): Float =
        (this[key] as? Number)?.toFloat()?.takeIf { it.isFinite() } ?: default

    private fun Map<String, Any?>.long(key: String, default: Long): Long =
        (this[key] as? Number)?.toLong() ?: default

    private fun Map<String, Any?>.stringList(key: String): List<String> =
        (this[key] as? List<*>)?.mapNotNull { it as? String }?.filter { it.isNotBlank() }?.distinct() ?: emptyList()

    private fun writeJson(value: Any?, indent: Int = 0): String {
        val sb = StringBuilder()
        appendJson(sb, value, indent)
        sb.append('\n')
        return sb.toString()
    }

    private fun appendJson(sb: StringBuilder, value: Any?, indent: Int) {
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(if (value) "true" else "false")
            is Number -> sb.append(value.toString())
            is String -> appendString(sb, value)
            is Map<*, *> -> {
                if (value.isEmpty()) {
                    sb.append("{}")
                    return
                }
                sb.append("{\n")
                val entries = value.entries.toList()
                entries.forEachIndexed { idx, (k, v) ->
                    sb.append("  ".repeat(indent + 1))
                    appendString(sb, k.toString())
                    sb.append(": ")
                    appendJson(sb, v, indent + 1)
                    if (idx < entries.lastIndex) sb.append(',')
                    sb.append('\n')
                }
                sb.append("  ".repeat(indent)).append('}')
            }
            is List<*> -> {
                if (value.isEmpty()) {
                    sb.append("[]")
                    return
                }
                sb.append("[\n")
                value.forEachIndexed { idx, item ->
                    sb.append("  ".repeat(indent + 1))
                    appendJson(sb, item, indent + 1)
                    if (idx < value.lastIndex) sb.append(',')
                    sb.append('\n')
                }
                sb.append("  ".repeat(indent)).append(']')
            }
            else -> appendString(sb, value.toString())
        }
    }

    private fun appendString(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c.code < 0x20) {
                    sb.append("\\u").append(c.code.toString(16).padStart(4, '0'))
                } else {
                    sb.append(c)
                }
            }
        }
        sb.append('"')
    }

    private fun parseJson(text: String): Any? {
        val reader = JsonReader(text)
        val result = reader.value()
        reader.skipWhitespace()
        if (!reader.atEnd()) error("Unexpected trailing JSON content")
        return result
    }

    private class JsonReader(private val text: String) {
        private var index = 0
        private var depth = 0

        fun atEnd() = index >= text.length

        fun skipWhitespace() {
            while (!atEnd() && text[index].isWhitespace()) index++
        }

        fun value(): Any? {
            skipWhitespace()
            if (atEnd()) error("Unexpected end of JSON")
            return when (val c = text[index]) {
                '{' -> nested(::obj)
                '[' -> nested(::array)
                '"' -> string()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (c == '-' || c.isDigit()) number() else error("Unexpected character '$c'")
            }
        }

        private fun <T> nested(read: () -> T): T {
            if (++depth > MAX_DEPTH) error("JSON nested too deep")
            return read().also { depth-- }
        }

        private fun expect(c: Char) {
            skipWhitespace()
            if (atEnd() || text[index] != c) error("Expected '$c'")
            index++
        }

        private fun peekIs(c: Char): Boolean {
            skipWhitespace()
            return !atEnd() && text[index] == c
        }

        private fun obj(): Map<String, Any?> {
            expect('{')
            val map = LinkedHashMap<String, Any?>()
            if (peekIs('}')) {
                index++
                return map
            }
            do {
                skipWhitespace()
                val key = string()
                expect(':')
                map[key] = value()
            } while (consumeComma())
            expect('}')
            return map
        }

        private fun array(): List<Any?> {
            expect('[')
            val list = ArrayList<Any?>()
            if (peekIs(']')) {
                index++
                return list
            }
            do {
                list.add(value())
            } while (consumeComma())
            expect(']')
            return list
        }

        private fun consumeComma(): Boolean {
            if (!peekIs(',')) return false
            index++
            return true
        }

        private fun literal(word: String, result: Any?): Any? {
            if (!text.startsWith(word, index)) error("Expected $word")
            index += word.length
            return result
        }

        private fun number(): Double {
            val start = index
            while (!atEnd() && text[index] in NUMBER_CHARS) index++
            return text.substring(start, index).toDoubleOrNull() ?: error("Invalid number")
        }

        private fun string(): String {
            if (atEnd() || text[index] != '"') error("Expected string")
            index++
            val out = StringBuilder()
            while (true) {
                if (atEnd()) error("Unterminated string")
                val c = text[index++]
                when (c) {
                    '"' -> return out.toString()
                    '\\' -> {
                        if (atEnd()) error("Unterminated escape")
                        when (val e = text[index++]) {
                            '"', '\\', '/' -> out.append(e)
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (index + 4 > text.length) error("Short unicode escape")
                                val code = text.substring(index, index + 4).toIntOrNull(16)
                                    ?: error("Invalid unicode escape")
                                index += 4
                                out.append(code.toChar())
                            }
                            else -> error("Invalid escape '\\$e'")
                        }
                    }
                    else -> out.append(c)
                }
            }
        }

        private companion object {
            const val NUMBER_CHARS = "0123456789+-.eE"
            const val MAX_DEPTH = 32
        }
    }
}
