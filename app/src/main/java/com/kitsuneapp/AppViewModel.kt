package com.kitsuneapp

import android.app.Application
import android.net.Uri
import androidx.annotation.MainThread
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kitsuneapp.backup.BackupCoordinator
import com.kitsuneapp.backup.FolderOption
import com.kitsuneapp.backup.GitHubConnectionInvalid
import com.kitsuneapp.backup.GitHubFailure
import com.kitsuneapp.backup.GitHubPreview
import com.kitsuneapp.backup.GitHubPreviewChanged
import com.kitsuneapp.backup.WifiUnavailable
import com.kitsuneapp.data.NoteAuthor
import com.kitsuneapp.data.NotePreferences
import com.kitsuneapp.data.OwnershipException
import com.kitsuneapp.data.Records
import com.kitsuneapp.data.Repository
import com.kitsuneapp.data.StagedSnapshot
import com.kitsuneapp.data.updateNotePreferences
import java.io.Closeable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AppState(val records: Records? = null, val openingError: String? = null, val needsNewDatabase: Boolean = false)

internal data class NoteSettingsState(
    val preferences: NotePreferences,
    val authors: List<NoteAuthor>,
    val enabled: Boolean,
)

internal data class GitHubWifiChange(val binding: String, val requested: Boolean? = null, val error: String? = null)

internal sealed interface RestorePreview : Closeable {
    class Local(val snapshot: StagedSnapshot) : RestorePreview {
        override fun close() = snapshot.close()
    }

    class Cloud(val source: GitHubPreview) : RestorePreview {
        override fun close() = source.close()
    }
}

class AppViewModel internal constructor(
    application: Application,
    private val openDatabase: suspend (Boolean) -> Pair<Repository, BackupCoordinator>,
) : AndroidViewModel(application) {
    constructor(application: Application) : this(application, { startNew ->
        val app = application as KitsuneApplication
        app.repository(startNew) to app.backups()
    })

    private val mutable = MutableStateFlow(AppState())
    val state = mutable.asStateFlow()
    private val working = MutableStateFlow(false)
    val busy = working.asStateFlow()
    val isBusy get() = working.value
    private val message = MutableStateFlow<String?>(null)
    val error = message.asStateFlow()
    private val notePreferenceEdits = MutableStateFlow<List<(NotePreferences) -> NotePreferences>>(emptyList())
    internal val noteSettings = combine(state, busy, notePreferenceEdits) { _, _, _ -> noteSettingsSnapshot() }
    private val pendingRestore = MutableStateFlow<RestorePreview?>(null)
    internal val restorePreview = pendingRestore.asStateFlow()
    private val localRestoreResult = MutableStateFlow(false)
    internal val localRestoreSucceeded = localRestoreResult.asStateFlow()
    private val wifiChange = MutableStateFlow<GitHubWifiChange?>(null)
    internal val githubWifiChange = wifiChange.asStateFlow()
    private var observe: Job? = null
    private lateinit var repository: Repository
    lateinit var backupServices: BackupCoordinator
        private set

    init { open(false) }

    fun open(startNew: Boolean) {
        observe?.cancel()
        mutable.value = AppState()
        observe = viewModelScope.launch {
            try {
                val (opened, backups) = openDatabase(startNew)
                repository = opened
                backupServices = backups
                repository.observe().collect { mutable.value = AppState(records = it) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                mutable.value = AppState(openingError = error.userMessage("无法打开本地数据库"),
                    needsNewDatabase = error is OwnershipException)
            }
        }
    }

    fun backup(onSuccess: () -> Unit = {}, work: suspend BackupCoordinator.() -> Unit) =
        save(onSuccess) { backupServices.work() }

    internal fun previewLocalRestore(uri: Uri) = backup {
        replaceRestorePreview(RestorePreview.Local(openFile(uri)))
    }

    internal fun previewFolderRestore(option: FolderOption, onSuccess: () -> Unit) = backup(onSuccess) {
        replaceRestorePreview(RestorePreview.Local(openFolder(option)))
    }

    internal fun previewCloudRestore(resolvePause: Boolean = false) = backup {
        replaceRestorePreview(RestorePreview.Cloud(github.preview(resolvePause)))
    }

    internal fun setGitHubWifi(binding: String, selected: Boolean) {
        if (isBusy || wifiChange.value?.requested != null) return
        wifiChange.value = GitHubWifiChange(binding, requested = selected)
        viewModelScope.launch {
            val github = backupServices.github
            var saved = false
            try {
                github.setWifi(binding, selected)
                saved = true
                github.schedule()
                wifiChange.value = null
            } catch (cancelled: CancellationException) {
                wifiChange.value = null
                throw cancelled
            } catch (failure: Exception) {
                val detail = if (saved) "Wi-Fi 设置已保存，暂时无法安排自动备份"
                    else failure.userMessage("无法保存 Wi-Fi 设置，请重试")
                wifiChange.value = GitHubWifiChange(binding, error = detail)
            }
        }
    }

    internal fun restoreBackup(preview: RestorePreview, protection: Uri?) = useRestorePreview(preview) {
        when (preview) {
            is RestorePreview.Local -> {
                restore(preview.snapshot, protection)
                localRestoreResult.value = true
            }
            is RestorePreview.Cloud -> restoreCloud(preview.source, protection)
        }
    }

    internal fun confirmCloudBackup(preview: RestorePreview.Cloud) = useRestorePreview(preview) {
        github.confirm(preview.source)
    }

    internal fun discardRestorePreview(preview: RestorePreview? = pendingRestore.value) {
        if (!isBusy && pendingRestore.value === preview) replaceRestorePreview(null)
    }

    internal fun clearLocalRestoreResult() { localRestoreResult.value = false }

    private fun replaceRestorePreview(next: RestorePreview?) {
        val previous = pendingRestore.value
        pendingRestore.value = next
        if (next is RestorePreview.Local) clearLocalRestoreResult()
        previous?.close()
    }

    private fun useRestorePreview(preview: RestorePreview, work: suspend BackupCoordinator.() -> Unit) {
        if (pendingRestore.value !== preview) return
        backup {
            // The running job owns the snapshot until the restore and its cleanup finish.
            pendingRestore.value = null
            var retry = false
            try {
                work()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (currentCoroutineContext().isActive &&
                    failure !is GitHubPreviewChanged && failure !is GitHubConnectionInvalid &&
                    (failure as? GitHubFailure)?.requiresConnection != true) {
                    pendingRestore.value = preview
                    retry = true
                }
                throw failure
            } finally {
                if (!retry) withContext(NonCancellable + Dispatchers.IO) { preview.close() }
            }
        }
    }

    override fun onCleared() {
        replaceRestorePreview(null)
        super.onCleared()
    }

    fun clearError() { message.value = null }

    internal fun noteSettingsSnapshot(): NoteSettingsState {
        val records = state.value.records
        val edits = notePreferenceEdits.value
        return NoteSettingsState(
            preferences = edits.fold(records?.notePreferences ?: NotePreferences()) { preferences, edit ->
                edit(preferences)
            },
            authors = records?.noteAuthors.orEmpty(),
            enabled = records != null && (!isBusy || edits.isNotEmpty()),
        )
    }

    @MainThread
    internal fun saveNotePreference(edit: (NotePreferences) -> NotePreferences) {
        val edits = notePreferenceEdits.value
        if (state.value.records == null || (isBusy && edits.isEmpty())) return
        notePreferenceEdits.value = edits + edit
        if (edits.isNotEmpty()) return

        working.value = true
        clearError()
        viewModelScope.launch {
            try {
                while (true) {
                    val next = notePreferenceEdits.value.first()
                    try {
                        val saved = repository.updateNotePreferences(next)
                        // Keep the optimistic value visible until Room publishes the committed revision.
                        state.first { app ->
                            val observed = app.records?.state
                            observed == null || observed.datasetId != saved.datasetId ||
                                observed.generation != saved.generation || observed.revision >= saved.revision
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        message.value = failure.userMessage("无法保存记事设置，请重试")
                    }
                    val pending = notePreferenceEdits.value
                    if (pending.size == 1) break
                    notePreferenceEdits.value = pending.drop(1)
                }
            } finally {
                // Release the shared guard while the queue still identifies this as a settings write.
                working.value = false
                notePreferenceEdits.value = emptyList()
            }
        }
    }

    fun save(onSuccess: () -> Unit = {}, work: suspend Repository.() -> Unit) {
        if (working.value || !::repository.isInitialized) return
        working.value = true
        clearError()
        viewModelScope.launch {
            try {
                repository.work()
                working.value = false
                onSuccess()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message.value = error.userMessage("操作失败，请重试")
            } finally {
                working.value = false
            }
        }
    }
}

fun Exception.userMessage(fallback: String): String = when (this) {
    is IllegalArgumentException, is IllegalStateException, is GitHubFailure, is WifiUnavailable -> message
        ?.takeIf { it.any { char -> char in '一'..'龥' } }
        ?: fallback
    else -> fallback
}
