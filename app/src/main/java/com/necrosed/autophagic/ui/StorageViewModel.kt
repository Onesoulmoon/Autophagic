package com.necrosed.autophagic.ui

import android.app.Application
import android.content.IntentSender
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.necrosed.autophagic.data.db.AutophagicDatabase
import com.necrosed.autophagic.data.db.dao.CategoryStat
import com.necrosed.autophagic.data.db.dao.ExtStat
import com.necrosed.autophagic.data.db.entity.FsNodeEntity
import com.necrosed.autophagic.data.db.entity.ScanAccess
import com.necrosed.autophagic.data.db.entity.ScanIssueEntity
import com.necrosed.autophagic.data.db.entity.ScanSessionEntity
import com.necrosed.autophagic.data.repository.*
import com.necrosed.autophagic.scanner.AppStorage
import com.necrosed.autophagic.scanner.AppStorageScanner
import com.necrosed.autophagic.scanner.FsProgress
import com.necrosed.autophagic.scanner.ScanMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

enum class ColorMode(val label: String) { TYPE("TYPE"), DIRECTORY("DIR"), AGE("AGE"), SIZE("SIZE") }
enum class MapView { TREEMAP, LIST }

data class AnalysisState(
    val categories: List<CategoryStat> = emptyList(),
    val extensions: List<ExtStat> = emptyList(),
    val largestDirs: List<FsNodeEntity> = emptyList(),
    val findings: List<Finding> = emptyList(),
    val issues: List<ScanIssueEntity> = emptyList(),
    val emptyDirs: Int = 0
)

class StorageViewModel(application: Application) : AndroidViewModel(application) {

    private val db by lazy { AutophagicDatabase.getInstance(application) }
    private val repo by lazy { StorageRepository(db, application) }

    // Opening the encrypted database (Keystore + SQLCipher) must never happen on the main thread,
    // and a failure in any background job must not take the whole app down.
    private val scanner = com.necrosed.autophagic.scanner.FsScanner(application)
    private val safe = kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
        com.necrosed.autophagic.CrashReporter.logNonFatal(getApplication(), "StorageViewModel", e)
        _message.value = "ERROR: ${e::class.java.simpleName}: ${e.message}"
        _scanning.value = false
        _progress.value = null
    }

    // ─── ACCESS ─────────────────────────────────────────────────
    private val _fullAccess = MutableStateFlow(false)
    val fullAccess: StateFlow<Boolean> = _fullAccess.asStateFlow()
    private val _volume = MutableStateFlow(0L to 0L)   // total to free
    val volume: StateFlow<Pair<Long, Long>> = _volume.asStateFlow()
    fun refreshAccess() {
        _fullAccess.value = scanner.hasFullAccess()
        _volume.value = scanner.volumeStats()
    }
    fun topLevelFolders() = scanner.topLevelFolders().map { it.absolutePath }

    // ─── SESSIONS ───────────────────────────────────────────────
    // flow { } defers touching `repo` (and so the encrypted database) until collection starts on IO,
    // instead of opening it on the main thread while the ViewModel is being constructed.
    val sessions: StateFlow<List<ScanSessionEntity>> = flow { emitAll(repo.observeSessions()) }
        .flowOn(Dispatchers.IO)
        .map { l -> l.filter { it.status == "COMPLETE" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val latest: StateFlow<ScanSessionEntity?> = flow { emitAll(repo.observeLatest()) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // ─── SCAN ───────────────────────────────────────────────────
    private val _progress = MutableStateFlow<FsProgress?>(null)
    val progress: StateFlow<FsProgress?> = _progress.asStateFlow()
    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private var scanJob: Job? = null
    private var lastMode = ScanMode.QUICK
    private var lastCustom: List<String> = emptyList()

    fun startScan(mode: ScanMode, custom: List<String> = emptyList()) {
        if (scanJob?.isActive == true) return
        lastMode = mode; lastCustom = custom
        _scanning.value = true
        _message.value = null
        _progress.value = FsProgress(0, 0, 0, 0, "", 0f)
        scanJob = viewModelScope.launch(Dispatchers.IO + safe) {
            try {
                val session = repo.runScan(mode, custom) { _progress.value = it }
                _message.value = when {
                    session == null -> "A SCAN IS ALREADY RUNNING"
                    session.access == ScanAccess.MEDIA && mode != ScanMode.MEDIA ->
                        "DONE (MEDIA ONLY) — grant all-files access to scan the whole storage"
                    else -> "SCAN COMPLETE"
                }
            } catch (e: CancellationException) {
                _message.value = "SCAN CANCELLED"
                throw e
            } catch (e: Exception) {
                _message.value = "SCAN FAILED: ${e.message}"
            } finally {
                _scanning.value = false
                _progress.value = null
            }
        }
    }

    fun rescan() = startScan(lastMode, lastCustom)
    fun cancelScan() { scanJob?.cancel() }
    fun clearMessage() { _message.value = null }

    // ─── ACTIVE SCAN + MAP ──────────────────────────────────────
    private val _activeScan = MutableStateFlow<ScanSessionEntity?>(null)
    val activeScan: StateFlow<ScanSessionEntity?> = _activeScan.asStateFlow()

    private val _mapLevel = MutableStateFlow<MapLevel?>(null)
    val mapLevel: StateFlow<MapLevel?> = _mapLevel.asStateFlow()
    private val _crumbs = MutableStateFlow<List<FsNodeEntity>>(emptyList())
    val crumbs: StateFlow<List<FsNodeEntity>> = _crumbs.asStateFlow()
    private val _selected = MutableStateFlow<FsNodeEntity?>(null)
    val selected: StateFlow<FsNodeEntity?> = _selected.asStateFlow()
    private val _colorMode = MutableStateFlow(ColorMode.TYPE)
    val colorMode: StateFlow<ColorMode> = _colorMode.asStateFlow()
    private val _mapView = MutableStateFlow(MapView.TREEMAP)
    val mapView: StateFlow<MapView> = _mapView.asStateFlow()
    private val _highlight = MutableStateFlow("")
    val highlight: StateFlow<String> = _highlight.asStateFlow()

    /** Switch the map/analysis to an older snapshot. */
    fun viewSnapshot(s: ScanSessionEntity) { _activeScan.value = s; openDir(null, resetSelection = true); loadAnalysis(s) }

    fun setColorMode(m: ColorMode) { _colorMode.value = m }
    fun setMapView(v: MapView) { _mapView.value = v }
    fun setHighlight(q: String) { _highlight.value = q }

    private fun onNewLatest(s: ScanSessionEntity) {
        val current = _activeScan.value
        if (current == null || current.id != s.id) { _activeScan.value = s; openDir(null, resetSelection = true); loadAnalysis(s) }
    }

    /** null = root. */
    fun openDir(dirId: Long?, resetSelection: Boolean = false) {
        val scan = _activeScan.value ?: return
        viewModelScope.launch(Dispatchers.IO + safe) {
            val id = dirId ?: repo.rootOf(scan.id)?.nodeId ?: return@launch
            _mapLevel.value = repo.mapLevel(scan.id, id)
            _crumbs.value = repo.breadcrumbs(scan.id, id)
            if (resetSelection) _selected.value = null
            explorerReset(id)
        }
    }

    fun up() {
        val c = _crumbs.value
        if (c.size >= 2) openDir(c[c.size - 2].nodeId)
    }

    fun select(node: FsNodeEntity?) { _selected.value = node; _hash.value = null }

    // ─── EXPLORER LIST ──────────────────────────────────────────
    private val _explorer = MutableStateFlow<List<FsNodeEntity>>(emptyList())
    val explorer: StateFlow<List<FsNodeEntity>> = _explorer.asStateFlow()
    private val _explorerBySize = MutableStateFlow(true)
    val explorerBySize: StateFlow<Boolean> = _explorerBySize.asStateFlow()
    private var explorerParent = 0L
    private var explorerTotal = 0

    private var explorerLoading = false
    private var explorerGeneration = 0

    private fun explorerReset(parent: Long) {
        explorerParent = parent
        val gen = ++explorerGeneration            // invalidates any page load still in flight
        explorerLoading = true
        viewModelScope.launch(Dispatchers.IO + safe) {
            try {
                val scan = _activeScan.value ?: return@launch
                val total = repo.childCount(scan.id, parent)
                val page = repo.explorerPage(scan.id, parent, _explorerBySize.value, 0)
                if (gen == explorerGeneration) { explorerTotal = total; _explorer.value = page }
            } finally {
                if (gen == explorerGeneration) explorerLoading = false
            }
        }
    }

    /**
     * Pages are appended once each: the old version could fire twice for the same offset
     * (or append a page of the previous folder), which produced duplicate LazyColumn keys,
     * and Compose crashes on duplicate keys.
     */
    fun explorerMore() {
        val scan = _activeScan.value ?: return
        if (explorerLoading) return
        val have = _explorer.value.size
        if (have >= explorerTotal) return
        explorerLoading = true
        val gen = explorerGeneration
        viewModelScope.launch(Dispatchers.IO + safe) {
            try {
                val page = repo.explorerPage(scan.id, explorerParent, _explorerBySize.value, have)
                if (gen == explorerGeneration) {
                    val seen = _explorer.value.mapTo(HashSet()) { it.nodeId }
                    _explorer.value = _explorer.value + page.filter { seen.add(it.nodeId) }
                }
            } finally {
                if (gen == explorerGeneration) explorerLoading = false
            }
        }
    }

    fun toggleExplorerSort() { _explorerBySize.value = !_explorerBySize.value; explorerReset(explorerParent) }

    // ─── ANALYSIS ───────────────────────────────────────────────
    private val _analysis = MutableStateFlow(AnalysisState())
    val analysis: StateFlow<AnalysisState> = _analysis.asStateFlow()
    private val _filter = MutableStateFlow(FileFilter())
    val filter: StateFlow<FileFilter> = _filter.asStateFlow()
    private val _filtered = MutableStateFlow<List<FsNodeEntity>>(emptyList())
    val filtered: StateFlow<List<FsNodeEntity>> = _filtered.asStateFlow()
    private val _filteredTotals = MutableStateFlow<Pair<Long, Long>>(0L to 0L)
    val filteredTotals: StateFlow<Pair<Long, Long>> = _filteredTotals.asStateFlow()
    private var filterLimit = 100

    private fun loadAnalysis(scan: ScanSessionEntity) {
        viewModelScope.launch(Dispatchers.IO + safe) {
            _analysis.value = AnalysisState(
                categories = repo.categoryStats(scan.id),
                extensions = repo.extensionStats(scan.id),
                largestDirs = repo.largestDirs(scan.id, 100),
                findings = repo.findings(scan),
                issues = repo.issues(scan.id),
                emptyDirs = repo.emptyDirs(scan.id, 1).size
            )
            applyFilter(FileFilter())
        }
    }

    fun applyFilter(f: FileFilter, limit: Int = 100) {
        val scan = _activeScan.value ?: return
        _filter.value = f; filterLimit = limit
        viewModelScope.launch(Dispatchers.IO + safe) {
            _filtered.value = repo.files(scan.id, f, limit)
            repo.totals(scan.id, f).let { _filteredTotals.value = it.cnt to it.bytes }
        }
    }

    fun moreFiltered() = applyFilter(_filter.value, filterLimit + 200)

    // ─── REVIEW QUEUE (investigate first, act second) ───────────
    private val _queue = MutableStateFlow<List<FsNodeEntity>>(emptyList())
    val queue: StateFlow<List<FsNodeEntity>> = _queue.asStateFlow()
    private val _queueMessage = MutableStateFlow<String?>(null)
    val queueMessage: StateFlow<String?> = _queueMessage.asStateFlow()

    private val _trashRequests = MutableSharedFlow<IntentSender>(extraBufferCapacity = 1)
    val trashRequests: SharedFlow<IntentSender> = _trashRequests.asSharedFlow()
    private var pendingTrash: List<FsNodeEntity>? = null

    fun queueAdd(n: FsNodeEntity) {
        if (n.isDir) return   // files only; directories are never queued for deletion here
        if (_queue.value.none { it.path == n.path }) _queue.value = _queue.value + n
    }
    fun queueRemove(n: FsNodeEntity) { _queue.value = _queue.value.filterNot { it.path == n.path } }
    fun queueClear() { _queue.value = emptyList() }
    fun clearQueueMessage() { _queueMessage.value = null }

    /** Call only after the user confirmed in the review dialog. */
    fun queueExecute() {
        val scan = _activeScan.value ?: return
        val items = _queue.value
        if (items.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO + safe) {
            val sender = repo.buildTrashRequest(items)
            if (sender != null) {
                pendingTrash = items
                _trashRequests.emit(sender)
            } else {
                val removed = repo.deleteDirect(scan.id, items)
                afterRemoval(scan.id, items, removed, trashed = false)
            }
        }
    }

    fun onTrashResult(approved: Boolean) {
        val items = pendingTrash ?: return
        pendingTrash = null
        val scan = _activeScan.value ?: return
        if (!approved) return
        viewModelScope.launch(Dispatchers.IO + safe) { afterRemoval(scan.id, items, items, trashed = true) }
    }

    private suspend fun afterRemoval(scanId: Long, requested: List<FsNodeEntity>, removed: List<FsNodeEntity>, trashed: Boolean) {
        repo.forgetRemoved(scanId, removed)
        val failed = requested.filter { r -> removed.none { it.path == r.path } }
        _queue.value = failed
        val bytes = removed.sumOf { it.sizeBytes }
        _queueMessage.value = when {
            removed.isEmpty() -> "NOTHING WAS REMOVED (${failed.size} FAILED — file in use, read-only, or no permission)"
            failed.isNotEmpty() -> "${removed.size} REMOVED, ${failed.size} FAILED — ${fmtBytes(bytes)}"
            trashed -> "${removed.size} MOVED TO TRASH — ${fmtBytes(bytes)} (space returns when Android empties the trash)"
            else -> "${removed.size} DELETED — ${fmtBytes(bytes)} FREED"
        }
        _activeScan.value = repo.session(scanId)
        _mapLevel.value?.dir?.let { openDir(it.nodeId) }
        loadAnalysis(repo.session(scanId) ?: return)
    }

    // ─── PROPERTIES ─────────────────────────────────────────────
    private val _hash = MutableStateFlow<HashResult?>(null)
    val hash: StateFlow<HashResult?> = _hash.asStateFlow()
    private val _hashing = MutableStateFlow(false)
    val hashing: StateFlow<Boolean> = _hashing.asStateFlow()

    fun computeHash(n: FsNodeEntity) {
        if (n.isDir) return
        _hashing.value = true
        viewModelScope.launch(Dispatchers.IO + safe) {
            _hash.value = repo.hash(n)
            _hashing.value = false
        }
    }

    // ─── HISTORY / COMPARISON ───────────────────────────────────
    private val _comparison = MutableStateFlow<Comparison?>(null)
    val comparison: StateFlow<Comparison?> = _comparison.asStateFlow()
    private val _comparing = MutableStateFlow(false)
    val comparing: StateFlow<Boolean> = _comparing.asStateFlow()

    fun compare(olderId: Long, newerId: Long) {
        _comparing.value = true
        viewModelScope.launch(Dispatchers.IO + safe) {
            _comparison.value = repo.compare(olderId, newerId)
            _comparing.value = false
        }
    }

    fun clearComparison() { _comparison.value = null }
    fun setPinned(id: Long, pinned: Boolean) { viewModelScope.launch(Dispatchers.IO + safe) { repo.setPinned(id, pinned) } }
    fun deleteSnapshot(id: Long) {
        viewModelScope.launch(Dispatchers.IO + safe) {
            repo.deleteSession(id)
            if (_activeScan.value?.id == id) { _activeScan.value = repo.latest(); _activeScan.value?.let { loadAnalysis(it); openDir(null, true) } }
        }
    }

    // ─── EXPORT ─────────────────────────────────────────────────
    fun export(format: String, onReady: (String) -> Unit) {
        val scan = _activeScan.value ?: return
        viewModelScope.launch(Dispatchers.IO + safe) {
            val text = repo.report(scan, format)
            kotlinx.coroutines.withContext(Dispatchers.Main) { onReady(text) }
        }
    }

    // ─── APPS (per-app storage from Android itself) ─────────────
    data class AppsState(val hasAccess: Boolean = false, val loading: Boolean = false, val apps: List<AppStorage> = emptyList())
    private val appScanner = AppStorageScanner(application)
    private val _apps = MutableStateFlow(AppsState())
    val apps: StateFlow<AppsState> = _apps.asStateFlow()

    fun refreshApps() {
        val access = appScanner.hasUsageAccess()
        if (!access) { _apps.value = AppsState(hasAccess = false); return }
        _apps.value = _apps.value.copy(hasAccess = true, loading = true)
        viewModelScope.launch(Dispatchers.IO + safe) {
            _apps.value = AppsState(hasAccess = true, loading = false, apps = appScanner.load())
        }
    }

    // ─── SINCE LAST SCAN (only for two scans of the same kind) ──
    private val _since = MutableStateFlow<Comparison?>(null)
    val since: StateFlow<Comparison?> = _since.asStateFlow()

    // Declared last so every property above is initialised before collection starts.
    init {
        refreshAccess()
        viewModelScope.launch(safe) { latest.filterNotNull().collect { onNewLatest(it) } }
        viewModelScope.launch(safe) {
            sessions.collect { list ->
                val n = list.getOrNull(0); val o = list.getOrNull(1)
                _since.value = if (n != null && o != null && n.mode == o.mode && n.access == o.access) repo.compare(o.id, n.id) else null
            }
        }
    }

    private fun fmtBytes(bytes: Long): String = when {
        bytes < 1_048_576L -> "${bytes / 1024} KB"
        bytes < 1_073_741_824L -> "${bytes / 1_048_576} MB"
        else -> "${"%.1f".format(bytes / 1_073_741_824.0)} GB"
    }
}
