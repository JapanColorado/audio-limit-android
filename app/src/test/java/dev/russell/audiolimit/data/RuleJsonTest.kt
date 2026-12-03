package dev.russell.audiolimit.data

import com.google.common.truth.Truth.assertThat
import dev.russell.audiolimit.domain.BlockWindow
import dev.russell.audiolimit.domain.Rule
import dev.russell.audiolimit.domain.RuleKind
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY

class RuleJsonTest {
    @Test
    fun `a draft survives a round trip`() {
        val rule = Rule(
            id = 7,
            name = "Evenings",
            kind = RuleKind.GROUP,
            packages = setOf("b", "a"),
            limitMinutes = 45,
            limitDays = setOf(MONDAY, FRIDAY),
            windows = listOf(BlockWindow(22 * 60, 6 * 60, setOf(SATURDAY))),
        )
        assertThat(RuleJson.decode(RuleJson.encode(rule))).isEqualTo(rule)
        val schedule = Rule(name = "", kind = RuleKind.TOTAL, packages = emptySet(), limitMinutes = null)
        assertThat(RuleJson.decode(RuleJson.encode(schedule))).isEqualTo(schedule)
    }
}
