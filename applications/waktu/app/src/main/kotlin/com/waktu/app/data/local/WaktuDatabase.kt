package com.waktu.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.waktu.app.data.places.SavedPlaceDao
import com.waktu.app.data.places.SavedPlaceEntity

@Database(
    entities = [PrayerDayEntity::class, AlarmDeliveryEntity::class, SavedPlaceEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class WaktuDatabase : RoomDatabase() {
    abstract fun prayerDayDao(): PrayerDayDao

    abstract fun alarmDeliveryDao(): AlarmDeliveryDao

    abstract fun savedPlaceDao(): SavedPlaceDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `alarm_deliveries` (
                        `alarm_key` TEXT NOT NULL,
                        `zone_code` TEXT NOT NULL,
                        `prayer_date` TEXT NOT NULL,
                        `prayer` TEXT NOT NULL,
                        `trigger_at` INTEGER NOT NULL,
                        `claimed_at` INTEGER NOT NULL,
                        PRIMARY KEY(`alarm_key`)
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_places` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `label` TEXT NOT NULL,
                        `zone_code` TEXT NOT NULL,
                        `is_favourite` INTEGER NOT NULL,
                        `is_default` INTEGER NOT NULL,
                        `is_active` INTEGER NOT NULL,
                        `is_confirmed` INTEGER NOT NULL,
                        `created_at` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_saved_places_zone_code` " +
                        "ON `saved_places` (`zone_code`)",
                )
            }
        }

        fun create(context: Context): WaktuDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                WaktuDatabase::class.java,
                "waktu.db",
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
