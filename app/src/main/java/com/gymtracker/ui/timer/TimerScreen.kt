package com.gymtracker.ui.timer

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.view.WindowManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────────────────────
// ViewModel
// ─────────────────────────────────────────────────────────────────────────────

enum class TimerMode(val title: String) { SET("Set Timer"), CONTINUOUS("Interval Timer") }
enum class TimerPhase { IDLE, PREPARING, RUNNING, BEEPING, PAUSED, FINISHED }

class TimerViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("timer_settings", Context.MODE_PRIVATE)

    private val _mode = MutableStateFlow(TimerMode.SET)
    val mode: StateFlow<TimerMode> = _mode

    // SET mode
    private val _setDuration = MutableStateFlow(prefs.getInt("set", 60))
    val setDuration: StateFlow<Int> = _setDuration

    // CONTINUOUS mode
    // The list of work intervals (seconds). Always at least one, at most MAX_INTERVALS.
    private val _intervals = MutableStateFlow(loadIntervals())
    val intervals: StateFlow<List<Int>> = _intervals
    private val _gapSeconds = MutableStateFlow(prefs.getInt("gap", DEFAULT_GAP_SECONDS))
    private val _repeatCount = MutableStateFlow(prefs.getInt("repeats", 0))      // 0 = infinite
    val gapSeconds: StateFlow<Int> = _gapSeconds
    val repeatCount: StateFlow<Int> = _repeatCount

    // Runtime state
    private val _elapsed = MutableStateFlow(0)
    val elapsed: StateFlow<Int> = _elapsed

    private val _phase = MutableStateFlow(TimerPhase.IDLE)
    val phase: StateFlow<TimerPhase> = _phase

    private val _beepCountdown = MutableStateFlow(_gapSeconds.value)
    val beepCountdown: StateFlow<Int> = _beepCountdown

    private val _startCountdown = MutableStateFlow(START_COUNTDOWN_SECONDS)
    val startCountdown: StateFlow<Int> = _startCountdown

    private val _currentRepeat = MutableStateFlow(0)
    val currentRepeat: StateFlow<Int> = _currentRepeat

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex

    private val _shouldBeep = MutableStateFlow(false)
    val shouldBeep: StateFlow<Boolean> = _shouldBeep

    private var timerJob: Job? = null
    private var phaseStart = 0L

    fun setMode(m: TimerMode) { _mode.value = m; reset() }
    fun setSetDuration(s: Int) { _setDuration.value = s.coerceIn(1, 999); prefs.edit().putInt("set", _setDuration.value).apply() }
    private fun loadIntervals(): List<Int> =
        prefs.getString("intervals", null)
            ?.split(",")?.mapNotNull { it.trim().toIntOrNull() }?.map { it.coerceIn(1, 999) }
            ?.take(MAX_INTERVALS)?.takeIf { it.isNotEmpty() }
            ?: listOf(45)

    private fun saveIntervals(list: List<Int>) {
        _intervals.value = list
        prefs.edit().putString("intervals", list.joinToString(",")).apply()
    }

    fun setInterval(index: Int, seconds: Int) {
        val list = _intervals.value.toMutableList()
        if (index !in list.indices) return
        list[index] = seconds.coerceIn(1, 999)
        saveIntervals(list)
    }

    /** Adds another work interval (copying the last one's length). Max [MAX_INTERVALS] in total. */
    fun addInterval() {
        val list = _intervals.value
        if (list.size >= MAX_INTERVALS) return
        saveIntervals(list + list.last())
    }

    /** Removes an interval, but always keeps at least one. */
    fun removeInterval(index: Int) {
        val list = _intervals.value
        if (list.size <= 1 || index !in list.indices) return
        saveIntervals(list.filterIndexed { i, _ -> i != index })
    }
    fun setGapSeconds(s: Int) {
        _gapSeconds.value = s.coerceIn(0, MAX_GAP_SECONDS)
        _beepCountdown.value = _gapSeconds.value
        prefs.edit().putInt("gap", _gapSeconds.value).apply()
    }
    fun setRepeatCount(n: Int) { _repeatCount.value = n.coerceIn(0, 999); prefs.edit().putInt("repeats", _repeatCount.value).apply() }

    /** [withCountdown] gives a 3-second "get ready" first; used by Start, not by Resume. */
    fun start(withCountdown: Boolean = false) {
        if (_phase.value == TimerPhase.RUNNING || _phase.value == TimerPhase.PREPARING) return
        _phase.value = if (withCountdown) TimerPhase.PREPARING else TimerPhase.RUNNING
        timerJob = viewModelScope.launch {
            if (withCountdown) {
                for (i in START_COUNTDOWN_SECONDS downTo 1) {
                    _startCountdown.value = i
                    triggerBeep()
                    delay(1000)
                }
                _phase.value = TimerPhase.RUNNING
                triggerBeep() // "go"
            }
            if (_mode.value == TimerMode.SET) runSetTimer()
            else runContinuousTimer()
        }
    }

    fun pause() {
        timerJob?.cancel()
        _phase.value = TimerPhase.PAUSED
    }

    fun resume() { start() }

    fun reset() {
        timerJob?.cancel()
        _elapsed.value = 0
        _currentRepeat.value = 0
        _currentIndex.value = 0
        _beepCountdown.value = _gapSeconds.value
        _phase.value = TimerPhase.IDLE
        _shouldBeep.value = false
    }

    private fun triggerBeep() {
        _shouldBeep.value = true
        viewModelScope.launch {
            delay(100)
            _shouldBeep.value = false
        }
    }

    private suspend fun runSetTimer() {
        val target = _setDuration.value
        phaseStart = System.currentTimeMillis() - (_elapsed.value * 1000L)
        while (true) {
            delay(200)
            if (_phase.value != TimerPhase.RUNNING) return
            val e = ((System.currentTimeMillis() - phaseStart) / 1000).toInt()
            _elapsed.value = e
            if (e >= target) {
                _phase.value = TimerPhase.BEEPING
                triggerBeep()
                delay(2500)
                _phase.value = TimerPhase.FINISHED
                return
            }
        }
    }

    private suspend fun runContinuousTimer() {
        val maxRepeats = _repeatCount.value
        // When resuming after a pause, carry on from where the current interval left off.
        var carried = _elapsed.value

        while (true) {
            val intervals = _intervals.value
            val index = _currentIndex.value.coerceIn(0, intervals.lastIndex)
            val target = intervals[index]
            phaseStart = System.currentTimeMillis() - carried * 1000L
            _elapsed.value = carried
            carried = 0

            while (true) {
                delay(200)
                if (_phase.value != TimerPhase.RUNNING) return
                val e = ((System.currentTimeMillis() - phaseStart) / 1000).toInt()
                _elapsed.value = e
                if (e >= target) break
            }

            val isLastInCycle = index == intervals.lastIndex
            // The very last interval of the very last cycle ends the timer: no rest after it.
            if (isLastInCycle && maxRepeats > 0 && _currentRepeat.value + 1 >= maxRepeats) {
                _currentRepeat.value = _currentRepeat.value + 1
                _phase.value = TimerPhase.FINISHED
                triggerBeep()
                return
            }

            // Rest/gap between intervals: one beep per second for the length of the gap.
            val gap = _gapSeconds.value
            if (gap > 0) {
                _phase.value = TimerPhase.BEEPING
                for (i in 0 until gap) {
                    if (_phase.value != TimerPhase.BEEPING) return
                    _beepCountdown.value = gap - i
                    triggerBeep()
                    delay(1000)
                }
                if (_phase.value != TimerPhase.BEEPING) return
                _phase.value = TimerPhase.RUNNING
            } else {
                triggerBeep()
            }

            // Advance to the next workout; after the last one, a new cycle begins at the first.
            if (isLastInCycle) {
                _currentRepeat.value = _currentRepeat.value + 1
                _currentIndex.value = 0
            } else {
                _currentIndex.value = index + 1
            }
            _elapsed.value = 0
        }
    }

    companion object {
        const val START_COUNTDOWN_SECONDS = 3
        const val DEFAULT_GAP_SECONDS = 5
        const val MAX_GAP_SECONDS = 60
        const val MAX_INTERVALS = 6   // the default one plus up to five more
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Screen
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerScreen(viewModel: TimerViewModel) {
    val mode by viewModel.mode.collectAsState()
    val phase by viewModel.phase.collectAsState()
    val elapsed by viewModel.elapsed.collectAsState()
    val setDuration by viewModel.setDuration.collectAsState()
    val intervals by viewModel.intervals.collectAsState()
    val gap by viewModel.gapSeconds.collectAsState()
    val repeatCount by viewModel.repeatCount.collectAsState()
    val currentRepeat by viewModel.currentRepeat.collectAsState()
    val currentIndex by viewModel.currentIndex.collectAsState()
    val beepCountdown by viewModel.beepCountdown.collectAsState()
    val startCountdown by viewModel.startCountdown.collectAsState()
    val shouldBeep by viewModel.shouldBeep.collectAsState()

    val isSetup = phase == TimerPhase.IDLE || phase == TimerPhase.FINISHED

    // Keep screen on while timer runs
    val view = LocalView.current
    DisposableEffect(phase) {
        val window = (view.context as? android.app.Activity)?.window
        if (phase == TimerPhase.PREPARING || phase == TimerPhase.RUNNING || phase == TimerPhase.BEEPING) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    // Beep sound
    // One tone player for the whole screen, released when you leave it.
    val tone = remember {
        try { ToneGenerator(AudioManager.STREAM_ALARM, 90) } catch (_: Exception) { null }
    }
    DisposableEffect(Unit) { onDispose { tone?.release() } }
    LaunchedEffect(shouldBeep) {
        if (shouldBeep) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 400)
    }

    val bgColor by animateColorAsState(
        targetValue = if (phase == TimerPhase.BEEPING) MaterialTheme.colorScheme.errorContainer
                      else MaterialTheme.colorScheme.background,
        label = "bg"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Timer", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        containerColor = bgColor
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (isSetup) {
                // ── Setup: scrollable, with the Start button always visible below ──
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (phase == TimerPhase.FINISHED) {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Text("Finished!", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TimerMode.entries.forEach { m ->
                            FilterChip(
                                selected = mode == m, onClick = { viewModel.setMode(m) },
                                label = { Text(m.title, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    when (mode) {
                        TimerMode.SET -> SetModeConfig(setDuration, viewModel::setSetDuration)
                        TimerMode.CONTINUOUS -> IntervalConfig(
                            intervals, gap, repeatCount,
                            viewModel::setInterval, viewModel::addInterval, viewModel::removeInterval,
                            viewModel::setGapSeconds, viewModel::setRepeatCount
                        )
                    }
                }

                Button(
                    onClick = { viewModel.reset(); viewModel.start(withCountdown = true) },
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (phase == TimerPhase.FINISHED) "Run Again" else "Start",
                        style = MaterialTheme.typography.titleMedium)
                }
            } else if (phase == TimerPhase.PREPARING) {
                // ── 3-second get-ready countdown ──
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("GET READY", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(16.dp))
                    Text("$startCountdown", fontSize = 160.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground)
                }
                OutlinedButton(
                    onClick = viewModel::reset,
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp)
                ) { Text("Cancel") }
            } else {
                // ── Running / paused: big countdown ──
                val resting = phase == TimerPhase.BEEPING && mode == TimerMode.CONTINUOUS
                val safeIndex = currentIndex.coerceIn(0, intervals.lastIndex)
                val multi = intervals.size > 1
                val target = when {
                    mode == TimerMode.SET -> setDuration
                    resting -> gap
                    else -> intervals[safeIndex]
                }
                val remaining = when {
                    mode == TimerMode.SET -> (setDuration - elapsed).coerceAtLeast(0)
                    resting -> beepCountdown
                    else -> (target - elapsed).coerceAtLeast(0)
                }
                val phaseLabel = when {
                    mode == TimerMode.SET -> if (phase == TimerPhase.BEEPING) "TIME'S UP" else "REMAINING"
                    resting -> "REST"
                    multi -> "WORK ${safeIndex + 1}"
                    else -> "WORK"
                }
                val accents = listOf(
                    MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary,
                    MaterialTheme.colorScheme.tertiary
                )
                val phaseColor = when {
                    mode == TimerMode.SET -> MaterialTheme.colorScheme.primary
                    resting -> MaterialTheme.colorScheme.error
                    else -> accents[safeIndex % accents.size]
                }

                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(color = phaseColor.copy(alpha = 0.18f), shape = RoundedCornerShape(50)) {
                        Text(phaseLabel, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                            color = phaseColor)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(formatTime(remaining), fontSize = 104.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onBackground)
                    Spacer(Modifier.height(16.dp))
                    LinearProgressIndicator(
                        progress = { (remaining.toFloat() / target.coerceAtLeast(1)).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(10.dp),
                        color = phaseColor,
                        trackColor = phaseColor.copy(alpha = 0.2f)
                    )
                    if (mode == TimerMode.CONTINUOUS) {
                        Spacer(Modifier.height(24.dp))
                        val cycleNow = currentRepeat + 1
                        Text(
                            if (repeatCount == 0) "Cycle $cycleNow" else "Cycle $cycleNow of $repeatCount",
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium
                        )
                        val nextIndex = (safeIndex + 1) % intervals.size
                        val nextName = if (multi) "Work ${nextIndex + 1}" else "Work"
                        val nextWork = "$nextName (${intervals[nextIndex]}s)"
                        val nextText = when {
                            resting -> "Next: $nextWork"
                            gap > 0 -> "Next: rest ${gap}s, then $nextWork"
                            else -> "Next: $nextWork"
                        }
                        Text(nextText, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (phase == TimerPhase.PAUSED) {
                        Spacer(Modifier.height(16.dp))
                        Text("Paused", style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (phase) {
                        TimerPhase.PAUSED -> {
                            OutlinedButton(onClick = viewModel::reset, modifier = Modifier.weight(1f).height(56.dp)) {
                                Icon(Icons.Default.Stop, null)
                                Spacer(Modifier.width(8.dp))
                                Text("End")
                            }
                            Button(onClick = viewModel::resume, modifier = Modifier.weight(1f).height(56.dp)) {
                                Icon(Icons.Default.PlayArrow, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Resume")
                            }
                        }
                        else -> {
                            OutlinedButton(onClick = viewModel::pause, modifier = Modifier.weight(1f).height(56.dp)) {
                                Icon(Icons.Default.Pause, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Pause")
                            }
                            Button(
                                onClick = viewModel::reset, modifier = Modifier.weight(1f).height(56.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) {
                                Icon(Icons.Default.Stop, null)
                                Spacer(Modifier.width(8.dp))
                                Text("End")
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Setup panels
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun SetModeConfig(duration: Int, onSet: (Int) -> Unit) {
    StepperCard(
        title = "Countdown", subtitle = "Beeps when time is up (max 999 s)",
        accent = MaterialTheme.colorScheme.primary,
        value = duration, step = 5, min = 1, max = 999, unit = "sec", onChange = onSet
    )
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Quick pick", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Two short rows keep the chips readable on narrow screens.
            val presets = listOf(30, 60, 90, 120, 180, 300)
            presets.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { s ->
                        FilterChip(
                            selected = duration == s, onClick = { onSet(s) },
                            label = { Text(presetLabel(s), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IntervalConfig(
    intervals: List<Int>, gap: Int, repeats: Int,
    onInterval: (Int, Int) -> Unit, onAdd: () -> Unit, onRemove: (Int) -> Unit,
    onGap: (Int) -> Unit, onRepeats: (Int) -> Unit
) {
    val accents = listOf(
        MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary
    )
    val multi = intervals.size > 1

    intervals.forEachIndexed { index, seconds ->
        StepperCard(
            title = if (multi) "Work ${index + 1}" else "Work",
            subtitle = if (multi) "Workout ${index + 1} of ${intervals.size}" else "Your workout interval",
            accent = accents[index % accents.size],
            value = seconds, step = 5, min = 1, max = 999, unit = "sec",
            onChange = { onInterval(index, it) },
            onRemove = if (multi) ({ onRemove(index) }) else null
        )
    }

    val canAdd = intervals.size < TimerViewModel.MAX_INTERVALS
    OutlinedButton(onClick = onAdd, enabled = canAdd, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Add, null)
        Spacer(Modifier.width(8.dp))
        Text(
            if (canAdd) "Add another workout (${TimerViewModel.MAX_INTERVALS - intervals.size} more allowed)"
            else "Maximum of ${TimerViewModel.MAX_INTERVALS} workouts reached"
        )
    }

    StepperCard(
        title = "Rest between", subtitle = "Beeps once per second (0 = single beep, no rest)",
        accent = MaterialTheme.colorScheme.error,
        value = gap, step = 1, min = 0, max = TimerViewModel.MAX_GAP_SECONDS, unit = "sec", onChange = onGap
    )
    StepperCard(
        title = "Cycles",
        subtitle = if (multi) "One cycle = all ${intervals.size} workouts once. Leave blank to run until you stop"
                   else "How many times to repeat. Leave blank to run until you stop",
        accent = MaterialTheme.colorScheme.tertiary,
        value = repeats, step = 1, min = 0, max = 999, unit = "", zeroText = "∞", onChange = onRepeats
    )

    // Plain-language summary of what will happen.
    val workTotal = intervals.sum()
    val workList = intervals.joinToString(", ") { "${it}s" }
    val cycleSeconds = workTotal + gap * intervals.size
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Your timer", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(
                (if (multi) "Workouts: $workList" else "Work ${intervals[0]}s") +
                    (if (gap > 0) ", with ${gap}s rest between" else ", single beep between"),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                if (repeats == 0) "Runs until you press End"
                else "$repeats ${if (repeats == 1) "cycle" else "cycles"} • about " +
                    formatTime((cycleSeconds * repeats - gap).coerceAtLeast(0)) + " total",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** A card with a title, a hint, and a [-] [number] [+] control. The number can also be typed. */
@Composable
private fun StepperCard(
    title: String, subtitle: String, accent: Color,
    value: Int, step: Int, min: Int, max: Int, unit: String,
    onChange: (Int) -> Unit, zeroText: String? = null, onRemove: (() -> Unit)? = null
) {
    var text by remember(value) { mutableStateOf(if (value == 0 && zeroText != null) "" else value.toString()) }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Bold, color = accent, style = MaterialTheme.typography.titleSmall)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (onRemove != null) {
                    IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Delete, "Remove $title", modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(onClick = { onChange((value - step).coerceIn(min, max)) }, enabled = value > min) {
                    Icon(Icons.Default.Remove, "Decrease")
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(3)
                        text = digits
                        val n = digits.toIntOrNull()
                        if (n != null) onChange(n.coerceIn(min, max))
                        else if (digits.isEmpty() && min == 0) onChange(0)
                    },
                    placeholder = if (zeroText != null) ({ Text(zeroText, modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center, fontSize = 28.sp) }) else null,
                    suffix = if (unit.isNotEmpty()) ({ Text(unit) }) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f), singleLine = true,
                    textStyle = TextStyle(textAlign = TextAlign.Center, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                )
                FilledTonalIconButton(onClick = { onChange((value + step).coerceIn(min, max)) }, enabled = value < max) {
                    Icon(Icons.Default.Add, "Increase")
                }
            }
        }
    }
}

private fun presetLabel(s: Int): String =
    if (s >= 60) "${s / 60}m${if (s % 60 > 0) "${s % 60}s" else ""}" else "${s}s"

private fun formatTime(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    val m = s / 60
    val sec = s % 60
    return if (m > 0) "%d:%02d".format(m, sec) else "%d".format(sec)
}
