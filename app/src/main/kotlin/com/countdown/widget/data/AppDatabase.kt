package com.countdown.widget.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * The app's Room database, and the single source of truth for countdown data.
 *
 * Schemas are exported (see the `room.schemaLocation` KSP argument) so that
 * future migrations can be written and tested against the committed schema.
 */
@Database(
    entities = [CountdownItem::class],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun countdownDao(): CountdownDao

    companion object {
        private const val DATABASE_NAME = "countdown.db"

        @Volatile
        private var instance: AppDatabase? = null

        /** Returns the process-wide singleton, creating it on first call. */
        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context.applicationContext).also { instance = it }
            }

        private fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, DATABASE_NAME)
                // No fallbackToDestructiveMigration: once a release exists, schema
                // changes ship an explicit migration instead of dropping user data.
                .addMigrations(*Migrations.ALL)
                .build()
    }
}
