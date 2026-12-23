package com.sanobld.suite.recorder.ui

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.recorder.audio.WavReader
import com.sanobld.suite.recorder.data.deviceFiles
import kotlinx.coroutines.withContext
import okio.Path
import java.io.File

@Composable
actual fun rememberMicPermission(): (onAnswer: (granted: Boolean) -> Unit) -> Unit {
    val context = LocalContext.current
    val waiting = remember { arrayOfNulls<(Boolean) -> Unit>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        waiting[0]?.invoke(has(context, Manifest.permission.RECORD_AUDIO))
        waiting[0] = null
    }
    return { onAnswer ->
        if (has(context, Manifest.permission.RECORD_AUDIO)) onAnswer(true) else {
            waiting[0] = onAnswer
            // The notification shows the recording when the screen is off. Refused, the recording still works.
            val more = if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()
            launcher.launch(arrayOf(Manifest.permission.RECORD_AUDIO, *more))
        }
    }
}

private fun has(context: Context, permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private class AndroidSharer(private val context: Context) : Sharer {
    override val compressed = true

    override suspend fun audio(wav: Path, name: String, compress: Boolean) {
        val file = withContext(IoDispatcher) {
            // Only the last shared file is kept: the app that got it had time to read it
            val folder = File(context.cacheDir, "shared").apply { deleteRecursively(); mkdirs() }
            File(folder, name + if (compress) ".m4a" else ".wav").also { if (compress) encodeM4a(wav, it) else wav.toFile().copyTo(it) }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        send(Intent(Intent.ACTION_SEND).setType(if (compress) "audio/mp4" else "audio/wav").putExtra(Intent.EXTRA_STREAM, uri).apply {
            clipData = ClipData.newRawUri(name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
    }

    override suspend fun text(text: String, name: String) =
        send(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, name))

    private fun send(intent: Intent) = context.startActivity(Intent.createChooser(intent, null))
}

@Composable
actual fun rememberSharer(): Sharer {
    val context = LocalContext.current
    return remember(context) { AndroidSharer(context) }
}

/** AAC in an M4A file, about ten times smaller than the WAV file. */
private fun encodeM4a(wav: Path, target: File) {
    val reader = WavReader(deviceFiles, wav)
    val format = reader.format
    val media = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, format.sampleRate, format.channels).apply {
        setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        setInteger(MediaFormat.KEY_BIT_RATE, (if (format.sampleRate <= 16_000) 48_000 else 96_000) * format.channels)
        setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1 shl 15)
    }
    val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    val muxer = MediaMuxer(target.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    try {
        codec.configure(media, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val info = MediaCodec.BufferInfo()
        val pcm = ShortArray(4096 * format.channels)
        var at = 0L
        var fed = false
        var track = -1
        while (true) {
            if (!fed) {
                val i = codec.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    val room = checkNotNull(codec.getInputBuffer(i)).asShortBuffer()
                    val n = reader.read(at, pcm, minOf(pcm.size, room.remaining()) / format.channels)
                    room.put(pcm, 0, n * format.channels)
                    fed = n == 0
                    codec.queueInputBuffer(i, 0, n * format.frameBytes, at * 1_000_000 / format.sampleRate, if (fed) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    at += n
                }
            }
            val o = codec.dequeueOutputBuffer(info, 10_000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.outputFormat)
                muxer.start()
            } else if (o >= 0) {
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) muxer.writeSampleData(track, checkNotNull(codec.getOutputBuffer(o)), info)
                codec.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        }
        muxer.stop()
    } finally {
        codec.release()
        muxer.release()
        reader.close()
    }
}
