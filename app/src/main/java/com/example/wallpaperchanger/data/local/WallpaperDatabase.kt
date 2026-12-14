package com.example.wallpaperchanger.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.wallpaperchanger.data.local.dao.WallpaperDao
import com.example.wallpaperchanger.data.local.entity.PlayHistoryEntity
import com.example.wallpaperchanger.data.local.entity.ScheduleRuleEntity
import com.example.wallpaperchanger.data.local.entity.ScheduleRuleType
import com.example.wallpaperchanger.data.local.entity.ScheduledAlarmRuleEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperConfigEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperFolderEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperGroupEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperImageEntity

class WallpaperTypeConverters {
    @TypeConverter
    fun fromScheduleRuleType(value: ScheduleRuleType): String = value.name

    @TypeConverter
    fun toScheduleRuleType(value: String): ScheduleRuleType =
        ScheduleRuleType.entries.firstOrNull { it.name == value } ?: ScheduleRuleType.TIME_RANGE
}

@Database(
    entities = [
        WallpaperGroupEntity::class,
        WallpaperFolderEntity::class,
        WallpaperImageEntity::class,
        PlayHistoryEntity::class,
        ScheduleRuleEntity::class,
        WallpaperConfigEntity::class,
        ScheduledAlarmRuleEntity::class
    ],
    version = 9,
    exportSchema = false
)
@TypeConverters(WallpaperTypeConverters::class)
abstract class WallpaperDatabase : RoomDatabase() {

    abstract fun wallpaperDao(): WallpaperDao

    suspend fun ensureDefaultGroup(): Long {
        val dao = wallpaperDao()
        val existing = dao.getAllGroups()
        if (existing.isNotEmpty()) {
            return existing.first().id
        }
        return dao.insertGroup(
            WallpaperGroupEntity(
                name = "默认壁纸库",
                isEnabled = true,
                sortOrder = 0
            )
        )
    }

    companion object {
        private const val DB_NAME = "instant_wallpaper.db"

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE wallpaper_config ADD COLUMN activeFolderId INTEGER NOT NULL DEFAULT -1"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS scheduled_alarm_rules (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        hour INTEGER NOT NULL,
                        minute INTEGER NOT NULL,
                        daysOfWeekMask INTEGER NOT NULL,
                        folderIdsCsv TEXT NOT NULL,
                        isEnabled INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE wallpaper_config ADD COLUMN folderPlayModeName TEXT NOT NULL DEFAULT 'SHUFFLE_NO_REPEAT'"
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE wallpaper_config ADD COLUMN gravityParallaxEnabled INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE wallpaper_config ADD COLUMN selectedFxIdsCsv TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE wallpaper_config ADD COLUMN selectedEaseIdsCsv TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE wallpaper_config ADD COLUMN transitionDurationMs INTEGER NOT NULL DEFAULT 600"
                )
            }
        }

        @Volatile
        private var INSTANCE: WallpaperDatabase? = null

        fun getInstance(context: Context): WallpaperDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WallpaperDatabase::class.java,
                    DB_NAME
                )
                    .enableMultiInstanceInvalidation()
                    .addMigrations(MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
