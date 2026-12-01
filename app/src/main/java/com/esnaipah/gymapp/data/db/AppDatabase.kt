package com.esnaipah.gymapp.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

/**
 * Base de dades local. Cada canvi d'esquema ha d'apujar `version` i afegir una
 * migració a [MIGRATIONS] (l'esquema exportat queda a app/schemas per comparar).
 */
@Database(
    entities = [
        ExerciseEntity::class, RoutineEntity::class, RoutineDayEntity::class, RoutineExerciseEntity::class,
        RoutineSetEntity::class, WorkoutEntity::class, WorkoutExerciseEntity::class, WorkoutSetEntity::class,
        BodyEntryEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun exercises(): ExerciseDao
    abstract fun routines(): RoutineDao
    abstract fun workouts(): WorkoutDao
    abstract fun body(): BodyDao

    companion object {
        /** Migracions futures. Exemple:
         *  val MIGRATION_1_2 = object : Migration(1, 2) {
         *      override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("ALTER TABLE workouts ADD COLUMN bodyWeight REAL") }
         *  }
         */
        val MIGRATIONS: Array<Migration> = arrayOf()

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "gymapp.db")
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
