package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BookmarkEntity::class,
        HistoryEntity::class,
        SandboxedAppEntity::class,
        SettingsEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class BrowserDatabase : RoomDatabase() {
    abstract fun browserDao(): BrowserDao

    companion object {
        @Volatile
        private var INSTANCE: BrowserDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Rebuild sandboxed_apps with new isolation columns, deduplicated URLs, and unique index
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sandboxed_apps_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        url TEXT NOT NULL,
                        originHost TEXT NOT NULL,
                        iconEmoji TEXT NOT NULL,
                        iconColorHex TEXT NOT NULL,
                        iconPath TEXT,
                        processSlot INTEGER NOT NULL,
                        profileKey TEXT NOT NULL,
                        adBlock INTEGER NOT NULL,
                        isolatedStorage INTEGER NOT NULL,
                        desktopModeDefault INTEGER NOT NULL,
                        originLockEnabled INTEGER NOT NULL,
                        allowCamera INTEGER NOT NULL,
                        allowMicrophone INTEGER NOT NULL,
                        allowLocation INTEGER NOT NULL,
                        needsWipe INTEGER NOT NULL,
                        lastUsedTimestamp INTEGER NOT NULL,
                        timestamp INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                val cursor = db.query(
                    "SELECT id, name, url, iconEmoji, adBlock, isolatedStorage, timestamp FROM sandboxed_apps ORDER BY timestamp DESC"
                )
                val seenUrls = HashSet<String>()
                var nextSlot = 0
                cursor.use {
                    while (it.moveToNext()) {
                        val id = it.getLong(0)
                        val name = it.getString(1) ?: "Web App"
                        val rawUrl = (it.getString(2) ?: "").trim().removeSuffix("/")
                        if (rawUrl.isEmpty() || !seenUrls.add(rawUrl.lowercase())) {
                            continue
                        }
                        val emoji = it.getString(3) ?: "🌐"
                        val adBlock = it.getInt(4)
                        val isolated = it.getInt(5)
                        val ts = it.getLong(6)
                        val host = extractHost(rawUrl)
                        val slot = if (nextSlot < SandboxedAppEntity.DEDICATED_SLOT_COUNT) nextSlot++ else SandboxedAppEntity.OVERFLOW_SLOT
                        val profileKey = "app_${id}_${host.replace(Regex("[^a-zA-Z0-9_]"), "_").take(24)}"

                        db.execSQL(
                            """
                            INSERT INTO sandboxed_apps_new (
                                id, name, url, originHost, iconEmoji, iconColorHex, iconPath,
                                processSlot, profileKey, adBlock, isolatedStorage,
                                desktopModeDefault, originLockEnabled,
                                allowCamera, allowMicrophone, allowLocation,
                                needsWipe, lastUsedTimestamp, timestamp
                            ) VALUES (?, ?, ?, ?, ?, ?, NULL, ?, ?, ?, ?, 0, 1, 0, 0, 0, 0, ?, ?)
                            """.trimIndent(),
                            arrayOf<Any>(
                                id, name, rawUrl, host, emoji, "#0F766E",
                                slot, profileKey, adBlock, isolated, ts, ts
                            )
                        )
                    }
                }

                db.execSQL("DROP TABLE sandboxed_apps")
                db.execSQL("ALTER TABLE sandboxed_apps_new RENAME TO sandboxed_apps")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_sandboxed_apps_url ON sandboxed_apps (url)")
            }

            private fun extractHost(url: String): String {
                val withoutScheme = url.substringAfter("://", url)
                return withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#').lowercase()
            }
        }

        fun getDatabase(context: Context): BrowserDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    BrowserDatabase::class.java,
                    "weblite_browser_db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .enableMultiInstanceInvalidation()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
