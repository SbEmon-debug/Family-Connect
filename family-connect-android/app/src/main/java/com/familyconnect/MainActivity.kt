package com.familyconnect

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.familyconnect.call.CallActivity
import com.familyconnect.call.SignalingRepository
import com.familyconnect.chat.ChatScreen
import com.familyconnect.data.*
import com.familyconnect.service.LocationSharingService
import com.familyconnect.ui.FamilyGroupScreen
import com.familyconnect.ui.FamilyMapScreen
import com.familyconnect.ui.HomeScreen
import com.familyconnect.util.Prefs
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.launch
import java.util.UUID

private enum class Screen { NAME_ENTRY, GROUP, HOME, CHAT, MAP }

class MainActivity : ComponentActivity() {

    private val chatRepo = ChatRepository()
    private val signalingRepo = SignalingRepository()
    private val groupRepo = FamilyGroupRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
            .launch(
                arrayOf(
                    Manifest.permission.RECORD_AUDIO,
                    Manifest.permission.CAMERA,
                    Manifest.permission.POST_NOTIFICATIONS
                )
            )

        FirebaseAuth.getInstance().signInAnonymously().addOnSuccessListener {
            val uid = it.user?.uid ?: return@addOnSuccessListener
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                groupRepo.saveMyFcmToken(uid, token)
            }
        }

        setContent {
            MaterialTheme { Surface(modifier = Modifier) { AppRoot() } }
        }
    }

    @Composable
    private fun AppRoot() {
        val myUid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
        var screen by remember {
            mutableStateOf(if (Prefs.getDisplayName(this).isBlank()) Screen.NAME_ENTRY else Screen.HOME)
        }
        var activeChat by remember { mutableStateOf<Chat?>(null) }

        val myGroup by groupRepo.observeMyGroup(myUid).collectAsStateWithLifecycle(initialValue = null)
        val chats by chatRepo.observeChatsFor(myUid).collectAsStateWithLifecycle(initialValue = emptyList())

        // Incoming calls pop the call UI automatically, from anywhere in the app.
        LaunchedEffect(myUid) {
            if (myUid.isBlank()) return@LaunchedEffect
            signalingRepo.observeIncomingCalls(myUid).collect { incoming ->
                incoming.firstOrNull()?.let { session ->
                    startActivity(
                        Intent(this@MainActivity, CallActivity::class.java).apply {
                            putExtra(CallActivity.EXTRA_CALL_ID, session.callId)
                            putExtra(CallActivity.EXTRA_IS_CALLER, false)
                            putExtra(CallActivity.EXTRA_PEER_UID, session.callerUid)
                            putExtra(CallActivity.EXTRA_MY_UID, myUid)
                            putExtra(CallActivity.EXTRA_MY_NAME, Prefs.getDisplayName(this@MainActivity))
                            putExtra(CallActivity.EXTRA_CHAT_ID, session.chatId)
                            putExtra(CallActivity.EXTRA_CALL_TYPE, session.type.name)
                        }
                    )
                }
            }
        }

        when (screen) {
            Screen.NAME_ENTRY -> NameEntryScreen { name ->
                Prefs.setDisplayName(this, name)
                groupRepo.saveMyProfile(myUid, name)
                screen = if (myGroup == null) Screen.GROUP else Screen.HOME
            }

            Screen.GROUP -> FamilyGroupScreen(
                existingGroup = myGroup,
                onCreateGroup = { name ->
                    lifecycleScope.launch {
                        groupRepo.createGroup(myUid, name)
                        screen = Screen.HOME
                    }
                },
                onJoinGroup = { code ->
                    lifecycleScope.launch {
                        val joined = groupRepo.joinGroupByInviteCode(code, myUid, Prefs.getDisplayName(this@MainActivity))
                        if (joined != null) screen = Screen.HOME
                    }
                }
            )

            Screen.HOME -> {
                if (myGroup == null) {
                    screen = Screen.GROUP
                } else {
                    HomeScreen(
                        chats = chats,
                        onOpenChat = { activeChat = it; screen = Screen.CHAT },
                        onOpenMap = {
                            LocationSharingService.start(this)
                            screen = Screen.MAP
                        },
                        onNewChat = { screen = Screen.GROUP } // shows the invite code to add more members
                    )
                }
            }

            Screen.CHAT -> {
                val chat = activeChat
                if (chat == null) {
                    screen = Screen.HOME
                } else {
                    val messages by chatRepo.observeMessages(chat.chatId)
                        .collectAsStateWithLifecycle(initialValue = emptyList())
                    val peerUid = chat.memberUids.firstOrNull { it != myUid } ?: ""

                    ChatScreen(
                        title = chat.title,
                        myUid = myUid,
                        messages = messages,
                        onSend = { text ->
                            chatRepo.sendTextMessage(chat.chatId, myUid, Prefs.getDisplayName(this), text)
                        },
                        onSendImage = { uri ->
                            lifecycleScope.launch {
                                chatRepo.sendImageMessage(chat.chatId, myUid, Prefs.getDisplayName(this@MainActivity), uri)
                            }
                        },
                        onAudioCall = { launchCall(chat.chatId, peerUid, myUid, CallType.AUDIO) },
                        onVideoCall = { launchCall(chat.chatId, peerUid, myUid, CallType.VIDEO) },
                        onBack = { screen = Screen.HOME }
                    )
                }
            }

            Screen.MAP -> FamilyMapScreen()
        }
    }

    private fun launchCall(chatId: String, peerUid: String, myUid: String, type: CallType) {
        if (peerUid.isBlank()) return
        startActivity(
            Intent(this, CallActivity::class.java).apply {
                putExtra(CallActivity.EXTRA_CALL_ID, UUID.randomUUID().toString())
                putExtra(CallActivity.EXTRA_IS_CALLER, true)
                putExtra(CallActivity.EXTRA_PEER_UID, peerUid)
                putExtra(CallActivity.EXTRA_MY_UID, myUid)
                putExtra(CallActivity.EXTRA_MY_NAME, Prefs.getDisplayName(this@MainActivity))
                putExtra(CallActivity.EXTRA_CHAT_ID, chatId)
                putExtra(CallActivity.EXTRA_CALL_TYPE, type.name)
            }
        )
    }
}

@Composable
private fun NameEntryScreen(onDone: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Welcome to Family Connect", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = name, onValueChange = { name = it },
            label = { Text("Your name") },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { if (name.isNotBlank()) onDone(name) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Continue") }
    }
}
