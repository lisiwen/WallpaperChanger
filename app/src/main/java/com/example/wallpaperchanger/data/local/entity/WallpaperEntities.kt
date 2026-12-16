package com.example.wallpaperchanger.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "wallpaper_groups")
data class WallpaperGroupEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val isEnabled: Boolean = true,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "wallpaper_folders",
    foreignKeys = [
        ForeignKey(
            entity = WallpaperGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["groupId"]),
        Index(value = ["groupId", "folderPath"], unique = true)
    ]
)
data class WallpaperFolderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val groupId: Long,
    val folderPath: String,
    val displayName: String,
    val isEnabled: Boolean = true,
    val imageCount: Int = 0,
    val lastScannedAt: Long = 0L,
    val coverImagePath: String? = null
)

@Entity(
    tableName = "wallpaper_images",
    foreignKeys = [
        ForeignKey(
            entity = WallpaperFolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["folderId"]),
        Index(value = ["filePath"])
    ]
)
data class WallpaperImageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val folderId: Long,
    val filePath: String,
    val fileName: String,
    val lastModified: Long,
    val fileSize: Long
)

@Entity(
    tableName = "play_history",
    primaryKeys = ["groupId", "imagePath"]
)
data class PlayHistoryEntity(
    val groupId: Long,
    val imagePath: String,
    val playedAt: Long = System.currentTimeMillis()
)

enum class ScheduleRuleType {
    TIME_RANGE,
    WIFI_SSID
}

@Entity(tableName = "schedule_rules")
data class ScheduleRuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val ruleType: ScheduleRuleType,
    val conditionValue: String,
    val targetGroupId: Long,
    val isEnabled: Boolean = true,
    val priority: Int = 0
)

data class GroupWithFolders(
    @Embedded val group: WallpaperGroupEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "groupId"
    )
    val folders: List<WallpaperFolderEntity>
)

@Entity(tableName = "wallpaper_config")
data class WallpaperConfigEntity(
    @PrimaryKey
    val id: Int = 1,
    val currentWallpaperPath: String? = null,
    val activeGroupId: Long = -1L,
    val activeFolderId: Long = -1L,
    val folderPlayModeName: String = "SHUFFLE_NO_REPEAT",
    val playModeName: String = "SHUFFLE_NO_REPEAT",
    val transitionEffectName: String = "CROSSFADE",
    val selectedFxIdsCsv: String = "",
    val selectedEaseIdsCsv: String = "",
    val transitionDurationMs: Int = 600,
    val fxElementScalePercent: Int = 60,
    val scaleModeName: String = "FILL",
    val themeModeName: String = "SYSTEM",
    val forcePortrait: Boolean = true,
    val gravityParallaxEnabled: Boolean = false,
    val gravityParallaxIntensity: Int = 130,
    val gravity3dEnabled: Boolean = true,
    val gravityRollEnabled: Boolean = true,
    val gravitySpecularEnabled: Boolean = true,
    val gravitySpecularIntensity: Int = 28,
    val gravitySensitivityPercent: Int = 100,
    val gravityAutoCenterEnabled: Boolean = true,
    val autoRescanHours: Int = 12,
    val dimPercent: Int = 0,
    val wallpaperMaterialName: String = "NONE",
    val wallpaperMaterialAlpha: Int = 35,
    val todoDueWarningMinutes: Int = 30,
    val intervalMinutes: Int = 0,
    val changeOnUnlock: Boolean = false,
    val changeOnDoubleTap: Boolean = true,
    val isPaused: Boolean = false,
    val sequentialIndex: Int = -1,
    val lastChangedTimestamp: Long = 0L
)

@Entity(tableName = "scheduled_alarm_rules")
data class ScheduledAlarmRuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val hour: Int,
    val minute: Int,
    val daysOfWeekMask: Int = ALL_DAYS_MASK,
    val folderIdsCsv: String = "",
    val isEnabled: Boolean = true
) {
    fun getFolderIds(): List<Long> =
        folderIdsCsv.split(",").mapNotNull { it.trim().toLongOrNull() }

    companion object {
        const val ALL_DAYS_MASK = 0b1111111 // 127: Mon(bit0)..Sun(bit6)
    }
}

enum class TodoRepeatMode(val label: String) {
    NONE("不重复"),
    HOURLY_N("每 N 小时"),
    DAILY("每天"),
    WEEKLY("每周"),
    MONTHLY("每月"),
    YEARLY("每年"),
    CUSTOM_DAYS("每 N 天")
}

enum class TodoNotifyType(val label: String) {
    NOTIFICATION("系统通知"),
    POPUP("弹窗提醒"),
    BOTH("通知 + 弹窗")
}

@Entity(tableName = "todo_items")
data class TodoItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val note: String = "",
    val isCompleted: Boolean = false,
    val repeatModeName: String = TodoRepeatMode.NONE.name,
    val repeatIntervalValue: Int = 1,
    val repeatWeekdaysMask: Int = 0b0000001,
    val repeatMonth: Int = 1,
    val repeatDayOfMonth: Int = 1,
    val remindHour: Int = 9,
    val remindMinute: Int = 0,
    val reminderEnabled: Boolean = false,
    val notifyTypeName: String = TodoNotifyType.NOTIFICATION.name,
    val dueSoonMinutesOverride: Int = -1,
    val nextTriggerAtMs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun getRepeatMode(): TodoRepeatMode =
        TodoRepeatMode.entries.firstOrNull { it.name == repeatModeName } ?: TodoRepeatMode.NONE

    fun getNotifyType(): TodoNotifyType =
        TodoNotifyType.entries.firstOrNull { it.name == notifyTypeName } ?: TodoNotifyType.NOTIFICATION
}
