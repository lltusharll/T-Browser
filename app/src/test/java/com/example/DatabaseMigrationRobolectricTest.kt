package com.example

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.BrowserDatabase
import com.example.data.SandboxedAppEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseMigrationRobolectricTest {

    @Test
    fun `migration 1 to 2 deduplicates urls assigns slots and adds unique index`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_${System.nanoTime()}.db"
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS sandboxed_apps (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                name TEXT NOT NULL,
                                url TEXT NOT NULL,
                                iconEmoji TEXT NOT NULL,
                                adBlock INTEGER NOT NULL,
                                isolatedStorage INTEGER NOT NULL,
                                timestamp INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val db = helper.writableDatabase
        try {
            // Insert 12 rows including 1 duplicate URL (trailing slash variant) -> 11 unique apps
            db.execSQL(
                "INSERT INTO sandboxed_apps (id, name, url, iconEmoji, adBlock, isolatedStorage, timestamp) VALUES (1, 'Dup Older', 'https://app0.example.com/', '🌐', 1, 1, 100)"
            )
            db.execSQL(
                "INSERT INTO sandboxed_apps (id, name, url, iconEmoji, adBlock, isolatedStorage, timestamp) VALUES (2, 'App 0', 'https://app0.example.com', '🚀', 1, 1, 200)"
            )
            for (i in 1..10) {
                val id = i + 2
                db.execSQL(
                    "INSERT INTO sandboxed_apps (id, name, url, iconEmoji, adBlock, isolatedStorage, timestamp) VALUES ($id, 'App $i', 'https://app$i.example.com', '🔒', 1, 1, ${200 + i})"
                )
            }

            BrowserDatabase.MIGRATION_1_2.migrate(db)

            val slots = mutableListOf<Int>()
            val names = mutableListOf<String>()
            val hosts = mutableListOf<String>()
            var originLockAllOn = true
            var hardwarePermsAllOff = true

            db.query("SELECT name, originHost, processSlot, originLockEnabled, allowCamera, allowMicrophone, allowLocation FROM sandboxed_apps ORDER BY timestamp DESC")
                .use { cursor ->
                    while (cursor.moveToNext()) {
                        names.add(cursor.getString(0))
                        hosts.add(cursor.getString(1))
                        slots.add(cursor.getInt(2))
                        if (cursor.getInt(3) != 1) originLockAllOn = false
                        if (cursor.getInt(4) != 0 || cursor.getInt(5) != 0 || cursor.getInt(6) != 0) {
                            hardwarePermsAllOff = false
                        }
                    }
                }

            assertEquals(11, names.size)
            assertEquals("App 10", names.first())
            assertEquals("app10.example.com", hosts.first())
            assertTrue("Older duplicate should be removed", !names.contains("Dup Older"))
            assertEquals((0 until SandboxedAppEntity.DEDICATED_SLOT_COUNT).toList() + listOf(SandboxedAppEntity.OVERFLOW_SLOT), slots)
            assertTrue(originLockAllOn)
            assertTrue(hardwarePermsAllOff)

            try {
                db.execSQL(
                    """
                    INSERT INTO sandboxed_apps (
                        name, url, originHost, iconEmoji, iconColorHex, iconPath,
                        processSlot, profileKey, adBlock, isolatedStorage,
                        desktopModeDefault, originLockEnabled,
                        allowCamera, allowMicrophone, allowLocation,
                        needsWipe, lastUsedTimestamp, timestamp
                    ) VALUES ('Dup', 'https://app0.example.com', 'app0.example.com', '🌐', '#0F766E', NULL, -1, 'dup', 1, 1, 0, 1, 0, 0, 0, 0, 999, 999)
                    """.trimIndent()
                )
                fail("Expected unique index constraint on url")
            } catch (_: SQLiteConstraintException) {
                // Expected
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }
}
