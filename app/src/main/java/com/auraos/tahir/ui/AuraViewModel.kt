package com.auraos.tahir.ui

import android.Manifest
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.auraos.tahir.BuildConfig
import com.auraos.tahir.brain.AuraCustomSkill
import com.auraos.tahir.brain.AuraMacro
import com.auraos.tahir.brain.AuraMemoryFact
import com.auraos.tahir.brain.AuraMemoryStore
import com.auraos.tahir.brain.AuraNote
import com.auraos.tahir.brain.AuraTaskItem
import com.auraos.tahir.config.AuraConfigStore
import com.auraos.tahir.config.AuraSettings
import com.auraos.tahir.config.ModelDiscoveryClient
import com.auraos.tahir.config.ModelDiscoveryResult
import com.auraos.tahir.live.AuraLiveForegroundService
import com.auraos.tahir.live.AuraRuntimeHub
import com.auraos.tahir.live.LiveConnectionState
import com.auraos.tahir.brain.FirebaseBrainSync
import com.auraos.tahir.swarm.FirebasePcBridge
import com.auraos.tahir.swarm.GoogleWorkspaceBridge
import com.auraos.tahir.swarm.SocialCreatorPipeline
import com.auraos.tahir.swarm.SocialDraftResult
import com.auraos.tahir.system.AuraUpdater
import com.auraos.tahir.system.AuraWakeWordService
import com.auraos.tahir.system.PermissionItemStatus
import com.auraos.tahir.system.PermissionManager
import com.auraos.tahir.system.ReleaseUpdateInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AuraViewModel(application: Application) : AndroidViewModel(application) {

    private val configStore = AuraConfigStore(application)
    private val memoryStore = AuraMemoryStore(application)

    private val _settings = MutableStateFlow(configStore.load())
    val settings: StateFlow<AuraSettings> = _settings.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionManager.inspectAll(application))
    val permissions: StateFlow<List<PermissionItemStatus>> = _permissions.asStateFlow()

    private val _discoveryState = MutableStateFlow<ModelDiscoveryResult?>(null)
    val discoveryState: StateFlow<ModelDiscoveryResult?> = _discoveryState.asStateFlow()

    private val _isTestingApi = MutableStateFlow(false)
    val isTestingApi: StateFlow<Boolean> = _isTestingApi.asStateFlow()

    private val _updateInfo = MutableStateFlow<ReleaseUpdateInfo?>(null)
    val updateInfo: StateFlow<ReleaseUpdateInfo?> = _updateInfo.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _isDownloadingUpdate = MutableStateFlow(false)
    val isDownloadingUpdate: StateFlow<Boolean> = _isDownloadingUpdate.asStateFlow()

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()

    private val _updateActionMsg = MutableStateFlow("")
    val updateActionMsg: StateFlow<String> = _updateActionMsg.asStateFlow()

    private val _pcBridgeTestMsg = MutableStateFlow("")
    val pcBridgeTestMsg: StateFlow<String> = _pcBridgeTestMsg.asStateFlow()

    private val _workspaceBridgeTestMsg = MutableStateFlow("")
    val workspaceBridgeTestMsg: StateFlow<String> = _workspaceBridgeTestMsg.asStateFlow()

    private val _creatorActionMsg = MutableStateFlow("")
    val creatorActionMsg: StateFlow<String> = _creatorActionMsg.asStateFlow()

    val socialDraft = AuraRuntimeHub.socialDraft
    val socialStageMsg = AuraRuntimeHub.socialStageMsg
    val isRunningSocial = AuraRuntimeHub.isRunningSocial

    private val _brainSyncStatus = MutableStateFlow("")
    val brainSyncStatus: StateFlow<String> = _brainSyncStatus.asStateFlow()

    private val _notes = MutableStateFlow(memoryStore.getNotes())
    val notes: StateFlow<List<AuraNote>> = _notes.asStateFlow()

    private val _tasks = MutableStateFlow(memoryStore.getTasks())
    val tasks: StateFlow<List<AuraTaskItem>> = _tasks.asStateFlow()

    private val _memories = MutableStateFlow(memoryStore.getMemories())
    val memories: StateFlow<List<AuraMemoryFact>> = _memories.asStateFlow()

    private val _skills = MutableStateFlow(memoryStore.getSkills())
    val skills: StateFlow<List<AuraCustomSkill>> = _skills.asStateFlow()

    private val _macros = MutableStateFlow(memoryStore.getMacros())
    val macros: StateFlow<List<AuraMacro>> = _macros.asStateFlow()

    val connectionState = AuraRuntimeHub.connectionState
    val activeModel = AuraRuntimeHub.activeModel
    val statusMessage = AuraRuntimeHub.statusMessage
    val inputAmplitude = AuraRuntimeHub.inputAmplitude
    val outputAmplitude = AuraRuntimeHub.outputAmplitude
    val isMuted = AuraRuntimeHub.isMuted
    val isVisionActive = AuraRuntimeHub.isVisionActive
    val txAudioCount = AuraRuntimeHub.txAudioCount
    val rxAudioCount = AuraRuntimeHub.rxAudioCount
    val transcript = AuraRuntimeHub.transcript
    val swarmTasks = AuraRuntimeHub.swarmTasks

    init {
        viewModelScope.launch {
            AuraRuntimeHub.brainVersion.collect {
                refreshBrainData()
            }
        }
        viewModelScope.launch {
            AuraRuntimeHub.settingsVersion.collect {
                _settings.value = configStore.load()
            }
        }
        if (_settings.value.wakeWordEnabled && PermissionManager.hasPermission(application, Manifest.permission.RECORD_AUDIO)) {
            AuraWakeWordService.start(application)
        }
        // Silent background update check on launch
        viewModelScope.launch {
            runCatching {
                val res = AuraUpdater.checkForUpdate(getApplication(), BuildConfig.UPDATE_REPO)
                if (res.available) {
                    _updateInfo.value = res
                }
            }
        }
    }

    fun refreshBrainData() {
        _notes.value = memoryStore.getNotes()
        _tasks.value = memoryStore.getTasks()
        _memories.value = memoryStore.getMemories()
        _skills.value = memoryStore.getSkills()
        _macros.value = memoryStore.getMacros()
    }

    private fun autoSyncBrainIfEnabled() {
        val current = _settings.value
        if (current.brainCloudSyncEnabled) {
            viewModelScope.launch {
                FirebaseBrainSync.pushBrain(current, memoryStore.exportBackupJson())
            }
        }
    }

    fun addNote(title: String, content: String) {
        if (content.isBlank()) return
        memoryStore.addNote(title, content)
        refreshBrainData()
        autoSyncBrainIfEnabled()
    }

    fun deleteNote(id: String) {
        memoryStore.deleteNote(id)
        refreshBrainData()
    }

    fun addTask(title: String) {
        if (title.isBlank()) return
        memoryStore.addTask(title)
        refreshBrainData()
        autoSyncBrainIfEnabled()
    }

    fun toggleTask(id: String) {
        memoryStore.toggleTask(id)
        refreshBrainData()
    }

    fun deleteTask(id: String) {
        memoryStore.deleteTask(id)
        refreshBrainData()
    }

    fun addMemory(fact: String) {
        if (fact.isBlank()) return
        memoryStore.addMemory(fact)
        refreshBrainData()
        autoSyncBrainIfEnabled()
    }

    fun deleteMemory(id: String) {
        memoryStore.deleteMemory(id)
        refreshBrainData()
    }

    fun addSkill(name: String, instruction: String) {
        if (name.isBlank() || instruction.isBlank()) return
        memoryStore.addSkill(name, instruction)
        refreshBrainData()
        autoSyncBrainIfEnabled()
    }

    fun toggleSkill(id: String) {
        memoryStore.toggleSkill(id)
        refreshBrainData()
    }

    fun deleteSkill(id: String) {
        memoryStore.deleteSkill(id)
        refreshBrainData()
    }

    fun refreshPermissions() {
        _permissions.value = PermissionManager.inspectAll(getApplication())
    }

    fun setOperationMode(mode: String) {
        val current = configStore.load()
        configStore.save(current.copy(operationMode = mode))
        _settings.value = configStore.load()
    }

    fun testPcBridge(customSettings: AuraSettings? = null) {
        viewModelScope.launch {
            _pcBridgeTestMsg.value = "Testing Firebase PC Bridge..."
            val target = customSettings ?: configStore.load()
            val (_, msg) = FirebasePcBridge.testConnection(target)
            _pcBridgeTestMsg.value = msg
        }
    }

    fun testWorkspaceBridge(customSettings: AuraSettings? = null) {
        viewModelScope.launch {
            _workspaceBridgeTestMsg.value = "Testing Google Workspace Bridge..."
            val target = customSettings ?: configStore.load()
            val (_, msg) = GoogleWorkspaceBridge.testConnection(target)
            _workspaceBridgeTestMsg.value = msg
        }
    }

    fun runSocialCreatorPipeline(niche: String, platform: String) {
        val st = configStore.load()
        if (niche.isNotBlank() && niche != st.creatorNiche) {
            configStore.save(st.copy(creatorNiche = niche.trim()))
            _settings.value = configStore.load()
        }
        viewModelScope.launch {
            _creatorActionMsg.value = ""
            AuraRuntimeHub.updateSocialState(true, "Launching Trend & Competitor Agents...", null)
            val (draft, msg) = SocialCreatorPipeline.generateViralPackage(niche, platform, configStore.load()) { stage ->
                AuraRuntimeHub.updateSocialState(true, stage, null)
            }
            AuraRuntimeHub.updateSocialState(false, msg, draft)
        }
    }

    fun approveSocialDraft(autoPublish: Boolean) {
        val draft = AuraRuntimeHub.socialDraft.value ?: return
        val st = configStore.load()
        viewModelScope.launch {
            // Always save to local Neural Brain Notes first
            memoryStore.addNote("[${draft.platform}] ${draft.viralTopic}", draft.toDocumentBody())
            refreshBrainData()
            autoSyncBrainIfEnabled()

            // Also save to Google Docs + Sheets if Workspace Bridge is configured
            var cloudNote = "Saved to Neural Brain Notes."
            if (GoogleWorkspaceBridge.isConfigured(st)) {
                _creatorActionMsg.value = "Saving approved script to Google Docs & Sheets..."
                val (docOk, docMsg) = GoogleWorkspaceBridge.createDoc(
                    st,
                    "AURA Reel - ${draft.viralTopic}",
                    draft.toDocumentBody()
                )
                GoogleWorkspaceBridge.appendSheetRow(
                    st,
                    "AURA_Social_Pipeline",
                    listOf(
                        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date()),
                        draft.platform,
                        draft.niche,
                        draft.viralTopic,
                        draft.hooks.firstOrNull()?.hookText.orEmpty(),
                        if (autoPublish) "APPROVED_AUTO_PUBLISH" else "APPROVED_DRAFT"
                    )
                )
                cloudNote = if (docOk) "Saved to Google Docs & Sheets! $docMsg" else "Saved locally. Docs note: $docMsg"
            }

            if (autoPublish) {
                val publishGoal = "Open ${draft.platform} and prepare a new post with caption: ${draft.caption} ${draft.hashtags}"
                dispatchManualSwarm(publishGoal)
                _creatorActionMsg.value = "Approved! $cloudNote Swarm Auto-Publish dispatched."
            } else {
                _creatorActionMsg.value = "Approved! $cloudNote"
            }
        }
    }

    fun dismissSocialDraft() {
        AuraRuntimeHub.clearSocialDraft()
        _creatorActionMsg.value = ""
    }

    fun saveSettings(updated: AuraSettings) {
        configStore.save(updated)
        val reloaded = configStore.load()
        _settings.value = reloaded
        val ctx = getApplication<Application>()
        if (reloaded.wakeWordEnabled && PermissionManager.hasPermission(ctx, Manifest.permission.RECORD_AUDIO)) {
            AuraWakeWordService.start(ctx)
        } else {
            AuraWakeWordService.stop(ctx)
        }
    }

    fun testAndDiscoverModels(apiKey: String) {
        viewModelScope.launch {
            _isTestingApi.value = true
            _discoveryState.value = ModelDiscoveryClient.discoverModels(apiKey)
            _isTestingApi.value = false
        }
    }

    fun toggleLiveCore(onNeedMicPermission: () -> Unit, onNeedApiKey: () -> Unit) {
        val ctx = getApplication<Application>()
        val state = connectionState.value

        if (state == LiveConnectionState.LIVE_LISTENING ||
            state == LiveConnectionState.LIVE_THINKING ||
            state == LiveConnectionState.LIVE_SPEAKING ||
            state == LiveConnectionState.CONNECTING
        ) {
            AuraLiveForegroundService.stopLive(ctx)
            return
        }

        val currentSettings = configStore.load()
        _settings.value = currentSettings
        if (currentSettings.apiKey.isBlank()) {
            onNeedApiKey()
            return
        }
        if (!PermissionManager.hasPermission(ctx, Manifest.permission.RECORD_AUDIO)) {
            onNeedMicPermission()
            return
        }
        AuraLiveForegroundService.startLive(ctx)
    }

    fun toggleMute() {
        AuraLiveForegroundService.toggleMute(getApplication())
    }

    fun toggleVision(onNeedCameraPermission: () -> Unit) {
        val ctx = getApplication<Application>()
        if (!PermissionManager.hasPermission(ctx, Manifest.permission.CAMERA)) {
            onNeedCameraPermission()
            return
        }
        AuraLiveForegroundService.toggleVision(ctx)
    }

    fun sendQuickText(text: String) {
        AuraLiveForegroundService.sendText(getApplication(), text)
    }

    fun checkForAppUpdate(repoInput: String) {
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            _updateActionMsg.value = ""
            _updateInfo.value = AuraUpdater.checkForUpdate(getApplication(), repoInput)
            _isCheckingUpdate.value = false
        }
    }

    fun installAvailableUpdate() {
        val info = _updateInfo.value ?: return
        if (!info.available) return
        viewModelScope.launch {
            _isDownloadingUpdate.value = true
            _downloadProgress.value = 0f
            val (_, msg) = AuraUpdater.downloadAndInstallApk(getApplication(), info) { prog ->
                _downloadProgress.value = prog
            }
            _updateActionMsg.value = msg
            _isDownloadingUpdate.value = false
        }
    }


    fun addMacro(name: String, goalPrompt: String) {
        if (name.isBlank() || goalPrompt.isBlank()) return
        memoryStore.addMacro(name, goalPrompt)
        refreshBrainData()
    }

    fun deleteMacro(id: String) {
        memoryStore.deleteMacro(id)
        refreshBrainData()
    }

    fun dispatchManualSwarm(goal: String) {
        if (goal.isBlank()) return
        AuraLiveForegroundService.dispatchManualSwarm(getApplication(), goal)
    }

    fun testBrainCloud(customSettings: AuraSettings? = null) {
        viewModelScope.launch {
            _brainSyncStatus.value = "Testing Neural Brain Cloud..."
            val (_, msg) = FirebaseBrainSync.testConnection(customSettings ?: configStore.load())
            _brainSyncStatus.value = msg
        }
    }

    fun pushBrainToCloud(customSettings: AuraSettings? = null) {
        viewModelScope.launch {
            _brainSyncStatus.value = "Syncing to Firebase Cloud..."
            val (_, msg) = FirebaseBrainSync.pushBrain(customSettings ?: configStore.load(), memoryStore.exportBackupJson())
            _brainSyncStatus.value = msg
        }
    }

    fun pullBrainFromCloud(customSettings: AuraSettings? = null) {
        viewModelScope.launch {
            _brainSyncStatus.value = "Pulling from Firebase Cloud..."
            val (ok, payload) = FirebaseBrainSync.pullBrain(customSettings ?: configStore.load())
            if (ok) {
                val (impOk, impMsg) = memoryStore.importBackupJson(payload)
                if (impOk) refreshBrainData()
                _brainSyncStatus.value = impMsg
            } else {
                _brainSyncStatus.value = payload
            }
        }
    }

    fun exportBackupJson(): String = memoryStore.exportBackupJson()

    fun importBackupJson(json: String): Pair<Boolean, String> {
        val res = memoryStore.importBackupJson(json)
        if (res.first) refreshBrainData()
        return res
    }

    fun cancelAllSwarmTasks() {
        AuraLiveForegroundService.cancelSwarm(getApplication())
    }
}
