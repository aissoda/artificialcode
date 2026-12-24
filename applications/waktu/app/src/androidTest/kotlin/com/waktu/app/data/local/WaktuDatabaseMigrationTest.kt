package com.waktu.app.data.local

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WaktuDatabaseMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var helper: SupportSQLiteOpenHelper

    @Before
    fun setUp() {
        context.deleteDatabase(NAME)
        helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(NAME)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
    }

    @After
    fun tearDown() {
        helper.close()
        context.deleteDatabase(NAME)
    }

    @Test
    fun migration2To3CreatesThePlacesTableAndIndex() {
        val db = helper.writableDatabase
        WaktuDatabase.MIGRATION_2_3.migrate(db)

        val columns = mutableListOf<String>()
        db.query("PRAGMA table_info(`saved_places`)").use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) columns += cursor.getString(nameIndex)
        }
        assertEquals(
            listOf(
                "id",
                "label",
                "zone_code",
                "is_favourite",
                "is_default",
                "is_active",
                "is_confirmed",
                "created_at",
            ),
            columns,
        )

        var indexCount = 0
        db.query(
            "SELECT name FROM sqlite_master WHERE type = 'index' " +
                "AND name = 'index_saved_places_zone_code'",
        ).use { cursor -> indexCount = cursor.count }
        assertEquals(1, indexCount)

        db.execSQL(
            "INSERT INTO saved_places " +
                "(label, zone_code, is_favourite, is_default, is_active, is_confirmed, created_at) " +
                "VALUES ('Rumah', 'PRK02', 0, 1, 1, 1, 123)",
        )
        db.query("SELECT label, zone_code FROM saved_places").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Rumah", cursor.getString(0))
            assertEquals("PRK02", cursor.getString(1))
        }
    }

    private companion object {
        const val NAME = "waktu-migration-test.db"
    }
}
