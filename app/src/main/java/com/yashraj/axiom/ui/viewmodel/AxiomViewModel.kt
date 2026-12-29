package com.yashraj.axiom.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceResponse
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yashraj.axiom.ai.LlamaEngine
import com.yashraj.axiom.data.AppSettings
import com.yashraj.axiom.data.AppThemeMode
import com.yashraj.axiom.data.ChapterItem
import com.yashraj.axiom.data.ChatMessage
import com.yashraj.axiom.data.ModelFileEntry
import com.yashraj.axiom.data.PreferencesRepository
import com.yashraj.axiom.data.RagEngine
import com.yashraj.axiom.data.RagSource
import com.yashraj.axiom.data.StartMode
import com.yashraj.axiom.data.StoragePathResolver
import com.yashraj.axiom.data.ZipContentManager
import com.yashraj.axiom.data.ZipSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class ActiveSession(
    val chapter: ChapterItem,
    val mode: StartMode,
    val url: String
)

data class AxiomUiState(
    val settings: AppSettings = AppSettings(),
    val chapters: List<ChapterItem> = emptyList(),
    val selectedSubject: String = "All",
    val searchQuery: String = "",
    val hasAllFilesAccess: Boolean = false,
    val discoveredModels: List<ModelFileEntry> = emptyList(),
    val isModelLoading: Boolean = false,
    val loadedModelName: String? = null,
    val modelStatusMessage: String? = null,
    val isNativeLlamaAvailable: Boolean = false,
    val ragChunkCount: Int = 0,
    val isIndexingRag: Boolean = false,
    val activeSession: ActiveSession? = null,
    val currentPageContext: String = "",
    val chatMessages: List<ChatMessage> = emptyList(),
    val isGenerating: Boolean = false,
    val usePageContextInAi: Boolean = true,
    val snackbarMessage: String? = null
)

class AxiomViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = PreferencesRepository(application)
    private val zipManager = ZipContentManager(application)
    private val ragEngine = RagEngine(application)
    private val llamaEngine = LlamaEngine()

    private val _uiState = MutableStateFlow(
        AxiomUiState(
            hasAllFilesAccess = StoragePathResolver.hasAllFilesAccess(),
            isNativeLlamaAvailable = llamaEngine.isNativeEngineAvailable
        )
    )
    val uiState: StateFlow<AxiomUiState> = _uiState.asStateFlow()

    private var generationJob: Job? = null
    private var lastIndexedRagKey: String = ""

    init {
        viewModelScope.launch {
            prefs.settingsFlow.collectLatest { settings ->
                val chapters = withContext(Dispatchers.IO) {
                    zipManager.loadAllChapters(
                        zipSources = settings.zipSources,
                        showStarters = settings.showStarterChapters,
                        lastModes = settings.chapterLastModes
                    )
                }
                val models = withContext(Dispatchers.IO) {
                    settings.modelFolderPath?.let { StoragePathResolver.scanGgufModels(it) } ?: emptyList()
                }
                _uiState.update { state ->
                    state.copy(
                        settings = settings,
                        chapters = chapters,
                        discoveredModels = models,
                        hasAllFilesAccess = StoragePathResolver.hasAllFilesAccess()
                    )
                }

                // Auto-index RAG sources when changed
                val ragKey = settings.ragSources.joinToString("|") { it.uriString }
                if (ragKey != lastIndexedRagKey) {
                    lastIndexedRagKey = ragKey
                    reindexRag(settings.ragSources)
                }
            }
        }
    }

    fun refreshStoragePermission() {
        val granted = StoragePathResolver.hasAllFilesAccess()
        _uiState.update { it.copy(hasAllFilesAccess = granted) }
        val folderPath = _uiState.value.settings.modelFolderPath
        if (granted && folderPath != null) {
            rescanModelFolder()
        }
    }

    fun selectSubject(subject: String) {
        _uiState.update { it.copy(selectedSubject = subject) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun openChapter(chapter: ChapterItem, mode: StartMode) {
        val url = zipManager.buildChapterUrl(chapter, mode)
        viewModelScope.launch {
            prefs.recordChapterMode(chapter.id, mode)
        }
        _uiState.update {
            it.copy(
                activeSession = ActiveSession(chapter = chapter, mode = mode, url = url),
                currentPageContext = ""
            )
        }
    }

    fun closeChapter() {
        stopGeneration()
        _uiState.update { it.copy(activeSession = null) }
    }

    fun updateCurrentPageContext(text: String) {
        _uiState.update { it.copy(currentPageContext = text.take(2200)) }
    }

    fun toggleUsePageContext(enabled: Boolean) {
        _uiState.update { it.copy(usePageContextInAi = enabled) }
    }

    fun interceptWebRequest(uri: Uri): WebResourceResponse? {
        return zipManager.interceptRequest(uri, _uiState.value.settings.zipSources)
    }

    // ---- Settings: Theme & Starters ----

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { prefs.updateThemeMode(mode) }
    }

    fun setShowStarterChapters(show: Boolean) {
        viewModelScope.launch { prefs.updateShowStarterChapters(show) }
    }

    fun updateInferenceParams(
        nThreads: Int? = null,
        nCtx: Int? = null,
        temperature: Float? = null,
        maxTokens: Int? = null,
        ragTopK: Int? = null
    ) {
        viewModelScope.launch {
            prefs.updateInferenceParams(nThreads, nCtx, temperature, maxTokens, ragTopK)
        }
    }

    // ---- Settings: Study ZIPs ----

    fun addZipSource(uri: Uri) {
        val app = getApplication<Application>()
        runCatching {
            app.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val doc = DocumentFile.fromSingleUri(app, uri)
        val name = doc?.name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "study_pack.zip"
        val resolvedPath = StoragePathResolver.resolveDocumentUriToPath(app, uri)

        val current = _uiState.value.settings.zipSources
        if (current.any { it.uriString == uri.toString() }) {
            _uiState.update { it.copy(snackbarMessage = "$name is already added.") }
            return
        }

        val updated = current + ZipSource(
            id = UUID.randomUUID().toString().take(8),
            uriString = uri.toString(),
            displayName = name,
            resolvedPath = resolvedPath
        )
        viewModelScope.launch {
            prefs.saveZipSources(updated)
            _uiState.update { it.copy(snackbarMessage = "Added study ZIP: $name") }
        }
    }

    fun removeZipSource(id: String) {
        val updated = _uiState.value.settings.zipSources.filterNot { it.id == id }
        viewModelScope.launch {
            prefs.saveZipSources(updated)
        }
    }

    // ---- Settings: Zero-Copy Model Folder & Model Loading ----

    fun setModelFolder(treeUri: Uri) {
        val app = getApplication<Application>()
        runCatching {
            app.contentResolver.takePersistableUriPermission(
                treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val resolvedPath = StoragePathResolver.resolveTreeUriToPath(treeUri)
        viewModelScope.launch {
            prefs.setModelFolder(treeUri.toString(), resolvedPath)
            if (resolvedPath != null) {
                val found = withContext(Dispatchers.IO) {
                    StoragePathResolver.scanGgufModels(resolvedPath)
                }
                _uiState.update {
                    it.copy(
                        discoveredModels = found,
                        snackbarMessage = "Linked folder (zero-copy): ${found.size} GGUF model(s) found."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(snackbarMessage = "Folder saved, but direct storage path could not be resolved.")
                }
            }
        }
    }

    fun rescanModelFolder() {
        val folderPath = _uiState.value.settings.modelFolderPath ?: return
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) {
                StoragePathResolver.scanGgufModels(folderPath)
            }
            _uiState.update {
                it.copy(
                    discoveredModels = found,
                    snackbarMessage = "Found ${found.size} GGUF model(s) in storage."
                )
            }
        }
    }

    fun selectAndLoadModel(entry: ModelFileEntry) {
        viewModelScope.launch {
            prefs.setSelectedModel(entry.absolutePath, entry.name)
            _uiState.update {
                it.copy(
                    isModelLoading = true,
                    modelStatusMessage = "Memory-mapping ${entry.name}..."
                )
            }
            val result = llamaEngine.loadModel(entry.absolutePath)
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isModelLoading = false,
                            loadedModelName = entry.name,
                            modelStatusMessage = "Loaded directly from storage (0 MB copied)",
                            snackbarMessage = "AI Ready: ${entry.name}"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isModelLoading = false,
                            loadedModelName = null,
                            modelStatusMessage = err.message ?: "Failed to load model",
                            snackbarMessage = err.message ?: "Failed to load model"
                        )
                    }
                }
            )
        }
    }

    fun unloadModel() {
        viewModelScope.launch {
            llamaEngine.unloadModel()
            _uiState.update {
                it.copy(
                    loadedModelName = null,
                    modelStatusMessage = "Model unloaded from memory"
                )
            }
        }
    }

    // ---- Settings: RAG Sources ----

    fun addRagFile(uri: Uri) {
        val app = getApplication<Application>()
        runCatching {
            app.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val doc = DocumentFile.fromSingleUri(app, uri)
        val name = doc?.name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "notes.txt"
        val current = _uiState.value.settings.ragSources
        if (current.any { it.uriString == uri.toString() }) return

        val updated = current + RagSource(
            id = UUID.randomUUID().toString().take(8),
            uriString = uri.toString(),
            displayName = name,
            isFolder = false
        )
        viewModelScope.launch { prefs.saveRagSources(updated) }
    }

    fun addRagFolder(treeUri: Uri) {
        val app = getApplication<Application>()
        runCatching {
            app.contentResolver.takePersistableUriPermission(
                treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val doc = DocumentFile.fromTreeUri(app, treeUri)
        val name = doc?.name ?: "RAG Folder"
        val current = _uiState.value.settings.ragSources
        if (current.any { it.uriString == treeUri.toString() }) return

        val updated = current + RagSource(
            id = UUID.randomUUID().toString().take(8),
            uriString = treeUri.toString(),
            displayName = "$name/",
            isFolder = true
        )
        viewModelScope.launch { prefs.saveRagSources(updated) }
    }

    fun removeRagSource(id: String) {
        val updated = _uiState.value.settings.ragSources.filterNot { it.id == id }
        viewModelScope.launch { prefs.saveRagSources(updated) }
    }

    fun reindexRag(sources: List<RagSource> = _uiState.value.settings.ragSources) {
        viewModelScope.launch {
            _uiState.update { it.copy(isIndexingRag = true) }
            val count = ragEngine.rebuildIndex(sources)
            _uiState.update {
                it.copy(
                    isIndexingRag = false,
                    ragChunkCount = count
                )
            }
        }
    }

    // ---- On-Device AI Chat with RAG ----

    fun clearChat() {
        stopGeneration()
        _uiState.update { it.copy(chatMessages = emptyList()) }
    }

    fun stopGeneration() {
        llamaEngine.stopGeneration()
        generationJob?.cancel()
        generationJob = null
        _uiState.update { state ->
            state.copy(
                isGenerating = false,
                chatMessages = state.chatMessages.map { it.copy(isStreaming = false) }
            )
        }
    }

    fun sendAiPrompt(userText: String) {
        val trimmed = userText.trim()
        if (trimmed.isEmpty() || _uiState.value.isGenerating) return

        val stateSnapshot = _uiState.value
        val settings = stateSnapshot.settings
        val session = stateSnapshot.activeSession

        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            content = trimmed
        )
        val assistantId = UUID.randomUUID().toString()
        val placeholderAiMsg = ChatMessage(
            id = assistantId,
            isUser = false,
            content = "",
            isStreaming = true
        )

        _uiState.update {
            it.copy(
                chatMessages = it.chatMessages + userMsg + placeholderAiMsg,
                isGenerating = true
            )
        }

        generationJob = viewModelScope.launch {
            // 1. Retrieve relevant RAG chunks offline
            val ragQuery = buildString {
                append(trimmed)
                if (session != null) {
                    append(" ")
                    append(session.chapter.title)
                }
            }
            val ragHits = withContext(Dispatchers.Default) {
                ragEngine.search(ragQuery, topK = settings.ragTopK)
            }

            // 2. If no GGUF model is loaded, try auto-loading saved model or show helpful RAG fallback
            if (!llamaEngine.isModelLoaded) {
                val savedPath = settings.selectedModelPath
                if (savedPath != null && llamaEngine.isNativeEngineAvailable) {
                    val loadRes = llamaEngine.loadModel(savedPath)
                    if (loadRes.isSuccess) {
                        _uiState.update { it.copy(loadedModelName = settings.selectedModelName) }
                    }
                }
            }

            if (!llamaEngine.isModelLoaded) {
                val fallback = buildString {
                    append("No on-device GGUF model is loaded yet. Open **Settings → On-Device AI Model** to pick your local model folder and tap a `.gguf` file (zero-copy).")
                    if (ragHits.isNotEmpty()) {
                        append("\n\nHowever, your offline RAG index found ${ragHits.size} relevant passage(s) below:")
                    }
                }
                _uiState.update { st ->
                    st.copy(
                        isGenerating = false,
                        chatMessages = st.chatMessages.map { msg ->
                            if (msg.id == assistantId) {
                                msg.copy(content = fallback, ragHits = ragHits, isStreaming = false)
                            } else msg
                        }
                    )
                }
                return@launch
            }

            // 3. Build grounded ChatML-compatible prompt with RAG + Page Context
            val fullPrompt = buildPrompt(
                userQuestion = trimmed,
                session = session,
                pageContext = if (stateSnapshot.usePageContextInAi) stateSnapshot.currentPageContext else "",
                ragHits = ragHits
            )

            // Attach RAG hits immediately
            _uiState.update { st ->
                st.copy(
                    chatMessages = st.chatMessages.map { msg ->
                        if (msg.id == assistantId) msg.copy(ragHits = ragHits) else msg
                    }
                )
            }

            val accumulated = StringBuilder()
            runCatching {
                llamaEngine.generateStream(
                    prompt = fullPrompt,
                    nCtx = settings.nCtx,
                    nThreads = settings.nThreads,
                    maxTokens = settings.maxTokens,
                    temperature = settings.temperature
                ).collect { chunk ->
                    accumulated.append(chunk)
                    val currentText = accumulated.toString()
                    _uiState.update { st ->
                        st.copy(
                            chatMessages = st.chatMessages.map { msg ->
                                if (msg.id == assistantId) msg.copy(content = currentText) else msg
                            }
                        )
                    }
                }
            }.onFailure { err ->
                val msgText = if (accumulated.isNotEmpty()) {
                    accumulated.toString()
                } else {
                    "Inference interrupted: ${err.message ?: "unknown error"}"
                }
                _uiState.update { st ->
                    st.copy(
                        chatMessages = st.chatMessages.map { msg ->
                            if (msg.id == assistantId) msg.copy(content = msgText, isStreaming = false) else msg
                        }
                    )
                }
            }

            _uiState.update { st ->
                st.copy(
                    isGenerating = false,
                    chatMessages = st.chatMessages.map { msg ->
                        if (msg.id == assistantId) msg.copy(isStreaming = false) else msg
                    }
                )
            }
        }
    }

    private fun buildPrompt(
        userQuestion: String,
        session: ActiveSession?,
        pageContext: String,
        ragHits: List<com.yashraj.axiom.data.RagHit>
    ): String {
        val system = buildString {
            append("You are Axiom, an offline JEE Physics, Chemistry, and Mathematics tutor. ")
            append("Give clear, rigorous, step-by-step explanations with formulas where helpful. ")
            if (session != null) {
                append("Active chapter: ${session.chapter.title} (${session.chapter.subject}), Mode: ${session.mode.title}. ")
            }
            if (ragHits.isNotEmpty()) {
                append("\n\nRelevant retrieved notes (RAG):\n")
                ragHits.forEachIndexed { idx, hit ->
                    append("[${idx + 1}: ${hit.sourceName}] ${hit.snippet}\n")
                }
            }
            if (pageContext.isNotBlank()) {
                append("\n\nCurrent HTML page excerpt:\n")
                append(pageContext.take(1200))
            }
        }
        return "<|im_start|>system\n$system<|im_end|>\n<|im_start|>user\n$userQuestion<|im_end|>\n<|im_start|>assistant\n"
    }

    override fun onCleared() {
        super.onCleared()
        llamaEngine.stopGeneration()
    }
}
