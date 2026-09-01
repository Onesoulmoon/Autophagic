package com.necrosed.autophagic.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.necrosed.autophagic.data.db.AutophagicDatabase
import com.necrosed.autophagic.data.model.*
import com.necrosed.autophagic.data.repository.BiomassRepository
import com.necrosed.autophagic.worker.MetabolicCycleWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db by lazy { AutophagicDatabase.getInstance(application) }
    private val repo by lazy { BiomassRepository(db.biomassDao(), application) }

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
        viewModelScope.launch {
            kotlinx.coroutines.delay(400)
            _isLoading.value = false
            refreshMetabolicState()
        }
        MetabolicCycleWorker.schedule(getApplication())
        viewModelScope.launch {
            biomass.collect { if (it != null) refreshMetabolicState() }
        }
    }

    // ─── METABOLIC STATE ─────────────────────────────────────────
    private fun refreshMetabolicState() {
        viewModelScope.launch(Dispatchers.IO) {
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
    fun runMetabolicCycle() {
        _status.value = AutoStatus.Working("METABOLIC CYCLE INITIATING...")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val cycleId = repo.startCycle()
                val biomass = repo.runFullScan(cycleId) { progress ->
                    _scanProgress.value = progress
                    _status.value = AutoStatus.Working(progress.message)
                }
                repo.completeCycle(cycleId, biomass)
                repo.recordLedgerEntry(cycleId, biomass.totalBytes,
                    biomass.redundantBytes + biomass.wasteBytes, 0L, 0)
                _scanProgress.value = null
                _status.value = AutoStatus.Done("CYCLE COMPLETE — ${formatBytes(biomass.reclaimableBytes)} RECLAIMABLE")
                refreshMetabolicState()
            } catch (e: Exception) {
                _status.value = AutoStatus.Failure("CYCLE FAILED: ${e.message}")
                _scanProgress.value = null
            }
        }
    }

    // ─── CLASS BROWSING ──────────────────────────────────────────
    fun openClass(massClass: MassClass) {
        _selectedClass.value = massClass
        viewModelScope.launch(Dispatchers.IO) {
            _classFiles.value = repo.getFilesForClass(massClass.name)
        }
    }

    fun clearSelectedClass() {
        _selectedClass.value = null
        _classFiles.value = emptyList()
    }

    // ─── DUPLICATE GROUP ────────────────────────────────────────
    fun openGroup(groupId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            _selectedGroup.value = repo.getDuplicateGroupWithMembers(groupId)
        }
    }

    fun clearSelectedGroup() { _selectedGroup.value = null }

    fun stageGroup(groupId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.stageGroupForRecycle(groupId)
            _selectedGroup.value = repo.getDuplicateGroupWithMembers(groupId)
            refreshStagedBatch()
        }
    }

    fun clearGroupStaging(groupId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.clearGroupStaging(groupId)
            _selectedGroup.value = repo.getDuplicateGroupWithMembers(groupId)
            refreshStagedBatch()
        }
    }

    fun stageFile(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.stageForRecycle(id)
            refreshStagedBatch()
        }
    }

    fun unstageFile(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.unstageForRecycle(id)
            refreshStagedBatch()
        }
    }

    private suspend fun refreshStagedBatch() {
        _stagedBatch.value = repo.getStagedBatch().takeIf { it.count > 0 }
    }

    // ─── METABOLIZE (RECYCLE) ───────────────────────────────────
    fun executeMetabolize() {
        val batch = _stagedBatch.value ?: return
        _status.value = AutoStatus.Working("METABOLIZING ${batch.count} ITEMS...")
        viewModelScope.launch(Dispatchers.IO) {
            val recycled = repo.executeRecycle(batch)
            val bytes    = batch.items.take(recycled).sumOf { it.sizeBytes }
            val cycleId  = repo.getLatestCycle()?.id ?: 0L
            repo.recordLedgerEntry(cycleId, 0L, 0L, bytes, recycled)
            _stagedBatch.value = null
            _status.value = AutoStatus.Done("$recycled ITEMS METABOLIZED — ${formatBytes(bytes)} RECLAIMED")
            refreshMetabolicState()
            // Refresh class files if browsing
            _selectedClass.value?.let { openClass(it) }
        }
    }

    // ─── PROJECT CLUSTERS ────────────────────────────────────────
    fun dismissCluster(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.updateClusterAction(id, com.necrosed.autophagic.data.db.entity.ClusterAction.DISMISSED)
        }
    }

    fun markClusterInterred(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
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
