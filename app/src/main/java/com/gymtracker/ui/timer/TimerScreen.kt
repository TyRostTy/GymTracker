package com.gymtracker.ui.timer

import android.media.AudioManager
import android.media.ToneGenerator
import android.view.WindowManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────────────────────
// ViewModel
// ─────────────────────────────────────────────────────────────────────────────

enum class TimerMode { SET, CONTINUOUS }
enum class TimerPhase { IDLE, RUNNING, BEEPING, PAUSED, FINISHED }

class TimerViewModel : ViewModel() {

    private val _mode = MutableStateFlow(TimerMode.SET)
    val mode: StateFlow<TimerMode> = _mode

    // SET mode
    private val _setDuration = MutableStateFlow(60)
    val setDuration: StateFlow<Int> = _setDuration

    // CONTINUOUS mode
    private val _time1 = MutableStateFlow(45)
    private val _time2 = MutableStateFlow(60)
    private val _repeatCount = MutableStateFlow(0)      // 0 = infinite
    val time1: StateFlow<Int> = _time1
    val time2: StateFlow<Int> = _time2
    val repeatCount: StateFlow<Int> = _repeatCount

    // Runtime state
    private val _elapsed = MutableStateFlow(0)
    val elapsed: StateFlow<Int> = _elapsed

    private val _phase = MutableStateFlow(TimerPhase.IDLE)
    val phase: StateFlow<TimerPhase> = _phase

    private val _beepCountdown = MutableStateFlow(3)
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
    fun setSetDuration(s: Int) { _setDuration.value = s.coerceIn(1, 999) }
    fun setTime1(s: Int) { _time1.value = s.coerceIn(1, 999) }
    fun setTime2(s: Int) { _time2.value = s.coerceIn(1, 999) }
    fun setRepeatCount(n: Int) { _repeatCount.value = n.coerceAtLeast(0) }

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
        _beepCountdown.value = 3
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

        while (true) {
            // Run active phase
            val target = if (_isTimeOneActive.value) _time1.value else _time2.value
            phaseStart = System.currentTimeMillis()
            _elapsed.value = 0

            while (true) {
                delay(200)
                if (_phase.value != TimerPhase.RUNNING) return
                val e = ((System.currentTimeMillis() - phaseStart) / 1000).toInt()
                _elapsed.value = e
                if (e >= target) break
            }

            // 3-second beep transition
            _phase.value = TimerPhase.BEEPING
            repeat(3) { i ->
                if (_phase.value != TimerPhase.BEEPING) return
                _beepCountdown.value = 3 - i
                triggerBeep()
                delay(1000)
            }
            if (_phase.value != TimerPhase.BEEPING) return
            _phase.value = TimerPhase.RUNNING

            // Advance — increment repeat count when time2 phase ends
            val wasTime1 = _isTimeOneActive.value
            _isTimeOneActive.value = !wasTime1
            if (wasTime1) {
                // just finished time1, switching to time2 — no repeat increment yet
            } else {
                // just finished time2, one full cycle done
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
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>) = TimerViewModel() as T
        }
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
    val repeatCount by viewModel.repeatCount.collectAsState()
    val currentRepeat by viewModel.currentRepeat.collectAsState()
    val isTime1Active by viewModel.isTimeOneActive.collectAsState()
    val beepCountdown by viewModel.beepCountdown.collectAsState()
    val shouldBeep by viewModel.shouldBeep.collectAsState()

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
        targetValue = when (phase) {
            TimerPhase.BEEPING -> MaterialTheme.colorScheme.errorContainer
            TimerPhase.FINISHED -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.background
        },
        label = "bg"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Timer", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        containerColor = bgColor
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {

            // Mode selector
            if (phase == TimerPhase.IDLE || phase == TimerPhase.FINISHED) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimerMode.entries.forEach { m ->
                        FilterChip(selected = mode == m, onClick = { viewModel.setMode(m) },
                            label = { Text(m.name) })
                    }
                }
            }

            // Config panel (only when idle)
            if (phase == TimerPhase.IDLE || phase == TimerPhase.FINISHED) {
                when (mode) {
                    TimerMode.SET -> SetModeConfig(setDuration, viewModel::setSetDuration)
                    TimerMode.CONTINUOUS -> ContinuousModeConfig(
                        time1, time2, repeatCount,
                        viewModel::setTime1, viewModel::setTime2, viewModel::setRepeatCount
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // Big clock display
            val displaySeconds = when {
                phase == TimerPhase.BEEPING -> beepCountdown
                mode == TimerMode.SET -> (setDuration - elapsed).coerceAtLeast(0)
                else -> elapsed
            }
            val label = when {
                phase == TimerPhase.BEEPING -> "REST"
                phase == TimerPhase.FINISHED -> "DONE"
                mode == TimerMode.CONTINUOUS && phase != TimerPhase.IDLE ->
                    if (isTime1Active) "WORK 1" else "WORK 2"
                else -> if (mode == TimerMode.SET) "REMAINING" else "ELAPSED"
            }

            Text(label, style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)

            Text(
                formatTime(displaySeconds),
                fontSize = 80.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = when (phase) {
                    TimerPhase.BEEPING -> MaterialTheme.colorScheme.error
                    TimerPhase.FINISHED -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onBackground
                }
            )

            if (mode == TimerMode.CONTINUOUS && phase != TimerPhase.IDLE) {
                val cycleText = if (repeatCount == 0) "Cycle $currentRepeat (∞)"
                else "Cycle $currentRepeat / $repeatCount"
                Text(cycleText, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (mode == TimerMode.SET && phase == TimerPhase.RUNNING) {
                LinearProgressIndicator(
                    progress = { (elapsed.toFloat() / setDuration.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp)
                )
            }

            Spacer(Modifier.weight(1f))

            // Controls
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                when (phase) {
                    TimerPhase.IDLE, TimerPhase.FINISHED -> {
                        Button(onClick = { viewModel.reset(); viewModel.start() },
                            modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.PlayArrow, null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (phase == TimerPhase.FINISHED) "Restart" else "Start")
                        }
                    }
                    TimerPhase.RUNNING, TimerPhase.BEEPING -> {
                        OutlinedButton(onClick = viewModel::pause, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Pause, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Pause")
                        }
                        Button(onClick = viewModel::reset, modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                            Icon(Icons.Default.Stop, null)
                            Spacer(Modifier.width(8.dp))
                            Text("End")
                        }
                    }
                    TimerPhase.PAUSED -> {
                        OutlinedButton(onClick = viewModel::reset, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Stop, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Reset")
                        }
                        Button(onClick = viewModel::resume, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.PlayArrow, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Resume")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetModeConfig(duration: Int, onSet: (Int) -> Unit) {
    var text by remember(duration) { mutableStateOf(duration.toString()) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Countdown Duration", fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconButton(onClick = { onSet(duration - 5) }) { Icon(Icons.Default.Remove, null) }
                OutlinedTextField(
                    value = text, onValueChange = { text = it; it.toIntOrNull()?.let(onSet) },
                    suffix = { Text("sec") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f), singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(textAlign = TextAlign.Center, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                )
                IconButton(onClick = { onSet(duration + 5) }) { Icon(Icons.Default.Add, null) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(30, 60, 90, 120, 180, 300).forEach { s ->
                    FilterChip(selected = duration == s, onClick = { onSet(s); text = s.toString() },
                        label = { Text(if (s >= 60) "${s / 60}m${if (s % 60 > 0) "${s % 60}s" else ""}" else "${s}s",
                            style = MaterialTheme.typography.bodySmall) })
                }
            }
        }
    }
}

@Composable
private fun ContinuousModeConfig(
    time1: Int, time2: Int, repeats: Int,
    onTime1: (Int) -> Unit, onTime2: (Int) -> Unit, onRepeats: (Int) -> Unit
) {
    var t1Text by remember(time1) { mutableStateOf(time1.toString()) }
    var t2Text by remember(time2) { mutableStateOf(time2.toString()) }
    var rText by remember(repeats) { mutableStateOf(if (repeats == 0) "" else repeats.toString()) }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Interval Configuration", fontWeight = FontWeight.Bold)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Work 1 (sec)", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(value = t1Text, onValueChange = { t1Text = it; it.toIntOrNull()?.let(onTime1) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(textAlign = TextAlign.Center, fontSize = 20.sp, fontWeight = FontWeight.Bold))
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Work 2 (sec)", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary)
                    OutlinedTextField(value = t2Text, onValueChange = { t2Text = it; it.toIntOrNull()?.let(onTime2) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(textAlign = TextAlign.Center, fontSize = 20.sp, fontWeight = FontWeight.Bold))
                }
            }
            Text("→ Work 1 → 3s rest beep → Work 2 → 3s rest beep → repeat",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            OutlinedTextField(
                value = rText,
                onValueChange = { rText = it; onRepeats(it.toIntOrNull() ?: 0) },
                label = { Text("Cycles (0 = run until stopped)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
        }
    }
}

private fun formatTime(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    val m = s / 60
    val sec = s % 60
    return if (m > 0) "%d:%02d".format(m, sec) else "%d".format(sec)
}
