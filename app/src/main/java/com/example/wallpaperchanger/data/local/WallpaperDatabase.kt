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
import com.example.wallpaperchanger.data.local.entity.TodoItemEntity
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
        ScheduledAlarmRuleEntity::class,
        TodoItemEntity::class
    ],
    version = 16,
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

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE wallpaper_config ADD COLUMN fxElementScalePercent INTEGER NOT NULL DEFAULT 60"
                )
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS todo_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        note TEXT NOT NULL,
                        isCompleted INTEGER NOT NULL,
                        repeatModeName TEXT NOT NULL,
                        repeatIntervalValue INTEGER NOT NULL,
                        remindHour INTEGER NOT NULL,
                        remindMinute INTEGER NOT NULL,
                        reminderEnabled INTEGER NOT NULL,
                        notifyTypeName TEXT NOT NULL,
                        nextTriggerAtMs INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE wallpaper_config ADD COLUMN gravityParallaxIntensity INTEGER NOT NULL DEFAULT 130"
                )
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE todo_items ADD COLUMN repeatWeekdaysMask INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE todo_items ADD COLUMN repeatMonth INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE todo_items ADD COLUMN repeatDayOfMonth INTEGER NOT NULL DEFAULT 1")
            }
        }

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE wallpaper_config ADD COLUMN gravity3dEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE wallpaper_config ADD COLUMN gravityRollEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE wallpaper_config ADD COLUMN gravitySpecularEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE wallpaper_config ADD COLUMN gravitySpecularIntensity INTEGER NOT NULL DEFAULT 28")
                db.execSQL("ALTER TABLE wallpaper_config ADD COLUMN gravitySensitivityPercent INTEGER NOT NULL DEFAULT 100")
                db.execSQL("ALTER TABLE wallpaper_config ADD COLUMN gravityAutoCenterEnabled INTEGER NOT NULL DEFAULT 1")
            }
        }

        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE wallpaper_config ADD COLUMN wallpaperMaterialName TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE wallpaper_config ADD COLUMN wallpaperMaterialAlpha INTEGER NOT NULL DEFAULT 35")
            }
        }

        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE wallpaper_config ADD COLUMN todoDueWarningMinutes INTEGER NOT NULL DEFAULT 30")
                db.execSQL("ALTER TABLE todo_items ADD COLUMN dueSoonMinutesOverride INTEGER NOT NULL DEFAULT -1")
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
                    .addMigrations(
                        MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
                        MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13,
                        MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
