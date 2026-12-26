package com.familyconnect.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.familyconnect.data.FamilyGroup

/**
 * Shown when the signed-in user doesn't belong to a family group yet: they can
 * either start a new circle (and get a code to share) or join one with a code
 * a family member already shared with them.
 */
@Composable
fun FamilyGroupScreen(
    existingGroup: FamilyGroup?,
    onCreateGroup: (name: String) -> Unit,
    onJoinGroup: (code: String) -> Unit
) {
    var groupName by remember { mutableStateOf("") }
    var joinCode by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Your family circle", style = MaterialTheme.typography.headlineSmall)

        if (existingGroup != null) {
            Card {
                Column(Modifier.padding(16.dp)) {
                    Text(existingGroup.groupName, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text("Invite code — share this with a family member so they can join:")
                    Text(existingGroup.inviteCode, style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(8.dp))
                    Text("${existingGroup.memberUids.size} member(s) in this circle")
                }
            }
            return@Column
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Start a new family circle", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = groupName, onValueChange = { groupName = it },
                    label = { Text("Family name, e.g. \"Rahman Family\"") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onCreateGroup(groupName.ifBlank { "My Family" }) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Create circle") }
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Join an existing circle", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = joinCode, onValueChange = { joinCode = it },
                    label = { Text("6-digit invite code") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { if (joinCode.isNotBlank()) onJoinGroup(joinCode.trim()) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Join circle") }
            }
        }
    }
}
