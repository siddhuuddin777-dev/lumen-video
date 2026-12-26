package com.lumen.video.engine

import android.content.Context
import android.os.Build
import android.os.Handler
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector

/**
 * Hardware-first Media3 RenderersFactory:
 * - HW mode: prefers Snapdragon 7s Gen 4 hardware decoders (lowest power, 120Hz zero-drop)
 *   while seamlessly enabling Jellyfin's FFmpeg audio renderer for AC3/EAC3/DTS/TrueHD/FLAC/Opus.
 * - SW mode: prefers software video codecs (c2.android.* / OMX.google.*) + prefers FFmpeg audio.
 */
@UnstableApi
class LumenRenderersFactory(
    context: Context,
    private val dialogueBoostProcessor: DialogueBoostAudioProcessor,
    private val modeProvider: () -> DecoderMode
) : DefaultRenderersFactory(context) {

    init {
        setEnableDecoderFallback(true)
        setExtensionRendererMode(EXTENSION_RENDERER_MODE_ON)
        setMediaCodecSelector(LumenMediaCodecSelector(modeProvider))
    }

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean
    ): AudioSink {
        return DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf(dialogueBoostProcessor))
            .build()
    }

    override fun buildAudioRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        audioSink: AudioSink,
        eventHandler: Handler,
        eventListener: AudioRendererEventListener,
        out: ArrayList<Renderer>
    ) {
        val preferSw = modeProvider() == DecoderMode.SOFTWARE
        @Suppress("DEPRECATION")
        val ffmpegRenderer = runCatching {
            FfmpegAudioRenderer(eventHandler, eventListener, dialogueBoostProcessor)
        }.getOrNull()

        if (preferSw && ffmpegRenderer != null) {
            out.add(ffmpegRenderer)
        }

        super.buildAudioRenderers(
            context,
            EXTENSION_RENDERER_MODE_OFF, // We manually manage FfmpegAudioRenderer to attach DialogueBoostAudioProcessor
            mediaCodecSelector,
            enableDecoderFallback,
            audioSink,
            eventHandler,
            eventListener,
            out
        )

        if (!preferSw && ffmpegRenderer != null) {
            out.add(ffmpegRenderer)
        }
    }
}

@UnstableApi
private class LumenMediaCodecSelector(
    private val modeProvider: () -> DecoderMode
) : MediaCodecSelector {

    override fun getDecoderInfos(
        mimeType: String,
        requiresSecureDecoder: Boolean,
        requiresTunnelingDecoder: Boolean
    ): List<MediaCodecInfo> {
        val infos = MediaCodecSelector.DEFAULT.getDecoderInfos(
            mimeType,
            requiresSecureDecoder,
            requiresTunnelingDecoder
        )
        if (infos.isEmpty()) return infos

        val isVideo = mimeType.startsWith("video/")
        if (!isVideo) return infos

        return if (modeProvider() == DecoderMode.SOFTWARE) {
            infos.sortedBy { if (it.isSoftwareCodec()) 0 else 1 }
        } else {
            infos.sortedBy { if (it.isSoftwareCodec()) 1 else 0 }
        }
    }

    private fun MediaCodecInfo.isSoftwareCodec(): Boolean {
        val lower = name.lowercase()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            softwareOnly || lower.startsWith("c2.android.") || lower.startsWith("omx.google.") || lower.contains("sw")
        } else {
            lower.startsWith("c2.android.") || lower.startsWith("omx.google.") || lower.contains("ffmpeg")
        }
    }
}
