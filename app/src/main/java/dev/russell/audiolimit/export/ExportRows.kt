package dev.russell.audiolimit.export

import dev.russell.audiolimit.data.AppSettings
import dev.russell.audiolimit.domain.DayMask
import dev.russell.audiolimit.domain.Evaluation
import dev.russell.audiolimit.domain.Rule
import dev.russell.audiolimit.domain.Span
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * The rows [ExportProvider] hands to Bulwark's one-time import. The columns, their order and the JSON
 * shapes are a contract with Bulwark (`self-control-apps/android/IMPORT.md`): don't change them.
 */
object ExportRows {
    /** The contract version Bulwark checks before reading anything else. */
    const val VERSION = 1

    val VERSION_COLUMNS = arrayOf("version", "app_version")
    val RULE_COLUMNS = arrayOf("id", "name", "kind", "packages", "limit_minutes", "limit_days", "windows")
    val SETTINGS_COLUMNS = arrayOf("reset_hour", "protect_settings", "warn_minutes")
    val USAGE_COLUMNS = arrayOf("package", "start", "end")
    val STATE_COLUMNS = arrayOf("frozen_until")

    @Serializable
    private data class WindowRow(val start: Int, val end: Int, val days: Int)

    fun version(appVersion: String?): Array<Any?> = arrayOf(VERSION, appVersion)

    fun rules(rules: List<Rule>): List<Array<Any?>> = rules.sortedBy { it.id }.map { r ->
        arrayOf(
            r.id,
            r.name,
            r.kind.name,
            Json.encodeToString(r.packages.sorted()),
            r.limitMinutes,
            DayMask.of(r.limitDays),
            Json.encodeToString(r.windows.map { WindowRow(it.startMinute, it.endMinute, DayMask.of(it.days)) }),
        )
    }

    fun settings(s: AppSettings): Array<Any?> = arrayOf(s.resetHour, if (s.protectSettings) 1 else 0, s.warnMinutes)

    /** Segments by start; with [since], only those that end after it. */
    fun usage(spans: List<Span>, since: Long?): List<Array<Any?>> =
        spans.filter { since == null || it.end > since }.sortedBy { it.start }.map { arrayOf(it.packageName, it.start, it.end) }

    fun state(evaluation: Evaluation): Array<Any?> = arrayOf(evaluation.frozenUntil?.toInstant()?.toEpochMilli())
}
