package com.boundlessnote.app.data

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import com.boundlessnote.app.model.AudioClip
import com.boundlessnote.app.model.newId
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AudioPlaybackState(
    val isRecording: Boolean = false,
    val recordingNoteId: String? = null,
    val recordingClipId: String? = null,
    val recordingElapsedMs: Long = 0L,
    val activeClipId: String? = null,
    val isPlaying: Boolean = false,
    val playbackPosMs: Long = 0L,
    val playbackDurationMs: Long = 0L
)

/**
 * Handles AAC audio recording and synchronized playback for Audio-Synced Notes.
 * Strokes drawn during recording tag themselves with (recordingClipId, currentRecordingOffsetMs()).
 */
class AudioSyncManager(
    private val context: Context,
    private val repository: NoteRepository
) {
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null

    private var recordingNoteId: String? = null
    private var recordingClipId: String? = null
    private var recordingAssetName: String? = null
    private var recordingStartMs: Long = 0L

    private var playingNoteId: String? = null
    private var playingClipId: String? = null
    private var isPlayerPrepared: Boolean = false

    val isRecording: Boolean get() = recorder != null

    fun currentRecordingOffsetMs(): Long {
        if (recorder == null) return 0L
        return (SystemClock.elapsedRealtime() - recordingStartMs).coerceAtLeast(0L)
    }

    fun startRecording(noteId: String): Result<String> {
        if (recorder != null) {
            return Result.failure(IllegalStateException("正在录音中"))
        }
        stopPlayback()
        val clipId = newId()
        val assetName = "audio_${clipId}.m4a"
        val outFile = repository.resolveAssetFile(noteId, assetName)
        outFile.parentFile?.mkdirs()

        return runCatching {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(44100)
            mr.setAudioEncodingBitRate(96000)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()

            recorder = mr
            recordingNoteId = noteId
            recordingClipId = clipId
            recordingAssetName = assetName
            recordingStartMs = SystemClock.elapsedRealtime()
            clipId
        }.onFailure {
            runCatching { recorder?.release() }
            recorder = null
            outFile.delete()
        }
    }

    fun stopRecording(): AudioClip? {
        val mr = recorder ?: return null
        val clipId = recordingClipId ?: return null
        val assetName = recordingAssetName ?: return null
        val duration = currentRecordingOffsetMs()

        runCatching { mr.stop() }
        runCatching { mr.release() }
        recorder = null
        recordingNoteId = null
        recordingClipId = null
        recordingAssetName = null

        val stamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        return AudioClip(
            id = clipId,
            title = "语音记录 $stamp",
            assetPath = assetName,
            durationMs = duration.coerceAtLeast(500L),
            createdAt = System.currentTimeMillis()
        )
    }

    fun playOrSeek(noteId: String, clip: AudioClip, seekMs: Long? = null, onCompletion: () -> Unit): Result<Unit> {
        if (isRecording) {
            return Result.failure(IllegalStateException("请先停止当前录音"))
        }
        val file: File = runCatching { repository.resolveAssetFile(noteId, clip.assetPath) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("音频路径无效"))
        if (!file.exists()) {
            return Result.failure(IllegalStateException("录音文件不存在"))
        }

        return runCatching {
            if (playingClipId == clip.id && playingNoteId == noteId && player != null && isPlayerPrepared) {
                val mp = player!!
                if (seekMs != null) {
                    mp.seekTo(seekMs.toInt().coerceIn(0, mp.duration.coerceAtLeast(1)))
                }
                if (!mp.isPlaying) mp.start()
            } else {
                stopPlayback()
                val mp = MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    setOnCompletionListener { onCompletion() }
                    prepare()
                    if (seekMs != null) {
                        seekTo(seekMs.toInt().coerceIn(0, duration.coerceAtLeast(1)))
                    }
                    start()
                }
                player = mp
                playingNoteId = noteId
                playingClipId = clip.id
                isPlayerPrepared = true
            }
        }
    }

    fun togglePauseResume(): Boolean {
        val mp = player ?: return false
        if (!isPlayerPrepared) return false
        return if (mp.isPlaying) {
            mp.pause()
            false
        } else {
            mp.start()
            true
        }
    }

    fun seekTo(posMs: Long) {
        val mp = player ?: return
        if (!isPlayerPrepared) return
        mp.seekTo(posMs.toInt().coerceIn(0, mp.duration.coerceAtLeast(1)))
    }

    fun stopPlayback() {
        player?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        player = null
        playingNoteId = null
        playingClipId = null
        isPlayerPrepared = false
    }

    fun snapshotState(): AudioPlaybackState {
        val mp = player
        val playing = mp != null && isPlayerPrepared && runCatching { mp.isPlaying }.getOrDefault(false)
        val pos = if (mp != null && isPlayerPrepared) runCatching { mp.currentPosition.toLong() }.getOrDefault(0L) else 0L
        val dur = if (mp != null && isPlayerPrepared) runCatching { mp.duration.toLong() }.getOrDefault(0L) else 0L
        return AudioPlaybackState(
            isRecording = recorder != null,
            recordingNoteId = recordingNoteId,
            recordingClipId = recordingClipId,
            recordingElapsedMs = currentRecordingOffsetMs(),
            activeClipId = playingClipId,
            isPlaying = playing,
            playbackPosMs = pos,
            playbackDurationMs = dur
        )
    }

    fun release() {
        if (recorder != null) stopRecording()
        stopPlayback()
    }
}
