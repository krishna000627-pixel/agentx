package dev.agentx.swarkatha

import android.Manifest
import android.app.Application
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.agentx.swarkatha.ui.screens.AboutScreen
import dev.agentx.swarkatha.ui.screens.GlossaryScreen
import dev.agentx.swarkatha.ui.screens.HomeScreen
import dev.agentx.swarkatha.ui.screens.NovelDetailsScreen
import dev.agentx.swarkatha.ui.screens.NovelScreen
import dev.agentx.swarkatha.ui.screens.PlayerScreen
import dev.agentx.swarkatha.ui.screens.ReaderHomeScreen
import dev.agentx.swarkatha.ui.screens.ReaderNovelScreen
import dev.agentx.swarkatha.ui.screens.ReaderScreen
import dev.agentx.swarkatha.ui.screens.SettingsAudioScreen
import dev.agentx.swarkatha.ui.screens.SettingsCrashLogScreen
import dev.agentx.swarkatha.ui.screens.SettingsHubScreen
import dev.agentx.swarkatha.ui.screens.SettingsPlaybackScreen
import dev.agentx.swarkatha.ui.screens.SettingsSystemScreen
import dev.agentx.swarkatha.ui.screens.SettingsVoicesScreen
import dev.agentx.swarkatha.ui.theme.DivyaAmarTheme
import dev.agentx.swarkatha.ui.theme.ObsidianBg
import kotlinx.coroutines.flow.MutableSharedFlow

sealed interface SwarKathaRoute {
    data object Home : SwarKathaRoute
    data object Novel : SwarKathaRoute
    data object Player : SwarKathaRoute
    data object Reader : SwarKathaRoute
    data class Glossary(val initialTab: Int = 0) : SwarKathaRoute
    data object NovelDetails : SwarKathaRoute
    data object Settings : SwarKathaRoute
    data object SettingsVoices : SwarKathaRoute
    data object SettingsAudio : SwarKathaRoute
    data object SettingsPlayback : SwarKathaRoute
    data object SettingsSystem : SwarKathaRoute
    data object SettingsCrashLog : SwarKathaRoute
    data object About : SwarKathaRoute
}

/**
 * Process-level holder keeping Swar Katha's audio engine, voices, BGM/SFX, and
 * notification service 100% alive even when the UI is closed/unmounted (low RAM on 4 GB phones).
 */
object SwarKathaHolder {
    @Volatile
    private var vmRef: PlayerViewModel? = null
    private var pausedByExternalAudio = false

    fun getOrCreate(application: Application): PlayerViewModel {
        vmRef?.let { return it }
        return synchronized(this) {
            vmRef ?: PlayerViewModel(application).also { vmRef = it }
        }
    }

    fun getOrNull(): PlayerViewModel? = vmRef

    /** Politely pauses narration when AgentX starts a voice call or recording (never on normal text chat). */
    fun pauseForExternalAudio() {
        val vm = vmRef ?: return
        if (vm.state.value.isPlaying) {
            pausedByExternalAudio = true
            vm.togglePlayPause()
        }
    }

    fun resumeAfterExternalAudio() {
        if (!pausedByExternalAudio) return
        pausedByExternalAudio = false
        val vm = vmRef ?: return
        if (!vm.state.value.isPlaying) vm.togglePlayPause()
    }
}

/**
 * Native AgentX-themed Swar Katha tool screen.
 * Closing or switching to Chat/Gallery NEVER stops background playback or notification controls.
 */
@Composable
fun SwarKathaToolHost(
    isVisible: Boolean,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as Application }
    val vm = remember(app) { SwarKathaHolder.getOrCreate(app) }
    val state by vm.state.collectAsState()
    val volumeScrollEvents = remember { MutableSharedFlow<Int>(extraBufferCapacity = 4) }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            vm.refreshBatteryStatus()
        } else {
            vm.persistPlaybackPositionNow()
            vm.keepWarmAndPreloadNextOnUiExit()
        }
    }

    DivyaAmarTheme(appTheme = state.appTheme) {
        val snackbarHostState = remember { SnackbarHostState() }
        val novelListStates = remember { mutableStateMapOf<String, LazyListState>() }
        val novelListState = state.selectedAlbumId?.let { id ->
            novelListStates.getOrPut(id) { LazyListState() }
        } ?: rememberLazyListState()

        val backStack = remember { mutableStateListOf<SwarKathaRoute>(SwarKathaRoute.Home) }
        val currentRoute = backStack.lastOrNull() ?: SwarKathaRoute.Home

        fun navigate(route: SwarKathaRoute) {
            if (backStack.lastOrNull() != route) backStack.add(route)
        }

        fun pop() {
            if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) else onClose()
        }

        BackHandler(enabled = isVisible) { pop() }

        var pendingBgmGroup by remember { mutableStateOf("calm") }

        LaunchedEffect(state.toastMessage) {
            val msg = state.toastMessage
            if (!msg.isNullOrBlank()) {
                snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
                vm.clearToast()
            }
        }

        val notifPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { }

        LaunchedEffect(Unit) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val importNewPackLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) vm.importPack(uris, intoCurrentAlbum = false)
        }
        val updatePackLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) vm.updateActiveAlbumFromZip(uri)
        }
        val addFilesToAlbumLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) vm.importPack(uris, intoCurrentAlbum = true)
        }
        val importGlossaryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) vm.importGlossaryEntriesFromUri(uri)
        }
        val bgmGroupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) vm.importBgmToGroup(pendingBgmGroup, uris)
        }
        val coverPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) vm.updateAlbumCover(uri)
        }
        val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            if (uri != null) vm.exportBackup(uri)
        }
        val restoreBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) vm.restoreBackup(uri)
        }

        val bottomSpace = dev.agentx.ui.components.LocalBottomSpace.current
        val colors = MaterialTheme.colorScheme
        val dark = dev.agentx.theme.isAppInDarkTheme()
        val glowPrimary = colors.primary.copy(alpha = if (dark) 0.16f else 0.09f)
        val glowSecondary = dev.agentx.theme.AppColors.accentAlt.copy(alpha = if (dark) 0.10f else 0.05f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.surface)
        ) {
            // Soft ambient radial glow matching Mission Hall's liquid-glass canvas
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowPrimary, Color.Transparent),
                        center = Offset(size.width * 0.22f, size.height * 0.14f),
                        radius = size.width * 0.9f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowSecondary, Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.30f),
                        radius = size.width * 0.75f
                    )
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(bottom = bottomSpace)
            ) {
            AnimatedContent(
                targetState = currentRoute,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "swarkatha_route"
            ) { route ->
                when (route) {
                    SwarKathaRoute.Home -> if (state.readerModeEnabled) {
                        ReaderHomeScreen(
                            state = state,
                            onImportNewPack = { importNewPackLauncher.launch(arrayOf("*/*")) },
                            onOpenSettings = { navigate(SwarKathaRoute.Settings) },
                            onSetHomeSort = { vm.setHomeSortOrder(it) },
                            onOpenBook = { album ->
                                if (state.selectedAlbumId != album.id) vm.selectAlbum(album.id)
                                navigate(SwarKathaRoute.Novel)
                            },
                            onOpenBookDetails = { album ->
                                if (state.selectedAlbumId != album.id) vm.selectAlbum(album.id)
                                navigate(SwarKathaRoute.NovelDetails)
                            },
                            onUpdateAlbumZip = { album ->
                                if (state.selectedAlbumId != album.id) vm.selectAlbum(album.id)
                                updatePackLauncher.launch(arrayOf("application/zip", "*/*"))
                            },
                            onDeleteAlbum = { vm.deleteAlbum(it.id) },
                            onContinueReading = { if (state.currentChapter != null) navigate(SwarKathaRoute.Reader) }
                        )
                    } else {
                        HomeScreen(
                            state = state,
                            onImportNewPack = { importNewPackLauncher.launch(arrayOf("*/*")) },
                            onOpenSettings = { navigate(SwarKathaRoute.Settings) },
                            onSetHomeSort = { vm.setHomeSortOrder(it) },
                            onOpenNovel = { album ->
                                if (state.selectedAlbumId != album.id) vm.selectAlbum(album.id)
                                navigate(SwarKathaRoute.Novel)
                            },
                            onOpenNovelDetails = { album ->
                                if (state.selectedAlbumId != album.id) vm.selectAlbum(album.id)
                                navigate(SwarKathaRoute.NovelDetails)
                            },
                            onUpdateAlbumZip = { album ->
                                if (state.selectedAlbumId != album.id) vm.selectAlbum(album.id)
                                updatePackLauncher.launch(arrayOf("application/zip", "*/*"))
                            },
                            onDeleteAlbum = { vm.deleteAlbum(it.id) },
                            onResumePlayer = { if (state.currentChapter != null) navigate(SwarKathaRoute.Player) }
                        )
                    }

                    SwarKathaRoute.Novel -> if (state.readerModeEnabled) {
                        ReaderNovelScreen(
                            state = state,
                            listState = novelListState,
                            onBack = { pop() },
                            onSearchChange = { vm.updateSearch(it) },
                            onSelectChapter = { ch ->
                                vm.selectChapter(ch.id, startPlaying = false)
                                navigate(SwarKathaRoute.Reader)
                            },
                            onMarkChapterCompleted = { vm.markChapterCompleted(it.id) },
                            onResetChapterProgress = { vm.resetChapterProgress(it.id) },
                            onSetSortOrder = { vm.setChapterSortOrder(it) },
                            onOpenGlossary = { navigate(SwarKathaRoute.Glossary(state.lastGlossaryTab)) },
                            onOpenDetails = { navigate(SwarKathaRoute.NovelDetails) },
                            onUpdateAlbumZip = { updatePackLauncher.launch(arrayOf("application/zip", "*/*")) },
                            onContinueReading = { if (state.currentChapter != null) navigate(SwarKathaRoute.Reader) }
                        )
                    } else {
                        NovelScreen(
                            state = state,
                            listState = novelListState,
                            onBack = { pop() },
                            onSearchChange = { vm.updateSearch(it) },
                            onSelectChapter = { ch ->
                                vm.selectChapter(ch.id, startPlaying = true)
                                navigate(SwarKathaRoute.Player)
                            },
                            onMarkChapterCompleted = { vm.markChapterCompleted(it.id) },
                            onResetChapterProgress = { vm.resetChapterProgress(it.id) },
                            onSetSortOrder = { vm.setChapterSortOrder(it) },
                            onOpenReader = { if (state.currentChapter != null) navigate(SwarKathaRoute.Reader) },
                            onOpenGlossary = { navigate(SwarKathaRoute.Glossary(state.lastGlossaryTab)) },
                            onOpenDetails = { navigate(SwarKathaRoute.NovelDetails) },
                            onUpdateAlbumZip = { updatePackLauncher.launch(arrayOf("application/zip", "*/*")) },
                            onResumeClick = { if (state.currentChapter != null) navigate(SwarKathaRoute.Player) }
                        )
                    }

                    SwarKathaRoute.Player -> PlayerScreen(
                        state = state,
                        onTogglePlay = { vm.togglePlayPause() },
                        onPrevLine = { vm.prevLine() },
                        onNextLine = { vm.nextLine() },
                        onSkipLines = { vm.skipLines(it) },
                        onPrevChapter = { vm.prevChapter() },
                        onNextChapter = { vm.nextChapter() },
                        onSelectChapter = { vm.selectChapter(it.id, startPlaying = true) },
                        onSeekLine = { vm.seekToLine(it) },
                        onOpenGlossary = { navigate(SwarKathaRoute.Glossary(state.lastGlossaryTab)) },
                        onOpenSettings = { navigate(SwarKathaRoute.Settings) },
                        onCycleSpeed = { vm.cycleGlobalSpeed() },
                        onResetSpeed = { vm.resetSpeedToOne() },
                        onToggleRepeatLine = { vm.toggleRepeatLine() },
                        onCycleSleepTimer = { vm.cycleSleepTimer() },
                        onAdjustScriptFont = { vm.adjustScriptFontSize(it) },
                        onPreloadNow = { vm.triggerPreload2Chapters() },
                        onBackToLibrary = { pop() },
                        onToast = { vm.showToast(it) }
                    )

                    SwarKathaRoute.Reader -> ReaderScreen(
                        state = state,
                        volumeScrollEvents = volumeScrollEvents,
                        onBack = { pop() },
                        onSeekLine = { idx -> vm.updateReadingLineOnly(idx) },
                        onSelectChapter = { ch -> vm.selectChapter(ch.id, startPlaying = false) },
                        onPrevChapter = {
                            val idx = state.chapters.indexOfFirst { it.id == state.currentChapterId }
                            if (idx > 0) vm.selectChapter(state.chapters[idx - 1].id, startPlaying = false)
                        },
                        onNextChapter = {
                            val idx = state.chapters.indexOfFirst { it.id == state.currentChapterId }
                            if (idx >= 0 && idx < state.chapters.lastIndex) {
                                vm.selectChapter(state.chapters[idx + 1].id, startPlaying = false)
                            }
                        },
                        onMarkChapterRead = { vm.markChapterCompleted(it.id) },
                        onOpenGlossary = { navigate(SwarKathaRoute.Glossary(state.lastGlossaryTab)) },
                        onThemeChange = { vm.setReaderTheme(it) },
                        onFontSizeChange = { vm.setReaderFontSizeSp(it) },
                        onLineSpacingChange = { vm.setReaderLineSpacing(it) },
                        onMarginChange = { vm.setReaderMarginDp(it) },
                        onParagraphGapChange = { vm.setReaderParagraphGapDp(it) },
                        onUseSerifChange = { vm.setReaderUseSerif(it) },
                        onJustifyTextChange = { vm.setReaderJustifyText(it) },
                        onIndentParagraphsChange = { vm.setReaderIndentParagraphs(it) },
                        onUnderlineGlossaryChange = { vm.setReaderUnderlineGlossary(it) },
                        onShowSpeakersChange = { vm.setReaderShowSpeakers(it) },
                        onVolumeScrollChange = { vm.setReaderVolumeScroll(it) },
                        onFocusRulerChange = { vm.setReaderFocusRuler(it) },
                        onBrightnessChange = { vm.setReaderBrightness(it) },
                        onKeepScreenOnChange = { vm.setReaderKeepScreenOn(it) },
                        onExtraDimChange = { vm.setReaderExtraDim(it) },
                        onToast = { vm.showToast(it) }
                    )

                    is SwarKathaRoute.Glossary -> GlossaryScreen(
                        state = state,
                        initialTab = route.initialTab,
                        initialSort = state.lastGlossarySort,
                        onTabChanged = { vm.setLastGlossaryTab(it) },
                        onSortChanged = { vm.setLastGlossarySort(it) },
                        onBack = { pop() },
                        onScanAlbum = { vm.scanActiveAlbum() },
                        onFixAlbum = { vm.fixActiveAlbum() },
                        onApplyGlossaryLiveChange = { vm.updateApplyGlossaryLive(it) },
                        onSpoilerSafeChange = { vm.setSpoilerSafeGlossary(it) },
                        onHideEmptyCategoriesChange = { vm.setHideEmptyGlossaryCategories(it) },
                        onTogglePinEntry = { vm.togglePinGlossaryEntry(it) },
                        onAddGlossaryRule = { f, r -> vm.addGlossaryRule(f, r) },
                        onUpdateGlossaryRule = { old, f, r -> vm.updateGlossaryRule(old, f, r) },
                        onRemoveGlossaryRule = { vm.removeGlossaryRule(it) },
                        onResetGlossaryRules = { vm.resetGlossaryRulesToDefault() },
                        onImportBulkRules = { vm.importBulkGlossaryRules(it) },
                        onImportGlossaryFileClick = { importGlossaryLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        onFindTermMatchesAsync = { q, a, cb -> vm.findTermMatchesAsync(q, a, cb) },
                        onJumpToMatch = { chId, lineIdx ->
                            vm.jumpToMatch(chId, lineIdx, startPlaying = false)
                            navigate(if (state.readerModeEnabled) SwarKathaRoute.Reader else SwarKathaRoute.Player)
                        },
                        onAddChaptersClick = { addFilesToAlbumLauncher.launch(arrayOf("*/*")) },
                        onCopyToast = { vm.showToast(it) }
                    )

                    SwarKathaRoute.NovelDetails -> NovelDetailsScreen(
                        state = state,
                        onBack = { pop() },
                        onUpdateAlbumMeta = { t, a, d -> vm.updateAlbumMeta(t, a, d) },
                        onPickCover = { coverPickerLauncher.launch("image/*") },
                        onHideGlossaryChange = { vm.setHideGlossaryForAlbum(it) },
                        onCustomVoiceProfileChange = { vm.setUseCustomVoiceProfile(it) },
                        onMarkRangeCompleted = { fromEp, toEp -> vm.markChapterRangeCompleted(fromEp, toEp) },
                        onResetAllProgress = { vm.resetAllChapterProgress() },
                        onUpdateAlbumZip = { updatePackLauncher.launch(arrayOf("application/zip", "*/*")) },
                        onAddFilesToAlbum = { addFilesToAlbumLauncher.launch(arrayOf("*/*")) },
                        onOpenGlossary = { navigate(SwarKathaRoute.Glossary(state.lastGlossaryTab)) },
                        onOpenVoices = { navigate(SwarKathaRoute.SettingsVoices) },
                        onClearChapterNames = { vm.clearChapterNamesForActiveAlbum() },
                        onDeleteAlbum = {
                            state.selectedAlbumId?.let { vm.deleteAlbum(it) }
                            backStack.clear()
                            backStack.add(SwarKathaRoute.Home)
                        }
                    )

                    SwarKathaRoute.Settings -> SettingsHubScreen(
                        state = state,
                        onBack = { pop() },
                        onAppThemeChange = { vm.setAppTheme(it) },
                        onReaderModeChange = { vm.setReaderModeEnabled(it) },
                        onOpenVoices = { navigate(SwarKathaRoute.SettingsVoices) },
                        onOpenAudio = { navigate(SwarKathaRoute.SettingsAudio) },
                        onOpenPlayback = { navigate(SwarKathaRoute.SettingsPlayback) },
                        onOpenSystem = { navigate(SwarKathaRoute.SettingsSystem) },
                        onOpenCrashLog = { navigate(SwarKathaRoute.SettingsCrashLog) },
                        onOpenAbout = { navigate(SwarKathaRoute.About) }
                    )

                    SwarKathaRoute.SettingsVoices -> SettingsVoicesScreen(
                        state = state,
                        onBack = { pop() },
                        onCustomVoiceProfileChange = { vm.setUseCustomVoiceProfile(it) },
                        onApplyPreset = { vm.applyVoicePreset(it) },
                        onUpdateCast = { role, cfg -> vm.updateCastConfig(role, cfg) },
                        onResetCastRole = { vm.resetCastRole(it) },
                        onTestSingleVoice = { vm.testSingleVoice(it) },
                        onTestThreeVoices = { vm.testThreeVoices() }
                    )

                    SwarKathaRoute.SettingsAudio -> SettingsAudioScreen(
                        state = state,
                        onBack = { pop() },
                        onSetSleepTimerMinutes = { vm.setSleepTimerMinutes(it) },
                        onBgmEnabledChange = { vm.updateBgmEnabled(it) },
                        onBgmVolumeChange = { vm.updateBgmVolume(it) },
                        onSfxEnabledChange = { vm.updateSfxEnabled(it) },
                        onPreviewBgmGroup = { vm.previewBgmGroup(it) },
                        onStopBgmPreview = { vm.stopBgmPreview() },
                        onPreviewSfxCue = { vm.previewSfxCue(it) },
                        onImportBgmGroup = { grp ->
                            pendingBgmGroup = grp
                            bgmGroupLauncher.launch(arrayOf("audio/*", "*/*"))
                        }
                    )

                    SwarKathaRoute.SettingsPlayback -> SettingsPlaybackScreen(
                        state = state,
                        onBack = { pop() },
                        onAudioFocusChange = { vm.setAudioFocusEnabled(it) },
                        onHeadsetPauseChange = { vm.setHeadsetPauseEnabled(it) },
                        onApplyGlossaryLiveChange = { vm.updateApplyGlossaryLive(it) },
                        onAutoNextChapterChange = { vm.updateAutoNextChapter(it) },
                        onLinePauseMsChange = { vm.updateLinePauseMs(it) },
                        onToggleRepeatLine = { vm.toggleRepeatLine() },
                        onSpoilerSafeChange = { vm.setSpoilerSafeGlossary(it) },
                        onHideEmptyCategoriesChange = { vm.setHideEmptyGlossaryCategories(it) },
                        onScriptTapLookupChange = { vm.setScriptTapLookupEnabled(it) }
                    )

                    SwarKathaRoute.SettingsSystem -> SettingsSystemScreen(
                        state = state,
                        onBack = { pop() },
                        onOpenBatterySettings = { vm.openBatteryOptimizationSettings(context) },
                        onWakeLockEnabledChange = { vm.setWakeLockEnabled(it) },
                        onPreloadEnabledChange = { vm.setPreloadEnabled(it) },
                        onPreloadCacheCapChange = { vm.setPreloadCacheCapMb(it) },
                        onTriggerPreload2 = { vm.triggerPreload2Chapters() },
                        onClearCache = { vm.clearPreloadBufferManually() },
                        onExportBackup = { exportBackupLauncher.launch("SwarKatha_Backup.zip") },
                        onRestoreBackup = { restoreBackupLauncher.launch(arrayOf("application/zip", "*/*")) },
                        onOpenGlossaryAlways = { navigate(SwarKathaRoute.Glossary(state.lastGlossaryTab)) }
                    )

                    SwarKathaRoute.SettingsCrashLog -> SettingsCrashLogScreen(
                        crashLog = state.lastCrashLog,
                        onBack = { pop() },
                        onClearCrashLog = { vm.clearCrashLog() },
                        onCopyToast = { vm.showToast(it) }
                    )

                    SwarKathaRoute.About -> AboutScreen(
                        versionName = "28.0.0",
                        onBack = { pop() },
                        onToast = { vm.showToast(it) }
                    )
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
            )
            }
        }
    }
}
