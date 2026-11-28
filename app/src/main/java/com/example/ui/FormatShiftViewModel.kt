package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.CapabilityDecision
import com.example.core.CapabilityPlanner
import com.example.core.CapabilityStatus
import com.example.core.ConversionHistoryItem
import com.example.core.ConversionItem
import com.example.core.ConversionOptions
import com.example.core.ConversionRegistry
import com.example.core.DeviceCapabilities
import com.example.core.EngineType
import com.example.core.FileCategory
import com.example.core.InterruptedJournalNotice
import com.example.core.MatrixAuditRow
import com.example.core.SocialMediaPreset
import com.example.core.TaskState
import com.example.core.ZipExportState
import com.example.mediaengine.ConversionRouter
import com.example.mediaengine.DeviceCodecProbe
import com.example.mediaengine.FormatDetector
import com.example.service.ConversionForegroundService
import com.example.storage.HistoryRepository
import com.example.storage.PreferencesRepository
import com.example.storage.SafStorageHelper
import com.example.storage.SampleFileGenerator
import com.example.storage.ZipExporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class FormatShiftViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = PreferencesRepository(application)
    private val historyRepo = HistoryRepository(application)

    val isDarkTheme: StateFlow<Boolean> = prefsRepo.isDarkTheme
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val history: StateFlow<List<ConversionHistoryItem>> = historyRepo.history
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _deviceCapabilities = MutableStateFlow(DeviceCodecProbe.probe(application, includeFfmpeg = false))
    val deviceCapabilities: StateFlow<DeviceCapabilities> = _deviceCapabilities.asStateFlow()

    private val _auditMatrix = MutableStateFlow(CapabilityPlanner.buildAuditMatrix(_deviceCapabilities.value))
    val auditMatrix: StateFlow<List<MatrixAuditRow>> = _auditMatrix.asStateFlow()

    private val _selectedCategory = MutableStateFlow<FileCategory?>(null)
    val selectedCategory: StateFlow<FileCategory?> = _selectedCategory.asStateFlow()

    private val _queue = MutableStateFlow<List<ConversionItem>>(emptyList())
    val queue: StateFlow<List<ConversionItem>> = _queue.asStateFlow()

    private val _interruptedNotice = MutableStateFlow<InterruptedJournalNotice?>(null)
    val interruptedNotice: StateFlow<InterruptedJournalNotice?> = _interruptedNotice.asStateFlow()

    private val _zipExportState = MutableStateFlow<ZipExportState>(ZipExportState.Idle)
    val zipExportState: StateFlow<ZipExportState> = _zipExportState.asStateFlow()

    private val _toastEvent = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvent: SharedFlow<String> = _toastEvent.asSharedFlow()

    private val _batchCompletedCelebration = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val batchCompletedCelebration: SharedFlow<Int> = _batchCompletedCelebration.asSharedFlow()

    private val _incomingShareNavigate = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val incomingShareNavigate: SharedFlow<Unit> = _incomingShareNavigate.asSharedFlow()

    private val heavySemaphore = Semaphore(CapabilityPlanner.DEFAULT_MAX_HEAVY_CONCURRENCY)
    private val lightSemaphore = Semaphore(2)

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private var zipExportJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val probed = DeviceCodecProbe.probe(getApplication())
            withContext(Dispatchers.Main.immediate) {
                _deviceCapabilities.value = probed
                _auditMatrix.value = CapabilityPlanner.buildAuditMatrix(probed)
            }
        }
        viewModelScope.launch {
            val recovered = historyRepo.recoverInterruptedTasks()
            if (recovered != null) {
                _interruptedNotice.value = recovered
            }
        }
        viewModelScope.launch {
            ConversionForegroundService.cancelRequests.collect { reason ->
                cancelAllActiveConversions(reason)
            }
        }
    }

    fun dismissInterruptedNotice() {
        _interruptedNotice.value = null
    }

    fun refreshDeviceCapabilities() {
        viewModelScope.launch(Dispatchers.IO) {
            val probed = DeviceCodecProbe.probe(getApplication())
            withContext(Dispatchers.Main.immediate) {
                _deviceCapabilities.value = probed
                _auditMatrix.value = CapabilityPlanner.buildAuditMatrix(probed)
            }
        }
    }

    fun toggleTheme() {
        val next = !isDarkTheme.value
        viewModelScope.launch { prefsRepo.setDarkTheme(next) }
    }

    fun selectCategory(category: FileCategory?) {
        _selectedCategory.value = category
    }

    fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val uris = linkedSetOf<Uri>()
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                intent.data?.let { uris.add(it) }
            }
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let {
                    uris.add(it)
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let {
                    uris.addAll(it)
                }
            }
        }
        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i).uri?.let { uris.add(it) }
            }
        }

        if (uris.isNotEmpty()) {
            _incomingShareNavigate.tryEmit(Unit)
            addUris(uris.toList())
            return
        }

        if (intent.action == Intent.ACTION_SEND) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            if (!sharedText.isNullOrEmpty()) {
                _incomingShareNavigate.tryEmit(Unit)
                ingestSharedText(sharedText)
            }
        }
    }

    private fun ingestSharedText(text: String) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                val dir = File(app.cacheDir, "shared").apply { mkdirs() }
                val ext = when {
                    text.startsWith("{") || text.startsWith("[") -> "json"
                    text.startsWith("<!doctype html", ignoreCase = true) ||
                        text.startsWith("<html", ignoreCase = true) -> "html"
                    text.contains("# ") || text.contains("**") -> "md"
                    else -> "txt"
                }
                val file = File(dir, "shared_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$ext")
                file.writeText(text, Charsets.UTF_8)
                Uri.fromFile(file)
            }
            addUris(listOf(uri))
        }
    }

    fun addUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val app = getApplication<Application>()

        viewModelScope.launch {
            val device = withContext(Dispatchers.IO) { DeviceCodecProbe.probe(app) }
            _deviceCapabilities.value = device
            _auditMatrix.value = CapabilityPlanner.buildAuditMatrix(device)

            val newItems = withContext(Dispatchers.IO) {
                uris.map { uri ->
                    SafStorageHelper.tryTakePersistableReadPermission(app.contentResolver, uri)
                    val info = SafStorageHelper.resolveUriInfo(app.contentResolver, uri)
                    val ext = info.name.substringAfterLast('.', "").lowercase()
                    var detectedCategory = FileCategory.DOCUMENT
                    var sourceFormat = ext
                    var targetFormat = ""
                    var availableTargets = emptyList<String>()
                    var detectError: String? = null
                    var decision: CapabilityDecision

                    try {
                        val det = FormatDetector.detectFromUri(
                            contentResolver = app.contentResolver,
                            uri = uri,
                            fileName = info.name,
                            mimeType = info.mimeType,
                            device = device,
                        )
                        detectedCategory = det.category
                        sourceFormat = det.sourceFormat
                        availableTargets = det.availableTargets
                        targetFormat = det.defaultTargetFormat.orEmpty()
                        if (targetFormat.isBlank() || availableTargets.isEmpty()) {
                            decision = CapabilityDecision(
                                engine = EngineType.UNSUPPORTED,
                                status = CapabilityStatus.DEVICE_UNAVAILABLE,
                                reason = "No supported on-device target encoders are available for .${sourceFormat.uppercase()} on this device."
                            )
                            detectError = decision.reason
                        } else {
                            decision = CapabilityPlanner.plan(
                                category = detectedCategory,
                                sourceFormat = sourceFormat,
                                targetFormat = targetFormat,
                                device = device,
                                fileSizeBytes = info.sizeBytes,
                            )
                        }
                    } catch (e: Exception) {
                        val msg = e.message ?: "Unsupported file type"
                        detectError = msg
                        decision = CapabilityDecision(
                            engine = EngineType.UNSUPPORTED,
                            status = CapabilityStatus.UNSUPPORTED,
                            reason = msg,
                        )
                    }

                    val initialState = if (detectError != null || !decision.isRunnable) {
                        TaskState.UNSUPPORTED
                    } else {
                        TaskState.QUEUED
                    }

                    ConversionItem(
                        id = UUID.randomUUID().toString(),
                        sourceUri = uri,
                        name = info.name,
                        originalSize = info.sizeBytes,
                        originalExtension = sourceFormat,
                        category = detectedCategory,
                        targetFormat = targetFormat,
                        availableTargets = availableTargets,
                        capabilityDecision = decision,
                        state = initialState,
                        progress = 0,
                        statusMessage = detectError ?: "Ready (${decision.status.label})",
                        errorMessage = detectError,
                    )
                }
            }

            _queue.update { it + newItems }

            // Extract rich metadata asynchronously per valid item and refresh low-RAM planning
            newItems.filter { it.errorMessage == null }.forEach { item ->
                launch {
                    val meta = SafStorageHelper.extractMetadata(
                        context = app,
                        uri = item.sourceUri,
                        category = item.category,
                        sourceFormat = item.originalExtension,
                    )
                    _queue.update { list ->
                        list.map { q ->
                            if (q.id == item.id) {
                                val updatedDecision = CapabilityPlanner.plan(
                                    category = q.category,
                                    sourceFormat = q.originalExtension,
                                    targetFormat = q.targetFormat,
                                    device = _deviceCapabilities.value,
                                    options = q.options,
                                    fileSizeBytes = q.originalSize,
                                    sourceDimensions = meta.dimensions,
                                )
                                q.copy(
                                    dimensions = meta.dimensions,
                                    durationMs = meta.durationMs,
                                    lineCount = meta.lineCount,
                                    capabilityDecision = updatedDecision,
                                )
                            } else q
                        }
                    }
                }
            }
        }
    }

    fun addSampleFile(category: FileCategory) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            try {
                val uri = SampleFileGenerator.generateSample(app, category)
                addUris(listOf(uri))
            } catch (e: Exception) {
                _toastEvent.tryEmit("Failed to create sample file: ${e.message}")
            }
        }
    }

    fun updateTargetFormat(itemId: String, targetFormat: String) {
        val device = _deviceCapabilities.value
        _queue.update { list ->
            list.map { item ->
                if (item.id == itemId && targetFormat in item.availableTargets && !item.state.isActive) {
                    val newDecision = CapabilityPlanner.plan(
                        category = item.category,
                        sourceFormat = item.originalExtension,
                        targetFormat = targetFormat,
                        device = device,
                        options = item.options,
                        fileSizeBytes = item.originalSize,
                        sourceDimensions = item.dimensions,
                    )
                    item.copy(
                        targetFormat = targetFormat,
                        capabilityDecision = newDecision,
                        state = if (newDecision.isRunnable) TaskState.QUEUED else TaskState.UNSUPPORTED,
                        statusMessage = if (newDecision.isRunnable) "Ready (${newDecision.status.label})" else newDecision.reason,
                        errorMessage = if (newDecision.isRunnable) null else newDecision.reason,
                    )
                } else item
            }
        }
    }

    fun applyGlobalFormat(targetFormat: String) {
        val device = _deviceCapabilities.value
        _queue.update { list ->
            list.map { item ->
                if (targetFormat in item.availableTargets && !item.state.isActive) {
                    val newDecision = CapabilityPlanner.plan(
                        category = item.category,
                        sourceFormat = item.originalExtension,
                        targetFormat = targetFormat,
                        device = device,
                        options = item.options,
                        fileSizeBytes = item.originalSize,
                        sourceDimensions = item.dimensions,
                    )
                    item.copy(
                        targetFormat = targetFormat,
                        capabilityDecision = newDecision,
                        state = if (newDecision.isRunnable) TaskState.QUEUED else TaskState.UNSUPPORTED,
                        statusMessage = if (newDecision.isRunnable) "Ready (${newDecision.status.label})" else newDecision.reason,
                        errorMessage = if (newDecision.isRunnable) null else newDecision.reason,
                    )
                } else item
            }
        }
    }

    fun saveOptions(itemId: String, updated: ConversionOptions) {
        val device = _deviceCapabilities.value
        _queue.update { list ->
            list.map { item ->
                if (item.id != itemId) return@map item
                val isPreset = item.category == FileCategory.IMAGE &&
                    updated.image.socialPreset != SocialMediaPreset.CUSTOM
                val targetFormat = if (isPreset && "jpg" in item.availableTargets) "jpg" else item.targetFormat
                val newDecision = CapabilityPlanner.plan(
                    category = item.category,
                    sourceFormat = item.originalExtension,
                    targetFormat = targetFormat,
                    device = device,
                    options = updated,
                    fileSizeBytes = item.originalSize,
                    sourceDimensions = item.dimensions,
                )
                item.copy(
                    options = updated,
                    targetFormat = targetFormat,
                    capabilityDecision = newDecision,
                    state = if (item.state.isActive) item.state else if (newDecision.isRunnable) TaskState.QUEUED else TaskState.UNSUPPORTED,
                    statusMessage = if (item.state.isActive) item.statusMessage else if (newDecision.isRunnable) "Ready (${newDecision.status.label})" else newDecision.reason,
                    errorMessage = if (item.state.isActive) item.errorMessage else if (newDecision.isRunnable) null else newDecision.reason,
                )
            }
        }
    }

    fun convertSingle(itemId: String) {
        if (activeJobs[itemId]?.isActive == true) return
        val current = _queue.value.find { it.id == itemId } ?: return
        if (current.state.isActive || !current.capabilityDecision.isRunnable || current.availableTargets.isEmpty()) {
            return
        }
        val job = viewModelScope.launch {
            executeWithConcurrency(current)
        }
        activeJobs[itemId] = job
    }

    fun retryItem(itemId: String) {
        val current = _queue.value.find { it.id == itemId } ?: return
        if (current.state.isActive || !current.capabilityDecision.isRunnable) return
        _queue.update { list ->
            list.map { q ->
                if (q.id == itemId) {
                    q.copy(
                        state = TaskState.QUEUED,
                        progress = 0,
                        errorMessage = null,
                        statusMessage = "Queued for retry",
                    )
                } else q
            }
        }
        convertSingle(itemId)
    }

    fun cancelConversion(itemId: String, reason: String = "Conversion cancelled") {
        activeJobs[itemId]?.cancel()
        activeJobs.remove(itemId)
        _queue.update { list ->
            list.map { item ->
                if (item.id == itemId && (item.state.isActive || item.state == TaskState.QUEUED)) {
                    item.copy(
                        state = TaskState.CANCELLED,
                        progress = 0,
                        errorMessage = reason,
                        statusMessage = reason,
                    )
                } else item
            }
        }
        syncForegroundServiceState()
    }

    private fun cancelAllActiveConversions(reason: String) {
        val ids = activeJobs.keys.toList()
        ids.forEach { cancelConversion(it, reason) }
        ConversionForegroundService.stop(getApplication())
    }

    fun convertAll() {
        val pendingItems = _queue.value.filter {
            it.state != TaskState.COMPLETED &&
                !it.state.isActive &&
                activeJobs[it.id]?.isActive != true &&
                it.capabilityDecision.isRunnable &&
                it.availableTargets.isNotEmpty()
        }
        if (pendingItems.isEmpty()) return

        viewModelScope.launch {
            val jobs = pendingItems.map { item ->
                async {
                    val job = launch { executeWithConcurrency(item) }
                    activeJobs[item.id] = job
                    job.join()
                }
            }
            jobs.awaitAll()
            val completedInBatch = _queue.value.count { it.state == TaskState.COMPLETED }
            if (completedInBatch > 0) {
                _batchCompletedCelebration.tryEmit(completedInBatch)
            }
        }
    }

    private suspend fun executeWithConcurrency(itemSnapshot: ConversionItem) {
        val isHeavy = itemSnapshot.category in setOf(FileCategory.IMAGE, FileCategory.AUDIO, FileCategory.VIDEO)
        val sem = if (isHeavy) heavySemaphore else lightSemaphore
        sem.withPermit {
            runConversion(itemSnapshot.id)
        }
    }

    private suspend fun runConversion(itemId: String) {
        val item = _queue.value.find { it.id == itemId } ?: return
        val app = getApplication<Application>()
        val isHeavy = item.category in setOf(FileCategory.IMAGE, FileCategory.AUDIO, FileCategory.VIDEO)
        val startTimeMs = System.currentTimeMillis()

        val outDir = File(app.cacheDir, "converted").apply { mkdirs() }
        val baseName = item.name.substringBeforeLast('.', item.name).ifBlank { "converted" }
        val safeBase = baseName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val targetExt = item.targetFormat.lowercase()
        val outFile = File(outDir, "${safeBase}_${item.id.take(6)}_converted.$targetExt")

        var lastNotifiedPct = -10
        var lastNotifiedMs = 0L

        fun updateProgress(pct: Int, stageMsg: String) {
            val clamped = pct.coerceIn(0, 100)
            _queue.update { list ->
                list.map { q ->
                    if (q.id == itemId && q.state.isActive) {
                        q.copy(
                            state = TaskState.RUNNING,
                            progress = clamped,
                            statusMessage = stageMsg,
                        )
                    } else q
                }
            }
            if (isHeavy) {
                val now = System.currentTimeMillis()
                if (clamped == 100 || clamped - lastNotifiedPct >= 5 || now - lastNotifiedMs >= 350L) {
                    lastNotifiedPct = clamped
                    lastNotifiedMs = now
                    ConversionForegroundService.startOrUpdate(
                        context = app,
                        title = "Converting ${item.name}",
                        detail = stageMsg,
                        progress = clamped,
                    )
                }
            }
        }

        _queue.update { list ->
            list.map { q ->
                if (q.id == itemId) {
                    q.copy(
                        state = TaskState.PREPARING,
                        progress = 5,
                        errorMessage = null,
                        statusMessage = "Preparing ${item.capabilityDecision.engine.label}..."
                    )
                } else q
            }
        }

        historyRepo.recordTaskState(
            taskId = item.id,
            sourceUriString = item.sourceUri.toString(),
            sourceName = item.name,
            categoryId = item.category.id,
            sourceFormat = item.originalExtension,
            targetFormat = targetExt,
            state = TaskState.PREPARING,
            tempOutputPath = outFile.absolutePath,
        )

        if (isHeavy) {
            ConversionForegroundService.startOrUpdate(
                context = app,
                title = "Converting ${item.name}",
                detail = "Preparing ${targetExt.uppercase()} pipeline...",
                progress = 5,
            )
        }

        try {
            historyRepo.recordTaskState(
                taskId = item.id,
                sourceUriString = item.sourceUri.toString(),
                sourceName = item.name,
                categoryId = item.category.id,
                sourceFormat = item.originalExtension,
                targetFormat = targetExt,
                state = TaskState.RUNNING,
                tempOutputPath = outFile.absolutePath,
            )

            val artifact = ConversionRouter.execute(
                context = app,
                taskId = item.id,
                sourceUri = item.sourceUri,
                sourceName = item.name,
                sourceFormat = item.originalExtension,
                sourceSizeBytes = item.originalSize,
                category = item.category,
                targetFormat = targetExt,
                options = item.options,
                outputFile = outFile,
                onStage = ::updateProgress,
            )

            val actualExt = ConversionRegistry.extensionForMime(artifact.mimeType) ?: targetExt
            val convertedName = "${baseName}_converted.$actualExt"
            val convertedSize = artifact.outputFile.length()
            val elapsedMs = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(1L)

            _queue.update { list ->
                list.map { q ->
                    if (q.id == itemId) {
                        q.copy(
                            state = TaskState.COMPLETED,
                            progress = 100,
                            statusMessage = if (artifact.validation.verified) {
                                "Verified (${artifact.validation.formatSignature})"
                            } else {
                                "Created — limited validation (${artifact.validation.formatSignature})"
                            },
                            elapsedMs = elapsedMs,
                            convertedFilePath = artifact.outputFile.absolutePath,
                            convertedSize = convertedSize,
                            convertedName = convertedName,
                            convertedMime = artifact.mimeType,
                            validationEvidence = artifact.validation,
                            dimensions = artifact.dimensions ?: q.dimensions,
                            durationMs = artifact.durationMs ?: q.durationMs,
                        )
                    } else q
                }
            }

            historyRepo.recordTaskState(
                taskId = item.id,
                sourceUriString = item.sourceUri.toString(),
                sourceName = item.name,
                categoryId = item.category.id,
                sourceFormat = item.originalExtension,
                targetFormat = targetExt,
                state = TaskState.COMPLETED,
                tempOutputPath = artifact.outputFile.absolutePath,
            )

            val timeLabel = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            val historyEntry = ConversionHistoryItem(
                id = UUID.randomUUID().toString(),
                originalName = item.name,
                convertedName = convertedName,
                categoryId = item.category.id,
                sourceFormat = item.originalExtension,
                targetFormat = targetExt,
                originalSize = item.originalSize,
                convertedSize = convertedSize,
                timestamp = timeLabel,
                createdAtMs = System.currentTimeMillis(),
                sessionFilePath = artifact.outputFile.absolutePath,
                convertedMime = artifact.mimeType,
                engineUsed = artifact.engineUsed.label,
                capabilityStatus = item.capabilityDecision.status.label,
                isOutputAccessible = true,
            )
            historyRepo.addHistoryEntry(historyEntry, artifact.validation.detail)
        } catch (ce: CancellationException) {
            if (outFile.exists()) outFile.delete()
            historyRepo.recordTaskState(
                taskId = item.id,
                sourceUriString = item.sourceUri.toString(),
                sourceName = item.name,
                categoryId = item.category.id,
                sourceFormat = item.originalExtension,
                targetFormat = targetExt,
                state = TaskState.CANCELLED,
                errorMessage = "Cancelled by user",
            )
            _queue.update { list ->
                list.map { q ->
                    if (q.id == itemId) {
                        q.copy(
                            state = TaskState.CANCELLED,
                            progress = 0,
                            errorMessage = "Conversion cancelled",
                            statusMessage = "Conversion cancelled",
                        )
                    } else q
                }
            }
            throw ce
        } catch (e: Exception) {
            if (outFile.exists()) outFile.delete()
            val msg = e.message ?: "Conversion failed"
            historyRepo.recordTaskState(
                taskId = item.id,
                sourceUriString = item.sourceUri.toString(),
                sourceName = item.name,
                categoryId = item.category.id,
                sourceFormat = item.originalExtension,
                targetFormat = targetExt,
                state = TaskState.FAILED,
                errorMessage = msg,
            )
            _queue.update { list ->
                list.map { q ->
                    if (q.id == itemId) {
                        q.copy(
                            state = TaskState.FAILED,
                            progress = 0,
                            errorMessage = msg,
                            statusMessage = msg,
                        )
                    } else q
                }
            }
        } finally {
            activeJobs.remove(itemId)
            syncForegroundServiceState()
        }
    }

    private fun syncForegroundServiceState() {
        val anyHeavyActive = _queue.value.any {
            it.state.isActive && it.category in setOf(FileCategory.IMAGE, FileCategory.AUDIO, FileCategory.VIDEO)
        }
        if (!anyHeavyActive) {
            ConversionForegroundService.stop(getApplication())
        }
    }

    fun removeItem(itemId: String) {
        activeJobs[itemId]?.cancel()
        activeJobs.remove(itemId)
        val removed = _queue.value.find { it.id == itemId }
        _queue.update { list -> list.filterNot { it.id == itemId } }
        removed?.convertedFilePath?.let { path ->
            val inHistory = history.value.any { it.sessionFilePath == path }
            if (!inHistory) File(path).delete()
        }
        syncForegroundServiceState()
    }

    fun clearAll() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        val old = _queue.value
        _queue.value = emptyList()
        old.forEach { item ->
            item.convertedFilePath?.let { path ->
                val inHistory = history.value.any { it.sessionFilePath == path }
                if (!inHistory) File(path).delete()
            }
        }
        ConversionForegroundService.stop(getApplication())
    }

    fun clearHistory() {
        val activeQueuePaths = _queue.value.mapNotNull { it.convertedFilePath }.toSet()
        viewModelScope.launch {
            val oldPaths = historyRepo.clearHistory()
            oldPaths.forEach { path ->
                if (path !in activeQueuePaths) File(path).delete()
            }
        }
    }

    fun startBatchZipExport(onZipReady: (File) -> Unit) {
        val completed = _queue.value.filter {
            it.state == TaskState.COMPLETED && it.convertedFilePath != null
        }
        if (completed.isEmpty()) {
            _toastEvent.tryEmit("No completed files to archive.")
            return
        }

        zipExportJob?.cancel()
        val app = getApplication<Application>()
        zipExportJob = viewModelScope.launch {
            try {
                val zipFile = ZipExporter.exportBatchZip(
                    items = completed,
                    cacheDir = app.cacheDir,
                    onProgress = { progressState -> _zipExportState.value = progressState }
                )
                _zipExportState.value = ZipExportState.Completed(
                    zipFilePath = zipFile.absolutePath,
                    totalBytes = zipFile.length(),
                    entryCount = completed.size,
                )
                onZipReady(zipFile)
            } catch (_: CancellationException) {
                _zipExportState.value = ZipExportState.Cancelled
                _toastEvent.tryEmit("ZIP export cancelled.")
            } catch (e: Exception) {
                val msg = e.message ?: "ZIP export failed"
                _zipExportState.value = ZipExportState.Failed(msg)
                _toastEvent.tryEmit(msg)
            }
        }
    }

    fun cancelZipExport() {
        zipExportJob?.cancel()
        zipExportJob = null
        _zipExportState.value = ZipExportState.Cancelled
    }

    fun resetZipExportState() {
        _zipExportState.value = ZipExportState.Idle
    }

    suspend fun copyFileToUri(sourcePath: String, destUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val app = getApplication<Application>()
        val ok = SafStorageHelper.copyFileToUri(app.contentResolver, File(sourcePath), destUri)
        if (ok) {
            SafStorageHelper.tryTakePersistableWritePermission(app.contentResolver, destUri)
            val uriStr = destUri.toString()
            _queue.update { list ->
                list.map { q ->
                    if (q.convertedFilePath == sourcePath) q.copy(savedOutputUri = uriStr) else q
                }
            }
            historyRepo.recordSavedOutputUri(sourcePath, uriStr)
            _toastEvent.tryEmit("Saved file successfully")
        } else {
            _toastEvent.tryEmit("Failed to save file to selected location")
        }
        ok
    }

    fun shareConvertedFile(context: Context, filePath: String, mimeType: String, title: String) {
        try {
            val file = File(filePath)
            if (!file.exists()) {
                _toastEvent.tryEmit("Converted file is no longer available")
                return
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, title))
        } catch (e: Exception) {
            _toastEvent.tryEmit("Could not share file: ${e.message}")
        }
    }

    fun readTextPreview(filePath: String, maxChars: Int = 16000): String {
        return try {
            val f = File(filePath)
            if (!f.exists()) return ""
            f.bufferedReader(Charsets.UTF_8).use { reader ->
                val buf = CharArray(maxChars)
                val read = reader.read(buf)
                if (read <= 0) "" else String(buf, 0, read) + if (f.length() > maxChars) "\n\n… (truncated preview)" else ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    fun notifyMessage(message: String) {
        _toastEvent.tryEmit(message)
    }

    override fun onCleared() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        zipExportJob?.cancel()
        ConversionForegroundService.stop(getApplication())
        super.onCleared()
    }
}
