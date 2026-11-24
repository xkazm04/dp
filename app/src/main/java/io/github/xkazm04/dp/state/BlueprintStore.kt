package io.github.xkazm04.dp.state

import android.content.Context
import io.github.xkazm04.dp.contract.bake.NightEventKind
import io.github.xkazm04.dp.contract.bake.ReadingHealth
import io.github.xkazm04.dp.contract.bake.TourPlaceKind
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

/** The one place every container reads and writes: one focus, one lens, one decision queue, one playback clock. */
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

    /** Deferred proposals, in the order they were deferred: the back of the queue. */
    private val _deferred = MutableStateFlow<List<String>>(emptyList())
    val deferred: StateFlow<List<String>> = _deferred.asStateFlow()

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
    private var nightJob: Job? = null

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
        if (_site.value == null) {
            val site = Site(KettleBundle.load(context.applicationContext.assets))
            _site.value = site
            _glim.value = GlimLine(site.glim.lens["general"].orEmpty(), Mood.IDLE)
        }
    }

    /** For tests: start from a parsed bundle and a clean state. */
    fun reset(site: Site?) {
        scanJob?.cancel()
        _site.value = site
        _lens.value = "general"
        _focus.value = null
        _decided.value = emptyMap()
        _deferred.value = emptyList()
        _scan.value = ScanPlayback()
        _standup.value = 0
        _tour.value = null
        _at.value = null
        _compare.value = false
        nightJob?.cancel()
        _night.value = null
        _glim.value = GlimLine(site?.glim?.lens?.get("general").orEmpty(), Mood.IDLE)
    }

    private fun say(text: String, mood: Mood = Mood.SPEAKING) {
        if (text.isNotBlank()) _glim.update { GlimLine(text, mood, it.seq + 1) }
    }

    // ---- Lens and place ----------------------------------------------------------------------------------------------

    fun setLens(id: String) {
        _lens.value = id
        val s = _site.value ?: return
        (s.snapshot(_at.value)?.say?.get(id) ?: s.glim.lens[id])?.let { say(it) }
    }

    // ---- Time ----------------------------------------------------------------------------------------------------

    /** Goes back to a past snapshot, or to today with null. Glim says what read then and what changed since. */
    fun setAt(id: String?) {
        val s = _site.value ?: return
        _at.value = id
        if (id == null) _compare.value = false
        val snap = s.snapshot(id)
        say(snap?.say?.get(_lens.value) ?: "Today. ${s.glim.lens[_lens.value].orEmpty()}")
    }

    fun setCompare(on: Boolean) { _compare.value = on && _at.value != null }

    // ---- The swarm's night ---------------------------------------------------------------------------------------

    /** Replays the swarm's night event by event: each one it can place focuses its feature, and Glim says it. */
    fun playNight(stepMs: Long = 1800L) {
        val s = _site.value ?: return
        nightJob?.cancel()
        nightJob = scope.launch {
            s.night.forEachIndexed { i, e ->
                _night.value = i
                e.feature?.let { focusTile(it) }
                say(e.say, when (e.kind) {
                    NightEventKind.FAIL -> Mood.ALERT
                    NightEventKind.RUN, NightEventKind.MEASURE -> Mood.SCANNING
                    else -> Mood.SPEAKING
                })
                delay(stepMs)
            }
            _night.value = null
            val n = { k: NightEventKind -> s.night.count { it.kind == k } }
            say("That was the night: ${n(NightEventKind.RUN)} runs, ${n(NightEventKind.COMMIT)} commits, ${n(NightEventKind.FAIL)} failed checks.")
        }
    }

    fun stopNight() {
        nightJob?.cancel()
        _night.value = null
    }

    fun focusSite() { _focus.value = null }

    fun focusWing(wingId: String) { _focus.value = Focus(wingId) }

    fun focusRoom(roomId: String?) {
        val wing = roomId?.let { _site.value?.wingOfRoom(it) }
        _focus.value = if (roomId == null || wing == null) null else Focus(wing, roomId)
    }

    fun focusTile(tileId: String) {
        val s = _site.value ?: return
        val room = s.roomOfTile(tileId) ?: return
        _focus.value = Focus(s.wingOfRoom(room) ?: return, room, tileId)
    }

    /** One level up: feature to room, room to wing, wing to the whole site. */
    fun up() {
        _focus.update { f ->
            when {
                f == null -> null
                f.tileId != null -> f.copy(tileId = null)
                f.roomId != null -> Focus(f.wingId)
                else -> null
            }
        }
    }

    /** Walks to the next feature in trouble under the lens, and has Glim say why it is there. */
    fun nextInTrouble() {
        val s = _site.value ?: return
        val lens = _lens.value
        val next = s.nextInTrouble(lens, _focus.value?.tileId, _decided.value)
        if (next == null) {
            say("Nothing is left in trouble under ${s.lens(lens).name}.")
            return
        }
        focusTile(next)
        val r = s.reading(next, lens)
        val where = s.roomOfTile(next)?.let { s.room(it)?.name }
        say(listOfNotNull(s.tile(next)?.name, where).joinToString(", ") + ": " + (r?.why ?: "in trouble") + ".",
            if (r?.health == ReadingHealth.BAD) Mood.ALERT else Mood.SPEAKING)
    }

    // ---- Decisions ---------------------------------------------------------------------------------------------------

    /** The decision the card shows: the first still in the queue. */
    fun currentDecision(site: Site?, decided: Map<String, Verdict>, deferred: List<String> = _deferred.value): MorningCard? =
        site?.queue(decided, deferred)?.firstOrNull()

    fun decide(card: MorningCard, verdict: Verdict) {
        val s = _site.value ?: return
        val proposal = card.decision?.proposal ?: return
        _decided.update { it + (proposal to verdict) }
        _deferred.update { d -> if (verdict == Verdict.DEFERRED) d - proposal + proposal else d - proposal }
        s.featureOfCard(card)?.let { focusTile(it) } ?: s.roomOfCard(card)?.let { focusRoom(it) }
        s.glim.decide[proposal]?.let { lines ->
            say(when (verdict) {
                Verdict.APPROVED -> lines.approve
                Verdict.DECLINED -> lines.decline
                Verdict.DEFERRED -> lines.defer
                Verdict.HELD -> lines.hold
            })
        }
    }

    // ---- Scan replay -------------------------------------------------------------------------------------------------

    /**
     * Replays the sample scan under the current lens. The line sweeps left to right; trouble appears behind it, and Glim
     * names each bad feature as the line reaches it.
     */
    fun runScan(durationMs: Long = 8000L) {
        val s = _site.value ?: return
        val lens = _lens.value
        scanJob?.cancel()
        scanJob = scope.launch {
            s.glim.scan[lens]?.let { say(it.start, Mood.SCANNING) }
            val bad = s.replay(lens).filter { s.reading(it, lens)?.health == ReadingHealth.BAD && !s.cleared(it, lens, _decided.value) }
            var told = 0
            val frames = 160
            for (i in 0..frames) {
                val p = i / frames.toFloat()
                _scan.value = ScanPlayback(progress = p, running = i < frames, lens = lens)
                while (told < bad.size && s.swept(bad[told], p)) {
                    val id = bad[told++]
                    say("${s.tile(id)?.name}: ${s.reading(id, lens)?.why}.", Mood.ALERT)
                }
                delay(durationMs / frames)
            }
            s.glim.scan[lens]?.let { say(it.done) }
        }
    }

    // ---- Tour --------------------------------------------------------------------------------------------------------

    fun startTour() = showTour(0)

    fun tourStep(delta: Int) {
        val i = _tour.value ?: return
        val n = _site.value?.tour?.size ?: 0
        if (i + delta in 0 until n) showTour(i + delta) else endTour()
    }

    fun endTour() {
        _tour.value = null
        say("That is the tour. Tap anything; the tour is under Tour when you want it again.", Mood.IDLE)
    }

    private fun showTour(i: Int) {
        val s = _site.value ?: return
        val step = s.tour.getOrNull(i) ?: return
        _tour.value = i
        _lens.value = step.lens
        when (step.place.kind) {
            TourPlaceKind.SITE -> focusSite()
            TourPlaceKind.WING -> focusWing(step.place.id!!)
            TourPlaceKind.ROOM -> focusRoom(step.place.id)
            TourPlaceKind.FEATURE -> focusTile(step.place.id!!)
        }
        say(step.say)
    }

    // ---- Stand-up ----------------------------------------------------------------------------------------------------

    fun standupStep(delta: Int, count: Int) { _standup.update { (it + delta).coerceIn(0, (count - 1).coerceAtLeast(0)) } }

    fun standupReset() { _standup.value = 0 }
}
