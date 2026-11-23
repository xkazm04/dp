package io.github.xkazm04.dp.state

import android.content.Context
import io.github.xkazm04.dp.contract.morning.MorningCard
import io.github.xkazm04.dp.data.KettleBundle
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The one place every container reads and writes: one focus, one lens, one decision queue, one playback clock. */
data class Focus(val roomId: String, val tileId: String? = null)

/** The sample scan replayed: the line sweeps left to right; pins rise behind it. */
data class ScanPlayback(val progress: Float = 0f, val running: Boolean = false) {
    val started: Boolean get() = running || progress > 0f
}

object BlueprintStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _site = MutableStateFlow<Site?>(null)
    val site: StateFlow<Site?> = _site.asStateFlow()

    private val _lens = MutableStateFlow("general")
    val lens: StateFlow<String> = _lens.asStateFlow()

    private val _focus = MutableStateFlow<Focus?>(null)
    val focus: StateFlow<Focus?> = _focus.asStateFlow()

    private val _decided = MutableStateFlow<Map<String, Verdict>>(emptyMap())
    val decided: StateFlow<Map<String, Verdict>> = _decided.asStateFlow()

    private val _scan = MutableStateFlow(ScanPlayback())
    val scan: StateFlow<ScanPlayback> = _scan.asStateFlow()

    private val _standup = MutableStateFlow(0)
    val standup: StateFlow<Int> = _standup.asStateFlow()

    /** True while the stand-up stage is open; the windows hide for it and come back when it closes. */
    private val _stageOpen = MutableStateFlow(false)
    val stageOpen: StateFlow<Boolean> = _stageOpen.asStateFlow()

    private var scanJob: Job? = null

    fun setStageOpen(open: Boolean) { _stageOpen.value = open }

    /**
     * Ids of the windows minimized for the stage. The stage restores them before it closes: a minimized window draws no
     * frames, so it cannot run the code that would bring itself back.
     */
    var hiddenForStage: List<String> = emptyList()

    /** Loads the bundled sample once per process. Every container calls it; only the first call reads. */
    fun init(context: Context) {
        if (_site.value == null) _site.value = Site(KettleBundle.load(context.applicationContext.assets))
    }

    /** For tests: start from a parsed bundle and a clean state. */
    fun reset(site: Site?) {
        scanJob?.cancel()
        _site.value = site
        _lens.value = "general"
        _focus.value = null
        _decided.value = emptyMap()
        _scan.value = ScanPlayback()
        _standup.value = 0
    }

    fun setLens(id: String) { _lens.value = id }

    fun focusRoom(roomId: String?) { _focus.value = roomId?.let { Focus(it) } }

    fun focusTile(tileId: String) {
        val room = _site.value?.roomOfTile(tileId) ?: return
        _focus.value = Focus(room, tileId)
    }

    /** The decision the card shows: the first in deck order not yet answered. */
    fun currentDecision(site: Site?, decided: Map<String, Verdict>): MorningCard? =
        site?.decisionCards?.firstOrNull { it.decision!!.proposal !in decided }

    fun decide(card: MorningCard, verdict: Verdict) {
        val proposal = card.decision?.proposal ?: return
        _decided.update { it + (proposal to verdict) }
        _site.value?.roomOfCard(card)?.let { room ->
            _focus.value = Focus(room, card.place?.target?.id?.takeIf { _site.value?.tile(it) != null })
        }
    }

    fun runScan(durationMs: Long = 6000L) {
        scanJob?.cancel()
        scanJob = scope.launch {
            val frames = 120
            for (i in 0..frames) {
                _scan.value = ScanPlayback(progress = i / frames.toFloat(), running = i < frames)
                delay(durationMs / frames)
            }
        }
    }

    fun standupStep(delta: Int, count: Int) { _standup.update { (it + delta).coerceIn(0, (count - 1).coerceAtLeast(0)) } }

    fun standupReset() { _standup.value = 0 }
}
