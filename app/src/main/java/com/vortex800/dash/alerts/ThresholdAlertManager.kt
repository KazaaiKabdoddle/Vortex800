package com.vortex800.dash.alerts

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import com.vortex800.dash.model.DashboardWidget
import com.vortex800.dash.model.PidType
import com.vortex800.dash.model.SensorReading
import com.vortex800.dash.model.SensorStatus
import com.vortex800.dash.model.ThresholdBreachDirection
import com.vortex800.dash.model.thresholdBreachDirection
import java.util.Locale
import kotlin.math.roundToInt

/** Native speech alerts with a short notification-tone fallback and a per-PID 30-second cooldown. */
class ThresholdAlertManager(context: Context) : AutoCloseable {
    private val appContext = context.applicationContext
    private val lock = Any()
    private var textToSpeechReady = false
    private var isClosed = false
    @Volatile private var muted = false
    private var textToSpeech: TextToSpeech? = null
    private val toneGenerator: ToneGenerator? = runCatching {
        ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
    }.getOrNull()
    private val lastAlertAtElapsedMs = mutableMapOf<PidType, Long>()
    private data class ActiveThresholdBreach(val pid: PidType, val direction: ThresholdBreachDirection)
    private var activeThresholdBreaches: Set<ActiveThresholdBreach> = emptySet()

    init {
        textToSpeech = runCatching {
            TextToSpeech(appContext) { status ->
                synchronized(lock) {
                    if (!isClosed) {
                        val tts = textToSpeech
                        if (status == TextToSpeech.SUCCESS && tts != null) {
                            textToSpeechReady = runCatching { tts.setLanguage(Locale.US) >= TextToSpeech.LANG_AVAILABLE }.getOrDefault(false)
                        } else {
                            textToSpeechReady = false
                        }
                    }
                }
            }
        }.getOrNull()
    }

    fun setMuted(value: Boolean) {
        muted = value
        if (value) synchronized(lock) { runCatching { textToSpeech?.stop() } }
    }

    fun isMuted(): Boolean = muted

    /** Call for every sensor snapshot; state tracks crossings even when not in Drive Mode. */
    fun evaluate(
        widgets: List<DashboardWidget>,
        readings: Map<PidType, SensorReading>,
        driveMode: Boolean,
    ) {
        val breachesNow = widgets.asSequence()
            .filter { it.flashRedAboveThreshold }
            .mapNotNull { widget ->
                val value = readings[widget.pidType]?.takeIf { it.status == SensorStatus.VALID }?.value
                widget.thresholdBreachDirection(value)?.let { direction ->
                    ActiveThresholdBreach(widget.pidType, direction)
                }
            }
            .toSet()
        val newlyBreached = breachesNow - activeThresholdBreaches
        activeThresholdBreaches = breachesNow
        if (!driveMode || muted || isClosed) return

        newlyBreached.forEach { breach ->
            val reading = readings[breach.pid] ?: return@forEach
            val value = reading.value?.takeIf { it.isFinite() } ?: return@forEach
            val now = android.os.SystemClock.elapsedRealtime()
            synchronized(lock) {
                val previous = lastAlertAtElapsedMs[breach.pid]
                if (previous != null && now - previous < ALERT_COOLDOWN_MS) return@synchronized
                lastAlertAtElapsedMs[breach.pid] = now
                speakOrBeep(breach.pid, value, breach.direction)
            }
        }
    }

    private fun speakOrBeep(pid: PidType, value: Double, direction: ThresholdBreachDirection) {
        if (muted || isClosed) return
        val message = alertMessage(pid, value, direction)
        val tts = textToSpeech
        val speechStarted = textToSpeechReady && tts != null && runCatching {
            tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "vortex800-threshold-${pid.name}") != TextToSpeech.ERROR
        }.getOrDefault(false)
        if (!speechStarted) runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, FALLBACK_TONE_MS) }
    }

    private fun alertMessage(pid: PidType, value: Double, direction: ThresholdBreachDirection): String {
        val rounded = value.roundToInt()
        if (pid == PidType.VOLTAGE) {
            val voltage = String.format(Locale.US, "%.1f", value)
            val directionLabel = if (direction == ThresholdBreachDirection.LOW) "low" else "high"
            return "Warning: Control Module Voltage $directionLabel, $voltage volts"
        }
        if (direction == ThresholdBreachDirection.LOW) {
            return "Warning: ${pid.displayName} low, $rounded ${pid.unit}"
        }
        return when (pid) {
            PidType.TRANS_FLUID_TEMP -> "Warning: Transmission temperature $rounded degrees Fahrenheit"
            PidType.COOLANT_TEMP -> "Warning: Coolant temperature high"
            PidType.ENGINE_OIL_PRESSURE -> "Warning: Engine oil pressure $rounded PSI"
            PidType.KNOCK_RETARD -> "Warning: Knock retard $rounded degrees"
            PidType.TOTAL_MISFIRES -> "Warning: Total misfires $rounded"
            else -> "Warning: ${pid.displayName} $rounded ${pid.unit}"
        }
    }

    override fun close() {
        synchronized(lock) {
            if (isClosed) return
            isClosed = true
            textToSpeechReady = false
            runCatching { textToSpeech?.stop() }
            runCatching { textToSpeech?.shutdown() }
            textToSpeech = null
            runCatching { toneGenerator?.release() }
            lastAlertAtElapsedMs.clear()
            activeThresholdBreaches = emptySet()
        }
    }

    companion object {
        const val ALERT_COOLDOWN_MS = 30_000L
        private const val FALLBACK_TONE_MS = 450
    }
}
