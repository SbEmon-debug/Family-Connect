package com.familyconnect.chat

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.familyconnect.data.ChatMessage
import com.familyconnect.data.MessageType

@Composable
fun ChatScreen(
    title: String,
    myUid: String,
    messages: List<ChatMessage>,
    onSend: (String) -> Unit,
    onSendImage: (Uri) -> Unit,
    onAudioCall: () -> Unit,
    onVideoCall: () -> Unit,
    onBack: () -> Unit
) {
    var draft by remember { mutableStateOf("") }

    val imagePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri -> uri?.let(onSendImage) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(title) },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = null) }
            },
            actions = {
                IconButton(onClick = onAudioCall) { Icon(Icons.Filled.Call, contentDescription = "Audio call") }
                IconButton(onClick = onVideoCall) { Icon(Icons.Filled.Videocam, contentDescription = "Video call") }
            }
        )

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(messages) { msg ->
                val mine = msg.senderUid == myUid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (mine) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(Modifier.padding(if (msg.type == MessageType.IMAGE) 4.dp else 10.dp)) {
                            if (!mine) Text(msg.senderName, style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(start = 6.dp, top = 4.dp))
                            when (msg.type) {
                                MessageType.IMAGE -> AsyncImage(
                                    model = msg.mediaUrl,
                                    contentDescription = "Shared photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(200.dp)
                                )
                                else -> Text(msg.text, modifier = Modifier.padding(6.dp))
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { imagePicker.launch("image/*") }) {
                Icon(Icons.Filled.Image, contentDescription = "Send photo")
            }
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Message…") }
            )
            Spacer(Modifier.width(8.dp))
            IconButton(onClick = {
                if (draft.isNotBlank()) { onSend(draft); draft = "" }
            }) { Icon(Icons.Filled.Send, contentDescription = "Send") }
        }
    }
}
