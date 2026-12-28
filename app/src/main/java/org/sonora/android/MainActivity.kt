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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Button
import uniffi.sonora_core.SignInMethod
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

private val Background = Color(0xFF101311)
private val SurfaceColor = Color(0xFF1A211D)
private val Accent = Color(0xFFB7D7B0)
private val Muted = Color(0xFFB7C1BA)

class MainActivity : ComponentActivity() {
    private var controller: CoreController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        controller = CoreController(applicationContext)
        setContent {
            MaterialTheme {
                SonoraApp(controller = controller)
            }
        }
    }

    override fun onDestroy() {
        controller?.shutdown()
        controller = null
        super.onDestroy()
    }
}

@Composable
private fun SonoraApp(controller: CoreController?) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Inicio", "Buscar", "Biblioteca", "Ajustes")
    val icons = listOf(Icons.Default.Home, Icons.Default.Search, Icons.Default.LibraryMusic, Icons.Default.Settings)

    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 22.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SONORA", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                        Text(tabs[selectedTab], color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        modifier = Modifier.background(SurfaceColor, CircleShape).padding(horizontal = 13.dp, vertical = 9.dp)
                    ) {
                        Text("ANDROID", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                }

                when (selectedTab) {
                    0 -> HomeScreen(controller)
                    1 -> SearchScreen(controller)
                    2 -> LibraryScreen(controller)
                    else -> SettingsScreen(controller)
                }
            }

            NavigationBar(containerColor = SurfaceColor) {
                tabs.forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(icons[index], contentDescription = label) },
                        label = { Text(label) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(controller: CoreController?) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceColor),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Tu música, en un solo lugar", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Text(controller?.status ?: "Preparando el motor…", color = Accent, fontSize = 13.sp)
            controller?.error?.let { Text(it, color = Color(0xFFFFB4AB), fontSize = 12.sp) }
            Text(
                "El motor oficial de Sonora está integrado como biblioteca nativa. Las cuentas guardadas se restauran desde el almacenamiento privado del teléfono.",
                color = Muted, fontSize = 13.sp, lineHeight = 20.sp
            )
        }
    }

    controller?.playback?.track?.let { track ->
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceColor),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("REPRODUCIENDO", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text(track.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(track.artists, color = Muted, fontSize = 12.sp, maxLines = 1)
                }
                Button(onClick = { controller.togglePlay() }) {
                    Text("Pausa")
                }
            }
        }
    }

    Text("SERVICIOS DISPONIBLES", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
    if (controller == null || controller.services.isEmpty()) {
        Text("Cargando catálogo de servicios…", color = Muted, fontSize = 13.sp)
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(controller.services, key = { it.slug }) { service ->
                Row(
                    modifier = Modifier.fillMaxWidth().background(SurfaceColor, RoundedCornerShape(14.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(service.name, color = Color.White, fontWeight = FontWeight.Medium)
                        Text(service.methods.joinToString(" · ") { it.name.lowercase() }, color = Muted, fontSize = 11.sp)
                    }
                    if (service.methods.contains(SignInMethod.ANONYMOUS)) {
                        Button(onClick = { controller?.connectAnonymous(service.slug) }) {
                            Text("Conectar")
                        }
                    } else {
                        Text("›", color = Accent, fontSize = 20.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchScreen(controller: CoreController?) {
    var query by remember { androidx.compose.runtime.mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("BUSCAR EN TUS SERVICIOS", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Canción, artista o álbum") }
        )
        Button(onClick = { controller?.search(query) }, modifier = Modifier.fillMaxWidth()) {
            Text("Buscar música")
        }
        Text(controller?.searchMessage ?: "El motor se está iniciando…", color = Muted, fontSize = 12.sp)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(controller?.searchResults ?: emptyList(), key = { "${it.provider}:${it.id}" }) { track ->
                Row(
                    modifier = Modifier.fillMaxWidth().background(SurfaceColor, RoundedCornerShape(14.dp)).padding(13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(track.name, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1)
                        Text(track.artists, color = Muted, fontSize = 12.sp, maxLines = 1)
                    }
                    Button(onClick = { controller?.play(track) }, enabled = track.playable) {
                        Text("Play")
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryScreen(controller: CoreController?) {
    Text("CUENTAS CONECTADAS", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
    if (controller == null || controller.accounts.isEmpty()) {
        Text("Todavía no hay cuentas restauradas. Seleccione un servicio para iniciar sesión cuando esté habilitada la pantalla de conexión.", color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(controller.accounts, key = { it.slug }) { account ->
                Column(Modifier.fillMaxWidth().background(SurfaceColor, RoundedCornerShape(14.dp)).padding(14.dp)) {
                    Text(account.service, color = Color.White, fontWeight = FontWeight.Medium)
                    Text(account.name, color = Muted, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(controller: CoreController?) {
    Text("ESTADO DEL MOTOR", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
    Text(controller?.status ?: "No iniciado", color = Color.White, fontSize = 15.sp)
    Text("Sonora Core · Rust + UniFFI", color = Muted, fontSize = 12.sp)
    Text("Los datos de sesión y biblioteca se guardan en el almacenamiento privado de esta aplicación.", color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
}

@Composable
private fun InfoScreen(title: String, description: String) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Text(description, color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
    }
}
