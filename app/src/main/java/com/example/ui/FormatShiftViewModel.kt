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
import com.example.core.Dimensions
import com.example.core.EngineType
import com.example.core.FileCategory
import com.example.core.FileProbeState
import com.example.core.ImageConversionOptions
import com.example.core.InterruptedJournalNotice
import com.example.core.MatrixAuditRow
import com.example.core.OutputNameTemplate
import com.example.core.ProbeResult
import com.example.core.SocialMediaPreset
import com.example.core.TaskState
import com.example.core.ThemeMode
import com.example.core.TrackKind
import com.example.core.ZipExportState
import com.example.mediaengine.AndroidCodecCapabilityInspector
import com.example.mediaengine.AndroidImagePreflightInspector
import com.example.mediaengine.AndroidMediaTrackInspector
import com.example.mediaengine.AndroidTextPreflightInspector
import com.example.mediaengine.ConversionRouter
import com.example.mediaengine.DeviceCodecProbe
import com.example.mediaengine.FormatDetector
import com.example.mediaengine.SourcePreflight
import com.example.service.ConversionForegroundService
import com.example.storage.HistoryRepository
import com.example.storage.PreferencesRepository
import com.example.storage.SafStorageHelper
import com.example.storage.ZipExporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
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

    val themeMode: StateFlow<ThemeMode> = prefsRepo.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    val dynamicColorEnabled: StateFlow<Boolean> = prefsRepo.dynamicColorEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val autoSaveToFolder: StateFlow<Boolean> = prefsRepo.autoSaveToFolder
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val outputNameTemplate: StateFlow<OutputNameTemplate> = prefsRepo.outputNameTemplate
        .stateIn(viewModelScope, SharingStarted.Eagerly, OutputNameTemplate.SUFFIX_CONVERTED)

    val maxHeavyConcurrency: StateFlow<Int> = prefsRepo.maxHeavyConcurrency
        .stateIn(viewModelScope, SharingStarted.Eagerly, CapabilityPlanner.DEFAULT_MAX_HEAVY_CONCURRENCY)

    val defaultSaveFolderUri: StateFlow<Uri?> = prefsRepo.defaultSaveTreeUri
        .map { uriStr -> uriStr?.let { runCatching { Uri.parse(it) }.getOrNull() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val defaultSaveFolderName: StateFlow<String?> = defaultSaveFolderUri
        .map { uri -> uri?.let { SafStorageHelper.resolveTreeDisplayName(getApplication(), it) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val history: StateFlow<List<ConversionHistoryItem>> = historyRepo.history
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _deviceCapabilities = MutableStateFlow(DeviceCodecProbe.probe(application))
    val deviceCapabilities: StateFlow<DeviceCapabilities> = _deviceCapabilities.asStateFlow()

    private val _auditMatrix = MutableStateFlow(CapabilityPlanner.buildAuditMatrix(_deviceCapabilities.value))
    val auditMatrix: StateFlow<List<MatrixAuditRow>> = _auditMatrix.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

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

    private val heavyGateMutex = Mutex()
    private val activeHeavyCount = MutableStateFlow(0)
    private val lightSemaphore = Semaphore(2)

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private var zipExportJob: Job? = null
    private val tempCacheDirs = listOf("staging", "zips", "converted", "shared", "exports")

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
        viewModelScope.launch {
            var lastServiceErrorMs = 0L
            ConversionForegroundService.serviceErrors.collect { msg ->
                val now = System.currentTimeMillis()
                if (now - lastServiceErrorMs > 10_000L) {
                    lastServiceErrorMs = now
                    _toastEvent.tryEmit(msg)
                }
            }
        }
        refreshCacheSize()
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
                revalidateQueueAgainstDevice(probed)
            }
        }
    }

    private fun revalidateQueueAgainstDevice(device: DeviceCapabilities) {
        _queue.update { list ->
            list.map { item ->
                if (item.state.isActive ||
                    item.state == TaskState.COMPLETED ||
                    item.state == TaskState.PROBING ||
                    !item.probeState.allowsTargetSelection
                ) {
                    item
                } else {
                    val baseTargets = if (item.eligibleRoutes.isNotEmpty()) {
                        item.eligibleRoutes
                            .filter { it.route.isFullyImplemented }
                            .map { it.route.targetFormat.lowercase() }
                            .distinct()
                    } else {
                        item.availableTargets
                    }
                    val runnableTargets = baseTargets.filter { tgt ->
                        CapabilityPlanner.plan(
                            category = item.category,
                            sourceFormat = item.originalExtension,
                            targetFormat = tgt,
                            device = device,
                            options = item.options,
                            fileSizeBytes = item.originalSize,
                            sourceDimensions = item.dimensions,
                            sourceHasAudio = item.sourceHasAudio,
                        ).isRunnable
                    }
                    val nextTarget = CapabilityPlanner.recalculateTarget(
                        currentTarget = item.targetFormat,
                        category = item.category,
                        sourceFormat = item.originalExtension,
                        eligibleTargets = runnableTargets,
                    ).orEmpty()
                    val matchedRoute = item.eligibleRoutes.firstOrNull {
                        it.route.targetFormat.equals(nextTarget, ignoreCase = true)
                    }
                    val nextDecision = if (nextTarget.isBlank()) {
                        CapabilityDecision(
                            engine = EngineType.UNSUPPORTED,
                            status = CapabilityStatus.DEVICE_UNAVAILABLE,
                            reason = "No supported on-device target encoders are available under current device conditions."
                        )
                    } else {
                        val runtimeCheck = CapabilityPlanner.plan(
                            category = item.category,
                            sourceFormat = item.originalExtension,
                            targetFormat = nextTarget,
                            device = device,
                            options = item.options,
                            fileSizeBytes = item.originalSize,
                            sourceDimensions = item.dimensions,
                            sourceHasAudio = item.sourceHasAudio,
                        )
                        if (!runtimeCheck.isRunnable) {
                            runtimeCheck
                        } else if (matchedRoute != null) {
                            CapabilityPlanner.decisionForRoute(
                                eligibleRoute = matchedRoute,
                                device = device,
                                options = item.options,
                                fileSizeBytes = item.originalSize,
                                sourceDimensions = item.dimensions,
                            )
                        } else {
                            runtimeCheck
                        }
                    }
                    val canRun = nextTarget.isNotBlank() && nextDecision.isRunnable
                    item.copy(
                        availableTargets = runnableTargets,
                        targetFormat = nextTarget,
                        selectedRouteId = matchedRoute?.route?.routeId,
                        routeLimitations = matchedRoute?.warnings.orEmpty(),
                        capabilityDecision = nextDecision,
                        state = if (canRun) TaskState.QUEUED else TaskState.UNSUPPORTED,
                        statusMessage = if (canRun) "Ready (${nextDecision.status.label})" else nextDecision.reason,
                        errorMessage = if (canRun) null else nextDecision.reason,
                    )
                }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDynamicColorEnabled(enabled) }
    }

    fun setAutoSaveToFolder(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setAutoSaveToFolder(enabled)
            if (enabled && defaultSaveFolderUri.value == null) {
                _toastEvent.tryEmit("Pick a default folder to enable auto-save")
            }
        }
    }

    fun setOutputNameTemplate(template: OutputNameTemplate) {
        viewModelScope.launch { prefsRepo.setOutputNameTemplate(template) }
    }

    fun setMaxHeavyConcurrency(limit: Int) {
        viewModelScope.launch { prefsRepo.setMaxHeavyConcurrency(limit) }
    }

    fun refreshCacheSize() {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val total = tempCacheDirs.sumOf { name ->
                val dir = File(app.cacheDir, name)
                if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            }
            _cacheSizeBytes.value = total
        }
    }

    fun clearTempCache() {
        val app = getApplication<Application>()
        val protectedPaths = _queue.value.mapNotNull { it.convertedFilePath }.toSet()
        viewModelScope.launch(Dispatchers.IO) {
            var freedBytes = 0L
            tempCacheDirs.forEach { name ->
                val dir = File(app.cacheDir, name)
                if (dir.exists()) {
                    dir.walkBottomUp().forEach { file ->
                        if (file.isFile && file.absolutePath !in protectedPaths) {
                            val len = file.length()
                            if (file.delete()) freedBytes += len
                        }
                    }
                }
            }
            val remaining = tempCacheDirs.sumOf { name ->
                val dir = File(app.cacheDir, name)
                if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            }
            _cacheSizeBytes.value = remaining
            val msg = if (freedBytes > 0L) {
                "Cleared ${com.example.core.FormatUtils.formatBytes(freedBytes)} of temporary cache"
            } else {
                "Temporary cache is already clean"
            }
            _toastEvent.tryEmit(msg)
        }
    }

    fun toggleTheme(currentlyDark: Boolean) {
        val next = if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK
        viewModelScope.launch { prefsRepo.setThemeMode(next) }
    }

    fun setDefaultSaveFolder(treeUri: Uri?) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            if (treeUri != null) {
                SafStorageHelper.tryTakePersistableWritePermission(app.contentResolver, treeUri)
                prefsRepo.setDefaultSaveTreeUri(treeUri.toString())
                val name = SafStorageHelper.resolveTreeDisplayName(app, treeUri)
                _toastEvent.tryEmit("Default save folder set to \"$name\"")
            } else {
                prefsRepo.setDefaultSaveTreeUri(null)
                prefsRepo.setAutoSaveToFolder(false)
                _toastEvent.tryEmit("Cleared default save folder")
            }
        }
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

        val safeUris = uris
            .filter { uri ->
                val scheme = uri.scheme?.lowercase()
                scheme == "content" || scheme == "file"
            }
        if (safeUris.isNotEmpty()) {
            val maxItems = 50
            val bounded = if (safeUris.size > maxItems) {
                _toastEvent.tryEmit("Imported first $maxItems files from share intent")
                safeUris.take(maxItems)
            } else {
                safeUris
            }
            _incomingShareNavigate.tryEmit(Unit)
            addUris(bounded)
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

    fun addUris(
        uris: List<Uri>,
        preferredTarget: String? = null,
        preferredImageOptions: ImageConversionOptions? = null,
    ) {
        if (uris.isEmpty()) return
        val app = getApplication<Application>()
        val normalizedPreferred = preferredTarget?.lowercase()

        // Immediately enqueue items in PROBING state with zero selectable targets.
        val placeholders = uris.map { uri ->
            val fallbackName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "file" } ?: "file"
            val extHint = fallbackName.substringAfterLast('.', "").lowercase()
            ConversionItem(
                id = UUID.randomUUID().toString(),
                sourceUri = uri,
                name = fallbackName,
                originalSize = 0L,
                originalExtension = extHint,
                category = guessCategoryFromExtension(extHint),
                targetFormat = "",
                availableTargets = emptyList(),
                capabilityDecision = CapabilityDecision(
                    engine = EngineType.UNSUPPORTED,
                    status = CapabilityStatus.UNSUPPORTED,
                    reason = "Checking file compatibility…",
                ),
                state = TaskState.PROBING,
                progress = 0,
                statusMessage = "Checking file…",
                probeState = FileProbeState.PROBING,
            )
        }
        _queue.update { it + placeholders }

        viewModelScope.launch {
            val device = withContext(Dispatchers.IO) { DeviceCodecProbe.probe(app) }
            _deviceCapabilities.value = device
            _auditMatrix.value = CapabilityPlanner.buildAuditMatrix(device)

            placeholders.forEach { placeholder ->
                launch(Dispatchers.IO) {
                    val uri = placeholder.sourceUri
                    val updated = try {
                        SafStorageHelper.tryTakePersistableReadPermission(app.contentResolver, uri)
                        val info = SafStorageHelper.resolveUriInfo(app.contentResolver, uri)
                        val extHint = info.name.substringAfterLast('.', "").lowercase()
                        val knownSize = info.sizeBytes.takeIf { it > 0L }
                        val stage1 = FormatDetector.inspectFromUri(
                            contentResolver = app.contentResolver,
                            uri = uri,
                            fileName = info.name,
                            mimeType = info.mimeType,
                            fileSizeBytes = knownSize,
                        )
                        val probe = SourcePreflight.evaluate(
                            stage1Probe = stage1,
                            device = device,
                            codecInspector = AndroidCodecCapabilityInspector,
                            mediaInspector = AndroidMediaTrackInspector(app, uri),
                            imageInspector = AndroidImagePreflightInspector(app.contentResolver, uri),
                            textInspector = AndroidTextPreflightInspector(app.contentResolver, uri),
                        )
                        mapProbeToItem(
                            placeholder = placeholder,
                            fileName = info.name,
                            providerSizeBytes = info.sizeBytes,
                            extHint = extHint,
                            probe = probe,
                            device = device,
                            normalizedPreferred = normalizedPreferred,
                            preferredImageOptions = preferredImageOptions,
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        val msg = e.message ?: "Could not inspect file."
                        placeholder.copy(
                            state = TaskState.UNSUPPORTED,
                            probeState = FileProbeState.FAILED,
                            availableTargets = emptyList(),
                            targetFormat = "",
                            eligibleRoutes = emptyList(),
                            rejectedRoutes = emptyList(),
                            selectedRouteId = null,
                            routeLimitations = emptyList(),
                            capabilityDecision = CapabilityDecision(
                                engine = EngineType.UNSUPPORTED,
                                status = CapabilityStatus.UNSUPPORTED,
                                reason = msg,
                            ),
                            statusMessage = msg,
                            errorMessage = msg,
                            probeDiagnostics = listOf("Preflight exception: $msg"),
                        )
                    }

                    _queue.update { list ->
                        list.map { existing ->
                            if (existing.id == placeholder.id) updated else existing
                        }
                    }
                }
            }
        }
    }

    private fun mapProbeToItem(
        placeholder: ConversionItem,
        fileName: String,
        providerSizeBytes: Long,
        extHint: String,
        probe: ProbeResult,
        device: DeviceCapabilities,
        normalizedPreferred: String?,
        preferredImageOptions: ImageConversionOptions?,
    ): ConversionItem {
        val source = probe.source
        val resolvedCategory = source?.category ?: guessCategoryFromExtension(extHint)
        val resolvedFormat = source?.containerFormat?.lowercase()?.takeIf { it.isNotBlank() } ?: extHint
        val resolvedSize = if (providerSizeBytes > 0L) providerSizeBytes else (source?.fileSizeBytes ?: 0L)
        val selectableTargets = CapabilityPlanner.selectableTargetsFromProbe(probe)
        val itemOptions = if (resolvedCategory == FileCategory.IMAGE && preferredImageOptions != null) {
            ConversionOptions(image = preferredImageOptions)
        } else {
            ConversionOptions()
        }
        val effectiveTarget = if (normalizedPreferred != null && normalizedPreferred in selectableTargets) {
            normalizedPreferred
        } else {
            CapabilityPlanner.pickDefaultTarget(resolvedCategory, resolvedFormat, selectableTargets).orEmpty()
        }
        val selectedRoute = probe.eligibleRoutes.firstOrNull {
            it.route.targetFormat.equals(effectiveTarget, ignoreCase = true)
        }
        val dimensions = source?.imageInfo?.let { Dimensions(it.width, it.height) }
            ?: source?.tracks?.firstOrNull {
                it.kind == TrackKind.VIDEO && (it.width ?: 0) > 0 && (it.height ?: 0) > 0
            }?.let { Dimensions(it.width!!, it.height!!) }
        val durationMs = source?.tracks?.mapNotNull { it.durationUs }?.maxOrNull()
            ?.takeIf { it > 0L }?.div(1000L)
        val lineCount = source?.textInfo?.lineCount
        val mismatchWarning = if (source?.extensionMismatch == true && !source.extensionHint.isNullOrBlank()) {
            "File content looks like ${resolvedFormat.uppercase()}, but the name ends in .${source.extensionHint}."
        } else {
            null
        }
        val decision = if (probe.state.allowsTargetSelection && effectiveTarget.isNotBlank() && selectedRoute != null) {
            CapabilityPlanner.decisionForRoute(
                eligibleRoute = selectedRoute,
                device = device,
                options = itemOptions,
                fileSizeBytes = resolvedSize,
                sourceDimensions = dimensions,
            )
        } else {
            CapabilityDecision(
                engine = EngineType.UNSUPPORTED,
                status = if (probe.state == FileProbeState.RESOURCE_LIMITED) {
                    CapabilityStatus.DEVICE_UNAVAILABLE
                } else {
                    CapabilityStatus.UNSUPPORTED
                },
                reason = probe.userMessage,
            )
        }
        val canRun = probe.state.allowsTargetSelection &&
            effectiveTarget.isNotBlank() &&
            selectedRoute != null &&
            decision.isRunnable

        return placeholder.copy(
            name = fileName,
            originalSize = resolvedSize,
            originalExtension = resolvedFormat,
            category = resolvedCategory,
            targetFormat = if (canRun) effectiveTarget else "",
            availableTargets = if (probe.state.allowsTargetSelection) selectableTargets else emptyList(),
            capabilityDecision = decision,
            state = if (canRun) TaskState.QUEUED else TaskState.UNSUPPORTED,
            progress = 0,
            statusMessage = if (canRun) "Ready (${decision.status.label})" else probe.userMessage,
            options = itemOptions,
            errorMessage = if (canRun) null else probe.userMessage,
            dimensions = dimensions,
            durationMs = durationMs,
            lineCount = lineCount,
            sourceHasAudio = source?.sourceHasAudio,
            probeState = probe.state,
            eligibleRoutes = probe.eligibleRoutes,
            rejectedRoutes = probe.rejectedRoutes,
            extensionMismatchWarning = mismatchWarning,
            routeLimitations = selectedRoute?.warnings.orEmpty(),
            selectedRouteId = if (canRun) selectedRoute.route.routeId else null,
            probeDiagnostics = probe.diagnostics,
        )
    }

    private fun guessCategoryFromExtension(ext: String): FileCategory = when (ext.lowercase()) {
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "ico", "heic", "heif", "svg", "avif" -> FileCategory.IMAGE
        "mp3", "wav", "ogg", "aac", "m4a", "flac", "amr", "wma" -> FileCategory.AUDIO
        "mp4", "mov", "webm", "mkv", "3gp", "avi", "wmv" -> FileCategory.VIDEO
        "json", "csv", "tsv", "xml", "yaml", "yml" -> FileCategory.DATA
        else -> FileCategory.DOCUMENT
    }

    fun updateTargetFormat(itemId: String, targetFormat: String) {
        val device = _deviceCapabilities.value
        val normalized = targetFormat.lowercase()
        _queue.update { list ->
            list.map { item ->
                if (item.id == itemId &&
                    item.probeState.allowsTargetSelection &&
                    item.state != TaskState.PROBING &&
                    normalized in item.availableTargets &&
                    !item.state.isActive
                ) {
                    val matchedRoute = item.eligibleRoutes.firstOrNull {
                        it.route.targetFormat.equals(normalized, ignoreCase = true)
                    }
                    val newDecision = if (matchedRoute != null) {
                        val runtimeCheck = CapabilityPlanner.plan(
                            category = item.category,
                            sourceFormat = item.originalExtension,
                            targetFormat = normalized,
                            device = device,
                            options = item.options,
                            fileSizeBytes = item.originalSize,
                            sourceDimensions = item.dimensions,
                            sourceHasAudio = item.sourceHasAudio,
                        )
                        if (!runtimeCheck.isRunnable) runtimeCheck else {
                            CapabilityPlanner.decisionForRoute(
                                eligibleRoute = matchedRoute,
                                device = device,
                                options = item.options,
                                fileSizeBytes = item.originalSize,
                                sourceDimensions = item.dimensions,
                            )
                        }
                    } else {
                        CapabilityPlanner.plan(
                            category = item.category,
                            sourceFormat = item.originalExtension,
                            targetFormat = normalized,
                            device = device,
                            options = item.options,
                            fileSizeBytes = item.originalSize,
                            sourceDimensions = item.dimensions,
                            sourceHasAudio = item.sourceHasAudio,
                        )
                    }
                    item.copy(
                        targetFormat = normalized,
                        selectedRouteId = matchedRoute?.route?.routeId,
                        routeLimitations = matchedRoute?.warnings.orEmpty(),
                        capabilityDecision = newDecision,
                        state = if (newDecision.isRunnable) TaskState.QUEUED else TaskState.UNSUPPORTED,
                        statusMessage = if (newDecision.isRunnable) "Ready (${newDecision.status.label})" else newDecision.reason,
                        errorMessage = if (newDecision.isRunnable) null else newDecision.reason,
                    )
                } else item
            }
        }
    }

    fun applyGlobalFormat(targetFormat: String, category: FileCategory? = null) {
        val device = _deviceCapabilities.value
        val normalized = targetFormat.lowercase()
        _queue.update { list ->
            list.map { item ->
                if ((category == null || item.category == category) &&
                    item.probeState.allowsTargetSelection &&
                    item.state != TaskState.PROBING &&
                    normalized in item.availableTargets &&
                    !item.state.isActive
                ) {
                    val matchedRoute = item.eligibleRoutes.firstOrNull {
                        it.route.targetFormat.equals(normalized, ignoreCase = true)
                    }
                    val newDecision = if (matchedRoute != null) {
                        val runtimeCheck = CapabilityPlanner.plan(
                            category = item.category,
                            sourceFormat = item.originalExtension,
                            targetFormat = normalized,
                            device = device,
                            options = item.options,
                            fileSizeBytes = item.originalSize,
                            sourceDimensions = item.dimensions,
                            sourceHasAudio = item.sourceHasAudio,
                        )
                        if (!runtimeCheck.isRunnable) runtimeCheck else {
                            CapabilityPlanner.decisionForRoute(
                                eligibleRoute = matchedRoute,
                                device = device,
                                options = item.options,
                                fileSizeBytes = item.originalSize,
                                sourceDimensions = item.dimensions,
                            )
                        }
                    } else {
                        CapabilityPlanner.plan(
                            category = item.category,
                            sourceFormat = item.originalExtension,
                            targetFormat = normalized,
                            device = device,
                            options = item.options,
                            fileSizeBytes = item.originalSize,
                            sourceDimensions = item.dimensions,
                            sourceHasAudio = item.sourceHasAudio,
                        )
                    }
                    item.copy(
                        targetFormat = normalized,
                        selectedRouteId = matchedRoute?.route?.routeId,
                        routeLimitations = matchedRoute?.warnings.orEmpty(),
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
                if (item.state == TaskState.PROBING || !item.probeState.allowsTargetSelection) {
                    return@map item
                }
                val isPreset = item.category == FileCategory.IMAGE &&
                    updated.image.socialPreset != SocialMediaPreset.CUSTOM
                val candidateTarget = if (isPreset && "jpg" in item.availableTargets) "jpg" else item.targetFormat
                val targetFormat = CapabilityPlanner.recalculateTarget(
                    currentTarget = candidateTarget,
                    category = item.category,
                    sourceFormat = item.originalExtension,
                    eligibleTargets = item.availableTargets,
                ).orEmpty()

                val onlyNameChanged = item.state == TaskState.COMPLETED &&
                    targetFormat == item.targetFormat &&
                    item.options.copy(customOutputName = null) == updated.copy(customOutputName = null)

                if (onlyNameChanged) {
                    val rawBase = item.name.substringBeforeLast('.', item.name).ifBlank { "converted" }
                    val ext = item.convertedName?.substringAfterLast('.', targetFormat) ?: targetFormat
                    val customBase = updated.customOutputName?.trim()?.takeIf { it.isNotBlank() }
                        ?.let { SafStorageHelper.sanitizeOutputBaseName(it) }
                    val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                    val nextConvertedName = if (customBase != null) {
                        "$customBase.$ext"
                    } else {
                        "${outputNameTemplate.value.formatBaseName(rawBase, ext, dateStamp)}.$ext"
                    }
                    return@map item.copy(
                        options = updated,
                        convertedName = nextConvertedName,
                    )
                }

                val matchedRoute = item.eligibleRoutes.firstOrNull {
                    it.route.targetFormat.equals(targetFormat, ignoreCase = true)
                }
                val newDecision = if (targetFormat.isBlank()) {
                    CapabilityDecision(
                        engine = EngineType.UNSUPPORTED,
                        status = CapabilityStatus.UNSUPPORTED,
                        reason = "No compatible output target is available for these options.",
                    )
                } else {
                    val runtimeCheck = CapabilityPlanner.plan(
                        category = item.category,
                        sourceFormat = item.originalExtension,
                        targetFormat = targetFormat,
                        device = device,
                        options = updated,
                        fileSizeBytes = item.originalSize,
                        sourceDimensions = item.dimensions,
                        sourceHasAudio = item.sourceHasAudio,
                    )
                    if (!runtimeCheck.isRunnable) {
                        runtimeCheck
                    } else if (matchedRoute != null) {
                        CapabilityPlanner.decisionForRoute(
                            eligibleRoute = matchedRoute,
                            device = device,
                            options = updated,
                            fileSizeBytes = item.originalSize,
                            sourceDimensions = item.dimensions,
                        )
                    } else {
                        runtimeCheck
                    }
                }
                val canRun = targetFormat.isNotBlank() && newDecision.isRunnable
                item.copy(
                    options = updated,
                    targetFormat = targetFormat,
                    selectedRouteId = matchedRoute?.route?.routeId,
                    routeLimitations = matchedRoute?.warnings.orEmpty(),
                    capabilityDecision = newDecision,
                    state = if (item.state.isActive) item.state else if (canRun) TaskState.QUEUED else TaskState.UNSUPPORTED,
                    statusMessage = if (item.state.isActive) item.statusMessage else if (canRun) "Ready (${newDecision.status.label})" else newDecision.reason,
                    errorMessage = if (item.state.isActive) item.errorMessage else if (canRun) null else newDecision.reason,
                )
            }
        }
    }

    fun convertSingle(itemId: String) {
        if (activeJobs[itemId]?.isActive == true) return
        val current = _queue.value.find { it.id == itemId } ?: return
        if (current.state.isActive ||
            current.state == TaskState.PROBING ||
            !current.probeState.allowsTargetSelection ||
            !current.capabilityDecision.isRunnable ||
            current.targetFormat !in current.availableTargets ||
            current.availableTargets.isEmpty()
        ) {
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
                it.state != TaskState.PROBING &&
                it.probeState.allowsTargetSelection &&
                !it.state.isActive &&
                activeJobs[it.id]?.isActive != true &&
                it.capabilityDecision.isRunnable &&
                it.targetFormat in it.availableTargets &&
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
        if (!isHeavy) {
            lightSemaphore.withPermit {
                runConversion(itemSnapshot.id)
            }
            return
        }

        // Acquire dynamic heavy slot honoring live Settings preference (1 or 2 concurrent jobs)
        while (true) {
            val maxAllowed = maxHeavyConcurrency.value.coerceIn(1, 2)
            val acquired = heavyGateMutex.withLock {
                if (activeHeavyCount.value < maxAllowed) {
                    activeHeavyCount.value = activeHeavyCount.value + 1
                    true
                } else {
                    false
                }
            }
            if (acquired) break
            activeHeavyCount.first { it < maxHeavyConcurrency.value.coerceIn(1, 2) }
        }
        try {
            runConversion(itemSnapshot.id)
        } finally {
            heavyGateMutex.withLock {
                activeHeavyCount.value = (activeHeavyCount.value - 1).coerceAtLeast(0)
            }
        }
    }

    private suspend fun runConversion(itemId: String) {
        val item = _queue.value.find { it.id == itemId } ?: return
        val app = getApplication<Application>()
        val isHeavy = item.category in setOf(FileCategory.IMAGE, FileCategory.AUDIO, FileCategory.VIDEO)
        val startTimeMs = System.currentTimeMillis()

        val outDir = File(app.cacheDir, "converted").apply { mkdirs() }
        val stagingDir = File(app.cacheDir, "staging").apply { mkdirs() }
        val baseName = item.name.substringBeforeLast('.', item.name).ifBlank { "converted" }
        val safeBase = baseName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val targetExt = item.targetFormat.lowercase()
        val stagingFile = File(stagingDir, "${safeBase}_${item.id.take(6)}_${System.nanoTime()}_stage.$targetExt")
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

        try {
            historyRepo.recordTaskState(
                taskId = item.id,
                sourceUriString = item.sourceUri.toString(),
                sourceName = item.name,
                categoryId = item.category.id,
                sourceFormat = item.originalExtension,
                targetFormat = targetExt,
                state = TaskState.PREPARING,
                tempOutputPath = stagingFile.absolutePath,
            )

            if (isHeavy) {
                ConversionForegroundService.startOrUpdate(
                    context = app,
                    title = "Converting ${item.name}",
                    detail = "Preparing ${targetExt.uppercase()} pipeline...",
                    progress = 5,
                )
            }

            historyRepo.recordTaskState(
                taskId = item.id,
                sourceUriString = item.sourceUri.toString(),
                sourceName = item.name,
                categoryId = item.category.id,
                sourceFormat = item.originalExtension,
                targetFormat = targetExt,
                state = TaskState.RUNNING,
                tempOutputPath = stagingFile.absolutePath,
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
                sourceHasAudio = item.sourceHasAudio,
                expectedRouteId = item.selectedRouteId,
                stagingFileOverride = stagingFile,
                onStage = ::updateProgress,
            )

            if (!artifact.validation.isAcceptableForCompletion) {
                throw IllegalStateException("Validation failed (${artifact.validation.level.name}): ${artifact.validation.detail}")
            }

            val actualExt = ConversionRegistry.extensionForMime(artifact.mimeType)?.lowercase() ?: targetExt
            val extMatches = actualExt == targetExt ||
                ((actualExt == "jpg" || actualExt == "jpeg") && (targetExt == "jpg" || targetExt == "jpeg"))
            if (!extMatches) {
                throw IllegalStateException("Output format mismatch: expected .$targetExt, produced .$actualExt.")
            }
            val customBase = item.options.customOutputName?.trim()?.takeIf { it.isNotBlank() }
                ?.let { SafStorageHelper.sanitizeOutputBaseName(it) }
            val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            val convertedName = if (customBase != null) {
                "$customBase.$actualExt"
            } else {
                "${outputNameTemplate.value.formatBaseName(baseName, actualExt, dateStamp)}.$actualExt"
            }
            val convertedSize = artifact.outputFile.length()
            val elapsedMs = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(1L)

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
            val validationRecord = "[${artifact.validation.level.name}] ${artifact.validation.detail}"
            runCatching {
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
                historyRepo.addHistoryEntry(historyEntry, validationRecord)
            }

            _queue.update { list ->
                list.map { q ->
                    if (q.id == itemId) {
                        q.copy(
                            state = TaskState.COMPLETED,
                            progress = 100,
                            statusMessage = "Verified (${artifact.validation.formatSignature})",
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
            refreshCacheSize()

            val autoFolder = defaultSaveFolderUri.value
            if (autoSaveToFolder.value && autoFolder != null) {
                val savedUri = SafStorageHelper.saveFileToTreeUri(
                    context = app,
                    srcFile = artifact.outputFile,
                    treeUri = autoFolder,
                    desiredFileName = convertedName,
                    mimeType = artifact.mimeType,
                )
                if (savedUri != null) {
                    val uriStr = savedUri.toString()
                    _queue.update { list ->
                        list.map { q -> if (q.id == itemId) q.copy(savedOutputUri = uriStr) else q }
                    }
                    historyRepo.recordSavedOutputUri(artifact.outputFile.absolutePath, uriStr)
                }
            }
        } catch (ce: CancellationException) {
            withContext(NonCancellable) {
                if (stagingFile.exists()) stagingFile.delete()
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
            }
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
            val msg = e.message ?: "Conversion failed"
            withContext(NonCancellable) {
                if (stagingFile.exists()) stagingFile.delete()
                if (outFile.exists()) outFile.delete()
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
            }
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

    fun removeItem(itemId: String, deleteUnreferencedFile: Boolean = true) {
        activeJobs[itemId]?.cancel()
        activeJobs.remove(itemId)
        val removed = _queue.value.find { it.id == itemId }
        _queue.update { list -> list.filterNot { it.id == itemId } }
        if (deleteUnreferencedFile) {
            removed?.convertedFilePath?.let { path ->
                val inHistory = history.value.any { it.sessionFilePath == path }
                if (!inHistory) File(path).delete()
            }
        }
        syncForegroundServiceState()
        refreshCacheSize()
    }

    fun restoreRemovedItem(item: ConversionItem, originalIndex: Int) {
        _queue.update { list ->
            if (list.any { it.id == item.id }) return@update list
            val mutable = list.toMutableList()
            val targetIdx = originalIndex.coerceIn(0, mutable.size)
            mutable.add(targetIdx, item)
            mutable
        }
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

    fun saveToDefaultFolder(
        sourcePath: String,
        fileName: String,
        mimeType: String,
        onPermissionMissing: () -> Unit = {},
    ) {
        val treeUri = defaultSaveFolderUri.value
        if (treeUri == null) {
            onPermissionMissing()
            return
        }
        val app = getApplication<Application>()
        viewModelScope.launch {
            val savedUri = SafStorageHelper.saveFileToTreeUri(
                context = app,
                srcFile = File(sourcePath),
                treeUri = treeUri,
                desiredFileName = fileName,
                mimeType = mimeType,
            )
            if (savedUri != null) {
                val uriStr = savedUri.toString()
                _queue.update { list ->
                    list.map { q ->
                        if (q.convertedFilePath == sourcePath) q.copy(savedOutputUri = uriStr) else q
                    }
                }
                historyRepo.recordSavedOutputUri(sourcePath, uriStr)
                val folderName = defaultSaveFolderName.value ?: "folder"
                _toastEvent.tryEmit("Saved $fileName to $folderName")
            } else {
                _toastEvent.tryEmit("Could not write to saved folder — pick a file location")
                onPermissionMissing()
            }
        }
    }

    fun saveAllCompletedToDefaultFolder(onFolderMissing: () -> Unit) {
        val treeUri = defaultSaveFolderUri.value
        if (treeUri == null) {
            onFolderMissing()
            return
        }
        val completed = _queue.value.filter {
            it.state == TaskState.COMPLETED && it.convertedFilePath != null && it.convertedName != null
        }
        if (completed.isEmpty()) {
            _toastEvent.tryEmit("No completed files to save.")
            return
        }
        val app = getApplication<Application>()
        viewModelScope.launch {
            var savedCount = 0
            completed.forEach { item ->
                val path = item.convertedFilePath ?: return@forEach
                val name = item.convertedName ?: return@forEach
                val mime = item.convertedMime ?: "*/*"
                val savedUri = SafStorageHelper.saveFileToTreeUri(
                    context = app,
                    srcFile = File(path),
                    treeUri = treeUri,
                    desiredFileName = name,
                    mimeType = mime,
                )
                if (savedUri != null) {
                    savedCount++
                    val uriStr = savedUri.toString()
                    _queue.update { list ->
                        list.map { q -> if (q.id == item.id) q.copy(savedOutputUri = uriStr) else q }
                    }
                    historyRepo.recordSavedOutputUri(path, uriStr)
                }
            }
            if (savedCount > 0) {
                val folderName = defaultSaveFolderName.value ?: "Selected Folder"
                _toastEvent.tryEmit("Saved $savedCount file${if (savedCount == 1) "" else "s"} to $folderName")
            } else {
                _toastEvent.tryEmit("Could not write to folder — please re-select save folder")
                onFolderMissing()
            }
        }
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

    fun openConvertedFile(context: Context, filePath: String, mimeType: String) {
        try {
            val file = File(filePath)
            if (!file.exists()) {
                _toastEvent.tryEmit("Converted file is no longer available")
                return
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Open with"))
        } catch (e: Exception) {
            _toastEvent.tryEmit("No app found to open this file type")
        }
    }

    fun shareAllCompleted(context: Context) {
        val completed = _queue.value.filter {
            it.state == TaskState.COMPLETED && it.convertedFilePath != null && File(it.convertedFilePath).exists()
        }
        if (completed.isEmpty()) {
            _toastEvent.tryEmit("No completed files to share")
            return
        }
        if (completed.size == 1) {
            val single = completed.first()
            shareConvertedFile(
                context = context,
                filePath = single.convertedFilePath!!,
                mimeType = single.convertedMime ?: "*/*",
                title = "Share ${single.convertedName ?: single.name}"
            )
            return
        }
        try {
            val uris = ArrayList<Uri>(completed.size)
            val mimes = completed.map { it.convertedMime ?: "*/*" }.toSet()
            val commonMime = if (mimes.size == 1) mimes.first() else "*/*"
            var clip: ClipData? = null
            completed.forEach { item ->
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    File(item.convertedFilePath!!)
                )
                uris.add(uri)
                if (clip == null) {
                    clip = ClipData.newRawUri(item.convertedName ?: item.name, uri)
                } else {
                    clip?.addItem(ClipData.Item(uri))
                }
            }
            val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = commonMime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${completed.size} converted files"))
        } catch (e: Exception) {
            _toastEvent.tryEmit("Could not share files: ${e.message}")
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
