package org.gmautostop.hitchlogmp.ui.sharing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.gmautostop.hitchlogmp.data.RecentSharedChronicles
import org.gmautostop.hitchlogmp.domain.logic.InviteCode
import org.gmautostop.hitchlogmp.domain.repository.ChronicleViewer
import org.gmautostop.hitchlogmp.domain.repository.ChronicleShareMode
import org.gmautostop.hitchlogmp.domain.repository.ChronicleShareSettings
import org.gmautostop.hitchlogmp.domain.repository.ChronicleSharingRepository
import org.gmautostop.hitchlogmp.domain.repository.SharedChronicle
import org.gmautostop.hitchlogmp.domain.repository.SharedChronicleSummary

internal data class ShareSettingsState(
    val settings: ChronicleShareSettings? = null,
    val candidate: ChronicleViewer? = null,
    val lookupFailed: Boolean = false,
    val code: String = "",
    val busy: Boolean = true,
    val failed: Boolean = false,
)

internal class ShareSettingsViewModel(
    private val repository: ChronicleSharingRepository,
    private val logId: String,
) : ViewModel() {
    val state: StateFlow<ShareSettingsState>
        field = MutableStateFlow(ShareSettingsState())

    init {
        load()
    }

    fun load() = change(allowWhileBusy = true) { repository.settings(logId) }

    fun changeMode(mode: ChronicleShareMode) = change { repository.setMode(logId, mode) }

    fun changeCode(code: String) {
        if (!state.value.busy && code.length <= 16) {
            state.update { it.copy(code = code, candidate = null, failed = false, lookupFailed = false) }
        }
    }

    fun findViewer() {
        val current = state.value
        if (current.busy || current.settings?.canShare != true) return
        val code = InviteCode.normalize(current.code) ?: return
        state.update { it.copy(busy = true, failed = false, lookupFailed = false) }
        viewModelScope.launch {
            try {
                val viewer = repository.findViewer(logId, code)
                state.update { it.copy(candidate = viewer, busy = false) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                state.update { it.copy(busy = false, lookupFailed = true) }
            }
        }
    }

    fun dismissCandidate() = state.update { it.copy(candidate = null) }

    fun addViewer(canEdit: Boolean) {
        val current = state.value
        val candidate = current.candidate ?: return
        val code = InviteCode.normalize(current.code) ?: return
        if (canEdit && current.settings?.isRace != false) return
        change(clearCode = true) { repository.addViewer(logId, code, candidate.uid, canEdit) }
    }

    fun removeViewer(uid: String) = change { repository.removeViewer(logId, uid) }

    fun linkUrl(token: String) = repository.linkUrl(token)

    private fun change(
        allowWhileBusy: Boolean = false,
        clearCode: Boolean = false,
        request: suspend () -> ChronicleShareSettings,
    ) {
        if (state.value.busy && !allowWhileBusy) return
        state.update { it.copy(busy = true, failed = false, candidate = null, lookupFailed = false) }
        viewModelScope.launch {
            try {
                val settings = request()
                state.update { it.copy(settings = settings, code = if (clearCode) "" else it.code, busy = false) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                state.update { it.copy(busy = false, failed = true) }
            }
        }
    }
}

internal data class SharedChronicleItem(val summary: SharedChronicleSummary, val token: String? = null) {
    val canEdit: Boolean get() = token == null && !summary.isRace && summary.canEdit
}

internal data class SharedListState(
    val entries: List<SharedChronicleItem> = emptyList(),
    val nextCursor: String? = null,
    val busy: Boolean = false,
    val failed: Boolean = false,
)

internal class SharedChronicleListViewModel(
    private val repository: ChronicleSharingRepository,
    private val recentLinks: RecentSharedChronicles,
    private val uid: String,
) : ViewModel() {
    val state: StateFlow<SharedListState>
        field = MutableStateFlow(SharedListState())

    fun load() = query(reset = true)
    fun loadMore() = query(reset = false)

    private fun query(reset: Boolean) {
        if (state.value.busy) return
        val after = if (reset) null else state.value.nextCursor ?: return
        state.update { it.copy(busy = true, failed = false) }
        viewModelScope.launch {
            try {
                val page = repository.list(after)
                val named = page.items.map(::SharedChronicleItem)
                val links = if (reset) recentLinks.load(uid).mapNotNull { token ->
                    try {
                        SharedChronicleItem(repository.readLinkSummary(token), token)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                } else emptyList()
                state.update {
                    it.copy(
                        entries = if (reset) named + links else it.entries + named,
                        nextCursor = page.nextCursor, busy = false,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                state.update {
                    if (reset) SharedListState(failed = true) else it.copy(busy = false, failed = true)
                }
            }
        }
    }
}

internal data class SharedChronicleReadState(
    val chronicle: SharedChronicle? = null,
    val busy: Boolean = true,
)

internal class SharedChronicleViewModel(
    repository: ChronicleSharingRepository,
    logId: String,
    token: String,
) : ViewModel() {
    val state: StateFlow<SharedChronicleReadState>
        field = MutableStateFlow(SharedChronicleReadState())

    init {
        viewModelScope.launch {
            try {
                val chronicle = if (token.isEmpty()) repository.readForViewer(logId) else repository.readByLink(token)
                state.value = SharedChronicleReadState(chronicle, busy = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                state.value = SharedChronicleReadState(busy = false)
            }
        }
    }
}
