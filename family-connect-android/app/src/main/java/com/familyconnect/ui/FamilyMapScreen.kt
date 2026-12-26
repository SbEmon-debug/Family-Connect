package com.familyconnect.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.firebase.database.*
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState

private data class LivePoint(val name: String, val lat: Double, val lng: Double)

@Composable
fun FamilyMapScreen() {
    var points by remember { mutableStateOf<List<LivePoint>>(emptyList()) }

    DisposableEffect(Unit) {
        val ref = FirebaseDatabase.getInstance().getReference("locations")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                points = snapshot.children.mapNotNull { child ->
                    val name = child.child("name").getValue(String::class.java) ?: return@mapNotNull null
                    val lat = child.child("lat").getValue(Double::class.java) ?: return@mapNotNull null
                    val lng = child.child("lng").getValue(Double::class.java) ?: return@mapNotNull null
                    LivePoint(name, lat, lng)
                }
            }
            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        onDispose { ref.removeEventListener(listener) }
    }

    if (points.isEmpty()) {
        Text("No family members are currently sharing their location.")
        return
    }

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(points.first().lat, points.first().lng), 11f)
    }

    GoogleMap(modifier = Modifier.fillMaxSize(), cameraPositionState = cameraPositionState) {
        points.forEach { p ->
            Marker(state = MarkerState(position = LatLng(p.lat, p.lng)), title = p.name)
        }
    }
}
