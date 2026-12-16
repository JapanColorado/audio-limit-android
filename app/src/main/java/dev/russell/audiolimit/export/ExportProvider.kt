package dev.russell.audiolimit.export

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import dev.russell.audiolimit.AppGraph
import dev.russell.audiolimit.AudioLimitApp
import kotlinx.coroutines.runBlocking

/**
 * Read-only export of rules, settings, usage and lock state for Bulwark's one-time import
 * (`self-control-apps/android/IMPORT.md`). Only apps signed with this app's key can read it (the
 * signature-level `dev.russell.bulwark.permission.IMPORT`), and every write is refused.
 */
class ExportProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val graph = graph()
        return runBlocking {
            when (uri.pathSegments.singleOrNull()) {
                "version" -> cursor(ExportRows.VERSION_COLUMNS, listOf(ExportRows.version(appVersion())))
                "rules" -> cursor(ExportRows.RULE_COLUMNS, ExportRows.rules(graph.rules.getAll()))
                "settings" -> cursor(ExportRows.SETTINGS_COLUMNS, listOf(ExportRows.settings(graph.settings.current())))
                "usage" -> {
                    val since = uri.getQueryParameter("since")?.toLongOrNull()
                    cursor(ExportRows.USAGE_COLUMNS, ExportRows.usage(graph.usage.spans(since ?: Long.MIN_VALUE, Long.MAX_VALUE), since))
                }
                "state" -> cursor(ExportRows.STATE_COLUMNS, listOf(ExportRows.state(graph.enforcer.refresh())))
                else -> throw IllegalArgumentException("Unknown export path: $uri")
            }
        }
    }

    private fun cursor(columns: Array<String>, rows: List<Array<Any?>>): Cursor =
        MatrixCursor(columns, rows.size).apply { rows.forEach(::addRow) }

    private fun appVersion(): String? = context!!.run { packageManager.getPackageInfo(packageName, 0).versionName }

    /**
     * A query can arrive on a binder thread before [AudioLimitApp.onCreate] has built the graph (the
     * provider is published first), so wait for it briefly.
     */
    private fun graph(): AppGraph {
        val app = context!!.applicationContext as AudioLimitApp
        repeat(GRAPH_WAIT_TRIES) {
            runCatching { return app.graph }
            Thread.sleep(GRAPH_WAIT_MS)
        }
        return app.graph
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri = throw UnsupportedOperationException("Read-only")

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Read-only")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException("Read-only")

    private companion object {
        const val GRAPH_WAIT_TRIES = 200
        const val GRAPH_WAIT_MS = 25L
    }
}
