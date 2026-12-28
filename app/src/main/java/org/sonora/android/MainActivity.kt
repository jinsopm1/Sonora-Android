package org.sonora.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val SonoraBackground = Color(0xFF101311)
private val SonoraSurface = Color(0xFF1A211D)
private val SonoraAccent = Color(0xFFB7D7B0)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Load the official Rust core and give it the Android context before any core object starts.
        runCatching {
            System.loadLibrary("sonora_core")
            org.sonorahq.sonora.model.NativeHost.attach(
                applicationContext,
                filesDir.absolutePath,
                cacheDir.absolutePath
            )
        }.onFailure { android.util.Log.e("Sonora", "Could not initialise native core", it) }
        setContent {
            MaterialTheme {
                SonoraApp()
            }
        }
    }
}

@Composable
private fun SonoraApp() {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Inicio", "Buscar", "Biblioteca", "Ajustes")
    Surface(modifier = Modifier.fillMaxSize(), color = SonoraBackground) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Text("SONORA", color = SonoraAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Text(tabs[selectedTab], color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                Box(
                    modifier = Modifier.fillMaxWidth().background(SonoraSurface, RoundedCornerShape(24.dp)).padding(22.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Tu música, en un solo lugar", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Medium)
                        Text(
                            "La aplicación Android está en preparación. La búsqueda y reproducción se conectarán al motor oficial de Sonora Core.",
                            color = Color(0xFFB7C1BA), fontSize = 14.sp, lineHeight = 21.sp
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("PRÓXIMAMENTE", color = SonoraAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("Biblioteca · Búsqueda · Cola · Reproducción", color = Color(0xFFD9E0DA), fontSize = 15.sp)
            }
            NavigationBar(containerColor = SonoraSurface) {
                tabs.forEachIndexed { index, title ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = {
                            when (index) {
                                1 -> Icon(Icons.Default.Search, contentDescription = title)
                                2 -> Icon(Icons.Default.LibraryMusic, contentDescription = title)
                                3 -> Icon(Icons.Default.Settings, contentDescription = title)
                                else -> Text("S", color = SonoraAccent, fontWeight = FontWeight.Bold)
                            }
                        },
                        label = { Text(title) }
                    )
                }
            }
        }
    }
}
