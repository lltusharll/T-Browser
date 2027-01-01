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

    @Test
    fun `migration 2 to 3 adds chrome site settings columns with safe defaults`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_2_3_test_${System.nanoTime()}.db"
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS sandboxed_apps (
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
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val db = helper.writableDatabase
        try {
            db.execSQL(
                """
                INSERT INTO sandboxed_apps (
                    name, url, originHost, iconEmoji, iconColorHex, iconPath,
                    processSlot, profileKey, adBlock, isolatedStorage,
                    desktopModeDefault, originLockEnabled,
                    allowCamera, allowMicrophone, allowLocation,
                    needsWipe, lastUsedTimestamp, timestamp
                ) VALUES ('Docs', 'https://docs.example.com', 'docs.example.com', '📄', '#6B8260', NULL, 0, 'p0', 1, 1, 0, 1, 0, 0, 0, 0, 100, 100)
                """.trimIndent()
            )

            BrowserDatabase.MIGRATION_2_3.migrate(db)

            db.query(
                "SELECT allowFileUploads, allowJs, allowPopups, allowThirdPartyCookies, loadImages, autoPlayMedia, textZoomPercent FROM sandboxed_apps WHERE name = 'Docs'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
                assertEquals(1, cursor.getInt(1))
                assertEquals(0, cursor.getInt(2))
                assertEquals(0, cursor.getInt(3))
                assertEquals(1, cursor.getInt(4))
                assertEquals(0, cursor.getInt(5))
                assertEquals(100, cursor.getInt(6))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `migration 3 to 4 adds security preset theme override screenshot block and immersive mode`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_3_4_test_${System.nanoTime()}.db"
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS sandboxed_apps (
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
                                allowFileUploads INTEGER NOT NULL,
                                allowJs INTEGER NOT NULL,
                                allowPopups INTEGER NOT NULL,
                                allowThirdPartyCookies INTEGER NOT NULL,
                                loadImages INTEGER NOT NULL,
                                autoPlayMedia INTEGER NOT NULL,
                                textZoomPercent INTEGER NOT NULL,
                                needsWipe INTEGER NOT NULL,
                                lastUsedTimestamp INTEGER NOT NULL,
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
            db.execSQL(
                """
                INSERT INTO sandboxed_apps (
                    name, url, originHost, iconEmoji, iconColorHex, iconPath,
                    processSlot, profileKey, adBlock, isolatedStorage,
                    desktopModeDefault, originLockEnabled,
                    allowCamera, allowMicrophone, allowLocation,
                    allowFileUploads, allowJs, allowPopups, allowThirdPartyCookies,
                    loadImages, autoPlayMedia, textZoomPercent,
                    needsWipe, lastUsedTimestamp, timestamp
                ) VALUES ('Notes', 'https://notes.example.com', 'notes.example.com', '📝', '#6B8260', NULL, 0, 'p0', 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0, 1, 0, 100, 0, 100, 100)
                """.trimIndent()
            )

            BrowserDatabase.MIGRATION_3_4.migrate(db)

            db.query(
                "SELECT securityLevel, themeModeOverride, blockScreenshots, immersiveFullscreen FROM sandboxed_apps WHERE name = 'Notes'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("INHERIT", cursor.getString(0))
                assertEquals("INHERIT", cursor.getString(1))
                assertEquals(0, cursor.getInt(2))
                assertEquals(0, cursor.getInt(3))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `migration 4 to 5 adds biometric lock auto wipe user agent and userscript columns`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_4_5_test_${System.nanoTime()}.db"
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS sandboxed_apps (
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
                                allowFileUploads INTEGER NOT NULL,
                                allowJs INTEGER NOT NULL,
                                allowPopups INTEGER NOT NULL,
                                allowThirdPartyCookies INTEGER NOT NULL,
                                loadImages INTEGER NOT NULL,
                                autoPlayMedia INTEGER NOT NULL,
                                textZoomPercent INTEGER NOT NULL,
                                securityLevel TEXT NOT NULL,
                                themeModeOverride TEXT NOT NULL,
                                blockScreenshots INTEGER NOT NULL,
                                immersiveFullscreen INTEGER NOT NULL,
                                needsWipe INTEGER NOT NULL,
                                lastUsedTimestamp INTEGER NOT NULL,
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
            db.execSQL(
                """
                INSERT INTO sandboxed_apps (
                    name, url, originHost, iconEmoji, iconColorHex, iconPath,
                    processSlot, profileKey, adBlock, isolatedStorage,
                    desktopModeDefault, originLockEnabled,
                    allowCamera, allowMicrophone, allowLocation,
                    allowFileUploads, allowJs, allowPopups, allowThirdPartyCookies,
                    loadImages, autoPlayMedia, textZoomPercent,
                    securityLevel, themeModeOverride, blockScreenshots, immersiveFullscreen,
                    needsWipe, lastUsedTimestamp, timestamp
                ) VALUES ('Mail', 'https://mail.example.com', 'mail.example.com', '📧', '#4F7A65', NULL, 0, 'p0', 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0, 1, 0, 100, 'INHERIT', 'INHERIT', 0, 0, 0, 100, 100)
                """.trimIndent()
            )

            BrowserDatabase.MIGRATION_4_5.migrate(db)

            db.query(
                "SELECT biometricLockEnabled, autoWipeOnClose, customUserAgent, userScript, userCss, userScriptEnabled FROM sandboxed_apps WHERE name = 'Mail'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
                assertEquals(0, cursor.getInt(1))
                assertEquals("", cursor.getString(2))
                assertEquals("", cursor.getString(3))
                assertEquals("", cursor.getString(4))
                assertEquals(1, cursor.getInt(5))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `userscript builder injects css and js safely`() {
        val built = com.example.core.UserScriptPresets.buildInjectionScript(
            css = "body { background: #111; }",
            js = "window.__weblite = true;"
        )
        assertTrue(built.contains("weblite-user-css"))
        assertTrue(built.contains("body { background: #111; }"))
        assertTrue(built.contains("window.__weblite = true;"))
        assertEquals("", com.example.core.UserScriptPresets.buildInjectionScript("  ", ""))
    }
}
