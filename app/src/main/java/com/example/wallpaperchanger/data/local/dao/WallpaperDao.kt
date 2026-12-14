package com.example.wallpaperchanger.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.wallpaperchanger.data.local.entity.GroupWithFolders
import com.example.wallpaperchanger.data.local.entity.PlayHistoryEntity
import com.example.wallpaperchanger.data.local.entity.ScheduleRuleEntity
import com.example.wallpaperchanger.data.local.entity.ScheduledAlarmRuleEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperConfigEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperFolderEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperGroupEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperImageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WallpaperDao {

    // --- Groups ---

    @Transaction
    @Query("SELECT * FROM wallpaper_groups ORDER BY sortOrder ASC, id ASC")
    fun observeGroupsWithFolders(): Flow<List<GroupWithFolders>>

    @Query("SELECT * FROM wallpaper_groups ORDER BY sortOrder ASC, id ASC")
    fun observeAllGroups(): Flow<List<WallpaperGroupEntity>>

    @Query("SELECT * FROM wallpaper_groups ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllGroups(): List<WallpaperGroupEntity>

    @Query("SELECT * FROM wallpaper_groups WHERE isEnabled = 1 ORDER BY sortOrder ASC, id ASC")
    suspend fun getEnabledGroups(): List<WallpaperGroupEntity>

    @Query("SELECT * FROM wallpaper_groups WHERE id = :groupId LIMIT 1")
    suspend fun getGroupById(groupId: Long): WallpaperGroupEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroup(group: WallpaperGroupEntity): Long

    @Update
    suspend fun updateGroup(group: WallpaperGroupEntity)

    @Query("UPDATE wallpaper_groups SET isEnabled = :enabled WHERE id = :groupId")
    suspend fun setGroupEnabled(groupId: Long, enabled: Boolean)

    @Delete
    suspend fun deleteGroup(group: WallpaperGroupEntity)

    @Query("DELETE FROM wallpaper_groups WHERE id = :groupId")
    suspend fun deleteGroupById(groupId: Long)

    // --- Folders ---

    @Query("SELECT * FROM wallpaper_folders WHERE groupId = :groupId ORDER BY displayName ASC")
    fun observeFoldersByGroup(groupId: Long): Flow<List<WallpaperFolderEntity>>

    @Query("SELECT * FROM wallpaper_folders ORDER BY displayName ASC")
    fun observeAllFolders(): Flow<List<WallpaperFolderEntity>>

    @Query("SELECT * FROM wallpaper_folders WHERE id = :folderId LIMIT 1")
    suspend fun getFolderById(folderId: Long): WallpaperFolderEntity?

    @Query("SELECT * FROM wallpaper_folders WHERE groupId = :groupId ORDER BY displayName ASC")
    suspend fun getFoldersByGroup(groupId: Long): List<WallpaperFolderEntity>

    @Query("SELECT * FROM wallpaper_folders")
    suspend fun getAllFolders(): List<WallpaperFolderEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFolder(folder: WallpaperFolderEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFolders(folders: List<WallpaperFolderEntity>): List<Long>

    @Update
    suspend fun updateFolder(folder: WallpaperFolderEntity)

    @Query("UPDATE wallpaper_folders SET isEnabled = :enabled WHERE id = :folderId")
    suspend fun setFolderEnabled(folderId: Long, enabled: Boolean)

    @Query("UPDATE wallpaper_folders SET imageCount = :count, lastScannedAt = :scannedAt, coverImagePath = :coverPath WHERE id = :folderId")
    suspend fun updateFolderScanInfo(folderId: Long, count: Int, scannedAt: Long, coverPath: String?)

    @Delete
    suspend fun deleteFolder(folder: WallpaperFolderEntity)

    @Query("DELETE FROM wallpaper_folders WHERE id = :folderId")
    suspend fun deleteFolderById(folderId: Long)

    // --- Images ---

    @Query("SELECT * FROM wallpaper_images WHERE folderId = :folderId ORDER BY fileName ASC")
    fun observeImagesByFolder(folderId: Long): Flow<List<WallpaperImageEntity>>

    @Query("SELECT * FROM wallpaper_images WHERE folderId = :folderId ORDER BY fileName ASC")
    suspend fun getImagesByFolder(folderId: Long): List<WallpaperImageEntity>

    @Query(
        """
        SELECT wi.* FROM wallpaper_images wi
        INNER JOIN wallpaper_folders wf ON wi.folderId = wf.id
        INNER JOIN wallpaper_groups wg ON wf.groupId = wg.id
        WHERE wg.id = :groupId AND wg.isEnabled = 1 AND wf.isEnabled = 1
        ORDER BY wi.folderId ASC, wi.fileName ASC
        """
    )
    suspend fun getActiveImagesForGroup(groupId: Long): List<WallpaperImageEntity>

    @Query(
        """
        SELECT wi.* FROM wallpaper_images wi
        INNER JOIN wallpaper_folders wf ON wi.folderId = wf.id
        INNER JOIN wallpaper_groups wg ON wf.groupId = wg.id
        WHERE wg.isEnabled = 1 AND wf.isEnabled = 1
        ORDER BY wg.sortOrder ASC, wi.folderId ASC, wi.fileName ASC
        """
    )
    suspend fun getAllActiveImages(): List<WallpaperImageEntity>

    @Query(
        """
        SELECT COUNT(*) FROM wallpaper_images wi
        INNER JOIN wallpaper_folders wf ON wi.folderId = wf.id
        INNER JOIN wallpaper_groups wg ON wf.groupId = wg.id
        WHERE wg.isEnabled = 1 AND wf.isEnabled = 1
        """
    )
    fun observeActiveImageCount(): Flow<Int>

    @Query("SELECT * FROM wallpaper_images WHERE folderId IN (:folderIds) ORDER BY folderId ASC, fileName ASC")
    suspend fun getImagesByFolderIds(folderIds: List<Long>): List<WallpaperImageEntity>

    @Query(
        """
        SELECT wi.* FROM wallpaper_images wi
        INNER JOIN wallpaper_folders wf ON wi.folderId = wf.id
        WHERE wf.isEnabled = 1
        ORDER BY wi.folderId ASC, wi.fileName ASC
        """
    )
    suspend fun getAllEnabledFolderImages(): List<WallpaperImageEntity>

    @Query("SELECT COUNT(*) FROM wallpaper_images wi INNER JOIN wallpaper_folders wf ON wi.folderId = wf.id WHERE wf.isEnabled = 1")
    fun observeEnabledFolderImageCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImages(images: List<WallpaperImageEntity>)

    @Query("DELETE FROM wallpaper_images WHERE folderId = :folderId")
    suspend fun deleteImagesByFolder(folderId: Long)

    @Transaction
    suspend fun replaceImagesForFolder(
        folderId: Long,
        images: List<WallpaperImageEntity>,
        scannedAt: Long
    ) {
        deleteImagesByFolder(folderId)
        if (images.isNotEmpty()) {
            insertImages(images)
        }
        updateFolderScanInfo(
            folderId = folderId,
            count = images.size,
            scannedAt = scannedAt,
            coverPath = images.firstOrNull()?.filePath
        )
    }

    // --- Play History (Shuffle Without Repeat) ---

    @Query("SELECT imagePath FROM play_history WHERE groupId = :groupId")
    suspend fun getPlayedPaths(groupId: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordPlayed(entry: PlayHistoryEntity)

    @Query("DELETE FROM play_history WHERE groupId = :groupId")
    suspend fun clearHistoryForGroup(groupId: Long)

    // --- Schedule Rules ---

    @Query("SELECT * FROM schedule_rules ORDER BY priority DESC, id ASC")
    fun observeAllRules(): Flow<List<ScheduleRuleEntity>>

    @Query("SELECT * FROM schedule_rules WHERE isEnabled = 1 ORDER BY priority DESC, id ASC")
    suspend fun getEnabledRules(): List<ScheduleRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: ScheduleRuleEntity): Long

    @Update
    suspend fun updateRule(rule: ScheduleRuleEntity)

    @Query("UPDATE schedule_rules SET isEnabled = :enabled WHERE id = :ruleId")
    suspend fun setRuleEnabled(ruleId: Long, enabled: Boolean)

    @Delete
    suspend fun deleteRule(rule: ScheduleRuleEntity)

    // --- Multi-process Config ---

    @Query("SELECT * FROM wallpaper_config WHERE id = 1 LIMIT 1")
    fun observeConfig(): Flow<WallpaperConfigEntity?>

    @Query("SELECT * FROM wallpaper_config WHERE id = 1 LIMIT 1")
    suspend fun getConfig(): WallpaperConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(config: WallpaperConfigEntity)

    // --- Scheduled Alarm Rules ---

    @Query("SELECT * FROM scheduled_alarm_rules ORDER BY hour ASC, minute ASC, id ASC")
    fun observeScheduledAlarmRules(): Flow<List<ScheduledAlarmRuleEntity>>

    @Query("SELECT * FROM scheduled_alarm_rules WHERE isEnabled = 1 ORDER BY hour ASC, minute ASC")
    suspend fun getEnabledScheduledAlarmRules(): List<ScheduledAlarmRuleEntity>

    @Query("SELECT * FROM scheduled_alarm_rules WHERE id = :ruleId LIMIT 1")
    suspend fun getScheduledAlarmRuleById(ruleId: Long): ScheduledAlarmRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScheduledAlarmRule(rule: ScheduledAlarmRuleEntity): Long

    @Update
    suspend fun updateScheduledAlarmRule(rule: ScheduledAlarmRuleEntity)

    @Query("UPDATE scheduled_alarm_rules SET isEnabled = :enabled WHERE id = :ruleId")
    suspend fun setScheduledAlarmRuleEnabled(ruleId: Long, enabled: Boolean)

    @Delete
    suspend fun deleteScheduledAlarmRule(rule: ScheduledAlarmRuleEntity)
}
