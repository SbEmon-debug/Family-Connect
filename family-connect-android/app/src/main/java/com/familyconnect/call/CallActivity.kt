package com.familyconnect.call

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.familyconnect.data.CallSession
import com.familyconnect.data.CallType
import com.familyconnect.data.SignalMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import org.webrtc.*
import java.util.UUID

/**
 * Launch with extras: EXTRA_CALL_ID, EXTRA_IS_CALLER, EXTRA_CALL_TYPE ("AUDIO"/"VIDEO"),
 * EXTRA_PEER_UID, EXTRA_MY_UID, EXTRA_MY_NAME, EXTRA_CHAT_ID.
 */
class CallActivity : ComponentActivity() {

    private val eglBase = EglBase.create()
    private lateinit var rtcClient: WebRtcClient
    private val signaling = SignalingRepository()

    private var callId: String = ""
    private var isCaller: Boolean = false
    private var peerUid: String = ""
    private var myUid: String = ""
    private var myName: String = ""
    private var chatId: String = ""
    private var callType: CallType = CallType.AUDIO

    private var remoteRenderer: SurfaceViewRenderer? = null
    private var localRenderer: SurfaceViewRenderer? = null

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            CallForegroundService.start(this, isScreenShare = true)
            rtcClient.startScreenShare(result.data!!)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        callId = intent.getStringExtra(EXTRA_CALL_ID) ?: UUID.randomUUID().toString()
        isCaller = intent.getBooleanExtra(EXTRA_IS_CALLER, false)
        peerUid = intent.getStringExtra(EXTRA_PEER_UID) ?: ""
        myUid = intent.getStringExtra(EXTRA_MY_UID) ?: ""
        myName = intent.getStringExtra(EXTRA_MY_NAME) ?: ""
        chatId = intent.getStringExtra(EXTRA_CHAT_ID) ?: ""
        callType = CallType.valueOf(intent.getStringExtra(EXTRA_CALL_TYPE) ?: "AUDIO")

        CallForegroundService.start(this)

        rtcClient = WebRtcClient(
            context = this,
            eglBase = eglBase,
            onLocalSignal = { type, sdp, candidate ->
                val msg = when (type) {
                    "offer", "answer" -> SignalMessage(
                        fromUid = myUid, kind = type, sdp = sdp?.description,
                        timestampEpochMs = System.currentTimeMillis()
                    )
                    else -> SignalMessage(
                        fromUid = myUid, kind = "ice",
                        sdpMid = candidate?.sdpMid,
                        sdpMLineIndex = candidate?.sdpMLineIndex,
                        candidate = candidate?.sdp,
                        timestampEpochMs = System.currentTimeMillis()
                    )
                }
                signaling.sendSignal(callId, msg)
            },
            onRemoteVideoTrack = { track -> remoteRenderer?.let { track.addSink(it) } }
        )
        rtcClient.start(withVideo = callType == CallType.VIDEO)

        if (isCaller) {
            signaling.createCall(
                CallSession(
                    callId = callId, chatId = chatId, callerUid = myUid, callerName = myName,
                    calleeUid = peerUid, type = callType, createdAtEpochMs = System.currentTimeMillis()
                )
            ) { rtcClient.createOffer() }
        }

        collectSignals()

        setContent {
            MaterialTheme { CallScreen() }
        }
    }

    // NOTE: uses GlobalScope for brevity in this skeleton; in production, switch
    // this to lifecycleScope (androidx.lifecycle.lifecycleScope) so collection
    // stops automatically when the activity is destroyed.
    private fun collectSignals() {
        GlobalScope.launch(Dispatchers.Main) {
            signaling.observeSignals(callId).collect { msg ->
                when (msg.kind) {
                    "offer" -> {
                        rtcClient.setRemoteDescription(
                            SessionDescription(SessionDescription.Type.OFFER, msg.sdp ?: "")
                        )
                        rtcClient.createAnswer()
                    }
                    "answer" -> rtcClient.setRemoteDescription(
                        SessionDescription(SessionDescription.Type.ANSWER, msg.sdp ?: "")
                    )
                    "ice" -> {
                        if (msg.candidate != null) {
                            rtcClient.addRemoteIceCandidate(
                                IceCandidate(msg.sdpMid, msg.sdpMLineIndex ?: 0, msg.candidate)
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun CallScreen() {
        var micOn by remember { mutableStateOf(true) }
        var cameraOn by remember { mutableStateOf(callType == CallType.VIDEO) }
        var screenSharing by remember { mutableStateOf(false) }

        Box(modifier = Modifier.fillMaxSize()) {
            if (callType == CallType.VIDEO) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        SurfaceViewRenderer(ctx).also {
                            it.init(eglBase.eglBaseContext, null)
                            remoteRenderer = it
                        }
                    }
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Audio call in progress…", style = MaterialTheme.typography.titleLarge)
                }
            }

            Row(
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.BottomCenter)
                    .padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                FilledIconButton(onClick = {
                    micOn = !micOn; rtcClient.toggleMic(micOn)
                }) { Icon(if (micOn) Icons.Filled.Mic else Icons.Filled.MicOff, contentDescription = null) }

                if (callType == CallType.VIDEO) {
                    FilledIconButton(onClick = {
                        cameraOn = !cameraOn; rtcClient.toggleCamera(cameraOn)
                    }) { Icon(if (cameraOn) Icons.Filled.Videocam else Icons.Filled.VideocamOff, contentDescription = null) }
                }

                FilledIconButton(onClick = {
                    if (!screenSharing) {
                        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        screenCaptureLauncher.launch(mpm.createScreenCaptureIntent())
                        screenSharing = true
                    } else {
                        rtcClient.stopScreenShare()
                        screenSharing = false
                    }
                }) { Icon(Icons.Filled.ScreenShare, contentDescription = null) }

                FilledIconButton(
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = androidx.compose.ui.graphics.Color(0xFFD32F2F)
                    ),
                    onClick = {
                        signaling.updateStatus(callId, "ended")
                        finish()
                    }
                ) { Icon(Icons.Filled.CallEnd, contentDescription = null) }
            }
        }
    }

    override fun onDestroy() {
        rtcClient.dispose()
        remoteRenderer?.release()
        localRenderer?.release()
        CallForegroundService.stop(this)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_CALL_ID = "call_id"
        const val EXTRA_IS_CALLER = "is_caller"
        const val EXTRA_PEER_UID = "peer_uid"
        const val EXTRA_MY_UID = "my_uid"
        const val EXTRA_MY_NAME = "my_name"
        const val EXTRA_CHAT_ID = "chat_id"
        const val EXTRA_CALL_TYPE = "call_type"
    }
}
