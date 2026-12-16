package com.avikalabs.roll.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.avikalabs.roll.R
import com.avikalabs.roll.data.local.ThemeMode
import com.avikalabs.roll.data.model.DurationMode
import com.avikalabs.roll.data.model.PlaybackOrder
import com.avikalabs.roll.data.model.RotationConfig
import com.avikalabs.roll.data.model.WallpaperItem
import com.avikalabs.roll.data.model.WallpaperTarget
import com.avikalabs.roll.data.repository.RollRepository
import com.avikalabs.roll.wallpaper.WallpaperApplier
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RollUiState(
    val activeTarget: WallpaperTarget = WallpaperTarget.HOME,
    val homeItems: List<WallpaperItem> = emptyList(),
    val lockItems: List<WallpaperItem> = emptyList(),
    val homeConfig: RotationConfig = RotationConfig(WallpaperTarget.HOME),
    val lockConfig: RotationConfig = RotationConfig(WallpaperTarget.LOCK),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val homeDoubleTapEnabled: Boolean = false,
    val totalItemCount: Int = 0,
    val bannerMessage: String? = null,
    val finishedTipSets: Set<String> = emptySet(),
    val tutorialsDisabled: Boolean = false,
    val tutorialDataLoaded: Boolean = false
)

class RollViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val repository = RollRepository.getInstance(application)

    private val _activeTarget = MutableStateFlow(WallpaperTarget.HOME)
    val activeTarget: StateFlow<WallpaperTarget> = _activeTarget.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isLiveWallpaperActive = MutableStateFlow(WallpaperApplier.isLiveWallpaperActive(application))
    val isLiveWallpaperActive: StateFlow<Boolean> = _isLiveWallpaperActive.asStateFlow()

    fun refreshLiveWallpaperState() {
        _isLiveWallpaperActive.value = WallpaperApplier.isLiveWallpaperActive(getApplication())
        viewModelScope.launch {
            repository.disableUnlockModeIfLiveWallpaperInactive()
        }
    }

    val uiState: StateFlow<RollUiState> = combine(
        listOf(
            _activeTarget,
            repository.getItems(WallpaperTarget.HOME),
            repository.getItems(WallpaperTarget.LOCK),
            repository.getRotationConfig(WallpaperTarget.HOME),
            repository.getRotationConfig(WallpaperTarget.LOCK),
            repository.themeModeFlow,
            repository.homeDoubleTapEnabledFlow,
            _bannerMessage,
            repository.finishedTipSetsFlow,
            repository.tutorialsDisabledFlow
        )
    ) { values ->
        val target = values[0] as WallpaperTarget
        @Suppress("UNCHECKED_CAST")
        val homeItems = values[1] as List<WallpaperItem>
        @Suppress("UNCHECKED_CAST")
        val lockItems = values[2] as List<WallpaperItem>
        val homeConfig = (values[3] as? RotationConfig) ?: RotationConfig(WallpaperTarget.HOME)
        val lockConfig = (values[4] as? RotationConfig) ?: RotationConfig(WallpaperTarget.LOCK)
        val themeMode = values[5] as ThemeMode
        val doubleTap = values[6] as Boolean
        val banner = values[7] as? String
        @Suppress("UNCHECKED_CAST")
        val finishedTipSets = values[8] as Set<String>
        val tutorialsDisabled = values[9] as Boolean

        RollUiState(
            activeTarget = target,
            homeItems = homeItems,
            lockItems = lockItems,
            homeConfig = homeConfig,
            lockConfig = lockConfig,
            themeMode = themeMode,
            homeDoubleTapEnabled = doubleTap,
            totalItemCount = homeItems.size + lockItems.size,
            bannerMessage = banner,
            finishedTipSets = finishedTipSets,
            tutorialsDisabled = tutorialsDisabled,
            tutorialDataLoaded = true
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = RollUiState()
    )

    fun markTipSetFinished(tipSetId: String) {
        viewModelScope.launch {
            // Finish saving even if the user leaves the app right after tapping "Got it"
            withContext(NonCancellable) { repository.markTipSetFinished(tipSetId) }
        }
    }

    fun setTutorialsDisabled(disabled: Boolean) {
        viewModelScope.launch {
            withContext(NonCancellable) { repository.setTutorialsDisabled(disabled) }
        }
    }

    fun resetTutorials() {
        viewModelScope.launch {
            repository.resetTutorials()
            _bannerMessage.value = getApplication<Application>().getString(R.string.settings_tips_will_show_again)
        }
    }

    fun setActiveTarget(target: WallpaperTarget) {
        _activeTarget.value = target
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun addPhotos(target: WallpaperTarget, uris: List<Uri>) {
        viewModelScope.launch {
            val existing = if (target == WallpaperTarget.HOME) uiState.value.homeItems else uiState.value.lockItems
            var startSortIndex = (existing.maxOfOrNull { it.sortIndex } ?: -1) + 1

            // Skip photos that are already in this roll, and duplicates within this pick
            val existingUris = existing.map { it.uri }.toHashSet()
            val freshUris = uris.distinctBy { it.toString() }.filter { it.toString() !in existingUris }
            if (freshUris.isEmpty()) {
                if (uris.isNotEmpty()) _bannerMessage.value = "Those photos are already in your roll."
                return@launch
            }

            // Persist read permission if available
            val resolver = getApplication<Application>().contentResolver
            freshUris.forEach { uri ->
                try {
                    resolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {}
            }

            val newItems = freshUris.map { uri ->
                WallpaperItem(
                    uri = uri.toString(),
                    target = target,
                    durationSeconds = 900, // default 15 minutes per PRD §7.3.5
                    sourceFolderUri = null,
                    sortIndex = startSortIndex++
                )
            }
            repository.addItems(newItems)
        }
    }

    fun importFolder(target: WallpaperTarget, treeUri: Uri, folderName: String) {
        viewModelScope.launch {
            try {
                val count = repository.importFromFolder(target, treeUri, folderName)
                if (count == 0) {
                    _bannerMessage.value = "That folder didn't have any photos in it."
                }
            } catch (_: Exception) {
                _bannerMessage.value = "Unable to import folder. Please make sure the folder contains accessible photos."
            }
        }
    }

    fun updateItemDuration(itemId: String, durationSeconds: Int) {
        viewModelScope.launch {
            repository.updateItemDuration(itemId, durationSeconds)
        }
    }

    fun applyGlobalDuration(target: WallpaperTarget, durationSeconds: Int) {
        viewModelScope.launch {
            repository.applyGlobalDuration(target, durationSeconds)
        }
    }

    fun saveGlobalDuration(target: WallpaperTarget, durationSeconds: Int) {
        viewModelScope.launch {
            repository.saveGlobalDuration(target, durationSeconds)
        }
    }

    fun setDurationMode(target: WallpaperTarget, mode: DurationMode) {
        viewModelScope.launch {
            repository.setDurationMode(target, mode)
        }
    }

    fun setPlaybackOrder(target: WallpaperTarget, order: PlaybackOrder) {
        viewModelScope.launch {
            repository.setPlaybackOrder(target, order)
        }
    }

    fun setAutoChangeOnUnlock(autoChange: Boolean) {
        viewModelScope.launch {
            repository.setAutoChangeOnUnlock(autoChange)
        }
    }

    fun reorderItems(target: WallpaperTarget, reorderedList: List<WallpaperItem>) {
        viewModelScope.launch {
            repository.reorderItems(target, reorderedList)
        }
    }

    fun removeItem(itemId: String, target: WallpaperTarget) {
        viewModelScope.launch {
            repository.removeItem(itemId, target)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
        }
    }

    fun setHomeDoubleTapEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setHomeDoubleTapEnabled(enabled)
        }
    }

    fun executeRollSetup(target: WallpaperTarget, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val success = repository.executeRollSetup(target)
            if (!success) {
                _bannerMessage.value = "Couldn't set the wallpaper. The photos in this roll may have been deleted or moved."
            }
            onResult(success)
        }
    }
}
