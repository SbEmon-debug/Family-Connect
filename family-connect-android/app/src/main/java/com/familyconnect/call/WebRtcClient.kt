package com.familyconnect.call

import android.content.Context
import android.content.Intent
import org.webrtc.*

/**
 * Thin wrapper around a single WebRTC PeerConnection for one 1:1 call.
 * Handles: mic + camera capture, optional screen-share track (replacing the
 * camera track), and plumbing offer/answer/ICE through [onLocalSignal].
 *
 * STUN-only by default (works on many networks but not all). For reliable
 * connections behind strict NATs/firewalls, add your own TURN server(s) to
 * [iceServers] — see README "TURN server" section.
 */
class WebRtcClient(
    private val context: Context,
    private val eglBase: EglBase,
    private val onLocalSignal: (type: String, sdp: SessionDescription?, candidate: IceCandidate?) -> Unit,
    private val onRemoteVideoTrack: (VideoTrack) -> Unit
) {
    private val iceServers = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
        // TODO: add your TURN server here, e.g.
        // PeerConnection.IceServer.builder("turn:your.turn.server:3478")
        //     .setUsername("user").setPassword("pass").createIceServer()
    )

    private val factory: PeerConnectionFactory by lazy {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions()
        )
        PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()
    }

    private var peerConnection: PeerConnection? = null
    private var localAudioTrack: AudioTrack? = null
    private var localVideoTrack: VideoTrack? = null
    private var videoCapturer: VideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    fun start(withVideo: Boolean) {
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        peerConnection = factory.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                onLocalSignal("ice", null, candidate)
            }
            override fun onTrack(transceiver: RtpTransceiver) {
                val track = transceiver.receiver.track()
                if (track is VideoTrack) onRemoteVideoTrack(track)
            }
            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(p0: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onAddStream(p0: MediaStream?) {}
            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onDataChannel(p0: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(p0: RtpReceiver?, p1: Array<out MediaStream>?) {}
        })

        val audioSource = factory.createAudioSource(MediaConstraints())
        localAudioTrack = factory.createAudioTrack("audio0", audioSource)
        peerConnection?.addTrack(localAudioTrack)

        if (withVideo) {
            startCameraCapture()
        }
    }

    private fun startCameraCapture() {
        val enumerator = Camera2Enumerator(context)
        val deviceName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: enumerator.deviceNames.firstOrNull() ?: return
        videoCapturer = enumerator.createCapturer(deviceName, null)

        surfaceTextureHelper = SurfaceTextureHelper.create("CaptureThread", eglBase.eglBaseContext)
        val videoSource = factory.createVideoSource(false)
        videoCapturer?.initialize(surfaceTextureHelper, context, videoSource.capturerObserver)
        videoCapturer?.startCapture(1280, 720, 30)

        localVideoTrack = factory.createVideoTrack("video0", videoSource)
        peerConnection?.addTrack(localVideoTrack)
    }

    /** Switches the outgoing video track to a screen-capture source instead of the camera. */
    fun startScreenShare(mediaProjectionIntent: Intent) {
        videoCapturer?.stopCapture()
        videoCapturer = ScreenCapturerAndroid(
            mediaProjectionIntent,
            object : MediaProjection.Callback() {
                override fun onStop() { stopScreenShare() }
            }
        )
        surfaceTextureHelper = SurfaceTextureHelper.create("ScreenCaptureThread", eglBase.eglBaseContext)
        val videoSource = factory.createVideoSource(true)
        videoCapturer?.initialize(surfaceTextureHelper, context, videoSource.capturerObserver)
        videoCapturer?.startCapture(1280, 720, 15)
        // Replace existing sender's track with the new screen-share track
        peerConnection?.senders?.firstOrNull { it.track()?.kind() == "video" }
            ?.setTrack(factory.createVideoTrack("screen0", videoSource), false)
    }

    fun stopScreenShare() {
        videoCapturer?.stopCapture()
    }

    fun createOffer() {
        val constraints = MediaConstraints()
        peerConnection?.createOffer(object : SdpObserverAdapter() {
            override fun onCreateSuccess(desc: SessionDescription) {
                peerConnection?.setLocalDescription(SdpObserverAdapter(), desc)
                onLocalSignal("offer", desc, null)
            }
        }, constraints)
    }

    fun createAnswer() {
        val constraints = MediaConstraints()
        peerConnection?.createAnswer(object : SdpObserverAdapter() {
            override fun onCreateSuccess(desc: SessionDescription) {
                peerConnection?.setLocalDescription(SdpObserverAdapter(), desc)
                onLocalSignal("answer", desc, null)
            }
        }, constraints)
    }

    fun setRemoteDescription(desc: SessionDescription) {
        peerConnection?.setRemoteDescription(SdpObserverAdapter(), desc)
    }

    fun addRemoteIceCandidate(candidate: IceCandidate) {
        peerConnection?.addIceCandidate(candidate)
    }

    fun toggleMic(enabled: Boolean) { localAudioTrack?.setEnabled(enabled) }
    fun toggleCamera(enabled: Boolean) { localVideoTrack?.setEnabled(enabled) }

    fun dispose() {
        videoCapturer?.stopCapture()
        videoCapturer?.dispose()
        surfaceTextureHelper?.dispose()
        peerConnection?.close()
        peerConnection?.dispose()
    }

    open class SdpObserverAdapter : SdpObserver {
        override fun onCreateSuccess(p0: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(p0: String?) {}
        override fun onSetFailure(p0: String?) {}
    }
}
