package com.example.data.util

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.min

data class RecordedVoiceNote(
    val bytes: ByteArray,
    val durationSec: Int,
    val waveform: List<Int>
)

data class PlaybackState(
    val messageId: String? = null,
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val positionSec: Int = 0
)

/**
 * Low-connectivity optimized AAC-LC voice note recorder (16 kbps) and MediaPlayer controller.
 */
class VoiceAudioManager(private val context: Context) {
    private val appContext = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var recordingStartMs: Long = 0L
    private var sampleJob: Job? = null

    private var player: MediaPlayer? = null
    private var progressJob: Job? = null
    private var tempPlayFile: File? = null

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordingDurationSec = MutableStateFlow(0)
    val recordingDurationSec: StateFlow<Int> = _recordingDurationSec.asStateFlow()

    private val _liveWaveform = MutableStateFlow<List<Int>>(emptyList())
    val liveWaveform: StateFlow<List<Int>> = _liveWaveform.asStateFlow()

    private val _playback = MutableStateFlow(PlaybackState())
    val playback: StateFlow<PlaybackState> = _playback.asStateFlow()

    fun startRecording(scope: CoroutineScope, lowDataMode: Boolean = false): Boolean {
        stopRecordingAndDiscard()
        return runCatching {
            val outFile = File.createTempFile("cc_voice_", ".m4a", appContext.cacheDir)
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioChannels(1)
            mr.setAudioSamplingRate(if (lowDataMode) 12000 else 16000)
            mr.setAudioEncodingBitRate(if (lowDataMode) 12000 else 18000)
            mr.setMaxDuration(MAX_DURATION_MS)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()

            recorder = mr
            currentFile = outFile
            recordingStartMs = System.currentTimeMillis()
            _liveWaveform.value = emptyList()
            _recordingDurationSec.value = 0
            _isRecording.value = true

            sampleJob = scope.launch(Dispatchers.Main) {
                val samples = mutableListOf<Int>()
                while (_isRecording.value) {
                    val elapsedSec = ((System.currentTimeMillis() - recordingStartMs) / 1000L).toInt()
                    _recordingDurationSec.value = min(elapsedSec, 60)
                    val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    val normalized = ((amp / 32767f) * 100f).toInt().coerceIn(8, 100)
                    samples.add(normalized)
                    if (samples.size > 48) samples.removeAt(0)
                    _liveWaveform.value = samples.toList()
                    delay(180L)
                }
            }
            true
        }.getOrElse {
            stopRecordingAndDiscard()
            false
        }
    }

    fun stopAndBuildNote(): RecordedVoiceNote? {
        val mr = recorder ?: return null
        val file = currentFile ?: return null
        val duration = ((System.currentTimeMillis() - recordingStartMs) / 1000L).toInt().coerceIn(1, 60)
        val waveform = _liveWaveform.value.ifEmpty { listOf(18, 42, 65, 38, 70, 50, 28, 55) }
        sampleJob?.cancel()
        sampleJob = null
        _isRecording.value = false
        recorder = null
        currentFile = null
        return runCatching {
            mr.stop()
            mr.release()
            val bytes = file.readBytes()
            file.delete()
            if (bytes.isEmpty()) null else RecordedVoiceNote(bytes, duration, waveform.takeLast(40))
        }.getOrElse {
            runCatching { mr.release() }
            runCatching { file.delete() }
            null
        }
    }

    fun stopRecordingAndDiscard() {
        sampleJob?.cancel()
        sampleJob = null
        _isRecording.value = false
        _recordingDurationSec.value = 0
        _liveWaveform.value = emptyList()
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        runCatching { currentFile?.delete() }
        currentFile = null
    }

    fun togglePlayback(scope: CoroutineScope, messageId: String, audioBytes: ByteArray) {
        if (_playback.value.messageId == messageId && _playback.value.isPlaying) {
            stopPlayback()
            return
        }
        stopPlayback()
        runCatching {
            val file = File.createTempFile("cc_play_", ".m4a", appContext.cacheDir)
            file.writeBytes(audioBytes)
            tempPlayFile = file
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stopPlayback()
                }
                prepare()
                start()
            }
            player = mp
            _playback.value = PlaybackState(messageId = messageId, isPlaying = true, progress = 0f, positionSec = 0)
            progressJob = scope.launch(Dispatchers.Main) {
                while (_playback.value.isPlaying && player != null) {
                    val current = player ?: break
                    val dur = current.duration.coerceAtLeast(1)
                    val pos = current.currentPosition.coerceAtLeast(0)
                    _playback.value = PlaybackState(
                        messageId = messageId,
                        isPlaying = true,
                        progress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
                        positionSec = pos / 1000
                    )
                    delay(120L)
                }
            }
        }.onFailure {
            stopPlayback()
        }
    }

    fun stopPlayback() {
        progressJob?.cancel()
        progressJob = null
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        runCatching { tempPlayFile?.delete() }
        tempPlayFile = null
        _playback.value = PlaybackState()
    }

    fun release() {
        stopRecordingAndDiscard()
        stopPlayback()
    }

    companion object {
        private const val MAX_DURATION_MS = 60_000
    }
}
