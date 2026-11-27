package app.quinceos

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import java.io.File

class MainActivity : ComponentActivity() {
    private val runner by lazy { QemuRunner(this) }
    private var vnc: VncClient? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val profiles = parseProfiles(assets.open("profiles.json").bufferedReader().readText())
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { Surface(Modifier.fillMaxSize()) { App(profiles) } } }
    }

    private fun copyIn(uri: Uri, profile: Profile, slot: Slot): String {
        val dest = File(filesDir, "boot/${profile.id}/${slot.id}").apply { parentFile!!.mkdirs() }
        contentResolver.openInputStream(uri)!!.use { i -> dest.outputStream().use { i.copyTo(it) } }
        return dest.absolutePath
    }

    @Composable
    fun App(profiles: List<Profile>) {
        var sel by remember { mutableStateOf(profiles[0]) }
        val files = remember { mutableStateMapOf<String, String>() }
        val logs = remember { mutableStateListOf<String>() }
        var tick by remember { mutableIntStateOf(0) }
        var bmp by remember { mutableStateOf<Bitmap?>(null) }
        var status by remember { mutableStateOf("Idle") }
        var pendingSlot by remember { mutableStateOf<Slot?>(null) }

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val slot = pendingSlot; if (uri != null && slot != null) {
                status = "Copying ${slot.label}..."
                Thread { val p = copyIn(uri, sel, slot); runOnUiThread { files[slot.id] = p; status = "Loaded ${slot.label}" } }.start()
            }
        }
        fun log(s: String) = runOnUiThread { logs.add(s); if (logs.size > 300) logs.removeAt(0) }

        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("QuinceOS", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                profiles.forEach { p ->
                    FilterChip(selected = p == sel, onClick = { sel = p; files.clear() }, label = { Text(p.arch + " · " + p.id) })
                }
            }
            Text("${sel.name}\n${sel.iosRange}\n${sel.note}", style = MaterialTheme.typography.bodySmall)
            LazyColumn(Modifier.weight(1f)) {
                items(sel.slots) { s ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(s.label + if (s.required) " *" else "")
                            Text(files[s.id]?.let { File(it).length() / 1024 / 1024 }?.let { "$it MB loaded" } ?: "empty",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(onClick = { pendingSlot = s; picker.launch(arrayOf("*/*")) }) { Text("Insert") }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val miss = missingRequired(sel, files)
                    if (miss.isNotEmpty()) { status = "Missing: " + miss.joinToString { it.label }; return@Button }
                    runner.start(sel, files.toMap(), ::log)
                    vnc?.close()
                    vnc = VncClient({ bmp = it; runOnUiThread { tick++ } }, { s -> runOnUiThread { status = s } }).also { it.start() }
                }) { Text("Boot") }
                OutlinedButton(onClick = { runner.stop(); vnc?.close(); status = "Stopped" }) { Text("Stop") }
            }
            Text(status, style = MaterialTheme.typography.labelMedium)
            Box(Modifier.fillMaxWidth().height(240.dp).clipToBounds()) {
                Canvas(Modifier.fillMaxSize()) { tick; bmp?.let { drawImage(it.asImageBitmap()) } }
            }
            LazyColumn(Modifier.height(120.dp)) { items(logs.takeLast(40)) { Text(it, style = MaterialTheme.typography.labelSmall) } }
        }
    }
}
