package dev.russell.audiolimit.data

import com.google.common.truth.Truth.assertThat
import dev.russell.audiolimit.data.db.UsageDao
import dev.russell.audiolimit.data.db.UsageSegment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Test

class UsageRepositoryTest {
    private class FakeDao : UsageDao {
        val rows = mutableListOf<UsageSegment>()
        var distinctQueries = 0

        override suspend fun insert(segment: UsageSegment): Long {
            rows += segment.copy(id = rows.size + 1L)
            return rows.size.toLong()
        }

        override suspend fun extend(id: Long, end: Long) {
            val i = rows.indexOfFirst { it.id == id }
            rows[i] = rows[i].copy(endMillis = end)
        }

        override suspend fun overlapping(from: Long, to: Long) = rows.filter { it.endMillis > from && it.startMillis < to }

        override suspend fun mediaPackages(): List<String> {
            distinctQueries++
            return rows.map { it.packageName }.distinct()
        }

        override fun observeLatestEnd(): Flow<Long?> = emptyFlow()
    }

    @Test
    fun `media packages are read from the table once, then kept current from spans`() = runBlocking {
        val dao = FakeDao()
        dao.insert(UsageSegment(packageName = "old", startMillis = 0, endMillis = 10))
        val repo = UsageRepository(dao)

        assertThat(repo.mediaPackages()).containsExactly("old")

        // A package that starts playing today shows up through the day's spans, even before its first flush.
        dao.insert(UsageSegment(packageName = "new", startMillis = 1_000, endMillis = 1_000))
        repo.totals(500, 2_000)
        assertThat(repo.mediaPackages()).containsExactly("old", "new")
        assertThat(dao.distinctQueries).isEqualTo(1)
    }
}
