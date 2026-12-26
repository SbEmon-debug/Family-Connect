package com.familyconnect.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.familyconnect.data.Chat

@Composable
fun HomeScreen(
    chats: List<Chat>,
    onOpenChat: (Chat) -> Unit,
    onOpenMap: () -> Unit,
    onNewChat: () -> Unit
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Family Connect") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onNewChat) { Text("+") }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Button(onClick = onOpenMap, modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                Text("Family map (live location)")
            }
            LazyColumn {
                items(chats) { chat ->
                    ListItem(
                        headlineContent = { Text(chat.title.ifBlank { "Family chat" }) },
                        supportingContent = { Text(chat.lastMessage) },
                        modifier = Modifier.clickable { onOpenChat(chat) }
                    )
                    Divider()
                }
            }
        }
    }
}
