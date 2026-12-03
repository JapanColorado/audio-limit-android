package dev.russell.audiolimit.data

import dev.russell.audiolimit.data.db.UsageDao
import dev.russell.audiolimit.domain.Span
import dev.russell.audiolimit.domain.UsageMath
import kotlinx.coroutines.flow.Flow
import java.util.concurrent.ConcurrentHashMap

class UsageRepository(private val dao: UsageDao) {
    /**
     * Every package that has ever played. Rows are never deleted, so after one full read this only grows,
     * and it grows through [spans]: the Enforcer reads today's spans before asking for [mediaPackages].
     */
    private val known = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var loaded = false

    suspend fun spans(from: Long, to: Long): List<Span> =
        dao.overlapping(from, to)
            .map { Span(it.packageName, it.startMillis, it.endMillis) }
            .also { spans -> spans.forEach { known += it.packageName } }

    suspend fun totals(from: Long, to: Long): Map<String, Long> = UsageMath.totals(spans(from, to), from, to)

    /** Reads the whole table once; after that, packages seen by [spans] keep it current. */
    suspend fun mediaPackages(): Set<String> {
        if (!loaded) {
            known += dao.mediaPackages()
            loaded = true
        }
        return known.toSet()
    }

    fun changes(): Flow<Long?> = dao.observeLatestEnd()
}
