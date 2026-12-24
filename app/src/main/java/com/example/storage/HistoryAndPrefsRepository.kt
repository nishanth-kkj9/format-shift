package com.example.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.ConversionHistoryItem
import com.example.core.InterruptedJournalNotice
import com.example.core.OutputNameTemplate
import com.example.core.TaskState
import com.example.core.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

private val Context.formatShiftPrefs: DataStore<Preferences> by preferencesDataStore(name = "formatshift_prefs")

class PreferencesRepository(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("is_dark_theme")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_SAVE_TREE_URI = stringPreferencesKey("default_save_tree_uri")
        val MAX_HEAVY_CONCURRENCY = intPreferencesKey("max_heavy_concurrency")
        val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
        val AUTO_SAVE_TO_FOLDER = booleanPreferencesKey("auto_save_to_folder")
        val OUTPUT_NAME_TEMPLATE = stringPreferencesKey("output_name_template")
    }

    val themeMode: Flow<ThemeMode> = appContext.formatShiftPrefs.data.map { prefs ->
        val savedMode = prefs[Keys.THEME_MODE]?.let { raw ->
            runCatching { ThemeMode.valueOf(raw) }.getOrNull()
        }
        if (savedMode != null) {
            savedMode
        } else {
            when (prefs[Keys.DARK_THEME]) {
                true -> ThemeMode.DARK
                false -> ThemeMode.LIGHT
                null -> ThemeMode.SYSTEM
            }
        }
    }

    val defaultSaveTreeUri: Flow<String?> = appContext.formatShiftPrefs.data.map { prefs ->
        prefs[Keys.DEFAULT_SAVE_TREE_URI]?.takeIf { it.isNotBlank() }
    }

    val maxHeavyConcurrency: Flow<Int> = appContext.formatShiftPrefs.data.map { prefs ->
        (prefs[Keys.MAX_HEAVY_CONCURRENCY] ?: 1).coerceIn(1, 2)
    }

    val dynamicColorEnabled: Flow<Boolean> = appContext.formatShiftPrefs.data.map { prefs ->
        prefs[Keys.DYNAMIC_COLOR_ENABLED] ?: true
    }

    val autoSaveToFolder: Flow<Boolean> = appContext.formatShiftPrefs.data.map { prefs ->
        prefs[Keys.AUTO_SAVE_TO_FOLDER] ?: false
    }

    val outputNameTemplate: Flow<OutputNameTemplate> = appContext.formatShiftPrefs.data.map { prefs ->
        prefs[Keys.OUTPUT_NAME_TEMPLATE]?.let { raw ->
            runCatching { OutputNameTemplate.valueOf(raw) }.getOrNull()
        } ?: OutputNameTemplate.SUFFIX_CONVERTED
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        appContext.formatShiftPrefs.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setDefaultSaveTreeUri(uriString: String?) {
        appContext.formatShiftPrefs.edit { prefs ->
            if (uriString.isNullOrBlank()) {
                prefs.remove(Keys.DEFAULT_SAVE_TREE_URI)
            } else {
                prefs[Keys.DEFAULT_SAVE_TREE_URI] = uriString
            }
        }
    }

    suspend fun setMaxHeavyConcurrency(limit: Int) {
        appContext.formatShiftPrefs.edit { prefs ->
            prefs[Keys.MAX_HEAVY_CONCURRENCY] = limit.coerceIn(1, 2)
        }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        appContext.formatShiftPrefs.edit { prefs ->
            prefs[Keys.DYNAMIC_COLOR_ENABLED] = enabled
        }
    }

    suspend fun setAutoSaveToFolder(enabled: Boolean) {
        appContext.formatShiftPrefs.edit { prefs ->
            prefs[Keys.AUTO_SAVE_TO_FOLDER] = enabled
        }
    }

    suspend fun setOutputNameTemplate(template: OutputNameTemplate) {
        appContext.formatShiftPrefs.edit { prefs ->
            prefs[Keys.OUTPUT_NAME_TEMPLATE] = template.name
        }
    }
}

class HistoryRepository(
    context: Context,
    private val dao: FormatShiftDao = FormatShiftDatabase.getInstance(context).formatShiftDao(),
) {
    private val appContext = context.applicationContext

    companion object {
        const val MAX_HISTORY_ENTRIES = 50
    }

    val history: Flow<List<ConversionHistoryItem>> = dao.observeHistory().map { entities ->
        entities.map { entity ->
            val sessionExists = entity.sessionFilePath?.let { File(it).exists() } == true
            val savedUriAccessible = SafStorageHelper.isUriAccessible(appContext, entity.savedOutputUri)
            ConversionHistoryItem(
                id = entity.id,
                originalName = entity.originalName,
                convertedName = entity.convertedName,
                categoryId = entity.categoryId,
                sourceFormat = entity.sourceFormat,
                targetFormat = entity.targetFormat,
                originalSize = entity.originalSize,
                convertedSize = entity.convertedSize,
                timestamp = entity.timestampLabel,
                createdAtMs = entity.createdAtMs,
                sessionFilePath = entity.sessionFilePath?.takeIf { sessionExists },
                savedOutputUri = entity.savedOutputUri,
                convertedMime = entity.convertedMime,
                engineUsed = entity.engineUsed,
                capabilityStatus = entity.capabilityStatus,
                isOutputAccessible = sessionExists || savedUriAccessible,
            )
        }
    }

    suspend fun addHistoryEntry(item: ConversionHistoryItem, validationDetail: String = "") {
        withContext(Dispatchers.IO) {
            dao.insertHistory(
                HistoryEntity(
                    id = item.id,
                    originalName = item.originalName,
                    convertedName = item.convertedName,
                    categoryId = item.categoryId,
                    sourceFormat = item.sourceFormat,
                    targetFormat = item.targetFormat,
                    originalSize = item.originalSize,
                    convertedSize = item.convertedSize,
                    timestampLabel = item.timestamp,
                    createdAtMs = item.createdAtMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                    sessionFilePath = item.sessionFilePath,
                    savedOutputUri = item.savedOutputUri,
                    convertedMime = item.convertedMime,
                    engineUsed = item.engineUsed,
                    capabilityStatus = item.capabilityStatus,
                    validationDetail = validationDetail,
                )
            )
            dao.trimHistoryToLimit(MAX_HISTORY_ENTRIES)
        }
    }

    suspend fun recordSavedOutputUri(sessionFilePath: String, savedUri: String) {
        withContext(Dispatchers.IO) {
            dao.updateSavedUriBySessionPath(sessionFilePath, savedUri)
        }
    }

    suspend fun clearHistory(): List<String> = withContext(Dispatchers.IO) {
        val paths = dao.getAllHistory().mapNotNull { it.sessionFilePath }
        dao.clearHistory()
        paths
    }

    suspend fun recordTaskState(
        taskId: String,
        sourceUriString: String,
        sourceName: String,
        categoryId: String,
        sourceFormat: String,
        targetFormat: String,
        state: TaskState,
        tempOutputPath: String? = null,
        errorMessage: String? = null,
    ) {
        withContext(Dispatchers.IO) {
            dao.upsertTaskJournal(
                TaskJournalEntity(
                    taskId = taskId,
                    sourceUriString = sourceUriString,
                    sourceName = sourceName,
                    categoryId = categoryId,
                    sourceFormat = sourceFormat,
                    targetFormat = targetFormat,
                    state = state.name,
                    tempOutputPath = tempOutputPath,
                    errorMessage = errorMessage,
                    updatedAtMs = System.currentTimeMillis(),
                )
            )
        }
    }

    suspend fun recoverInterruptedTasks(): InterruptedJournalNotice? = withContext(Dispatchers.IO) {
        val interrupted = dao.getInterruptedTasks()
        if (interrupted.isEmpty()) return@withContext null

        interrupted.forEach { task ->
            task.tempOutputPath?.let { path ->
                val f = File(path)
                if (f.exists()) f.delete()
            }
        }

        dao.markInterruptedTasksFailed(
            reason = "Interrupted before completion — retry",
            nowMs = System.currentTimeMillis()
        )
        dao.pruneOldJournalEntries(System.currentTimeMillis() - 7L * 24L * 3600L * 1000L)

        InterruptedJournalNotice(
            count = interrupted.size,
            fileNames = interrupted.map { it.sourceName }.distinct()
        )
    }
}
