package com.countdown.widget.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Schema migrations for [AppDatabase].
 *
 * Destructive migration is deliberately not configured, so every schema change
 * ships an explicit migration here and existing countdowns survive the upgrade.
 */
internal object Migrations {

    /**
     * v1 -> v2: adds the optional background photo column.
     *
     * Added as a nullable column with no default, so existing rows come through
     * with a null background and keep rendering their theme colour. `ALTER TABLE
     * ADD COLUMN` rewrites no data, so this is safe on a large table.
     */
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE countdown_items ADD COLUMN background_image_uri TEXT DEFAULT NULL",
            )
        }
    }

    /** Every migration, in order, for [AppDatabase] to register. */
    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
}
