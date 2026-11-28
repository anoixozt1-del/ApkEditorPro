package com.beehepbe.apkeditorpro

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        setContent {
            var dark by remember { mutableStateOf(prefs.getBoolean("dark", false)) } // default: white theme
            AppTheme(dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    EditorScreen(dark = dark, onDarkChange = {
                        dark = it
                        prefs.edit().putBoolean("dark", it).apply()
                    })
                }
            }
        }
    }
}

private fun displayName(ctx: Context, uri: Uri): String =
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "file"

private fun isPoolFile(n: String) =
    n == "AndroidManifest.xml" || n == "resources.arsc" || (n.startsWith("res/") && n.endsWith(".xml")) ||
        Regex("classes[0-9]*\\.dex").matches(n)

private fun fmtSize(b: Long): String = when {
    b < 1024 -> "$b B"
    b < 1024 * 1024 -> String.format("%.1f KB", b / 1024.0)
    else -> String.format("%.1f MB", b / 1048576.0)
}

@Composable
private fun FileBadge(name: String) {
    val ext = name.substringAfterLast('.', "").uppercase().take(4).ifEmpty { "FILE" }
    Box(
        Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(
            ext, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
private fun RoundIconButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.softShadow(radius = 24.dp, elevation = 8.dp),
        shape = CircleShape, color = MaterialTheme.colorScheme.surface
    ) { IconButton(onClick = onClick, content = content) }
}

@Composable
private fun ThemeOption(title: String, swatch: Color, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(28.dp).clip(CircleShape).background(swatch).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun SettingsScreen(dark: Boolean, onDarkChange: (Boolean) -> Unit, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundIconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Yza") }
            Text("Sazlamalar", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        SoftCard(Modifier.fillMaxWidth()) {
            Text("Tema", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.size(8.dp))
            ThemeOption("Ak tema", Color(0xFFFFFFFF), !dark) { onDarkChange(false) }
            ThemeOption("Gara tema", Color(0xFF14161C), dark) { onDarkChange(true) }
        }
        SoftCard(Modifier.fillMaxWidth()) {
            Text("Hakynda", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.size(6.dp))
            Text("APK Editor Pro 1.0", style = MaterialTheme.typography.bodyMedium)
            Text(
                "APK faýllaryny açýar, setirleri, suratlary we faýllary üýtgedýär, täzeden gol çekýär we gurnaýar.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun EditorScreen(dark: Boolean, onDarkChange: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val work = remember { File(ctx.cacheDir, "work.apk") }

    var entries by remember { mutableStateOf(emptyList<ApkEntry>()) }
    var status by remember { mutableStateOf("APK faýlyny saýlaň") }
    var busy by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var editName by remember { mutableStateOf<String?>(null) }
    var editText by remember { mutableStateOf("") }
    var replaceName by remember { mutableStateOf<String?>(null) }
    var undoCount by remember { mutableStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }

    // string-pool editor state
    var strFile by remember { mutableStateOf<String?>(null) }
    var pool by remember { mutableStateOf(emptyList<String>()) }
    var info by remember { mutableStateOf<ManifestInfo?>(null) }
    var strQuery by remember { mutableStateOf("") }
    var strEditIdx by remember { mutableStateOf(-1) }
    var strEditText by remember { mutableStateOf("") }

    fun task(msg: String, block: () -> String) {
        scope.launch {
            busy = true
            status = msg
            status = try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: Throwable) {
                "Ýalňyşlyk: ${e.message}"
            }
            entries = if (work.exists()) {
                try { withContext(Dispatchers.IO) { ApkTools.list(work) } } catch (e: Throwable) { emptyList() }
            } else emptyList()
            loaded = entries.isNotEmpty()
            undoCount = ApkTools.undoCount(work)
            busy = false
        }
    }

    suspend fun loadStrings(name: String) {
        val r = withContext(Dispatchers.IO) {
            val b = ApkTools.read(work, name) ?: error("Faýl tapylmady")
            val l = if (name.endsWith(".dex")) DexTools.strings(b) else StringPool.parse(b).strings
            l to (if (name == "AndroidManifest.xml") StringPool.manifestInfo(b, l) else null)
        }
        pool = r.first
        info = r.second
    }

    fun openStrings(name: String) {
        scope.launch {
            try {
                loadStrings(name)
                strQuery = ""
                strFile = name
            } catch (e: Throwable) {
                status = "Ýalňyşlyk: ${e.message}"
            }
        }
    }

    fun saveString(name: String, idx: Int, value: String) {
        scope.launch {
            busy = true
            status = "Ýazylýar…"
            try {
                withContext(Dispatchers.IO) { ApkTools.replaceString(work, name, idx, value) }
                loadStrings(name)
                entries = withContext(Dispatchers.IO) { ApkTools.list(work) }
                undoCount = ApkTools.undoCount(work)
                status = "Üýtgedildi: #$idx"
            } catch (e: Throwable) {
                status = "Ýalňyşlyk: ${e.message}"
            }
            busy = false
        }
    }

    fun undoNow() {
        scope.launch {
            busy = true
            status = try {
                val ok = withContext(Dispatchers.IO) { ApkTools.undo(work) }
                if (ok) "Soňky üýtgetme ýatyryldy" else "Yzyna alara zat ýok"
            } catch (e: Throwable) {
                "Ýalňyşlyk: ${e.message}"
            }
            try {
                entries = withContext(Dispatchers.IO) { ApkTools.list(work) }
                strFile?.let { loadStrings(it) }
            } catch (e: Throwable) {
                // the open strings file may no longer exist after undo
            }
            undoCount = ApkTools.undoCount(work)
            busy = false
        }
    }

    val openApk = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) task("APK ýüklenýär…") {
            ApkTools.clearUndo(work)
            ctx.contentResolver.openInputStream(uri)!!.use { i -> work.outputStream().use { o -> i.copyTo(o) } }
            "Açyldy: ${displayName(ctx, uri)}"
        }
    }

    val pickReplace = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val name = replaceName
        if (uri != null && name != null) task("Çalşylýar…") {
            var data = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            var note = ""
            if (ApkTools.isImage(name)) {
                val orig = ApkTools.read(work, name)
                if (orig != null) {
                    data = ApkTools.resizeLike(orig, data, name)
                    note = " (asyl ölçege getirildi)"
                }
            }
            ApkTools.edit(work, mapOf(name to data), emptySet())
            "Çalşyldy: $name$note"
        }
    }

    val pickAdd = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) task("Goşulýar…") {
            val data = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            val n = "assets/" + displayName(ctx, uri)
            ApkTools.edit(work, mapOf(n to data), emptySet())
            "Goşuldy: $n"
        }
    }

    val save = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri ->
        if (uri != null) task("Gol çekilýär…") {
            val signed = File(ctx.cacheDir, "signed.apk")
            ApkTools.sign(work, signed)
            ctx.contentResolver.openOutputStream(uri)!!.use { o -> signed.inputStream().use { it.copyTo(o) } }
            signed.delete()
            "Saklandy (v2/v3 gol bilen)"
        }
    }

    fun beginEdit(name: String) {
        scope.launch {
            val b = withContext(Dispatchers.IO) { ApkTools.read(work, name) }
            if (b != null && b.size <= 500_000 && ApkTools.isText(b)) {
                editText = String(b, Charsets.UTF_8)
                editName = name
            } else {
                status = "Bu faýl tekst däl ýa-da gaty uly (ikilik format)"
            }
        }
    }

    fun installNow() {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            status = "Rugsat beriň, soňra ýene \"Gurna\" basyň"
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
            )
        } else {
            task("Gol çekilýär we gurnalýar…") {
                val signed = File(ctx.cacheDir, "install.apk")
                ApkTools.sign(work, signed)
                Installer.install(ctx, signed)
                "Gurnama dialogy açylmaly"
            }
        }
    }

    BackHandler(enabled = strFile != null || showSettings) {
        if (strFile != null) strFile = null else showSettings = false
    }

    val filtered = remember(entries, query) {
        if (query.isBlank()) entries else entries.filter { it.name.contains(query, ignoreCase = true) }
    }
    val shown = remember(pool, strQuery) {
        pool.withIndex().filter { strQuery.isBlank() || it.value.contains(strQuery, ignoreCase = true) }
    }
    val statusColor =
        if (status.startsWith("Ýalňyşlyk")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    val sf = strFile
    val btnShape = RoundedCornerShape(14.dp)

    if (showSettings) {
        SettingsScreen(dark, onDarkChange) { showSettings = false }
    } else if (sf == null) {
        // ---------------- main screen ----------------
        LazyColumn(
            Modifier.fillMaxSize().safeDrawingPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("APK Editor Pro", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            if (loaded) "${entries.size} faýl açyk" else "Başlamak üçin APK saýlaň",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    RoundIconButton({ showSettings = true }) { Icon(Icons.Filled.Settings, contentDescription = "Sazlamalar") }
                }
            }
            item {
                SoftCard(Modifier.fillMaxWidth()) {
                    Text(status, style = MaterialTheme.typography.bodyMedium, color = statusColor)
                    if (busy) {
                        Spacer(Modifier.size(10.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)))
                    }
                    Spacer(Modifier.size(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { openApk.launch(arrayOf("*/*")) }, enabled = !busy,
                            shape = btnShape, modifier = Modifier.weight(1f)
                        ) { Text("APK aç") }
                        FilledTonalButton(
                            onClick = { pickAdd.launch(arrayOf("*/*")) }, enabled = loaded && !busy,
                            shape = btnShape, modifier = Modifier.weight(1f)
                        ) { Text("Faýl goş") }
                    }
                    Spacer(Modifier.size(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(
                            onClick = { save.launch("apk_editor_pro_out.apk") }, enabled = loaded && !busy,
                            shape = btnShape, modifier = Modifier.weight(1f)
                        ) { Text("Sakla") }
                        Button(
                            onClick = { installNow() }, enabled = loaded && !busy,
                            shape = btnShape, modifier = Modifier.weight(1f)
                        ) { Text("Gurna") }
                    }
                    Spacer(Modifier.size(10.dp))
                    OutlinedButton(
                        onClick = { undoNow() }, enabled = undoCount > 0 && !busy,
                        shape = btnShape, modifier = Modifier.fillMaxWidth()
                    ) { Text("Yzyna al ($undoCount)") }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        placeholder = { Text("Faýl gözle") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true, shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = { query = "ic_launcher" }, label = { Text("Ikonalar") })
                        AssistChip(onClick = { query = ".dex" }, label = { Text("DEX") })
                        AssistChip(onClick = { query = "" }, label = { Text("Hemmesi") })
                    }
                }
            }
            if (filtered.isEmpty()) {
                item {
                    Text(
                        if (loaded) "Faýl tapylmady" else "Heniz APK açylmady",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
            items(filtered, key = { it.name }) { e ->
                SoftCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FileBadge(e.name)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                e.name.substringAfterLast('/'), style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis
                            )
                            val dir = e.name.substringBeforeLast('/', "")
                            Text(
                                (if (dir.isNotEmpty()) "$dir · " else "") + fmtSize(e.size) + if (e.stored) " · stored" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        if (isPoolFile(e.name)) {
                            TextButton(onClick = { openStrings(e.name) }, enabled = !busy) { Text("Setirler") }
                        } else {
                            TextButton(onClick = { beginEdit(e.name) }, enabled = !busy) { Text("Üýtget") }
                        }
                        TextButton(
                            onClick = { replaceName = e.name; pickReplace.launch(arrayOf("*/*")) },
                            enabled = !busy
                        ) { Text("Çalyş") }
                        TextButton(
                            onClick = {
                                task("Pozulýar…") {
                                    ApkTools.edit(work, emptyMap(), setOf(e.name))
                                    "Pozuldy: ${e.name}"
                                }
                            },
                            enabled = !busy
                        ) { Text("Poz", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    } else {
        // ---------------- strings screen ----------------
        LazyColumn(
            Modifier.fillMaxSize().safeDrawingPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RoundIconButton({ strFile = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Yza")
                    }
                    Column(Modifier.weight(1f)) {
                        Text(sf, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${pool.size} setir", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { undoNow() }, enabled = undoCount > 0 && !busy,
                        shape = btnShape
                    ) { Text("Yzyna al ($undoCount)") }
                }
            }
            item {
                SoftCard(Modifier.fillMaxWidth()) {
                    Text(status, style = MaterialTheme.typography.bodyMedium, color = statusColor)
                    if (busy) {
                        Spacer(Modifier.size(10.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)))
                    }
                    if (sf.endsWith(".dex")) {
                        Spacer(Modifier.size(10.dp))
                        Text(
                            "Täze setir köne setirden uzyn bolup bilmez; gysga bolsa boşluk bilen doldurylýar. " +
                                "Klas, metod we meýdan atlaryny üýtgetme.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    info?.let { mi ->
                        Spacer(Modifier.size(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (mi.packageIdx >= 0 && mi.packageIdx < pool.size) {
                                Button(
                                    onClick = { strEditIdx = mi.packageIdx; strEditText = pool[mi.packageIdx] },
                                    shape = btnShape
                                ) { Text("Paket ady") }
                            }
                            if (mi.labelIdx >= 0 && mi.labelIdx < pool.size) {
                                FilledTonalButton(
                                    onClick = { strEditIdx = mi.labelIdx; strEditText = pool[mi.labelIdx] },
                                    shape = btnShape
                                ) { Text("Programma ady") }
                            }
                        }
                        if (mi.labelIdx < 0 && mi.labelResId != 0) {
                            Spacer(Modifier.size(8.dp))
                            Text(
                                "Programma ady resurs görnüşinde (" + String.format("0x%08x", mi.labelResId) +
                                    "). Ony resources.arsc içindäki setirlerden gözläp üýtget.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = strQuery, onValueChange = { strQuery = it },
                    placeholder = { Text("Setir gözle") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true, shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            items(shown, key = { it.index }) { iv ->
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { strEditIdx = iv.index; strEditText = iv.value }
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    Text(
                        "#${iv.index}", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(iv.value, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }

    editName?.let { n ->
        AlertDialog(
            onDismissRequest = { editName = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(n, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                OutlinedTextField(
                    value = editText, onValueChange = { editText = it },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 400.dp)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val data = editText.toByteArray(Charsets.UTF_8)
                    editName = null
                    task("Ýazylýar…") {
                        ApkTools.edit(work, mapOf(n to data), emptySet())
                        "Üýtgedildi: $n"
                    }
                }) { Text("Sakla") }
            },
            dismissButton = { TextButton(onClick = { editName = null }) { Text("Ýap") } }
        )
    }

    if (strEditIdx >= 0 && sf != null) {
        AlertDialog(
            onDismissRequest = { strEditIdx = -1 },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Setir #$strEditIdx") },
            text = {
                OutlinedTextField(
                    value = strEditText, onValueChange = { strEditText = it },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 300.dp)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val i = strEditIdx
                    strEditIdx = -1
                    saveString(sf, i, strEditText)
                }) { Text("Sakla") }
            },
            dismissButton = { TextButton(onClick = { strEditIdx = -1 }) { Text("Ýap") } }
        )
    }
}
