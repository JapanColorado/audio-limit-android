package dev.russell.audiolimit.export

import com.google.common.truth.Truth.assertThat
import dev.russell.audiolimit.data.AppSettings
import dev.russell.audiolimit.domain.BlockWindow
import dev.russell.audiolimit.domain.Evaluation
import dev.russell.audiolimit.domain.Rule
import dev.russell.audiolimit.domain.RuleKind
import dev.russell.audiolimit.domain.RuleStatus
import dev.russell.audiolimit.domain.Span
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.ZoneOffset
import java.time.ZonedDateTime

/** The rows must match Bulwark's import contract (`self-control-apps/android/IMPORT.md`) exactly. */
class ExportRowsTest {
    private val group = Rule(
        id = 7,
        name = "Evenings",
        kind = RuleKind.GROUP,
        packages = setOf("com.b", "com.a"),
        limitMinutes = 45,
        limitDays = setOf(MONDAY, FRIDAY),
        windows = listOf(BlockWindow(22 * 60, 6 * 60, setOf(SATURDAY, SUNDAY))),
    )
    private val schedule = Rule(id = 2, name = "All", kind = RuleKind.TOTAL, packages = setOf("com.x"), limitMinutes = null)

    @Test
    fun `rules carry the stored fields, by id`() {
        val rows = ExportRows.rules(listOf(group, schedule))
        assertThat(rows.map { it.toList() }).containsExactly(
            listOf(2L, "All", "TOTAL", """["com.x"]""", null, 0x7f, "[]"),
            listOf(7L, "Evenings", "GROUP", """["com.a","com.b"]""", 45, 0b10001, """[{"start":1320,"end":360,"days":96}]"""),
        ).inOrder()
        assertThat(ExportRows.RULE_COLUMNS.toList())
            .containsExactly("id", "name", "kind", "packages", "limit_minutes", "limit_days", "windows").inOrder()
    }

    @Test
    fun `settings use 0 or 1 for booleans`() {
        assertThat(ExportRows.settings(AppSettings(resetHour = 3, protectSettings = false, warnMinutes = 0)).toList())
            .containsExactly(3, 0, 0).inOrder()
        assertThat(ExportRows.settings(AppSettings()).toList()).containsExactly(4, 1, 5).inOrder()
    }

    @Test
    fun `usage is ordered by start and since keeps segments ending after it`() {
        val spans = listOf(Span("com.b", 300, 400), Span("com.a", 100, 200), Span("com.a", 150, 260))
        assertThat(ExportRows.usage(spans, null).map { it.toList() }).containsExactly(
            listOf("com.a", 100L, 200L), listOf("com.a", 150L, 260L), listOf("com.b", 300L, 400L),
        ).inOrder()
        assertThat(ExportRows.usage(spans, 200).map { it[1] }).containsExactly(150L, 300L).inOrder()
    }

    @Test
    fun `state is the latest frozen time, or null`() {
        val reset = ZonedDateTime.of(2026, 12, 17, 4, 0, 0, 0, ZoneOffset.UTC)
        val blocking = RuleStatus(group, usedMillis = 50 * 60_000L, limitMillis = 45 * 60_000L, activeWindowEnd = null, nextReset = reset)
        assertThat(ExportRows.state(Evaluation(listOf(blocking), emptySet(), reset.minusDays(1), reset)).toList())
            .containsExactly(reset.toInstant().toEpochMilli())
        assertThat(ExportRows.state(Evaluation.NONE).toList()).containsExactly(null)
    }

    @Test
    fun `version is the contract version`() {
        assertThat(ExportRows.version("0.1.0.9").toList()).containsExactly(1, "0.1.0.9").inOrder()
    }
}
