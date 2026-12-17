package com.example.core.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "MeetingRecorder"

data class RecordedMeeting(
    val file: File,
    val title: String,
    val sizeKb: Long,
    val timestampLabel: String
)

class MeetingRecorder(context: Context) {
    private val recordingsDir = File(context.applicationContext.filesDir, "ultron_meetings").apply {
        mkdirs()
    }

    private var recorder: MediaRecorder? = null
    private var activeFile: File? = null

    fun startRecording(context: Context, title: String): Result<File> {
        return try {
            stopInternal()
            val safeTitle = title.trim()
                .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                .ifEmpty { "Session" }
                .take(32)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(recordingsDir, "${safeTitle}_${stamp}.m4a")

            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context.applicationContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96_000)
                setAudioSamplingRate(44_100)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            activeFile = outFile
            Result.success(outFile)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaRecorder", e)
            stopInternal()
            Result.failure(e)
        }
    }

    fun stopRecording(): File? {
        val file = activeFile
        stopInternal()
        return if (file != null && file.exists() && file.length() > 0L) file else null
    }

    private fun stopInternal() {
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        activeFile = null
    }

    fun listRecordings(): List<RecordedMeeting> {
        val fmt = SimpleDateFormat("MMM dd HH:mm", Locale.US)
        return recordingsDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("m4a", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { f ->
                RecordedMeeting(
                    file = f,
                    title = f.nameWithoutExtension.substringBeforeLast("_20"),
                    sizeKb = (f.length() / 1024L).coerceAtLeast(1L),
                    timestampLabel = fmt.format(Date(f.lastModified()))
                )
            } ?: emptyList()
    }

    fun deleteRecording(file: File): Boolean {
        return runCatching { file.delete() }.getOrDefault(false)
    }
}
