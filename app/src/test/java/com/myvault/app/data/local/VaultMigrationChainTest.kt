package com.myvault.app.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Test

class VaultMigrationChainTest {
    @Test
    fun registeredMigrations_coverEveryDatabaseVersionWithoutGaps() {
        val migrations = VaultDatabase.ALL_MIGRATIONS.sortedBy { it.startVersion }

        assertEquals(1, migrations.first().startVersion)
        migrations.zipWithNext().forEach { (current, next) ->
            assertEquals(current.endVersion, next.startVersion)
        }
        assertEquals(37, migrations.last().endVersion)
    }

    @Test
    fun migration26To27DropsOnlyRetiredAskAiStorageTables() {
        val executedSql = mutableListOf<String>()
        val database = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL" && !args.isNullOrEmpty()) {
                executedSql += args.first() as String
            }
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        VaultDatabase.MIGRATION_26_27.migrate(database)

        assertEquals(
            listOf(
                "DROP TABLE IF EXISTS ai_messages",
                "DROP TABLE IF EXISTS ai_conversations",
                "DROP TABLE IF EXISTS home_chat_history",
                "DROP TABLE IF EXISTS library_ai_file_cache",
                "DROP TABLE IF EXISTS library_pdf_text_cache",
            ),
            executedSql,
        )
    }

    @Test
    fun migration27To28AddsSelectedTextAndOrderedGeometryWithoutRewritingParents() {
        val executedSql = mutableListOf<String>()
        val database = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL" && !args.isNullOrEmpty()) {
                executedSql += args.first() as String
            }
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        VaultDatabase.MIGRATION_27_28.migrate(database)

        assertEquals("ALTER TABLE pdf_annotations ADD COLUMN selectedText TEXT", executedSql.first())
        assert(executedSql.any { it.contains("CREATE TABLE IF NOT EXISTS pdf_annotation_segments") })
        assert(executedSql.any { it.contains("FOREIGN KEY(annotationId) REFERENCES pdf_annotations(id)") })
        assert(executedSql.none { it.contains("DELETE FROM pdf_annotations", ignoreCase = true) })
        assert(executedSql.none { it.contains("DROP TABLE", ignoreCase = true) })
    }

    @Test
    fun migration28To29AddsOptionalFolderColorWithoutRewritingRows() {
        val executedSql = mutableListOf<String>()
        val database = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL" && !args.isNullOrEmpty()) executedSql += args.first() as String
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        VaultDatabase.MIGRATION_28_29.migrate(database)

        assertEquals(listOf("ALTER TABLE folders ADD COLUMN colorKey TEXT"), executedSql)
    }

    @Test
    fun migration30To31AddsIsolatedSyncTablesWithoutChangingUserTables() {
        val executedSql = mutableListOf<String>()
        val database = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL" && !args.isNullOrEmpty()) executedSql += args.first() as String
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        VaultDatabase.MIGRATION_30_31.migrate(database)

        assert(executedSql.any { it.contains("CREATE TABLE IF NOT EXISTS record_sync_pending") })
        assert(executedSql.any { it.contains("CREATE TRIGGER IF NOT EXISTS record_sync_capture_note_update") })
        assert(executedSql.none { it.contains("DROP TABLE", ignoreCase = true) })
        assert(executedSql.none { it.startsWith("ALTER TABLE notes") || it.startsWith("ALTER TABLE folders") })
    }

    @Test
    fun migration31To32DisablesSyncWithoutTouchingUserDataOrDroppingTables() {
        val executedSql = mutableListOf<String>()
        val database = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL" && !args.isNullOrEmpty()) executedSql += args.first() as String
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        VaultDatabase.MIGRATION_31_32.migrate(database)

        assertEquals(8, executedSql.size)
        assertEquals(
            "UPDATE record_sync_control SET enabled = 0, paused = 1, applyingRemote = 0",
            executedSql.first(),
        )
        assert(executedSql.drop(1).all { it.startsWith("DROP TRIGGER IF EXISTS record_sync_capture_") })
        assert(executedSql.none { it.contains("notes ") || it.contains("folders ") || it.contains("DROP TABLE") })
    }

    @Test
    fun migration36To37CreatesNotebookStickyNotesTableAndIndices() {
        val executedSql = mutableListOf<String>()
        val database = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL" && !args.isNullOrEmpty()) executedSql += args.first() as String
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        VaultDatabase.MIGRATION_36_37.migrate(database)

        assertEquals(4, executedSql.size)
        assert(executedSql[0].contains("CREATE TABLE IF NOT EXISTS notebook_sticky_notes"))
        assert(executedSql[0].contains("id TEXT NOT NULL PRIMARY KEY"))
        assert(executedSql[0].contains("text TEXT NOT NULL"))
        assert(executedSql[0].contains("colorPreset TEXT NOT NULL"))
        assert(executedSql[0].contains("isProminent INTEGER NOT NULL"))
        assert(executedSql[0].contains("sortOrder INTEGER NOT NULL"))
        assert(executedSql[1].contains("CREATE INDEX IF NOT EXISTS index_notebook_sticky_notes_isProminent_sortOrder"))
        assert(executedSql[2].contains("CREATE INDEX IF NOT EXISTS index_notebook_sticky_notes_sortOrder"))
        assert(executedSql[3].contains("CREATE INDEX IF NOT EXISTS index_notebook_sticky_notes_updatedAt"))
        assert(executedSql.none { it.contains("DROP TABLE", ignoreCase = true) })
    }
}
