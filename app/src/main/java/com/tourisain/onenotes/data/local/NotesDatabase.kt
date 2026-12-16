package com.tourisain.onenotes.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.Database
import androidx.room.migration.Migration
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PaintDocumentEntity::class,
        NotebookEntity::class,
        NoteTagEntity::class,
        NoteTagLinkEntity::class,
    ],
    version = 20,
    exportSchema = true,
)
abstract class NotesDatabase : RoomDatabase() {
    abstract fun paintDao(): PaintDao
    abstract fun notebookDao(): NotebookDao
}

object NotesDatabaseFactory {
    @Volatile
    private var instance: NotesDatabase? = null

    fun getDatabase(context: Context): NotesDatabase =
        instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
            NotesDatabase::class.java,
                "one_notes.db",
            )
                .addMigrations(
                    MIGRATION_1_6,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11,
                    MIGRATION_11_12,
                    MIGRATION_12_13,
                    MIGRATION_13_14,
                    MIGRATION_14_15,
                    MIGRATION_15_16,
                    MIGRATION_16_17,
                    MIGRATION_17_18,
                    MIGRATION_18_19,
                    MIGRATION_19_20,
                )
                .build()
                .also { instance = it }
        }
}

private val MIGRATION_1_6 = object : Migration(1, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        ensureNotesColumns(db)
        createNoteIndexes(db)
    }
}

private val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        ensureNotesColumns(db)
    }
}

private val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        ensureNotesColumns(db)
    }
}

private val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        ensureNotesColumns(db)
        createNoteIndexes(db)
    }
}

private val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        ensureNotesColumns(db)
    }
}

private val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        ensureNotesColumns(db)
    }
}

private val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        ensureNotesColumns(db)
        createNoteIndexes(db)
    }
}

private val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        ensureNotesColumns(db)
        createNoteIndexes(db)
    }
}

private val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        ensureNotesColumns(db)
        createNoteIndexes(db)
    }
}

private val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        ensureNotesColumns(db)
        createNoteIndexes(db)
    }
}

private val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        ensureNotesColumns(db)
        createNoteIndexes(db)
    }
}

private val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        ensureNotesColumns(db)
        createNoteIndexes(db)
    }
}

private val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        ensureNotesColumns(db)
    }
}

private val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // v13/v14/v15 的 schema identityHash 完全相同，本迁移实际是空变更。
        // audioPath/audioStartUptime 从未出现在任何导出 schema 版本中，原先无条件 DROP 会抛
        // "no such column" 导致 v14 升 v15 的用户启动即崩。这里先探测列是否存在再删。
        val columns = db.tableColumns("notes")
        if ("audioPath" in columns) {
            db.execSQL("ALTER TABLE notes DROP COLUMN audioPath")
        }
        if ("audioStartUptime" in columns) {
            db.execSQL("ALTER TABLE notes DROP COLUMN audioStartUptime")
        }
    }
}

private val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // 非破坏性：只加一列，带默认值，老笔记不受影响。
        db.execSQL("ALTER TABLE notes ADD COLUMN handwritingText TEXT NOT NULL DEFAULT ''")
    }
}

private val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // 只建绘画模式的新表与新索引，绝不碰 notes 表 —— 老用户的笔记一条都不能动。
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS paint_documents (
                id TEXT NOT NULL,
                title TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL,
                strokesJson TEXT NOT NULL,
                strokeCount INTEGER NOT NULL,
                PRIMARY KEY(id)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS index_paint_documents_updatedAt
            ON paint_documents(updatedAt)
            """.trimIndent(),
        )
    }
}

private val MIGRATION_17_18 = object : Migration(17, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // 笔记库的新数据层：只建笔记本 / 标签 / 关联三张新表，
        // notes 表一个字节都不动 —— 老用户的笔记一条都不能少。
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS notebooks (
                id TEXT NOT NULL,
                name TEXT NOT NULL,
                sortOrder INTEGER NOT NULL,
                createdAt INTEGER NOT NULL,
                PRIMARY KEY(id)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE UNIQUE INDEX IF NOT EXISTS index_notebooks_name
            ON notebooks(name)
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS note_tags (
                id TEXT NOT NULL,
                name TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                PRIMARY KEY(id)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE UNIQUE INDEX IF NOT EXISTS index_note_tags_name
            ON note_tags(name)
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS note_tag_links (
                noteId TEXT NOT NULL,
                tagId TEXT NOT NULL,
                PRIMARY KEY(noteId, tagId)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS index_note_tag_links_tagId
            ON note_tag_links(tagId)
            """.trimIndent(),
        )
    }
}

private val MIGRATION_18_19 = object : Migration(18, 19) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // 笔记库升成一等对象：只加列，不动老数据。
        // notebookId 默认空串 —— 老笔记、老画作一律留在「未分类」，一条都不删。
        db.execSQL("ALTER TABLE notes ADD COLUMN notebookId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE paint_documents ADD COLUMN notebookId TEXT NOT NULL DEFAULT ''")
        // 库里改名时要记时间；老库没有这一列，补 0。
        db.execSQL("ALTER TABLE notebooks ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * v19 → v20：旧手写笔记世界整体退场。
 *
 * `notes` 表连同它的索引一起删干净 —— 手写数据按产品决定彻底删除，不做迁移。
 * `paint_documents` / `notebooks` / `note_tags` / `note_tag_links` 一张表都不动。
 */
private val MIGRATION_19_20 = object : Migration(19, 20) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // 索引跟着表一起没：DROP TABLE 已经会带走它们，这里显式再删一遍是为了
        // 「表没了索引还在」这种半吊子状态不会留在用户机器上。
        db.execSQL("DROP INDEX IF EXISTS index_notes_deletedAt_isArchived_isPinned_updatedAt")
        db.execSQL("DROP INDEX IF EXISTS index_notes_deletedAt_updatedAt")
        db.execSQL("DROP INDEX IF EXISTS index_notes_strokeCount_updatedAt")
        db.execSQL("DROP INDEX IF EXISTS index_notes_isFavorite_lastOpenedAt")
        db.execSQL("DROP INDEX IF EXISTS index_notes_openCount_updatedAt")
        db.execSQL("DROP INDEX IF EXISTS index_notes_templateId_updatedAt")
        db.execSQL("DROP TABLE IF EXISTS notes")
    }
}

private fun ensureNotesColumns(db: SupportSQLiteDatabase) {
    if (!db.hasTable("notes")) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS notes (
                id TEXT NOT NULL,
                title TEXT NOT NULL,
                strokesJson TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL,
                deletedAt INTEGER,
                isPinned INTEGER NOT NULL DEFAULT 0,
                isArchived INTEGER NOT NULL DEFAULT 0,
                paperColor INTEGER NOT NULL DEFAULT 4294966262,
                paperTemplate TEXT NOT NULL DEFAULT 'Lined',
                strokeCount INTEGER NOT NULL DEFAULT 0,
                thumbnailPath TEXT,
                previewStrokesJson TEXT,
                stickersJson TEXT NOT NULL DEFAULT '[]',
                pageMode TEXT NOT NULL DEFAULT 'InfiniteCanvas',
                pageStrokesJson TEXT,
                currentPageIndex INTEGER NOT NULL DEFAULT 0,
                pageCount INTEGER NOT NULL DEFAULT 1,
                passwordSalt TEXT,
                passwordHash TEXT,
                folderName TEXT NOT NULL DEFAULT '',
                groupName TEXT NOT NULL DEFAULT '',
                tags TEXT NOT NULL DEFAULT '',
                templateId TEXT NOT NULL DEFAULT '',
                isFavorite INTEGER NOT NULL DEFAULT 0,
                lastOpenedAt INTEGER NOT NULL DEFAULT 0,
                openCount INTEGER NOT NULL DEFAULT 0,
                contentIntegrityHash TEXT,
                lastSelectedTool TEXT NOT NULL DEFAULT 'Pen',
                lastSelectedColor INTEGER NOT NULL DEFAULT 4280097560,
                lastStrokeWidth REAL NOT NULL DEFAULT 6.0,
                lastZoom REAL NOT NULL DEFAULT 1.0,
                lastPanX REAL NOT NULL DEFAULT 0.0,
                lastPanY REAL NOT NULL DEFAULT 0.0,
                PRIMARY KEY(id)
            )
            """.trimIndent(),
        )
        return
    }

    val columns = db.tableColumns("notes")
    db.addColumnIfMissing(columns, "deletedAt", "INTEGER")
    db.addColumnIfMissing(columns, "isPinned", "INTEGER NOT NULL DEFAULT 0")
    db.addColumnIfMissing(columns, "isArchived", "INTEGER NOT NULL DEFAULT 0")
    db.addColumnIfMissing(columns, "paperColor", "INTEGER NOT NULL DEFAULT 4294966262")
    db.addColumnIfMissing(columns, "paperTemplate", "TEXT NOT NULL DEFAULT 'Lined'")
    db.addColumnIfMissing(columns, "strokeCount", "INTEGER NOT NULL DEFAULT 0")
    db.addColumnIfMissing(columns, "thumbnailPath", "TEXT")
    db.addColumnIfMissing(columns, "passwordSalt", "TEXT")
    db.addColumnIfMissing(columns, "passwordHash", "TEXT")
    db.addColumnIfMissing(columns, "previewStrokesJson", "TEXT")
    db.addColumnIfMissing(columns, "stickersJson", "TEXT NOT NULL DEFAULT '[]'")
    db.addColumnIfMissing(columns, "pageMode", "TEXT NOT NULL DEFAULT 'InfiniteCanvas'")
    db.addColumnIfMissing(columns, "pageStrokesJson", "TEXT")
    db.addColumnIfMissing(columns, "currentPageIndex", "INTEGER NOT NULL DEFAULT 0")
    db.addColumnIfMissing(columns, "pageCount", "INTEGER NOT NULL DEFAULT 1")
    db.addColumnIfMissing(columns, "folderName", "TEXT NOT NULL DEFAULT ''")
    db.addColumnIfMissing(columns, "groupName", "TEXT NOT NULL DEFAULT ''")
    db.addColumnIfMissing(columns, "tags", "TEXT NOT NULL DEFAULT ''")
    db.addColumnIfMissing(columns, "templateId", "TEXT NOT NULL DEFAULT ''")
    db.addColumnIfMissing(columns, "isFavorite", "INTEGER NOT NULL DEFAULT 0")
    db.addColumnIfMissing(columns, "lastOpenedAt", "INTEGER NOT NULL DEFAULT 0")
    db.addColumnIfMissing(columns, "openCount", "INTEGER NOT NULL DEFAULT 0")
    db.addColumnIfMissing(columns, "contentIntegrityHash", "TEXT")
    db.addColumnIfMissing(columns, "lastSelectedTool", "TEXT NOT NULL DEFAULT 'Pen'")
    db.addColumnIfMissing(columns, "lastSelectedColor", "INTEGER NOT NULL DEFAULT 4280097560")
    db.addColumnIfMissing(columns, "lastStrokeWidth", "REAL NOT NULL DEFAULT 6.0")
    db.addColumnIfMissing(columns, "lastZoom", "REAL NOT NULL DEFAULT 1.0")
    db.addColumnIfMissing(columns, "lastPanX", "REAL NOT NULL DEFAULT 0.0")
    db.addColumnIfMissing(columns, "lastPanY", "REAL NOT NULL DEFAULT 0.0")
}

private fun createNoteIndexes(db: SupportSQLiteDatabase) {
    db.execSQL(
        """
        CREATE INDEX IF NOT EXISTS index_notes_deletedAt_isArchived_isPinned_updatedAt
        ON notes(deletedAt, isArchived, isPinned, updatedAt)
        """.trimIndent(),
    )
    db.execSQL(
        """
        CREATE INDEX IF NOT EXISTS index_notes_deletedAt_updatedAt
        ON notes(deletedAt, updatedAt)
        """.trimIndent(),
    )
    db.execSQL(
        """
        CREATE INDEX IF NOT EXISTS index_notes_strokeCount_updatedAt
        ON notes(strokeCount, updatedAt)
        """.trimIndent(),
    )
    db.execSQL(
        """
        CREATE INDEX IF NOT EXISTS index_notes_isFavorite_lastOpenedAt
        ON notes(isFavorite, lastOpenedAt)
        """.trimIndent(),
    )
    db.execSQL(
        """
        CREATE INDEX IF NOT EXISTS index_notes_openCount_updatedAt
        ON notes(openCount, updatedAt)
        """.trimIndent(),
    )
    db.execSQL(
        """
        CREATE INDEX IF NOT EXISTS index_notes_templateId_updatedAt
        ON notes(templateId, updatedAt)
        """.trimIndent(),
    )
}

private fun SupportSQLiteDatabase.hasTable(tableName: String): Boolean =
    query("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf(tableName)).use { cursor ->
        cursor.moveToFirst()
    }

private fun SupportSQLiteDatabase.tableColumns(tableName: String): Set<String> =
    query("PRAGMA table_info($tableName)").use { cursor ->
        buildSet {
            val nameIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                add(cursor.getString(nameIndex))
            }
        }
    }

private fun SupportSQLiteDatabase.addColumnIfMissing(columns: Set<String>, name: String, definition: String) {
    if (name !in columns) {
        execSQL("ALTER TABLE notes ADD COLUMN $name $definition")
    }
}
