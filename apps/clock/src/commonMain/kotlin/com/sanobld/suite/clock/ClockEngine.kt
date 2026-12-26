package com.sanobld.suite.clock

import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.clock.model.Alarm
import com.sanobld.suite.clock.model.Bedtime
import com.sanobld.suite.clock.model.ClockData
import com.sanobld.suite.clock.model.EventKind
import com.sanobld.suite.clock.model.LATE_MS
import com.sanobld.suite.clock.model.Ringing
import com.sanobld.suite.clock.model.SavedCity
import com.sanobld.suite.clock.model.Stopwatch
import com.sanobld.suite.clock.model.TimerItem
import com.sanobld.suite.clock.model.WAKE_ALARM_ID
import com.sanobld.suite.clock.model.events
import com.sanobld.suite.clock.model.fire
import com.sanobld.suite.clock.model.planned
import com.sanobld.suite.clock.model.shifted
import com.sanobld.suite.clock.model.skippingNext
import com.sanobld.suite.clock.sound.SleepSound
import com.sanobld.suite.clock.sound.Sounds
import com.sanobld.suite.clock.sound.Tone
import com.sanobld.suite.clock.ui.durationText
import com.sanobld.suite.clock.ui.timeText
import com.sanobld.suite.core.AppJson
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlin.random.Random
import kotlin.time.Clock

/** The time, in one place, so that the tests can choose it. */
object ClockTime {
    var source: () -> Long = { Clock.System.now().toEpochMilliseconds() }
    var zoneSource: () -> TimeZone = { TimeZone.currentSystemDefault() }
    fun now(): Long = source()
    fun zone(): TimeZone = zoneSource()
}

/**
 * The heart of the clock: holds the alarms, timers, stopwatch and cities, saves them, tells the system what comes
 * next and makes things ring. It works without any screen. Safe to call from any thread.
 */
object ClockEngine {
    private lateinit var settings: SettingsStore
    private lateinit var scope: CoroutineScope
    lateinit var platform: ClockPlatform
        private set

    private val _data = MutableStateFlow(ClockData())
    val data: StateFlow<ClockData> = _data

    private val _ringing = MutableStateFlow<List<Ringing>>(emptyList())
    /** What rings now, the most important first. */
    val ringing: StateFlow<List<Ringing>> = _ringing

    private val _sleeping = MutableStateFlow<Sleeping?>(null)
    val sleeping: StateFlow<Sleeping?> = _sleeping

    /** Tab to open, asked by a notification or another app. The screens put it back to null. */
    val tabRequest = MutableStateFlow<String?>(null)

    val isRinging = MutableStateFlow(false)
    /** True while closing the app would lose an alarm, a timer or the stopwatch. */
    val busy = MutableStateFlow(false)

    private val player by lazy { LoopPlayer() }
    private val sleepPlayer by lazy { LoopPlayer() }
    private val previewPlayer by lazy { LoopPlayer() }
    private val soundLock = Mutex()
    private var ringJob: Job? = null
    private var sleepJob: Job? = null
    private var previewJob: Job? = null
    private var waitJob: Job? = null

    class Sleeping(val sound: SleepSound, val until: Long)

    fun start(container: SuiteContainer, platform: ClockPlatform = createClockPlatform()) {
        waitJob?.cancel()
        settings = container.settings
        scope = container.appScope
        this.platform = platform
        _ringing.value = emptyList()
        isRinging.value = false
        val saved = settings.get(ClockPrefs.data).takeIf { it.isNotEmpty() }?.let { runCatching { AppJson.decodeFromString(ClockData.serializer(), it) }.getOrNull() }
        _data.value = saved ?: ClockData()
        if (!settings.contains(ClockPrefs.homeZone)) settings.put(ClockPrefs.homeZone, ClockTime.zone().id)
        // First what was due while the app was off, then the plan of what follows
        check()
        change { it.planned(ClockTime.now(), ClockTime.zone()) }
        if (platform.waitsItself) waitJob = scope.launch { waitForEvents() }
    }

    private fun change(plan: Boolean = true, block: (ClockData) -> ClockData) {
        _data.update(block)
        saved(plan)
    }

    private fun saved(plan: Boolean) {
        val now = _data.value
        settings.put(ClockPrefs.data, AppJson.encodeToString(ClockData.serializer(), now))
        busy.value = now.events().isNotEmpty() || now.stopwatch.running
        if (plan) platform.plan(now)
    }

    /** Waits until everything is on the disk: the system can stop the app right after waking it. */
    suspend fun flush() = settings.flush()

    // ── Time passes ──────────────────────────────────────────────────────────

    private suspend fun waitForEvents() {
        while (true) {
            val seen = _data.value
            val next = seen.events().firstOrNull()?.at
            // Never a long sleep: a computer that slept, or a clock that was set, is noticed soon after
            val wait = if (next == null) 30_000 else (next - ClockTime.now()).coerceIn(0, 10_000)
            withTimeoutOrNull(wait) { _data.first { it !== seen } }
            platform.refreshZone()
            check()
        }
    }

    /** Makes everything due ring, and works the alarms out again after a trip. */
    fun check() {
        val now = ClockTime.now()
        val zone = ClockTime.zone()
        while (true) {
            val before = _data.value
            val fired = before.fire(now, zone)
            if (fired.due.isEmpty()) break
            if (!_data.compareAndSet(before, fired.data)) continue
            saved(true)
            val rings = mutableListOf<Ringing>()
            for (e in fired.due) when {
                e.kind == EventKind.Bedtime -> if (now - e.at < LATE_MS) {
                    val left = before.bedtime.remind
                    platform.notify("bedtime", tx("clock_bed_notify_title"), if (left > 0) tx("clock_bed_notify", mapOf("time" to durationText(left * 60_000L))) else tx("clock_bed_notify_now"))
                }
                now - e.at >= LATE_MS -> missed(e.kind, e.id, e.at, e.label)
                else -> rings += Ringing(e.kind, e.id, e.at, now, e.label)
            }
            if (rings.isNotEmpty()) ring { list -> rings + list.filter { r -> rings.none { it.kind == r.kind && it.id == r.id } } }
            break
        }
        if (_data.value.zone != zone.id) change { it.planned(now, zone) }
    }

    /** The clock of the device moved by [delta] ms: running timers keep their length. */
    fun clockMoved(delta: Long) = change { it.shifted(delta).planned(ClockTime.now(), ClockTime.zone()) }

    private fun missed(kind: EventKind, id: String, at: Long, label: String) {
        val title = tx(if (kind == EventKind.Timer) "clock_missed_timer" else "clock_missed_alarm")
        platform.notify("missed-$id", title, listOf(timeText(at), label).filter { it.isNotEmpty() }.joinToString(" · "))
    }

    // ── Ringing ──────────────────────────────────────────────────────────────

    private fun ring(block: (List<Ringing>) -> List<Ringing>) {
        _ringing.update { list -> block(list).sortedWith(compareBy({ it.kind != EventKind.Alarm }, { -it.since })) }
        val now = _ringing.value
        isRinging.value = now.isNotEmpty()
        platform.ringing(now)
        ringJob?.cancel()
        ringJob = scope.launch {
            soundLock.withLock {
                player.stop()
                platform.vibrate(false)
                val first = now.firstOrNull() ?: return@launch
                stopSleep()
                stopPreview()
                val alarm = _data.value.alarms.firstOrNull { it.id == first.id }
                val timer = first.kind == EventKind.Timer
                val wanted = if (timer) settings.get(ClockPrefs.timerSound) else alarm?.sound?.ifEmpty { null } ?: settings.get(ClockPrefs.alarmSound)
                val full = settings.get(ClockPrefs.volume) / 100f
                val fade = settings.get(if (timer) ClockPrefs.timerFadeIn else ClockPrefs.fadeIn) * 1000L
                val source = Sounds.source(wanted)
                val start = if (fade > 0) full * 0.05f else full
                // A file that was deleted must not leave a silent alarm
                if (source != null && !player.start(source, start, true)) player.start(Tone.Dawn.source(), start, true)
                platform.vibrate(if (timer) settings.get(ClockPrefs.timerVibrate) else alarm?.vibrate ?: true)
                val began = first.since
                while (true) {
                    val passed = ClockTime.now() - began
                    if (fade > 0) player.volume(volumeAt(passed, fade, full))
                    val quiet = settings.get(ClockPrefs.silence) * 60_000L
                    if (quiet > 0 && passed >= quiet) break
                    delay(if (passed < fade) 200 else 1000)
                }
            }
            // Nobody came: it goes quiet and leaves a message
            val gone = now.first()
            ring { list -> list.filter { it != gone } }
            missed(gone.kind, gone.id, gone.at, gone.label)
        }
    }

    /** Volume [passed] ms after the start, for a fade of [fade] ms. It follows the ear, not a straight line. */
    internal fun volumeAt(passed: Long, fade: Long, full: Float): Float {
        val k = (passed / fade.toFloat()).coerceIn(0f, 1f)
        return full * (0.05f + 0.95f * k * k)
    }

    fun stop(r: Ringing) {
        ring { list -> list.filter { it.id != r.id || it.kind != r.kind } }
        if (r.kind == EventKind.Timer) resetTimer(r.id)
    }

    fun stopAll() = _ringing.value.forEach { stop(it) }

    /** Alarm: rings again later. Timer: one more minute. */
    fun snooze(r: Ringing) {
        if (r.kind == EventKind.Timer) {
            addMinute(r.id)
            return
        }
        val until = ClockTime.now() + settings.get(ClockPrefs.snooze) * 60_000L
        change { d -> d.copy(alarms = d.alarms.map { if (it.id == r.id) it.copy(snoozedUntil = until) else it }) }
        ring { list -> list.filter { it.id != r.id } }
    }

    private fun quiet(id: String) {
        if (_ringing.value.any { it.id == id }) ring { list -> list.filter { it.id != id } }
    }

    // ── Alarms ───────────────────────────────────────────────────────────────

    /** Adds or replaces an alarm, and gives it back with its next ring. */
    fun saveAlarm(alarm: Alarm): Alarm {
        val planned = alarm.copy(snoozedUntil = 0).planned(ClockTime.now(), ClockTime.zone())
        change { d ->
            val known = d.alarms.any { it.id == alarm.id }
            replan(d.copy(alarms = if (known) d.alarms.map { if (it.id == alarm.id) planned else it } else d.alarms + planned))
        }
        quiet(alarm.id)
        return planned
    }

    fun newAlarm(hour: Int, minute: Int): Alarm = saveAlarm(Alarm(newId(), hour, minute))

    /** An alarm turned on again after its date rings at the next occasion. */
    fun toggleAlarm(id: String, on: Boolean): Alarm? {
        val a = _data.value.alarms.firstOrNull { it.id == id } ?: return null
        val next = a.copy(enabled = on)
        if (id == WAKE_ALARM_ID) change { it.copy(bedtime = it.bedtime.copy(enabled = on)) }
        return saveAlarm(if (on && next.nextAfterNow() == 0L) next.copy(date = null) else next)
    }

    private fun Alarm.nextAfterNow() = planned(ClockTime.now(), ClockTime.zone()).nextAt

    fun deleteAlarm(id: String) {
        change { d -> replan(d.copy(alarms = d.alarms.filter { it.id != id }, bedtime = if (id == WAKE_ALARM_ID) d.bedtime.copy(enabled = false) else d.bedtime)) }
        quiet(id)
    }

    fun skipNext(id: String) = change { d ->
        d.copy(alarms = d.alarms.map { if (it.id == id) it.skippingNext(ClockTime.now(), ClockTime.zone()) else it })
    }

    fun unskip(id: String) = change { d ->
        d.copy(alarms = d.alarms.map { if (it.id == id) it.copy(skipUntil = 0).planned(ClockTime.now(), ClockTime.zone()) else it })
    }

    fun cancelSnooze(id: String) = change { d -> d.copy(alarms = d.alarms.map { if (it.id == id) it.copy(snoozedUntil = 0) else it }) }

    private fun replan(d: ClockData) = d.planned(ClockTime.now(), ClockTime.zone())

    // ── Timers ───────────────────────────────────────────────────────────────

    fun addTimer(length: Long, label: String = "", start: Boolean = true): TimerItem {
        val t = TimerItem(newId(), length, label, endAt = if (start) ClockTime.now() + length else null)
        change { it.copy(timers = listOf(t) + it.timers) }
        return t
    }

    private fun timer(id: String, block: (TimerItem) -> TimerItem) = change { d -> d.copy(timers = d.timers.map { if (it.id == id) block(it) else it }) }

    fun toggleTimer(id: String) {
        val now = ClockTime.now()
        timer(id) { t ->
            when {
                t.done -> t
                t.running -> t.copy(endAt = null, remaining = t.left(now).coerceAtLeast(0))
                else -> t.copy(endAt = now + t.remaining)
            }
        }
    }

    fun addMinute(id: String) {
        val now = ClockTime.now()
        timer(id) { t ->
            val left = t.left(now).coerceAtLeast(0) + 60_000
            when {
                t.done -> t.copy(done = false, endAt = now + 60_000, total = 60_000)
                t.running -> t.copy(endAt = now + left, total = maxOf(t.total, left))
                else -> t.copy(remaining = left, total = maxOf(t.total, left))
            }
        }
        quiet(id)
    }

    fun resetTimer(id: String) {
        timer(id) { it.copy(endAt = null, remaining = it.initial, total = it.initial, done = false) }
        quiet(id)
    }

    fun deleteTimer(id: String) {
        change { d -> d.copy(timers = d.timers.filter { it.id != id }) }
        quiet(id)
    }

    /** Undo of a deletion: the timer comes back at its place, still running if it was. */
    fun restoreTimer(timer: TimerItem, at: Int) = change { d ->
        if (d.timers.any { it.id == timer.id }) d else d.copy(timers = d.timers.toMutableList().apply { add(at.coerceIn(0, size), timer) })
    }

    fun renameTimer(id: String, label: String) = timer(id) { it.copy(label = label) }

    // ── Stopwatch ────────────────────────────────────────────────────────────

    fun toggleStopwatch() {
        val now = ClockTime.now()
        change { d ->
            val s = d.stopwatch
            d.copy(stopwatch = if (s.running) s.copy(startedAt = null, before = s.elapsed(now)) else s.copy(startedAt = now))
        }
    }

    fun lap() {
        val now = ClockTime.now()
        change { d -> if (d.stopwatch.running) d.copy(stopwatch = d.stopwatch.copy(laps = d.stopwatch.laps + d.stopwatch.elapsed(now))) else d }
    }

    fun resetStopwatch() = change { it.copy(stopwatch = Stopwatch()) }

    // ── World clock ──────────────────────────────────────────────────────────

    fun addCity(city: SavedCity) = change(plan = true) { d -> if (d.cities.any { it.id == city.id }) d else d.copy(cities = d.cities + city) }

    fun removeCity(id: String) = change { d -> d.copy(cities = d.cities.filter { it.id != id }) }

    fun setCities(list: List<SavedCity>) = change { it.copy(cities = list) }

    // ── Bedtime ──────────────────────────────────────────────────────────────

    /** Saves the evening and its wake-up alarm together. */
    fun saveBedtime(bedtime: Bedtime, wake: Alarm) {
        change { d ->
            val alarm = wake.copy(id = WAKE_ALARM_ID, enabled = bedtime.enabled, snoozedUntil = 0)
            val others = d.alarms.filter { it.id != WAKE_ALARM_ID }
            replan(d.copy(alarms = others + alarm, bedtime = bedtime))
        }
        quiet(WAKE_ALARM_ID)
    }

    fun startSleep(sound: SleepSound, minutes: Int) {
        sleepJob?.cancel()
        val until = ClockTime.now() + minutes * 60_000L
        _sleeping.value = Sleeping(sound, until)
        platform.sleeping(true)
        sleepJob = scope.launch {
            if (sleepPlayer.start(sound.source(), SLEEP_VOLUME, false)) {
                while (true) {
                    val left = until - ClockTime.now()
                    if (left <= 0) break
                    // The last half minute fades away
                    if (left < 30_000) sleepPlayer.volume(SLEEP_VOLUME * left / 30_000f)
                    delay(if (left < 31_000) 250 else 1000)
                }
            }
            stopSleep()
        }
    }

    fun stopSleep() {
        if (_sleeping.value == null) return
        _sleeping.value = null
        sleepPlayer.stop()
        platform.sleeping(false)
        sleepJob?.cancel()
    }

    /** Plays a sound for a few seconds, in the list of sounds. */
    fun preview(id: String) {
        stopPreview()
        val source = Sounds.source(id) ?: return
        previewJob = scope.launch {
            if (previewPlayer.start(source, settings.get(ClockPrefs.volume) / 100f, true)) delay(8000)
            previewPlayer.stop()
        }
    }

    fun stopPreview() {
        previewJob?.cancel()
        previewPlayer.stop()
    }

    private const val SLEEP_VOLUME = 0.6f

    private fun newId() = Random.nextLong().toULong().toString(36)
}
