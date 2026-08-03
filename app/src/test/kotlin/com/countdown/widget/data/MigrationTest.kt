package com.countdown.widget.data

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Verifies the v1 -> v2 upgrade against the committed schema.
 *
 * This matters more than most tests here: the app ships no destructive-migration
 * fallback, so a wrong migration is not a development-time crash, it is either a
 * crash on a user's device or lost countdowns.
 *
 * The v1 table is created from the `createSql` in the committed v1 schema JSON
 * rather than from DDL written by hand, so the starting point is exactly what
 * Room shipped. Room's own `MigrationTestHelper` is not used because it loads
 * schemas through the asset manager, and Robolectric unit tests do not merge the
 * test source set's assets.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    private lateinit var helper: SupportSQLiteOpenHelper
    private lateinit var db: SupportSQLiteDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.getDatabasePath(DB_NAME).delete()

        helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(DB_NAME)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        // Exactly the DDL Room shipped for v1.
                        db.execSQL(createTableSql(version = 1))
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, old: Int, new: Int) = Unit
                })
                .build(),
        )
        db = helper.writableDatabase
    }

    @After
    fun tearDown() {
        helper.close()
    }

    /** Runs the real migration against the open v1 database. */
    private fun migrateToV2() {
        Migrations.MIGRATION_1_2.migrate(db)
    }

    private fun columnNames(): List<String> =
        db.query("SELECT * FROM countdown_items LIMIT 0").use { it.columnNames.toList() }

    private fun insertV1Row(
        title: String,
        targetDate: String = "2027-06-15",
        themeId: String = "pure_white",
        createdAt: Long = 1_700_000_000_000L,
    ) {
        db.execSQL(
            "INSERT INTO countdown_items (title, target_date, theme_id, created_at) " +
                "VALUES (?, ?, ?, ?)",
            arrayOf(title, targetDate, themeId, createdAt),
        )
    }

    // --- Schema ---------------------------------------------------------------

    @Test
    fun `v1 does not have the background image column`() {
        // Guards the premise: if v1 already had it, the migration proves nothing.
        assertTrue("background_image_uri" !in columnNames())
    }

    @Test
    fun `v1 to v2 adds the background image column`() {
        migrateToV2()

        assertTrue("background_image_uri" in columnNames())
    }

    @Test
    fun `the migrated schema matches the committed v2 schema`() {
        migrateToV2()

        // Compares against what Room expects for v2, so a hand-written migration
        // that drifts from the entity is caught here rather than on a device.
        assertEquals(expectedV2Columns().sorted(), columnNames().sorted())
    }

    @Test
    fun `the new column is nullable`() {
        migrateToV2()

        db.query("PRAGMA table_info(countdown_items)").use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow("name")
            val notNullIndex = cursor.getColumnIndexOrThrow("notnull")
            var checked = false
            while (cursor.moveToNext()) {
                if (cursor.getString(nameIndex) == "background_image_uri") {
                    assertEquals("column must be nullable", 0, cursor.getInt(notNullIndex))
                    checked = true
                }
            }
            assertTrue("column not found in table_info", checked)
        }
    }

    @Test
    fun `the migration is registered on the database`() {
        // A correct migration that was never wired up still loses user data.
        assertTrue(Migrations.ALL.any { it.startVersion == 1 && it.endVersion == 2 })
    }

    // --- Data preservation ----------------------------------------------------

    @Test
    fun `a v1 row survives with its data intact`() {
        insertV1Row(title = "期末考试", themeId = "classic_black")

        migrateToV2()

        db.query(
            "SELECT title, target_date, theme_id, created_at FROM countdown_items",
        ).use { c ->
            assertTrue("the pre-existing row was lost", c.moveToFirst())
            assertEquals(1, c.count)
            assertEquals("期末考试", c.getString(0))
            assertEquals("2027-06-15", c.getString(1))
            assertEquals("classic_black", c.getString(2))
            assertEquals(1_700_000_000_000L, c.getLong(3))
        }
    }

    @Test
    fun `a migrated row has no background image`() {
        insertV1Row(title = "旅行")

        migrateToV2()

        db.query("SELECT background_image_uri FROM countdown_items").use { c ->
            assertTrue(c.moveToFirst())
            // Null, not empty string: "no image" has one representation.
            assertTrue("background should be null for a migrated row", c.isNull(0))
            assertNull(c.getString(0))
        }
    }

    @Test
    fun `every row survives when there are many`() {
        repeat(5) { i -> insertV1Row(title = "事件$i", createdAt = 1_700_000_000_000L + i) }

        migrateToV2()

        db.query("SELECT COUNT(*) FROM countdown_items").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(5, c.getInt(0))
        }
    }

    @Test
    fun `ids are preserved across the migration`() {
        insertV1Row(title = "A")
        insertV1Row(title = "B")

        migrateToV2()

        db.query("SELECT id, title FROM countdown_items ORDER BY id").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1L, c.getLong(0))
            assertEquals("A", c.getString(1))
            assertTrue(c.moveToNext())
            assertEquals(2L, c.getLong(0))
        }
    }

    @Test
    fun `an empty v1 database migrates cleanly`() {
        migrateToV2()

        db.query("SELECT COUNT(*) FROM countdown_items").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }
    }

    // --- The new column is usable afterwards ----------------------------------

    @Test
    fun `the v2 column stores and returns a uri`() {
        migrateToV2()

        db.execSQL(
            "INSERT INTO countdown_items " +
                "(title, target_date, theme_id, background_image_uri, created_at) " +
                "VALUES ('生日', '2027-03-03', 'pure_white', 'file:///data/bg_1.jpg', 1700000000000)",
        )

        db.query("SELECT background_image_uri FROM countdown_items").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("file:///data/bg_1.jpg", c.getString(0))
        }
    }

    @Test
    fun `a migrated row can be given a background image`() {
        insertV1Row(title = "旅行")
        migrateToV2()

        db.execSQL("UPDATE countdown_items SET background_image_uri = 'file:///data/x.jpg'")

        db.query("SELECT background_image_uri FROM countdown_items").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("file:///data/x.jpg", c.getString(0))
        }
    }

    private companion object {
        const val DB_NAME = "migration-test.db"

        /** Directory holding the committed schema exports, relative to the module. */
        val SCHEMA_DIR = File("schemas/com.countdown.widget.data.AppDatabase")

        private fun schemaJson(version: Int): JSONObject =
            JSONObject(File(SCHEMA_DIR, "$version.json").readText())
                .getJSONObject("database")

        /** The `createSql` Room exported for [version], with the table name filled in. */
        fun createTableSql(version: Int): String =
            schemaJson(version)
                .getJSONArray("entities")
                .getJSONObject(0)
                .getString("createSql")
                .replace("\${TABLE_NAME}", "countdown_items")

        /** Column names Room expects at v2, read from the committed export. */
        fun expectedV2Columns(): List<String> {
            val fields = schemaJson(2)
                .getJSONArray("entities")
                .getJSONObject(0)
                .getJSONArray("fields")
            return (0 until fields.length()).map {
                fields.getJSONObject(it).getString("columnName")
            }
        }
    }
}
