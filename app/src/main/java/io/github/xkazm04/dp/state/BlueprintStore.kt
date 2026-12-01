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
import kotlinx.coroutines.launch

/**
 * Where you are in the building. Four levels: the whole site (null), a wing, a room in it, and a feature in that room,
 * which opens its sheet.
 */
data class Focus(val wingId: String, val roomId: String? = null, val tileId: String? = null)

/** The sample scan replayed under one lens: the line sweeps left to right, and trouble shows up behind it. */
data class ScanPlayback(val progress: Float = 0f, val running: Boolean = false, val lens: String = "general") {
    val started: Boolean get() = running || progress > 0f

    /** How far the readings are revealed under [lens]: all of them, unless a scan under that lens is running. */
    fun revealed(lens: String): Float = if (running && lens == this.lens) progress else 1f
}

/** Glim's state, which the lamp shows: resting, reading the site, talking, or warning. */
enum class Mood { IDLE, SCANNING, SPEAKING, ALERT }

/** One line from Glim. [seq] tells two equal lines apart, so saying the same thing twice still shows. */
data class GlimLine(val text: String, val mood: Mood, val seq: Int = 0)

/**
 * The one place every container reads and writes: one focus, one lens, one decision queue, one playback clock. The
 * session is one [Session] value moved by its pure transitions. The store holds it, runs the replay clock, and publishes
 * each part as its own flow, so a container recomposes only on what it reads.
 */
object BlueprintStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _site = MutableStateFlow<Site?>(null)
    val site: StateFlow<Site?> = _site.asStateFlow()

    private val _session = MutableStateFlow(Session())
    val session: StateFlow<Session> = _session.asStateFlow()

    /** What replays: nothing, the tour, the night or the scan. One at a time. */
    private val _mode = MutableStateFlow<Mode>(Mode.Idle)
    val mode: StateFlow<Mode> = _mode.asStateFlow()

    private val _lens = MutableStateFlow("general")
    val lens: StateFlow<String> = _lens.asStateFlow()

    private val _focus = MutableStateFlow<Focus?>(null)
    val focus: StateFlow<Focus?> = _focus.asStateFlow()

    private val _decided = MutableStateFlow<Map<String, Verdict>>(emptyMap())
    val decided: StateFlow<Map<String, Verdict>> = _decided.asStateFlow()

    /** Deferred proposals, in the order they were deferred: the back of the queue. */
    private val _deferred = MutableStateFlow<List<String>>(emptyList())
    val deferred: StateFlow<List<String>> = _deferred.asStateFlow()

    /** The scan running, or else the last one that ran: its pins stay whatever replays next. */
    private val _scan = MutableStateFlow(ScanPlayback())
    val scan: StateFlow<ScanPlayback> = _scan.asStateFlow()

    private val _standup = MutableStateFlow(0)
    val standup: StateFlow<Int> = _standup.asStateFlow()

    private val _glim = MutableStateFlow(GlimLine("", Mood.IDLE))
    val glim: StateFlow<GlimLine> = _glim.asStateFlow()

    /** The tour step on show, or null when no tour runs. */
    private val _tour = MutableStateFlow<Int?>(null)
    val tour: StateFlow<Int?> = _tour.asStateFlow()

    /** The past snapshot on show, by id, or null for today. */
    private val _at = MutableStateFlow<String?>(null)
    val at: StateFlow<String?> = _at.asStateFlow()

    /**
     * Baseline compare: with a past snapshot chosen, show today and mark what got better or worse since, instead of
     * showing the past itself.
     */
    private val _compare = MutableStateFlow(false)
    val compare: StateFlow<Boolean> = _compare.asStateFlow()

    /** The event of the night on show while the swarm's night replays, or null. */
    private val _night = MutableStateFlow<Int?>(null)
    val night: StateFlow<Int?> = _night.asStateFlow()

    /** The decision whose approval the plan previews, before any verdict, or null. */
    private val _preview = MutableStateFlow<String?>(null)
    val preview: StateFlow<String?> = _preview.asStateFlow()

    /** True while the stand-up stage is open; the windows hide for it and come back when it closes. */
    private val _stageOpen = MutableStateFlow(false)
    val stageOpen: StateFlow<Boolean> = _stageOpen.asStateFlow()

    /** The clock of the scan or the night; starting any replay cancels it. */
    private var replayJob: Job? = null

    fun setStageOpen(open: Boolean) { _stageOpen.value = open }

    /**
     * Ids of the windows minimized for the stage. The stage restores them before it closes: a minimized window draws no
     * frames, so it cannot run the code that would bring itself back.
     */
    var hiddenForStage: List<String> = emptyList()

    /** Moves the session to [next] and publishes every part of it. A part that did not change does not emit. */
    private fun commit(next: Session) {
        _session.value = next
        _mode.value = next.mode
        _lens.value = next.lens
        _focus.value = next.focus
        _decided.value = next.decided
        _deferred.value = next.deferred
        _scan.value = next.scan
        _standup.value = next.standup
        _glim.value = next.glim
        _tour.value = next.tour
        _at.value = next.at
        _compare.value = next.compare
        _night.value = next.night
        _preview.value = next.preview
    }

    private inline fun move(transition: (Session) -> Session) = commit(transition(_session.value))

    /** A transition that needs the site: nothing happens before the sample is loaded. */
    private inline fun moveOn(transition: (Session, Site) -> Session) {
        val site = _site.value ?: return
        commit(transition(_session.value, site))
    }

    /** Loads the bundled sample once per process. Every container calls it; only the first call reads. */
    fun init(context: Context) {
        if (_site.value == null) {
            val site = Site(KettleBundle.load(context.applicationContext.assets))
            _site.value = site
            move { it.copy(glim = Session.start(site).glim) }
        }
    }

    /** For tests: start from a parsed bundle and a clean state. */
    fun reset(site: Site?) {
        replayJob?.cancel()
        _site.value = site
        commit(Session.start(site))
    }

    // ---- Lens and place ----------------------------------------------------------------------------------------------

    fun setLens(id: String) = moveOn { s, site -> s.setLens(site, id) }

    fun focusSite() = move { it.focusSite() }

    fun focusWing(wingId: String) = move { it.focusWing(wingId) }

    fun focusRoom(roomId: String?) = move { s -> _site.value?.let { s.focusRoom(it, roomId) } ?: s.copy(focus = null) }

    fun focusTile(tileId: String) = moveOn { s, site -> s.focusTile(site, tileId) }

    /** One level up: feature to room, room to wing, wing to the whole site. */
    fun up() = move { it.up() }

    /** Walks to the next feature in trouble under the lens, and has Glim say why it is there. */
    fun nextInTrouble() = moveOn { s, site -> s.nextInTrouble(site) }

    // ---- Time --------------------------------------------------------------------------------------------------------

    /** Goes back to a past snapshot, or to today with null. Glim says what read then and what changed since. */
    fun setAt(id: String?) = moveOn { s, site -> s.setAt(site, id) }

    fun setCompare(on: Boolean) = move { it.setCompare(on) }

    // ---- Decisions ---------------------------------------------------------------------------------------------------

    /** The decision the card shows: the first still in the queue. */
    fun currentDecision(site: Site?, decided: Map<String, Verdict>, deferred: List<String> = _deferred.value): MorningCard? =
        site?.queue(decided, deferred)?.firstOrNull()

    /**
     * Shows on the plan what approving [proposal] would change, and walks to its place, deciding nothing; null ends the
     * preview. Any verdict ends it too.
     */
    fun preview(proposal: String?) = moveOn { s, site -> s.preview(site, proposal) }

    fun decide(card: MorningCard, verdict: Verdict) = moveOn { s, site -> s.decide(site, card, verdict) }

    // ---- Replays: the tour, the night and the scan, one at a time ---------------------------------------------------

    /**
     * Starts a replay, ending any other. With [stepMs], a clock calls [tick] every step for as long as the session stays
     * in the mode the replay started, so a replay that something else ended stops ticking.
     */
    private fun replay(start: (Session, Site) -> Session, stepMs: Long = 0L, tick: ((Session, Site) -> Session)? = null) {
        val site = _site.value ?: return
        replayJob?.cancel()
        commit(start(_session.value, site))
        val mode = _session.value.mode
        if (tick == null || mode == Mode.Idle) return
        val kind = mode::class
        replayJob = scope.launch {
            while (_session.value.mode::class == kind) {
                delay(stepMs)
                if (_session.value.mode::class != kind) break
                move { tick(it, site) }
            }
        }
    }

    /**
     * Replays the sample scan under the current lens, on today. The line sweeps left to right; trouble appears behind
     * it, and Glim names each bad feature as the line reaches it. It ends a tour or a night that runs.
     */
    fun runScan(durationMs: Long = 8000L) {
        var frame = 0
        replay({ s, site -> s.startScan(site) }, durationMs / SCAN_FRAMES) { s, site -> s.scanTick(site, ++frame / SCAN_FRAMES.toFloat()) }
    }

    /**
     * Replays the swarm's night event by event: each one it can place focuses its feature, and Glim says it. It ends a
     * tour or a scan that runs.
     */
    fun playNight(stepMs: Long = 1800L) = replay({ s, site -> s.startNight(site) }, stepMs) { s, site -> s.nightTick(site) }

    fun stopNight() {
        if (_session.value.mode is Mode.Night) replayJob?.cancel()
        move { it.stopNight() }
    }

    /** Starts the tour at its first step. It ends a night or a scan that runs. */
    fun startTour() = replay({ s, site -> s.startTour(site) })

    fun tourStep(delta: Int) = moveOn { s, site -> s.tourStep(site, delta) }

    fun endTour() = move { it.endTour() }

    // ---- Stand-up ----------------------------------------------------------------------------------------------------

    fun standupStep(delta: Int, count: Int) = move { it.standupStep(delta, count) }

    fun standupReset() = move { it.standupReset() }

    private const val SCAN_FRAMES = 160
}
