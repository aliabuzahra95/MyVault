package com.myvault.app.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import org.json.JSONArray
import com.myvault.app.ui.theme.VaultThemeMode
import com.myvault.app.data.narration.AzureNarrationConfig
import com.myvault.app.data.narration.GeminiNarrationConfig
import com.myvault.app.data.narration.NarrationProvider
import com.myvault.app.data.quran.QuranRecentLocation
import com.myvault.app.data.quran.QuranTranslationSource
import com.myvault.app.data.quran.memorization.MemorizationRecord
import com.myvault.app.data.quran.memorization.QuranMemorizationSavedAttempt
import com.myvault.app.data.quran.memorization.QuranSurahMemorizationSavedAttempt
import com.myvault.app.data.quran.memorization.toMemorizationRecordOrNull
import com.myvault.app.data.quran.memorization.toPreferenceEntry
import com.myvault.app.data.quran.memorization.toAttemptPreferenceEntry
import com.myvault.app.data.quran.memorization.toQuranMemorizationSavedAttemptOrNull
import com.myvault.app.data.quran.memorization.toQuranSurahMemorizationSavedAttemptOrNull
import com.myvault.app.data.quran.memorization.toSurahAttemptPreferenceEntry
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.hilt.android.EntryPointAccessors
import com.myvault.app.data.repository.BackupChangeJournal
import com.myvault.app.data.sync.latestBackupNoticeStorageKey
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.vaultDataStore by preferencesDataStore(name = "vault_preferences")

data class VaultUserPreferences(
    val theme: VaultThemeMode = VaultThemeMode.FollowSystemDark,
    val workspace: String = WORKSPACE_ISLAMIC_CORPUS,
    val accentColor: String = "#4F88E6",
    val materialYouEnabled: Boolean = false,
    val fontSize: String = "medium",
    val dashboardFontSize: String = "medium",
    val noteFontSize: String = "medium",
    val notePreview: String = "off",
    val noteTitleColor: NoteTitleColorPreference = NoteTitleColorPreference.Standard,
    val showFullNoteTitles: Boolean = false,
    val showFullFileTitles: Boolean = false,
    val defaultNoteView: String = "reading",
    val dictationEngine: String = "whisper",
    val dictationMode: String = "standard",
    val narrationProvider: String = NarrationProvider.GeminiFlashLite.storedValue,
    val geminiNarrationVoice: String = GeminiNarrationConfig.DEFAULT_VOICE,
    val autoTagSuggestions: Boolean = true,
    val securityLockEnabled: Boolean = false,
    val securityLockTimeoutMs: Long = 30_000L,
    val lastLocalBackupAt: Long = 0L,
    val googleDriveAccountEmail: String = "",
    val lastGoogleDriveSyncAt: Long = 0L,
    val lastGoogleDriveManifestAt: Long = 0L,
    val quranLastReadSurah: Int = 1,
    val quranLastReadAyah: Int = 1,
    val quranArabicFontPercent: Int = 100,
    val quranTranslationFontPercent: Int = 100,
    val quranTranslationEnabled: Boolean = true,
    val quranTranslationSource: String = QuranTranslationSource.SahihInternational.storedValue,
    val quranTajweedEnabled: Boolean = false,
    val quranTafsirSourceId: Int = -1,
    val quranAudioReciterId: Int = 0,
    val quranAudioPlaybackSpeed: Float = 1f,
    val quranBookmarkedVerses: Set<String> = emptySet(),
    val quranRecentLocations: List<QuranRecentLocation> = emptyList(),
    val quranMemorizationRecords: List<MemorizationRecord> = emptyList(),
    val quranMemorizationAttempts: List<QuranMemorizationSavedAttempt> = emptyList(),
    val quranSurahMemorizationAttempts: List<QuranSurahMemorizationSavedAttempt> = emptyList(),
    val explorerExpandedKeys: Set<String> = emptySet(),
    val expandedFolderIds: Set<String> = emptySet(),
    val pinnedExpandedByMode: Map<String, Boolean> = emptyMap(),
    val libraryViewMode: String = "list",
    val libraryViewModesByLocation: Map<String, String> = emptyMap(),
    val dashboardFolderPins: Set<String> = emptySet(),
    val dashboardPinnedOrder: List<String> = emptyList(),
    val dashboardActivityJson: String? = null,
)

data class AzureSpeechSettings(
    val apiKey: String = "",
    val region: String = AzureNarrationConfig.DEFAULT_REGION,
    val voice: String = AzureNarrationConfig.DEFAULT_VOICE,
    val arabicVoice: String = AzureNarrationConfig.DEFAULT_ARABIC_VOICE,
)

data class GeminiSpeechSettings(
    val apiKey: String = "",
    val voice: String = GeminiNarrationConfig.DEFAULT_VOICE,
    val model: String = GeminiNarrationConfig.MODEL_FLASH_LITE,
)

@Singleton
class VaultPreferences @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val injectedBackupJournal: BackupChangeJournal? = null,
) {
    private val startupCache = context.getSharedPreferences("vault_startup_preferences", Context.MODE_PRIVATE)
    internal val backupJournal by lazy {
        injectedBackupJournal ?: EntryPointAccessors.fromApplication(context, BackupJournalEntryPoint::class.java).backupJournal()
    }

    private suspend fun editBackedUpSettings(restoring: Boolean = false, transform: suspend (MutablePreferences) -> Unit) {
        backupJournal.settingsMutex.withLock {
            val before = context.vaultDataStore.data.first()
            backupJournal.recoverInterruptedSettingsWrite()
            val candidate = before.toMutablePreferences()
            transform(candidate)
            if (!restoring && BackupFields.values.all { before[it] == candidate[it] }) return@withLock
            // The durable intent precedes DataStore's disk commit; capture/ack are blocked while it is open.
            val token = backupJournal.beginSettingsWrite(restoring)
            try { context.vaultDataStore.edit { transform(it) } }
            finally { withContext(NonCancellable) { backupJournal.finishSettingsWrite(token, restoring) } }
        }
    }

    val userPreferences: Flow<VaultUserPreferences> =
        context.vaultDataStore.data.map { preferences ->
            val googleDriveAccountEmail = preferences[Keys.GoogleDriveAccountEmail].orEmpty()
            val googleDriveMetadata = resolveGoogleDriveSyncMetadata(
                accountEmail = googleDriveAccountEmail,
                scopedEntries = preferences[Keys.GoogleDriveSyncMetadataByAccount].orEmpty(),
                legacyLastSyncAt = preferences[Keys.LastGoogleDriveSyncAt] ?: 0L,
                legacyLastManifestAt = preferences[Keys.LastGoogleDriveManifestAt] ?: 0L,
            )
            VaultUserPreferences(
                theme = VaultThemeMode.fromStoredValues(
                    themeModeV2 = preferences[Keys.ThemeModeV2],
                    legacyTheme = preferences[Keys.Theme],
                ),
                workspace = preferences[Keys.Workspace] ?: WORKSPACE_ISLAMIC_CORPUS,
                accentColor = preferences[Keys.AccentColor] ?: "#4F88E6",
                materialYouEnabled = preferences[Keys.MaterialYouEnabled] ?: false,
                fontSize = preferences[Keys.FontSize] ?: "medium",
                dashboardFontSize = preferences[Keys.DashboardFontSize] ?: preferences[Keys.FontSize] ?: "medium",
                noteFontSize = preferences[Keys.NoteFontSize] ?: preferences[Keys.FontSize] ?: "medium",
                notePreview = preferences[Keys.NotePreview] ?: "off",
                noteTitleColor = NoteTitleColorPreference.fromStoredValue(preferences[Keys.NoteTitleColor]),
                showFullNoteTitles = preferences[Keys.ShowFullNoteTitles] ?: false,
                showFullFileTitles = preferences[Keys.ShowFullFileTitles] ?: false,
                defaultNoteView = preferences[Keys.DefaultNoteView] ?: "reading",
                dictationEngine = preferences[Keys.DictationEngine] ?: "whisper",
                dictationMode = preferences[Keys.DictationMode] ?: "standard",
                narrationProvider = preferences[Keys.NarrationProvider] ?: NarrationProvider.GeminiFlashLite.storedValue,
                geminiNarrationVoice = preferences[Keys.GeminiSpeechVoice] ?: GeminiNarrationConfig.DEFAULT_VOICE,
                autoTagSuggestions = preferences[Keys.AutoTagSuggestions] ?: true,
                securityLockEnabled = preferences[Keys.SecurityLockEnabled] ?: false,
                securityLockTimeoutMs = preferences[Keys.SecurityLockTimeoutMs] ?: 30_000L,
                lastLocalBackupAt = preferences[Keys.LastLocalBackupAt] ?: 0L,
                googleDriveAccountEmail = googleDriveAccountEmail,
                lastGoogleDriveSyncAt = googleDriveMetadata.lastSyncAt,
                lastGoogleDriveManifestAt = googleDriveMetadata.lastManifestAt,
                quranLastReadSurah = preferences[Keys.QuranLastReadSurah] ?: 1,
                quranLastReadAyah = preferences[Keys.QuranLastReadAyah] ?: 1,
                quranArabicFontPercent = preferences[Keys.QuranArabicFontPercent] ?: 100,
                quranTranslationFontPercent = preferences[Keys.QuranTranslationFontPercent] ?: 100,
                quranTranslationEnabled = preferences[Keys.QuranTranslationEnabled] ?: true,
                quranTranslationSource = QuranTranslationSource
                    .fromStoredValue(preferences[Keys.QuranTranslationSource])
                    .storedValue,
                quranTajweedEnabled = preferences[Keys.QuranTajweedEnabled] ?: false,
                quranTafsirSourceId = preferences[Keys.QuranTafsirSourceId] ?: -1,
                quranAudioReciterId = preferences[Keys.QuranAudioReciterId] ?: 0,
                quranAudioPlaybackSpeed = preferences[Keys.QuranAudioPlaybackSpeed] ?: 1f,
                quranBookmarkedVerses = preferences[Keys.QuranBookmarkedVerses].orEmpty(),
                quranRecentLocations = preferences[Keys.QuranRecentLocations].orEmpty().toQuranRecentLocations(),
                quranMemorizationRecords = preferences[Keys.QuranMemorizationRecords].orEmpty()
                    .mapNotNull { it.toMemorizationRecordOrNull() },
                quranMemorizationAttempts = preferences[Keys.QuranMemorizationAttempts].orEmpty()
                    .mapNotNull { it.toQuranMemorizationSavedAttemptOrNull() }
                    .sortedByDescending { it.timestampMs },
                quranSurahMemorizationAttempts = preferences[Keys.QuranSurahMemorizationAttempts].orEmpty()
                    .mapNotNull { it.toQuranSurahMemorizationSavedAttemptOrNull() }
                    .sortedByDescending { it.timestampMs },
                explorerExpandedKeys = preferences[Keys.ExplorerExpandedKeys].orEmpty(),
                expandedFolderIds = preferences[Keys.ExpandedFolderIds].orEmpty(),
                pinnedExpandedByMode = preferences[Keys.PinnedExpandedByMode].orEmpty()
                    .mapNotNull { entry ->
                        val separator = entry.indexOf('=')
                        val value = if (separator <= 0) null else entry.substring(separator + 1).toBooleanStrictOrNull()
                        if (separator <= 0 || value == null) null else entry.substring(0, separator) to value
                    }
                    .toMap(),
                libraryViewMode = preferences[Keys.LibraryViewMode] ?: "list",
                libraryViewModesByLocation = preferences[Keys.LibraryViewModesByLocation].orEmpty()
                    .mapNotNull { entry ->
                        val separator = entry.indexOf('=')
                        if (separator <= 0) null else entry.substring(0, separator) to entry.substring(separator + 1)
                    }
                    .toMap(),
                dashboardFolderPins = preferences[Keys.DashboardFolderPins].orEmpty(),
                dashboardPinnedOrder = preferences[Keys.DashboardPinnedOrder]?.let {
                    runCatching {
                        val array = JSONArray(it)
                        (0 until array.length()).map { i -> array.getString(i) }
                    }.getOrNull()
                }.orEmpty(),
                dashboardActivityJson = preferences[Keys.DashboardActivity],
            ).also(::cacheStartupPreferences)
        }

    val azureSpeechSettings: Flow<AzureSpeechSettings> =
        context.vaultDataStore.data.map { preferences ->
            val legacyVoice = preferences[Keys.AzureSpeechVoice]
            AzureSpeechSettings(
                apiKey = preferences[Keys.AzureSpeechApiKey].orEmpty(),
                region = preferences[Keys.AzureSpeechRegion] ?: AzureNarrationConfig.DEFAULT_REGION,
                voice = legacyVoice
                    ?.takeIf { it in AzureNarrationConfig.EnglishVoiceOptions }
                    ?: AzureNarrationConfig.DEFAULT_VOICE,
                arabicVoice = preferences[Keys.AzureSpeechArabicVoice]
                    ?: legacyVoice?.takeIf { it in AzureNarrationConfig.ArabicVoiceOptions }
                    ?: AzureNarrationConfig.DEFAULT_ARABIC_VOICE,
            )
        }

    val geminiSpeechSettings: Flow<GeminiSpeechSettings> =
        context.vaultDataStore.data.map { preferences ->
            GeminiSpeechSettings(
                apiKey = preferences[Keys.GeminiSpeechApiKey].orEmpty(),
                voice = preferences[Keys.GeminiSpeechVoice] ?: GeminiNarrationConfig.DEFAULT_VOICE,
                model = preferences[Keys.GeminiSpeechModel] ?: GeminiNarrationConfig.MODEL_FLASH_LITE,
            )
        }

    val openAiNarrationVoice: Flow<String> = context.vaultDataStore.data.map {
        NarrationProvider.OpenAi.resolveVoice(it[Keys.OpenAiNarrationVoice])
    }

    fun cachedStartupPreferences(): VaultUserPreferences =
        VaultUserPreferences(
            dashboardFontSize = startupCache.getString(Keys.CachedDashboardFontSize, null) ?: "medium",
        )

    private fun cacheStartupPreferences(preferences: VaultUserPreferences) {
        startupCache.edit()
            .putString(Keys.CachedDashboardFontSize, preferences.dashboardFontSize)
            .apply()
    }

    suspend fun setTheme(theme: VaultThemeMode) {
        editBackedUpSettings { preferences ->
            preferences[Keys.Theme] = theme.legacyStoredValue
            preferences[Keys.ThemeModeV2] = theme.v2StoredValue
        }
    }

    suspend fun setMaterialYouEnabled(enabled: Boolean) {
        context.vaultDataStore.edit { preferences ->
            preferences[Keys.MaterialYouEnabled] = enabled
        }
    }

    suspend fun setWorkspace(workspace: String) {
        editBackedUpSettings { preferences ->
            preferences[Keys.Workspace] = workspace
        }
    }

    suspend fun setAccentColor(accentColor: String) {
        editBackedUpSettings { preferences ->
            preferences[Keys.AccentColor] = accentColor
        }
    }

    suspend fun setFontSize(fontSize: String) {
        editBackedUpSettings { preferences ->
            preferences[Keys.FontSize] = fontSize
        }
    }

    suspend fun setDashboardFontSize(fontSize: String) {
        startupCache.edit().putString(Keys.CachedDashboardFontSize, fontSize).apply()
        editBackedUpSettings { preferences ->
            preferences[Keys.DashboardFontSize] = fontSize
        }
    }

    suspend fun setNoteFontSize(fontSize: String) {
        editBackedUpSettings { preferences ->
            preferences[Keys.NoteFontSize] = fontSize
        }
    }

    suspend fun setDefaultNoteView(defaultNoteView: String) {
        editBackedUpSettings { preferences ->
            preferences[Keys.DefaultNoteView] = defaultNoteView
        }
    }

    suspend fun setNarrationProvider(provider: String) {
        context.vaultDataStore.edit { preferences ->
            preferences[Keys.NarrationProvider] = NarrationProvider.fromStoredValue(provider).storedValue
        }
    }

    suspend fun setNarrationSelection(provider: NarrationProvider, voice: String) {
        val selectedVoice = provider.resolveVoice(voice)
        context.vaultDataStore.edit { preferences ->
            preferences[Keys.NarrationProvider] = provider.storedValue
            when (provider) {
                NarrationProvider.GeminiFlashLite, NarrationProvider.GeminiFlash -> {
                    preferences[Keys.GeminiSpeechModel] = provider.defaultModel
                    preferences[Keys.GeminiSpeechVoice] = selectedVoice
                }
                NarrationProvider.OpenAi -> preferences[Keys.OpenAiNarrationVoice] = selectedVoice
                NarrationProvider.Azure -> {
                    val key = if (selectedVoice in AzureNarrationConfig.ArabicVoiceOptions)
                        Keys.AzureSpeechArabicVoice else Keys.AzureSpeechVoice
                    preferences[key] = selectedVoice
                }
                NarrationProvider.Device -> Unit
            }
        }
    }

    suspend fun setAzureSpeechSettings(apiKey: String, region: String, voice: String, arabicVoice: String) {
        context.vaultDataStore.edit { preferences ->
            preferences[Keys.AzureSpeechApiKey] = apiKey.trim()
            preferences[Keys.AzureSpeechRegion] = region.trim().lowercase().ifBlank { AzureNarrationConfig.DEFAULT_REGION }
            preferences[Keys.AzureSpeechVoice] = voice.trim().ifBlank { AzureNarrationConfig.DEFAULT_VOICE }
            preferences[Keys.AzureSpeechArabicVoice] = arabicVoice.trim().ifBlank { AzureNarrationConfig.DEFAULT_ARABIC_VOICE }
        }
    }

    suspend fun setGeminiSpeechSettings(apiKey: String, voice: String, model: String) {
        context.vaultDataStore.edit { preferences ->
            preferences[Keys.GeminiSpeechApiKey] = apiKey.trim()
            preferences[Keys.GeminiSpeechVoice] = voice.trim().ifBlank { GeminiNarrationConfig.DEFAULT_VOICE }
            preferences[Keys.GeminiSpeechModel] = model.trim().ifBlank { GeminiNarrationConfig.MODEL_FLASH_LITE }
        }
    }

    suspend fun setGeminiVoice(voice: String) {
        context.vaultDataStore.edit { preferences ->
            preferences[Keys.GeminiSpeechVoice] = voice.trim().ifBlank { GeminiNarrationConfig.DEFAULT_VOICE }
        }
    }

    suspend fun setNotePreview(notePreview: String) {
        editBackedUpSettings { preferences ->
            preferences[Keys.NotePreview] = notePreview
        }
    }

    suspend fun setDictationEngine(engine: String) {
        editBackedUpSettings { preferences ->
            preferences[Keys.DictationEngine] = engine
        }
    }

    suspend fun setDictationMode(mode: String) {
        editBackedUpSettings { preferences ->
            preferences[Keys.DictationMode] = mode
        }
    }

    suspend fun setNoteTitleColor(color: NoteTitleColorPreference) {
        context.vaultDataStore.edit { preferences ->
            preferences[Keys.NoteTitleColor] = color.storedValue
        }
    }

    suspend fun setShowFullNoteTitles(show: Boolean) {
        context.vaultDataStore.edit { preferences ->
            preferences[Keys.ShowFullNoteTitles] = show
        }
    }

    suspend fun setShowFullFileTitles(show: Boolean) {
        context.vaultDataStore.edit { preferences ->
            preferences[Keys.ShowFullFileTitles] = show
        }
    }

    suspend fun setSecurityLockEnabled(enabled: Boolean) {
        editBackedUpSettings { preferences ->
            preferences[Keys.SecurityLockEnabled] = enabled
        }
    }

    suspend fun setSecurityLockTimeout(timeoutMs: Long) {
        editBackedUpSettings { preferences ->
            preferences[Keys.SecurityLockTimeoutMs] = timeoutMs
        }
    }

    suspend fun markLocalBackupNow() {
        context.vaultDataStore.edit { preferences ->
            preferences[Keys.LastLocalBackupAt] = System.currentTimeMillis()
        }
    }

    suspend fun setGoogleDriveAccountEmail(email: String) {
        if (email.isNotBlank()) backupJournal.registerAccount(email)
        context.vaultDataStore.edit { preferences ->
            val displayEmail = email.trim()
            val metadata = preferences[Keys.GoogleDriveSyncMetadataByAccount]
                .orEmpty()
                .toGoogleDriveSyncMetadataByAccount()[normalizeGoogleDriveAccount(displayEmail)]
                ?: GoogleDriveSyncMetadata()
            preferences[Keys.GoogleDriveAccountEmail] = displayEmail
            preferences[Keys.LastGoogleDriveSyncAt] = metadata.lastSyncAt
            preferences[Keys.LastGoogleDriveManifestAt] = metadata.lastManifestAt
        }
    }

    fun lastNotifiedGraphTip(accountEmail: String, lineageId: String): String? =
        startupCache.getString(latestBackupNoticeStorageKey(accountEmail, lineageId), null)

    fun markGraphTipNotified(accountEmail: String, lineageId: String, commitId: String) {
        require(commitId.isNotBlank())
        startupCache.edit().putString(latestBackupNoticeStorageKey(accountEmail, lineageId), commitId).apply()
    }

    suspend fun googleDriveSyncMetadata(accountEmail: String): GoogleDriveSyncMetadata {
        val account = normalizeGoogleDriveAccount(accountEmail)
        if (account.isBlank()) return GoogleDriveSyncMetadata()
        return context.vaultDataStore.data.first()[Keys.GoogleDriveSyncMetadataByAccount]
            .orEmpty()
            .toGoogleDriveSyncMetadataByAccount()[account]
            ?: GoogleDriveSyncMetadata()
    }

    suspend fun markGraphBackupCompleted(
        accountEmail: String,
        completedAt: Long = System.currentTimeMillis(),
    ) {
        val account = normalizeGoogleDriveAccount(accountEmail)
        context.vaultDataStore.edit { preferences ->
            val updated = preferences[Keys.GoogleDriveSyncMetadataByAccount].orEmpty()
                .toGoogleDriveSyncMetadataByAccount()
                .withCompletedGraphBackup(account, completedAt)
            preferences[Keys.GoogleDriveSyncMetadataByAccount] = updated.toGoogleDriveSyncMetadataEntries()
            if (normalizeGoogleDriveAccount(preferences[Keys.GoogleDriveAccountEmail].orEmpty()) == account) {
                preferences[Keys.LastGoogleDriveSyncAt] = updated.getValue(account).lastSyncAt
            }
        }
    }

    suspend fun markGoogleDriveSync(
        accountEmail: String,
        cloudManifestAt: Long,
        syncedAt: Long = System.currentTimeMillis(),
    ) {
        val account = normalizeGoogleDriveAccount(accountEmail)
        require(account.isNotBlank()) { "Google Drive account is required before recording sync metadata." }
        context.vaultDataStore.edit { preferences ->
            val updated = preferences[Keys.GoogleDriveSyncMetadataByAccount]
                .orEmpty()
                .toGoogleDriveSyncMetadataByAccount()
                .toMutableMap()
                .apply {
                    this[account] = GoogleDriveSyncMetadata(
                        lastSyncAt = syncedAt.coerceAtLeast(0L),
                        lastManifestAt = cloudManifestAt.coerceAtLeast(0L),
                    )
                }
            preferences[Keys.GoogleDriveSyncMetadataByAccount] = updated.toGoogleDriveSyncMetadataEntries()

            if (normalizeGoogleDriveAccount(preferences[Keys.GoogleDriveAccountEmail].orEmpty()) == account) {
                preferences[Keys.LastGoogleDriveSyncAt] = syncedAt.coerceAtLeast(0L)
                preferences[Keys.LastGoogleDriveManifestAt] = cloudManifestAt.coerceAtLeast(0L)
            }
        }
    }

    suspend fun setQuranReadingPosition(surahNumber: Int, ayahNumber: Int) {
        editBackedUpSettings { preferences ->
            preferences[Keys.QuranLastReadSurah] = surahNumber.coerceAtLeast(1)
            preferences[Keys.QuranLastReadAyah] = ayahNumber.coerceAtLeast(1)
            val updated = preferences[Keys.QuranRecentLocations].orEmpty()
                .toQuranRecentLocations()
                .updatedWith(surahNumber = surahNumber, ayahNumber = ayahNumber)
            preferences[Keys.QuranRecentLocations] = updated.toPreferenceSet()
        }
    }

    suspend fun setQuranArabicFontPercent(percent: Int) {
        editBackedUpSettings { preferences ->
            preferences[Keys.QuranArabicFontPercent] = percent.coerceIn(70, 140)
        }
    }

    suspend fun setQuranTranslationFontPercent(percent: Int) {
        editBackedUpSettings { preferences ->
            preferences[Keys.QuranTranslationFontPercent] = percent.coerceIn(80, 130)
        }
    }

    suspend fun setQuranTranslationEnabled(enabled: Boolean) {
        editBackedUpSettings { preferences ->
            preferences[Keys.QuranTranslationEnabled] = enabled
        }
    }

    suspend fun setQuranTranslationSource(source: QuranTranslationSource) {
        editBackedUpSettings { preferences ->
            preferences[Keys.QuranTranslationSource] = source.storedValue
        }
    }

    suspend fun setQuranTajweedEnabled(enabled: Boolean) {
        editBackedUpSettings { preferences ->
            preferences[Keys.QuranTajweedEnabled] = enabled
        }
    }

    suspend fun setQuranTafsirSourceId(sourceId: Int) {
        editBackedUpSettings { preferences ->
            preferences[Keys.QuranTafsirSourceId] = sourceId
        }
    }

    suspend fun setQuranAudioReciterId(reciterId: Int) {
        editBackedUpSettings { preferences ->
            preferences[Keys.QuranAudioReciterId] = reciterId.coerceAtLeast(0)
        }
    }

    suspend fun setQuranAudioPlaybackSpeed(speed: Float) {
        editBackedUpSettings { preferences ->
            preferences[Keys.QuranAudioPlaybackSpeed] = speed.coerceIn(0.5f, 2f)
        }
    }

    suspend fun setQuranBookmarkedVerses(verseKeys: Set<String>) {
        editBackedUpSettings { preferences ->
            preferences[Keys.QuranBookmarkedVerses] = verseKeys
        }
    }

    suspend fun restoreBackedUpPreferences(backup: VaultBackupPreferences) {
        editBackedUpSettings(restoring = true) { preferences ->
            applyBackupPreferences(preferences, backup)
        }
    }

    /** Internal graph Restore owns the durable recovery token and holds settingsMutex. */
    internal suspend fun applyGraphRestorePreferences(backup: VaultBackupPreferences) {
        context.vaultDataStore.edit { applyBackupPreferences(it, backup) }
    }

    private fun applyBackupPreferences(preferences: MutablePreferences, backup: VaultBackupPreferences) {
            val restoredTheme = VaultThemeMode.fromStoredValues(
                themeModeV2 = backup.themeModeV2,
                legacyTheme = backup.theme,
            )
            preferences[Keys.Theme] = restoredTheme.legacyStoredValue
            preferences[Keys.ThemeModeV2] = restoredTheme.v2StoredValue
            preferences[Keys.Workspace] = backup.workspace
            preferences[Keys.AccentColor] = backup.accentColor
            preferences[Keys.FontSize] = backup.fontSize
            preferences[Keys.DashboardFontSize] = backup.dashboardFontSize
            preferences[Keys.NoteFontSize] = backup.noteFontSize
            preferences[Keys.NotePreview] = backup.notePreview
            preferences[Keys.DefaultNoteView] = backup.defaultNoteView
            preferences[Keys.AutoTagSuggestions] = backup.autoTagSuggestions
            preferences[Keys.SecurityLockEnabled] = backup.securityLockEnabled
            preferences[Keys.SecurityLockTimeoutMs] = backup.securityLockTimeoutMs
            preferences[Keys.QuranLastReadSurah] = backup.quranLastReadSurah.coerceAtLeast(1)
            preferences[Keys.QuranLastReadAyah] = backup.quranLastReadAyah.coerceAtLeast(1)
            preferences[Keys.QuranArabicFontPercent] = backup.quranArabicFontPercent.coerceIn(70, 140)
            preferences[Keys.QuranTranslationFontPercent] = backup.quranTranslationFontPercent.coerceIn(80, 130)
            preferences[Keys.QuranTranslationEnabled] = backup.quranTranslationEnabled
            preferences[Keys.QuranTranslationSource] = QuranTranslationSource
                .fromStoredValue(backup.quranTranslationSource)
                .storedValue
            preferences[Keys.QuranTajweedEnabled] = backup.quranTajweedEnabled
            preferences[Keys.QuranTafsirSourceId] = backup.quranTafsirSourceId
            preferences[Keys.QuranAudioReciterId] = backup.quranAudioReciterId.coerceAtLeast(0)
            preferences[Keys.QuranAudioPlaybackSpeed] = backup.quranAudioPlaybackSpeed.coerceIn(0.5f, 2f)
            preferences[Keys.QuranBookmarkedVerses] = backup.quranBookmarkedVerses
            preferences[Keys.QuranRecentLocations] = backup.quranRecentLocations.toPreferenceSet()
            preferences[Keys.QuranMemorizationRecords] = backup.quranMemorizationRecords.map { it.toPreferenceEntry() }.toSet()
            preferences[Keys.QuranMemorizationAttempts] = backup.quranMemorizationAttempts
                .sortedByDescending { it.timestampMs }
                .take(QURAN_MEMORIZATION_ATTEMPT_LIMIT)
                .map { it.toAttemptPreferenceEntry() }
                .toSet()
            preferences[Keys.QuranSurahMemorizationAttempts] = backup.quranSurahMemorizationAttempts
                .sortedByDescending { it.timestampMs }
                .take(QURAN_SURAH_MEMORIZATION_ATTEMPT_LIMIT)
                .map { it.toSurahAttemptPreferenceEntry() }
                .toSet()
            preferences[Keys.ExpandedFolderIds] = backup.expandedFolderIds
            preferences[Keys.LibraryViewMode] = backup.libraryViewMode
            preferences[Keys.LibraryViewModesByLocation] = backup.libraryViewModesByLocation
                .map { (key, value) -> "$key=$value" }
                .toSet()
            if (backup.dashboardFolderPins != null) {
                preferences[Keys.DashboardFolderPins] = backup.dashboardFolderPins
            }
            if (backup.dashboardPinnedOrder != null) {
                preferences[Keys.DashboardPinnedOrder] = JSONArray(backup.dashboardPinnedOrder).toString()
            }
            if (backup.dashboardActivity != null) {
                preferences[Keys.DashboardActivity] = backup.dashboardActivity
            }
    }

    suspend fun setDashboardFolderPins(folderIds: Set<String>) {
        editBackedUpSettings { preferences ->
            preferences[Keys.DashboardFolderPins] = folderIds
        }
    }

    suspend fun setDashboardPinnedOrder(order: List<String>) {
        editBackedUpSettings { preferences ->
            preferences[Keys.DashboardPinnedOrder] = JSONArray(order).toString()
        }
    }

    suspend fun setDashboardActivity(activityJson: String) {
        editBackedUpSettings { preferences ->
            preferences[Keys.DashboardActivity] = activityJson
        }
    }

    suspend fun setQuranMemorizationRecords(records: List<MemorizationRecord>) {
        editBackedUpSettings { preferences ->
            preferences[Keys.QuranMemorizationRecords] = records.map { it.toPreferenceEntry() }.toSet()
        }
    }

    suspend fun addQuranMemorizationAttempt(attempt: QuranMemorizationSavedAttempt) {
        editBackedUpSettings { preferences ->
            val currentAttempts = preferences[Keys.QuranMemorizationAttempts].orEmpty()
                .mapNotNull { it.toQuranMemorizationSavedAttemptOrNull() }
                .filterNot { it.attemptId == attempt.attemptId }
            val updated = (currentAttempts + attempt)
                .sortedByDescending { it.timestampMs }
                .take(QURAN_MEMORIZATION_ATTEMPT_LIMIT)
            preferences[Keys.QuranMemorizationAttempts] = updated.map { it.toAttemptPreferenceEntry() }.toSet()
        }
    }

    suspend fun addQuranSurahMemorizationAttempt(attempt: QuranSurahMemorizationSavedAttempt) {
        editBackedUpSettings { preferences ->
            val currentAttempts = preferences[Keys.QuranSurahMemorizationAttempts].orEmpty()
                .mapNotNull { it.toQuranSurahMemorizationSavedAttemptOrNull() }
                .filterNot { it.attemptId == attempt.attemptId }
            val updated = (currentAttempts + attempt)
                .sortedByDescending { it.timestampMs }
                .take(QURAN_SURAH_MEMORIZATION_ATTEMPT_LIMIT)
            preferences[Keys.QuranSurahMemorizationAttempts] = updated.map { it.toSurahAttemptPreferenceEntry() }.toSet()
        }
    }

    suspend fun setExpandedFolderIds(folderIds: Set<String>) {
        editBackedUpSettings { preferences ->
            preferences[Keys.ExpandedFolderIds] = folderIds
        }
    }

    suspend fun setExplorerExpandedKeys(keys: Set<String>) {
        context.vaultDataStore.edit { preferences ->
            preferences[Keys.ExplorerExpandedKeys] = keys
        }
    }

    suspend fun setPinnedExpanded(mode: String, expanded: Boolean) {
        context.vaultDataStore.edit { preferences ->
            val updated = preferences[Keys.PinnedExpandedByMode].orEmpty()
                .mapNotNull { entry ->
                    val separator = entry.indexOf('=')
                    if (separator <= 0) null else entry.substring(0, separator) to entry.substring(separator + 1)
                }
                .toMap()
                .toMutableMap()
                .apply { this[mode] = expanded.toString() }
            preferences[Keys.PinnedExpandedByMode] = updated.map { (key, value) -> "$key=$value" }.toSet()
        }
    }

    suspend fun setLibraryViewMode(mode: String) {
        editBackedUpSettings { preferences ->
            preferences[Keys.LibraryViewMode] = mode
        }
    }

    suspend fun setLibraryViewMode(locationKey: String, mode: String) {
        editBackedUpSettings { preferences ->
            val updated = preferences[Keys.LibraryViewModesByLocation].orEmpty()
                .mapNotNull { entry ->
                    val separator = entry.indexOf('=')
                    if (separator <= 0) null else entry.substring(0, separator) to entry.substring(separator + 1)
                }
                .toMap()
                .toMutableMap()
                .apply { this[locationKey] = mode }
            preferences[Keys.LibraryViewModesByLocation] = updated.map { (key, value) -> "$key=$value" }.toSet()
        }
    }

    internal companion object {
        // Tested against the actual settings.json serializer. Credentials and backup timestamps are excluded.
        val BackupFields: Map<String, Preferences.Key<*>> = linkedMapOf(
            "theme" to Keys.Theme, "themeModeV2" to Keys.ThemeModeV2, "workspace" to Keys.Workspace,
            "accentColor" to Keys.AccentColor, "fontSize" to Keys.FontSize,
            "dashboardFontSize" to Keys.DashboardFontSize, "noteFontSize" to Keys.NoteFontSize,
            "notePreview" to Keys.NotePreview, "defaultNoteView" to Keys.DefaultNoteView,
            "autoTagSuggestions" to Keys.AutoTagSuggestions, "securityLockEnabled" to Keys.SecurityLockEnabled,
            "securityLockTimeoutMs" to Keys.SecurityLockTimeoutMs, "quranLastReadSurah" to Keys.QuranLastReadSurah,
            "quranLastReadAyah" to Keys.QuranLastReadAyah, "quranArabicFontPercent" to Keys.QuranArabicFontPercent,
            "quranTranslationFontPercent" to Keys.QuranTranslationFontPercent,
            "quranTranslationEnabled" to Keys.QuranTranslationEnabled, "quranTranslationSource" to Keys.QuranTranslationSource,
            "quranTajweedEnabled" to Keys.QuranTajweedEnabled, "quranTafsirSourceId" to Keys.QuranTafsirSourceId,
            "quranAudioReciterId" to Keys.QuranAudioReciterId, "quranAudioPlaybackSpeed" to Keys.QuranAudioPlaybackSpeed,
            "quranBookmarkedVerses" to Keys.QuranBookmarkedVerses, "quranRecentLocations" to Keys.QuranRecentLocations,
            "quranMemorizationRecords" to Keys.QuranMemorizationRecords,
            "quranMemorizationAttempts" to Keys.QuranMemorizationAttempts,
            "quranSurahMemorizationAttempts" to Keys.QuranSurahMemorizationAttempts,
            "expandedFolderIds" to Keys.ExpandedFolderIds, "libraryViewMode" to Keys.LibraryViewMode,
            "libraryViewModesByLocation" to Keys.LibraryViewModesByLocation,
            "dashboardFolderPins" to Keys.DashboardFolderPins,
            "dashboardPinnedOrder" to Keys.DashboardPinnedOrder,
            "dashboardActivity" to Keys.DashboardActivity,
        )
    }

    private object Keys {
        val Theme: Preferences.Key<String> = stringPreferencesKey("theme")
        val ThemeModeV2: Preferences.Key<String> = stringPreferencesKey("theme_mode_v2")
        val Workspace: Preferences.Key<String> = stringPreferencesKey("workspace")
        val AccentColor: Preferences.Key<String> = stringPreferencesKey("accent_color")
        val MaterialYouEnabled: Preferences.Key<Boolean> = booleanPreferencesKey("material_you_enabled")
        val FontSize: Preferences.Key<String> = stringPreferencesKey("font_size")
        val DashboardFontSize: Preferences.Key<String> = stringPreferencesKey("dashboard_font_size")
        val NoteFontSize: Preferences.Key<String> = stringPreferencesKey("note_font_size")
        val NotePreview: Preferences.Key<String> = stringPreferencesKey("note_preview")
        val NoteTitleColor: Preferences.Key<String> = stringPreferencesKey("note_title_color")
        val ShowFullNoteTitles: Preferences.Key<Boolean> = booleanPreferencesKey("show_full_note_titles")
        val ShowFullFileTitles: Preferences.Key<Boolean> = booleanPreferencesKey("show_full_file_titles")
        val DefaultNoteView: Preferences.Key<String> = stringPreferencesKey("default_note_view")
        val DictationEngine: Preferences.Key<String> = stringPreferencesKey("dictation_engine")
        val DictationMode: Preferences.Key<String> = stringPreferencesKey("dictation_mode")
        val NarrationProvider: Preferences.Key<String> = stringPreferencesKey("narration_provider")
        val OpenAiNarrationVoice: Preferences.Key<String> = stringPreferencesKey("openai_narration_voice")
        val GeminiSpeechApiKey: Preferences.Key<String> = stringPreferencesKey("gemini_speech_api_key")
        val GeminiSpeechVoice: Preferences.Key<String> = stringPreferencesKey("gemini_speech_voice")
        val GeminiSpeechModel: Preferences.Key<String> = stringPreferencesKey("gemini_speech_model")
        val AzureSpeechApiKey: Preferences.Key<String> = stringPreferencesKey("azure_speech_api_key")
        val AzureSpeechRegion: Preferences.Key<String> = stringPreferencesKey("azure_speech_region")
        val AzureSpeechVoice: Preferences.Key<String> = stringPreferencesKey("azure_speech_voice")
        val AzureSpeechArabicVoice: Preferences.Key<String> = stringPreferencesKey("azure_speech_arabic_voice")
        val AutoTagSuggestions: Preferences.Key<Boolean> = booleanPreferencesKey("auto_tag_suggestions")
        val SecurityLockEnabled: Preferences.Key<Boolean> = booleanPreferencesKey("security_lock_enabled")
        val SecurityLockTimeoutMs: Preferences.Key<Long> = longPreferencesKey("security_lock_timeout_ms")
        val LastLocalBackupAt: Preferences.Key<Long> = longPreferencesKey("last_local_backup_at")
        val GoogleDriveAccountEmail: Preferences.Key<String> = stringPreferencesKey("google_drive_account_email")
        val LastGoogleDriveSyncAt: Preferences.Key<Long> = longPreferencesKey("last_google_drive_sync_at")
        val LastGoogleDriveManifestAt: Preferences.Key<Long> = longPreferencesKey("last_google_drive_manifest_at")
        val GoogleDriveSyncMetadataByAccount: Preferences.Key<Set<String>> =
            stringSetPreferencesKey("google_drive_sync_metadata_by_account")
        val QuranLastReadSurah: Preferences.Key<Int> = intPreferencesKey("quran_last_read_surah")
        val QuranLastReadAyah: Preferences.Key<Int> = intPreferencesKey("quran_last_read_ayah")
        val QuranArabicFontPercent: Preferences.Key<Int> = intPreferencesKey("quran_arabic_font_percent")
        val QuranTranslationFontPercent: Preferences.Key<Int> = intPreferencesKey("quran_translation_font_percent")
        val QuranTranslationEnabled: Preferences.Key<Boolean> = booleanPreferencesKey("quran_translation_enabled")
        val QuranTranslationSource: Preferences.Key<String> = stringPreferencesKey("quran_translation_source")
        val QuranTajweedEnabled: Preferences.Key<Boolean> = booleanPreferencesKey("quran_tajweed_enabled")
        val QuranTafsirSourceId: Preferences.Key<Int> = intPreferencesKey("quran_tafsir_source_id")
        val QuranAudioReciterId: Preferences.Key<Int> = intPreferencesKey("quran_audio_reciter_id")
        val QuranAudioPlaybackSpeed: Preferences.Key<Float> = floatPreferencesKey("quran_audio_playback_speed")
        val QuranBookmarkedVerses: Preferences.Key<Set<String>> = stringSetPreferencesKey("quran_bookmarked_verses")
        val QuranRecentLocations: Preferences.Key<Set<String>> = stringSetPreferencesKey("quran_recent_locations")
        val QuranMemorizationRecords: Preferences.Key<Set<String>> = stringSetPreferencesKey("quran_memorization_records")
        val QuranMemorizationAttempts: Preferences.Key<Set<String>> = stringSetPreferencesKey("quran_memorization_attempts")
        val QuranSurahMemorizationAttempts: Preferences.Key<Set<String>> = stringSetPreferencesKey("quran_surah_memorization_attempts")
        val ExplorerExpandedKeys: Preferences.Key<Set<String>> = stringSetPreferencesKey("explorer_expanded_keys")
        val ExpandedFolderIds: Preferences.Key<Set<String>> = stringSetPreferencesKey("expanded_folder_ids")
        val PinnedExpandedByMode: Preferences.Key<Set<String>> = stringSetPreferencesKey("pinned_expanded_by_mode")
        val LibraryViewMode: Preferences.Key<String> = stringPreferencesKey("library_view_mode")
        val LibraryViewModesByLocation: Preferences.Key<Set<String>> = stringSetPreferencesKey("library_view_modes_by_location")
        val DashboardFolderPins: Preferences.Key<Set<String>> = stringSetPreferencesKey("dashboard_folder_pins")
        val DashboardPinnedOrder: Preferences.Key<String> = stringPreferencesKey("dashboard_pinned_order")
        val DashboardActivity: Preferences.Key<String> = stringPreferencesKey("dashboard_activity")
        const val CachedDashboardFontSize: String = "dashboard_font_size"
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface BackupJournalEntryPoint {
    fun backupJournal(): BackupChangeJournal
}

const val WORKSPACE_PERSONAL = "personal"
const val WORKSPACE_ISLAMIC_CORPUS = "islamic_corpus"

data class VaultBackupPreferences(
    val theme: String,
    val themeModeV2: String? = null,
    val workspace: String,
    val accentColor: String,
    val fontSize: String,
    val dashboardFontSize: String,
    val noteFontSize: String,
    val notePreview: String,
    val defaultNoteView: String,
    val autoTagSuggestions: Boolean,
    val securityLockEnabled: Boolean,
    val securityLockTimeoutMs: Long,
    val quranLastReadSurah: Int,
    val quranLastReadAyah: Int,
    val quranArabicFontPercent: Int,
    val quranTranslationFontPercent: Int,
    val quranTranslationEnabled: Boolean,
    val quranTranslationSource: String = QuranTranslationSource.SahihInternational.storedValue,
    val quranTajweedEnabled: Boolean,
    val quranTafsirSourceId: Int = -1,
    val quranAudioReciterId: Int,
    val quranAudioPlaybackSpeed: Float,
    val quranBookmarkedVerses: Set<String>,
    val quranRecentLocations: List<QuranRecentLocation>,
    val quranMemorizationRecords: List<MemorizationRecord> = emptyList(),
    val quranMemorizationAttempts: List<QuranMemorizationSavedAttempt> = emptyList(),
    val quranSurahMemorizationAttempts: List<QuranSurahMemorizationSavedAttempt> = emptyList(),
    val expandedFolderIds: Set<String> = emptySet(),
    val pinnedExpandedByMode: Map<String, Boolean> = emptyMap(),
    val libraryViewMode: String = "list",
    val libraryViewModesByLocation: Map<String, String> = emptyMap(),
    val dashboardFolderPins: Set<String>? = null,
    val dashboardPinnedOrder: List<String>? = null,
    val dashboardActivity: String? = null,
)

private fun Set<String>.toQuranRecentLocations(): List<QuranRecentLocation> =
    mapNotNull { entry ->
        val parts = entry.split(':')
        if (parts.size != 3) return@mapNotNull null
        QuranRecentLocation(
            surahNumber = parts[0].toIntOrNull()?.coerceAtLeast(1) ?: return@mapNotNull null,
            ayahNumber = parts[1].toIntOrNull()?.coerceAtLeast(1) ?: return@mapNotNull null,
            lastReadAt = parts[2].toLongOrNull()?.coerceAtLeast(0L) ?: return@mapNotNull null,
        )
    }
        .sortedByDescending { it.lastReadAt }
        .take(QURAN_RECENT_LIMIT)

private fun List<QuranRecentLocation>.updatedWith(surahNumber: Int, ayahNumber: Int): List<QuranRecentLocation> =
    (
        listOf(
            QuranRecentLocation(
                surahNumber = surahNumber.coerceAtLeast(1),
                ayahNumber = ayahNumber.coerceAtLeast(1),
                lastReadAt = System.currentTimeMillis(),
            ),
        ) + filterNot { it.surahNumber == surahNumber }
    )
        .sortedByDescending { it.lastReadAt }
        .take(QURAN_RECENT_LIMIT)

private fun List<QuranRecentLocation>.toPreferenceSet(): Set<String> =
    take(QURAN_RECENT_LIMIT)
        .map { "${it.surahNumber}:${it.ayahNumber}:${it.lastReadAt}" }
        .toSet()

private const val QURAN_RECENT_LIMIT = 5
private const val QURAN_MEMORIZATION_ATTEMPT_LIMIT = 50
private const val QURAN_SURAH_MEMORIZATION_ATTEMPT_LIMIT = 50
