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
enum class TimerPhase { IDLE, RUNNING, BEEPING, PAUSED, FINISHED }

class TimerViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("timer_settings", Context.MODE_PRIVATE)

    private val _mode = MutableStateFlow(TimerMode.SET)
    val mode: StateFlow<TimerMode> = _mode

    // SET mode
    private val _setDuration = MutableStateFlow(prefs.getInt("set", 60))
    val setDuration: StateFlow<Int> = _setDuration

    // CONTINUOUS mode
    private val _time1 = MutableStateFlow(prefs.getInt("time1", 45))
    private val _time2 = MutableStateFlow(prefs.getInt("time2", 60))
    private val _gapSeconds = MutableStateFlow(prefs.getInt("gap", DEFAULT_GAP_SECONDS))
    private val _repeatCount = MutableStateFlow(prefs.getInt("repeats", 0))      // 0 = infinite
    val time1: StateFlow<Int> = _time1
    val time2: StateFlow<Int> = _time2
    val gapSeconds: StateFlow<Int> = _gapSeconds
    val repeatCount: StateFlow<Int> = _repeatCount

    // Runtime state
    private val _elapsed = MutableStateFlow(0)
    val elapsed: StateFlow<Int> = _elapsed

    private val _phase = MutableStateFlow(TimerPhase.IDLE)
    val phase: StateFlow<TimerPhase> = _phase

    private val _beepCountdown = MutableStateFlow(_gapSeconds.value)
    val beepCountdown: StateFlow<Int> = _beepCountdown

    private val _currentRepeat = MutableStateFlow(0)
    val currentRepeat: StateFlow<Int> = _currentRepeat

    private val _isTimeOneActive = MutableStateFlow(true)
    val isTimeOneActive: StateFlow<Boolean> = _isTimeOneActive

    private val _shouldBeep = MutableStateFlow(false)
    val shouldBeep: StateFlow<Boolean> = _shouldBeep

    private var timerJob: Job? = null
    private var phaseStart = 0L

    fun setMode(m: TimerMode) { _mode.value = m; reset() }
    fun setSetDuration(s: Int) { _setDuration.value = s.coerceIn(1, 999); prefs.edit().putInt("set", _setDuration.value).apply() }
    fun setTime1(s: Int) { _time1.value = s.coerceIn(1, 999); prefs.edit().putInt("time1", _time1.value).apply() }
    fun setTime2(s: Int) { _time2.value = s.coerceIn(1, 999); prefs.edit().putInt("time2", _time2.value).apply() }
    fun setGapSeconds(s: Int) {
        _gapSeconds.value = s.coerceIn(0, MAX_GAP_SECONDS)
        _beepCountdown.value = _gapSeconds.value
        prefs.edit().putInt("gap", _gapSeconds.value).apply()
    }
    fun setRepeatCount(n: Int) { _repeatCount.value = n.coerceIn(0, 999); prefs.edit().putInt("repeats", _repeatCount.value).apply() }

    fun start() {
        if (_phase.value == TimerPhase.RUNNING) return
        _phase.value = TimerPhase.RUNNING
        timerJob = viewModelScope.launch {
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
        _isTimeOneActive.value = true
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
            val target = if (_isTimeOneActive.value) _time1.value else _time2.value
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

            // Advance. A cycle is complete when the second interval ends.
            val wasTime1 = _isTimeOneActive.value
            _isTimeOneActive.value = !wasTime1
            if (!wasTime1) {
                val r = _currentRepeat.value + 1
                _currentRepeat.value = r
                if (maxRepeats > 0 && r >= maxRepeats) {
                    _phase.value = TimerPhase.FINISHED
                    triggerBeep()
                    return
                }
            }
            _elapsed.value = 0
        }
    }

    companion object {
        const val DEFAULT_GAP_SECONDS = 5
        const val MAX_GAP_SECONDS = 60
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
    val time1 by viewModel.time1.collectAsState()
    val time2 by viewModel.time2.collectAsState()
    val gap by viewModel.gapSeconds.collectAsState()
    val repeatCount by viewModel.repeatCount.collectAsState()
    val currentRepeat by viewModel.currentRepeat.collectAsState()
    val isTime1Active by viewModel.isTimeOneActive.collectAsState()
    val beepCountdown by viewModel.beepCountdown.collectAsState()
    val shouldBeep by viewModel.shouldBeep.collectAsState()

    val isSetup = phase == TimerPhase.IDLE || phase == TimerPhase.FINISHED

    // Keep screen on while timer runs
    val view = LocalView.current
    DisposableEffect(phase) {
        val window = (view.context as? android.app.Activity)?.window
        if (phase == TimerPhase.RUNNING || phase == TimerPhase.BEEPING) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    // Beep sound
    LaunchedEffect(shouldBeep) {
        if (shouldBeep) {
            try {
                val tg = ToneGenerator(AudioManager.STREAM_ALARM, 90)
                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 400)
                delay(600)
                tg.release()
            } catch (_: Exception) {}
        }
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
                            time1, time2, gap, repeatCount,
                            viewModel::setTime1, viewModel::setTime2,
                            viewModel::setGapSeconds, viewModel::setRepeatCount
                        )
                    }
                }

                Button(
                    onClick = { viewModel.reset(); viewModel.start() },
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (phase == TimerPhase.FINISHED) "Run Again" else "Start",
                        style = MaterialTheme.typography.titleMedium)
                }
            } else {
                // ── Running / paused: big countdown ──
                val resting = phase == TimerPhase.BEEPING && mode == TimerMode.CONTINUOUS
                val target = when {
                    mode == TimerMode.SET -> setDuration
                    resting -> gap
                    isTime1Active -> time1
                    else -> time2
                }
                val remaining = when {
                    mode == TimerMode.SET -> (setDuration - elapsed).coerceAtLeast(0)
                    resting -> beepCountdown
                    else -> (target - elapsed).coerceAtLeast(0)
                }
                val phaseLabel = when {
                    mode == TimerMode.SET -> if (phase == TimerPhase.BEEPING) "TIME'S UP" else "REMAINING"
                    resting -> "REST"
                    isTime1Active -> "WORK 1"
                    else -> "WORK 2"
                }
                val phaseColor = when {
                    mode == TimerMode.SET -> MaterialTheme.colorScheme.primary
                    resting -> MaterialTheme.colorScheme.error
                    isTime1Active -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.secondary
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
                        val nextText = when {
                            resting -> "Next: ${if (isTime1Active) "Work 2 (${time2}s)" else "Work 1 (${time1}s)"}"
                            isTime1Active -> "Next: ${if (gap > 0) "rest ${gap}s, then " else ""}Work 2 (${time2}s)"
                            else -> "Next: ${if (gap > 0) "rest ${gap}s, then " else ""}Work 1 (${time1}s)"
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
    time1: Int, time2: Int, gap: Int, repeats: Int,
    onTime1: (Int) -> Unit, onTime2: (Int) -> Unit, onGap: (Int) -> Unit, onRepeats: (Int) -> Unit
) {
    StepperCard(
        title = "Work 1", subtitle = "First interval",
        accent = MaterialTheme.colorScheme.primary,
        value = time1, step = 5, min = 1, max = 999, unit = "sec", onChange = onTime1
    )
    StepperCard(
        title = "Work 2", subtitle = "Second interval",
        accent = MaterialTheme.colorScheme.secondary,
        value = time2, step = 5, min = 1, max = 999, unit = "sec", onChange = onTime2
    )
    StepperCard(
        title = "Rest between", subtitle = "Beeps once per second (0 = single beep, no rest)",
        accent = MaterialTheme.colorScheme.error,
        value = gap, step = 1, min = 0, max = TimerViewModel.MAX_GAP_SECONDS, unit = "sec", onChange = onGap
    )
    StepperCard(
        title = "Cycles", subtitle = "One cycle = Work 1 + Work 2. Leave at 0 to run until you stop",
        accent = MaterialTheme.colorScheme.tertiary,
        value = repeats, step = 1, min = 0, max = 999, unit = "", zeroText = "∞", onChange = onRepeats
    )

    // Plain-language summary of what will happen.
    val cycleSeconds = time1 + time2 + 2 * gap
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Your timer", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(
                "Work ${time1}s → " + (if (gap > 0) "rest ${gap}s → " else "") +
                    "Work ${time2}s" + (if (gap > 0) " → rest ${gap}s" else "") + " → repeat",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                if (repeats == 0) "Runs until you press End"
                else "$repeats ${if (repeats == 1) "cycle" else "cycles"} • about ${formatTime(cycleSeconds * repeats)} total",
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
    onChange: (Int) -> Unit, zeroText: String? = null
) {
    var text by remember(value) { mutableStateOf(if (value == 0 && zeroText != null) "" else value.toString()) }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                Text(title, fontWeight = FontWeight.Bold, color = accent, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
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
