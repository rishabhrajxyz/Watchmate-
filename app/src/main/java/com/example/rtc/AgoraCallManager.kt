package com.example.rtc

import android.content.Context
import android.util.Log
import android.view.SurfaceView
import com.example.BuildConfig
import com.example.data.model.CallEngineMode
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
import io.agora.rtc2.video.VideoCanvas
import io.agora.rtc2.video.VideoEncoderConfiguration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Manages Agora RTC SDK group video calling capped at 360p (640x360 @ 15fps)
 * for smooth battery/thermal performance alongside Netflix DRM streaming.
 * Falls back gracefully to CameraX local preview when AGORA_APP_ID is unset.
 */
class AgoraCallManager(private val appContext: Context) {

    private var rtcEngine: RtcEngine? = null

    private val _engineMode = MutableStateFlow(resolveInitialMode())
    val engineMode: StateFlow<CallEngineMode> = _engineMode.asStateFlow()

    private val _isJoined = MutableStateFlow(false)
    val isJoined: StateFlow<Boolean> = _isJoined.asStateFlow()

    private val _remoteUids = MutableStateFlow<List<Int>>(emptyList())
    val remoteUids: StateFlow<List<Int>> = _remoteUids.asStateFlow()

    private val _statusNote = MutableStateFlow<String?>(null)
    val statusNote: StateFlow<String?> = _statusNote.asStateFlow()

    private val eventHandler = object : IRtcEngineEventHandler() {
        override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
            _isJoined.value = true
            _statusNote.value = null
        }

        override fun onUserJoined(uid: Int, elapsed: Int) {
            _remoteUids.update { current ->
                if (uid in current) current else current + uid
            }
        }

        override fun onUserOffline(uid: Int, reason: Int) {
            _remoteUids.update { current -> current.filterNot { it == uid } }
        }

        override fun onError(err: Int) {
            Log.w("AgoraCallManager", "Agora RTC error code: $err")
            _statusNote.value = "Agora RTC code $err — check token/App ID"
        }
    }

    private fun resolveInitialMode(): CallEngineMode {
        val appId = BuildConfig.AGORA_APP_ID.trim()
        val isConfigured = appId.isNotBlank() &&
            !appId.equals("YOUR_AGORA_APP_ID", ignoreCase = true) &&
            appId.length >= 16
        return if (isConfigured) CallEngineMode.AGORA_LIVE else CallEngineMode.LOCAL_CAMERA_FALLBACK
    }

    fun startCall(roomCode: String, localAgoraUid: Int, micMuted: Boolean, cameraEnabled: Boolean) {
        if (_engineMode.value != CallEngineMode.AGORA_LIVE) {
            _isJoined.value = true
            return
        }
        if (rtcEngine != null) return

        try {
            val config = RtcEngineConfig().apply {
                mContext = appContext
                mAppId = BuildConfig.AGORA_APP_ID.trim()
                mEventHandler = eventHandler
            }
            val engine = RtcEngine.create(config)
            rtcEngine = engine

            engine.setChannelProfile(Constants.CHANNEL_PROFILE_COMMUNICATION)
            engine.enableVideo()
            engine.enableAudio()

            // Cap video resolution at 360p @ 15fps to prevent overheating and movie buffering
            val encoderConfig = VideoEncoderConfiguration(
                VideoEncoderConfiguration.VD_640x360,
                VideoEncoderConfiguration.FRAME_RATE.FRAME_RATE_FPS_15,
                VideoEncoderConfiguration.STANDARD_BITRATE,
                VideoEncoderConfiguration.ORIENTATION_MODE.ORIENTATION_MODE_ADAPTIVE
            )
            engine.setVideoEncoderConfiguration(encoderConfig)
            engine.startPreview()

            val rawToken = BuildConfig.AGORA_TEMP_TOKEN.trim()
            val token = rawToken.takeIf {
                it.isNotBlank() && !it.equals("OPTIONAL_AGORA_TEMP_TOKEN", ignoreCase = true)
            }
            val channelOptions = ChannelMediaOptions().apply {
                channelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
                clientRoleType = Constants.CLIENT_ROLE_BROADCASTER
                autoSubscribeAudio = true
                autoSubscribeVideo = true
                publishMicrophoneTrack = !micMuted
                publishCameraTrack = cameraEnabled
            }
            engine.joinChannel(token, "watchmate_$roomCode", localAgoraUid, channelOptions)
            engine.muteLocalAudioStream(micMuted)
            engine.muteLocalVideoStream(!cameraEnabled)
        } catch (e: Exception) {
            Log.e("AgoraCallManager", "Failed to initialize Agora RTC; switching to local preview", e)
            _engineMode.value = CallEngineMode.LOCAL_CAMERA_FALLBACK
            _statusNote.value = "Local preview active"
            _isJoined.value = true
        }
    }

    fun setupLocalVideo(surfaceView: SurfaceView) {
        val engine = rtcEngine ?: return
        surfaceView.setZOrderMediaOverlay(true)
        engine.setupLocalVideo(VideoCanvas(surfaceView, VideoCanvas.RENDER_MODE_HIDDEN, 0))
    }

    fun setupRemoteVideo(uid: Int, surfaceView: SurfaceView) {
        val engine = rtcEngine ?: return
        surfaceView.setZOrderMediaOverlay(true)
        engine.setupRemoteVideo(VideoCanvas(surfaceView, VideoCanvas.RENDER_MODE_HIDDEN, uid))
    }

    fun setMicMuted(muted: Boolean) {
        rtcEngine?.muteLocalAudioStream(muted)
    }

    fun setCameraEnabled(enabled: Boolean) {
        rtcEngine?.muteLocalVideoStream(!enabled)
        rtcEngine?.enableLocalVideo(enabled)
    }

    fun switchCamera() {
        rtcEngine?.switchCamera()
    }

    fun leaveAndDestroy() {
        try {
            rtcEngine?.stopPreview()
            rtcEngine?.leaveChannel()
        } catch (e: Exception) {
            Log.w("AgoraCallManager", "Error leaving Agora channel: ${e.message}")
        } finally {
            rtcEngine = null
            _isJoined.value = false
            _remoteUids.value = emptyList()
            RtcEngine.destroy()
        }
    }
}
