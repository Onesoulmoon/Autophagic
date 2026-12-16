package com.necrosed.autophagic.ui

import android.app.Application
import android.content.IntentSender
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.necrosed.autophagic.data.db.AutophagicDatabase
import com.necrosed.autophagic.data.model.*
import com.necrosed.autophagic.data.repository.BiomassRepository
import com.necrosed.autophagic.worker.MetabolicCycleWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db by lazy { AutophagicDatabase.getInstance(application) }
    private val repo by lazy { BiomassRepository(db, application) }

    private val safe = kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
        com.necrosed.autophagic.CrashReporter.logNonFatal(getApplication(), "MainViewModel", e)
        _status.value = AutoStatus.Failure("ERROR: ${e::class.java.simpleName}: ${e.message}")
        _scanProgress.value = null
    }

    // ─── LOADING ────────────────────────────────────────────────
    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // ─── BIOMASS ────────────────────────────────────────────────
    val biomass: StateFlow<DigitalBiomass?> = repo.observeBiomass()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // ─── DUPLICATE GROUPS ────────────────────────────────────────
    val duplicateGroups: StateFlow<List<DuplicateGroup>> = repo.observeDuplicateGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ─── PROJECT CLUSTERS ────────────────────────────────────────
    val pendingClusters: StateFlow<List<ProjectCluster>> = repo.observePendingClusters()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ─── LEDGER ─────────────────────────────────────────────────
    val recentLedger: StateFlow<List<LedgerEntry>> = repo.observeRecentLedger()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ─── SCAN PROGRESS ──────────────────────────────────────────
    private val _scanProgress = MutableStateFlow<ScanProgress?>(null)
    val scanProgress: StateFlow<ScanProgress?> = _scanProgress.asStateFlow()

    // ─── SELECTED CLASS ─────────────────────────────────────────
    private val _selectedClass = MutableStateFlow<MassClass?>(null)
    val selectedClass: StateFlow<MassClass?> = _selectedClass.asStateFlow()

    private val _classFiles = MutableStateFlow<List<BiomassFile>>(emptyList())
    val classFiles: StateFlow<List<BiomassFile>> = _classFiles.asStateFlow()

    // ─── SELECTED DUPLICATE GROUP ────────────────────────────────
    private val _selectedGroup = MutableStateFlow<DuplicateGroup?>(null)
    val selectedGroup: StateFlow<DuplicateGroup?> = _selectedGroup.asStateFlow()

    // ─── STAGED BATCH ───────────────────────────────────────────
    private val _stagedBatch = MutableStateFlow<RecycleBatch?>(null)
    val stagedBatch: StateFlow<RecycleBatch?> = _stagedBatch.asStateFlow()

    // ─── METABOLIC STATE ────────────────────────────────────────
    private val _metabolicState = MutableStateFlow<MetabolicState?>(null)
    val metabolicState: StateFlow<MetabolicState?> = _metabolicState.asStateFlow()

    // ─── OPERATION STATUS ────────────────────────────────────────
    private val _status = MutableStateFlow<AutoStatus>(AutoStatus.Idle)
    val status: StateFlow<AutoStatus> = _status.asStateFlow()

    // ─── INIT ───────────────────────────────────────────────────
    init {
        viewModelScope.launch(safe) {
            kotlinx.coroutines.delay(400)
            _isLoading.value = false
            refreshMetabolicState()
        }
        MetabolicCycleWorker.schedule(getApplication())
        viewModelScope.launch(Dispatchers.IO + safe) {
            // A review queue built in an earlier session is still in the database.
            repo.getStagedBatch().takeIf { it.count > 0 }?.let { _stagedBatch.value = it }
        }
        viewModelScope.launch(safe) {
            biomass.collect { if (it != null) refreshMetabolicState() }
        }
    }

    // ─── METABOLIC STATE ─────────────────────────────────────────
    private fun refreshMetabolicState() {
        viewModelScope.launch(Dispatchers.IO + safe) {
            val b       = repo.getCurrentBiomass()
            val cycle   = repo.getLatestCycle()
            val reclaimed = repo.getTotalReclaimed()
            val isImbalanced = b != null &&
                b.reclaimableBytes > b.totalBytes * 0.10f

            _metabolicState.value = MetabolicState(
                lastCycleAt       = cycle?.completedAt,
                nextCycleAt       = cycle?.completedAt?.let { it + 86_400_000L },
                biomass           = b,
                pendingClusters   = pendingClusters.value.size,
                totalReclaimed    = reclaimed,
                totalItemsReclaimed = 0,
                isImbalanced      = isImbalanced
            )
        }
    }

    // ─── SCAN ───────────────────────────────────────────────────
    private var scanJob: kotlinx.coroutines.Job? = null

    fun runMetabolicCycle() {
        if (scanJob?.isActive == true) return
        _status.value = AutoStatus.Working("ANALYSING...")
        scanJob = viewModelScope.launch(Dispatchers.IO + safe) {
            repo.abortStaleCycles()
            if (repo.hasRunningCycle()) {
                _status.value = AutoStatus.Failure("ANOTHER ANALYSIS IS ALREADY RUNNING")
                return@launch
            }
            val cycleId = repo.startCycle()
            try {
                val before = repo.totalSizeNow()
                val biomass = repo.runFullScan(cycleId) { progress ->
                    _scanProgress.value = progress
                    _status.value = AutoStatus.Working(progress.message)
                }
                repo.completeCycle(cycleId, biomass)
                repo.recordLedgerEntry(
                    cycleId, biomass.totalBytes - before,
                    biomass.redundantBytes + biomass.wasteBytes, 0L, 0
                )
                _scanProgress.value = null
                _status.value = AutoStatus.Done("DONE — ${formatBytes(biomass.reclaimableBytes)} OF DUPLICATES / TEMP FOUND")
                refreshMetabolicState()
            } catch (e: CancellationException) {
                withContext(NonCancellable) { repo.abortCycle(cycleId) }
                _scanProgress.value = null
                _status.value = AutoStatus.Idle
                throw e
            } catch (e: Exception) {
                repo.abortCycle(cycleId)
                _status.value = AutoStatus.Failure("ANALYSIS FAILED: ${e.message}")
                _scanProgress.value = null
            }
        }
    }

    fun cancelMetabolicCycle() { scanJob?.cancel() }

    // ─── CLASS BROWSING ──────────────────────────────────────────
    fun openClass(massClass: MassClass) {
        _selectedClass.value = massClass
        viewModelScope.launch(Dispatchers.IO + safe) {
            _classFiles.value = repo.getFilesForClass(massClass.name)
        }
    }

    fun clearSelectedClass() {
        _selectedClass.value = null
        _classFiles.value = emptyList()
    }

    // ─── DUPLICATE GROUP ────────────────────────────────────────
    fun openGroup(groupId: Long) {
        viewModelScope.launch(Dispatchers.IO + safe) {
            _selectedGroup.value = repo.getDuplicateGroupWithMembers(groupId)
        }
    }

    fun clearSelectedGroup() { _selectedGroup.value = null }

    fun stageGroup(groupId: Long) {
        viewModelScope.launch(Dispatchers.IO + safe) {
            repo.stageGroupForRecycle(groupId)
            _selectedGroup.value = repo.getDuplicateGroupWithMembers(groupId)
            refreshStagedBatch()
        }
    }

    fun clearGroupStaging(groupId: Long) {
        viewModelScope.launch(Dispatchers.IO + safe) {
            repo.clearGroupStaging(groupId)
            _selectedGroup.value = repo.getDuplicateGroupWithMembers(groupId)
            refreshStagedBatch()
        }
    }

    fun stageFile(id: Long) {
        viewModelScope.launch(Dispatchers.IO + safe) {
            repo.stageForRecycle(id)
            refreshStagedBatch()
        }
    }

    fun unstageFile(id: Long) {
        viewModelScope.launch(Dispatchers.IO + safe) {
            repo.unstageForRecycle(id)
            refreshStagedBatch()
        }
    }

    private suspend fun refreshStagedBatch() {
        _stagedBatch.value = repo.getStagedBatch().takeIf { it.count > 0 }
    }

    // ─── METABOLIZE (RECYCLE) ───────────────────────────────────
    // Android 11+: the system shows its own confirmation. We emit the request, the Activity
    // launches it, and the result comes back through onTrashResult(). Nothing is removed from
    // our database (or reported as reclaimed) until the system confirms.
    private val _trashRequests = MutableSharedFlow<IntentSender>(extraBufferCapacity = 1)
    val trashRequests: SharedFlow<IntentSender> = _trashRequests.asSharedFlow()
    private var pendingBatch: RecycleBatch? = null

    fun executeMetabolize() {
        _status.value = AutoStatus.Working("PREPARING REVIEW...")
        viewModelScope.launch(Dispatchers.IO + safe) {
            // Re-derived here so a stale queue can never delete the last copy of a duplicate.
            val batch = repo.getStagedBatch().takeIf { it.count > 0 }
            if (batch == null) {
                _stagedBatch.value = null
                _status.value = AutoStatus.Idle
                return@launch
            }
            _stagedBatch.value = batch
            val sender = try { repo.buildTrashRequest(batch) } catch (e: Exception) { null }
            if (sender != null) {
                pendingBatch = batch
                _status.value = AutoStatus.Working("WAITING FOR CONFIRMATION...")
                _trashRequests.emit(sender)
            } else {
                val ids = repo.deleteDirect(batch)
                finishRemoval(batch.items.filter { it.id in ids }, permanent = true,
                    requested = batch.count)
            }
        }
    }

    fun onTrashResult(approved: Boolean) {
        val batch = pendingBatch ?: return
        pendingBatch = null
        if (!approved) {
            _status.value = AutoStatus.Idle   // user declined: nothing happened, queue kept
            return
        }
        viewModelScope.launch(Dispatchers.IO + safe) {
            finishRemoval(batch.items, permanent = false, requested = batch.count)
        }
    }

    private suspend fun finishRemoval(done: List<BiomassFile>, permanent: Boolean, requested: Int) {
        val (count, bytes) = repo.finalizeRemoved(done)
        val cycleId = repo.getLatestCycle()?.id ?: 0L
        if (count > 0) repo.recordLedgerEntry(cycleId, 0L, 0L, bytes, count)
        _stagedBatch.value = repo.getStagedBatch().takeIf { it.count > 0 }
        _status.value = when {
            count == 0 -> AutoStatus.Failure("NOTHING WAS REMOVED")
            count < requested -> AutoStatus.Done("$count OF $requested ITEMS REMOVED — ${formatBytes(bytes)}")
            permanent -> AutoStatus.Done("$count ITEMS DELETED — ${formatBytes(bytes)} FREED")
            else -> AutoStatus.Done("$count ITEMS MOVED TO TRASH — ${formatBytes(bytes)}. Space is freed when Android empties the trash (up to 30 days).")
        }
        refreshMetabolicState()
        _selectedClass.value?.let { openClass(it) }
    }

    // ─── PROJECT CLUSTERS ────────────────────────────────────────
    fun dismissCluster(id: Long) {
        viewModelScope.launch(Dispatchers.IO + safe) {
            repo.updateClusterAction(id, com.necrosed.autophagic.data.db.entity.ClusterAction.DISMISSED)
        }
    }

    fun markClusterInterred(id: Long) {
        viewModelScope.launch(Dispatchers.IO + safe) {
            repo.updateClusterAction(id, com.necrosed.autophagic.data.db.entity.ClusterAction.INTERRED)
        }
    }

    fun clearStatus() { _status.value = AutoStatus.Idle }

    private fun formatBytes(bytes: Long): String = when {
        bytes < 1_048_576L     -> "${bytes / 1024} KB"
        bytes < 1_073_741_824L -> "${bytes / 1_048_576} MB"
        else                   -> "${"%.1f".format(bytes / 1_073_741_824.0)} GB"
    }
}

sealed class AutoStatus {
    object Idle                             : AutoStatus()
    data class Working(val message: String) : AutoStatus()
    data class Done(val message: String)    : AutoStatus()
    data class Failure(val message: String) : AutoStatus()
}
