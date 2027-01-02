package com.omniagent.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.omniagent.app.data.AgentAuditStore
import com.omniagent.app.data.ChatMemoryStore
import com.omniagent.app.data.CloudChatClient
import com.omniagent.app.domain.AgentEngine
import com.omniagent.app.domain.AuditEvent
import com.omniagent.app.domain.SequentialAgentRunner
import com.omniagent.app.domain.ContextManager
import com.omniagent.app.domain.TaskPlan
import com.omniagent.app.domain.TaskPlanner
import com.omniagent.app.domain.ToolRequest
import com.omniagent.app.domain.ToolRouter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private data class UiMessage(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("omni_settings", MODE_PRIVATE)
        val memory = ChatMemoryStore(applicationContext)
        val auditStore = AgentAuditStore(applicationContext)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF8AB4F8), secondary = Color(0xFF80CBC4))) {
                OmniScreen(
                    memory = memory,
                    auditStore = auditStore,
                    initialBaseUrl = prefs.getString("base_url", "https://api.openai.com/v1") ?: "https://api.openai.com/v1",
                    initialModel = prefs.getString("model", "gpt-4.1-mini") ?: "gpt-4.1-mini",
                    saveSettings = { url, model -> prefs.edit().putString("base_url", url).putString("model", model).apply() },
                    launchApp = { packageName ->
                        val intent = packageManager.getLaunchIntentForPackage(packageName)
                            ?: throw IllegalStateException("Aplikasi tidak ditemukan atau tidak dapat dibuka.")
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(intent)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OmniScreen(
    memory: ChatMemoryStore,
    auditStore: AgentAuditStore,
    initialBaseUrl: String,
    initialModel: String,
    saveSettings: (String, String) -> Unit,
    launchApp: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val cloud = remember { CloudChatClient() }
    val local = remember { AgentEngine() }
    val contextManager = remember { ContextManager() }
    val router = remember { ToolRouter() }
    val planner = remember { TaskPlanner() }
    val runner = remember { SequentialAgentRunner(emptyMap()) }
    val messages = remember {
        mutableStateListOf<UiMessage>().apply {
            memory.latest(100).forEach { add(UiMessage(it.content, it.role == "user")) }
            if (isEmpty()) add(UiMessage("Halo, saya OmniAgent. Riwayat percakapan disimpan lokal di perangkat.", false))
        }
    }
    var input by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf(initialBaseUrl) }
    var model by remember { mutableStateOf(initialModel) }
    var apiKey by remember { mutableStateOf("") }
    var settingsOpen by remember { mutableStateOf(false) }
    var clearHistoryOpen by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var activeChatJob by remember { mutableStateOf<Job?>(null) }
    var pending by remember { mutableStateOf<ToolRequest?>(null) }
    var pendingToolRunId by remember { mutableStateOf<String?>(null) }
    var pendingPlan by remember { mutableStateOf<TaskPlan?>(null) }
    var pendingPlanRunId by remember { mutableStateOf<String?>(null) }
    var auditOpen by remember { mutableStateOf(false) }
    var auditText by remember { mutableStateOf("Belum ada riwayat audit.") }
    var status by remember { mutableStateOf("Hybrid • offline") }
    var activityLog by remember { mutableStateOf("Belum ada tindakan perangkat.") }
    var errorText by remember { mutableStateOf<String?>(null) }

    // Keep credentials only while the app is foregrounded; clear on background/lock.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                apiKey = ""
                activeChatJob?.cancel()
                activeChatJob = null
                busy = false
                if (status == "Cloud AI • tersambung" || status == "Hybrid • cloud siap") {
                    status = "Hybrid • offline"
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun addMessage(text: String, fromUser: Boolean) {
        messages.add(UiMessage(text, fromUser))
        memory.append(if (fromUser) "user" else "assistant", text)
    }

    Scaffold(topBar = {
        TopAppBar(title = {
            Column {
                Text("OmniAgent", fontWeight = FontWeight.Bold)
                Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(activityLog, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary, maxLines = 1)
            }
        }, actions = {
            IconButton(onClick = { clearHistoryOpen = true }) {
                Icon(Icons.Default.Add, contentDescription = "Percakapan baru")
            }
            IconButton(onClick = {
                auditText = auditStore.latestAll(100).takeIf { it.isNotEmpty() }?.joinToString("\n") {
                    "${it.type} • run ${it.runId} • ${it.detail}"
                } ?: "Belum ada riwayat audit."
                auditOpen = true
            }) { Icon(Icons.Default.History, contentDescription = "Riwayat audit") }
            IconButton(onClick = { settingsOpen = true }) { Icon(Icons.Default.Settings, contentDescription = "Pengaturan AI") }
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 14.dp)) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages) { msg ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start) {
                        Surface(
                            color = if (msg.fromUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(18.dp), modifier = Modifier.widthIn(max = 340.dp)
                        ) {
                            Text(msg.text, Modifier.padding(13.dp), color = if (msg.fromUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            }
            errorText?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f),
                    placeholder = { Text("Tulis pesan atau perintah…") }, maxLines = 4, enabled = !busy
                )
                FilledIconButton(onClick = {
                    val prompt = input.trim()
                    if (prompt.isNotEmpty() && !busy) {
                        input = ""
                        errorText = null
                        addMessage(prompt, true)
                        val normalizedPrompt = prompt.trim()
                        if (normalizedPrompt.startsWith("rencanakan ", ignoreCase = true) ||
                            normalizedPrompt.startsWith("buat rencana ", ignoreCase = true)) {
                            val goal = Regex("(?i)^(?:rencanakan|buat\\s+rencana)\\s+")
                                .replaceFirst(normalizedPrompt, "").trim()
                            runCatching { planner.plan(goal) }
                                .onSuccess {
                                    pendingPlan = it
                                    val runId = "plan-${System.currentTimeMillis()}"
                                    pendingPlanRunId = runId
                                    val snapshot = runner.createRun(runId, it.goal, it.steps)
                                    snapshot.audit.forEach { event -> auditStore.append(runId, event) }
                                    status = "Rencana menunggu tinjauan"
                                    activityLog = "PLAN_REVIEW: ${it.steps.size} langkah"
                                }
                                .onFailure { addMessage("Tidak dapat menyusun rencana: ${it.message}", false) }
                        } else {
                        val tool = router.route(prompt)
                        if (tool != null) {
                            val runId = "tool-${System.currentTimeMillis()}"
                            pendingToolRunId = runId
                            auditStore.append(runId, AuditEvent(1, "RUN_CREATED", detail = "App launch requested: ${tool.displayName}."))
                            auditStore.append(runId, AuditEvent(2, "APPROVAL_REQUIRED", detail = "Waiting for user approval to open ${tool.displayName}."))
                            pending = tool
                            status = "Menunggu persetujuan"
                            activityLog = "WAITING_APPROVAL: ${tool.displayName}"
                        } else {
                            val context = contextManager.buildContext(memory.latest(100).dropLast(1))
                            busy = true
                            activeChatJob = scope.launch {
                                val fallback = local.localReply(prompt)
                                try {
                                    val answer = if (apiKey.isNotBlank()) {
                                        cloud.complete(baseUrl, model, apiKey, prompt, context).also { status = "Cloud AI • tersambung" }
                                    } else fallback ?: "AI cloud belum dikonfigurasi. Buka Pengaturan untuk menghubungkan endpoint model. Mode offline mendukung bantuan dan rencana dasar."
                                    addMessage(answer, false)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (e: Exception) {
                                    status = "Hybrid • cloud gagal"
                                    addMessage(fallback ?: "Permintaan cloud gagal. Periksa koneksi, endpoint, model, dan API key.", false)
                                } finally {
                                    busy = false
                                    activeChatJob = null
                                }
                            }
                        }
                        }
                    }
                }, enabled = input.isNotBlank() && !busy) { Icon(Icons.Default.Send, contentDescription = "Kirim") }
            }
        }
    }

    pendingPlan?.let { plan ->
        AlertDialog(
            onDismissRequest = {
                pendingPlanRunId?.let { runId ->
                    auditStore.append(runId, AuditEvent(2, "PLAN_REJECTED", detail = "Review dialog dismissed without approval."))
                }
                activityLog = "PLAN_REJECTED: ditutup tanpa persetujuan"
                status = "Hybrid • siap"
                pendingPlan = null
                pendingPlanRunId = null
            },
            title = { Text("Tinjau rencana tugas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(plan.render(), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Persetujuan ini hanya menyimpan rencana dalam percakapan. Tidak ada tindakan perangkat atau layanan eksternal yang dijalankan.",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingPlanRunId?.let { runId ->
                        auditStore.append(runId, AuditEvent(2, "PLAN_APPROVED", detail = "User approved the plan for review only; no steps executed."))
                    }
                    addMessage("Rencana disetujui untuk ditinjau. Belum ada tindakan yang dijalankan.\\n\\n${plan.render()}", false)
                    activityLog = "PLAN_APPROVED: ${plan.steps.size} langkah"
                    status = "Hybrid • siap"
                    pendingPlan = null
                    pendingPlanRunId = null
                }) { Text("Setujui rencana") }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingPlanRunId?.let { runId ->
                        auditStore.append(runId, AuditEvent(2, "PLAN_REJECTED", detail = "User rejected the plan."))
                    }
                    addMessage("Rencana tugas dibatalkan.", false)
                    activityLog = "PLAN_REJECTED: pengguna menolak"
                    status = "Hybrid • siap"
                    pendingPlan = null
                    pendingPlanRunId = null
                }) { Text("Tolak") }
            }
        )
    }

    pending?.let { request ->
        AlertDialog(
            onDismissRequest = {
                pendingToolRunId?.let { runId ->
                    auditStore.append(runId, AuditEvent(3, "APPROVAL_REJECTED", detail = "Approval dialog dismissed; app was not opened."))
                }
                activityLog = "BLOCKED: persetujuan dibatalkan"
                status = "Hybrid • siap"
                pending = null
                pendingToolRunId = null
            },
            title = { Text("Konfirmasi tindakan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Buka aplikasi ${request.displayName}?")
                    Text(request.explanation, style = MaterialTheme.typography.bodySmall)
                    Text("Tool: ${request.toolId}. Tidak ada tindakan sebelum Anda menyetujui.", style = MaterialTheme.typography.labelSmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val runId = pendingToolRunId
                    try {
                        runId?.let { auditStore.append(it, AuditEvent(3, "APPROVAL_GRANTED", detail = "User approved opening ${request.displayName}.")) }
                        launchApp(request.packageName)
                        runId?.let { auditStore.append(it, AuditEvent(4, "STEP_SUCCEEDED", detail = "Android launch request submitted for ${request.displayName}.")) }
                        activityLog = "SUCCEEDED: ${request.displayName} dibuka"
                        status = "Tool • berhasil"
                        addMessage("Permintaan membuka aplikasi ${request.displayName} telah dikirim ke Android.", false)
                    } catch (e: Exception) {
                        runId?.let { auditStore.append(it, AuditEvent(4, "STEP_FAILED", detail = "Android could not launch ${request.displayName}.")) }
                        activityLog = "FAILED: ${e.message}"
                        addMessage("Tidak dapat membuka ${request.displayName}: ${e.message}", false)
                    } finally {
                        pending = null
                        pendingToolRunId = null
                    }
                }) { Text("Setujui") }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingToolRunId?.let { runId ->
                        auditStore.append(runId, AuditEvent(3, "APPROVAL_REJECTED", detail = "User rejected opening ${request.displayName}; app was not opened."))
                    }
                    activityLog = "BLOCKED: pengguna menolak"
                    status = "Hybrid • siap"
                    addMessage("Tindakan membuka ${request.displayName} dibatalkan.", false)
                    pending = null
                    pendingToolRunId = null
                }) { Text("Tolak") }
            }
        )
    }


    if (clearHistoryOpen) {
        AlertDialog(
            onDismissRequest = { clearHistoryOpen = false },
            title = { Text("Hapus riwayat percakapan?") },
            text = { Text("Semua pesan lokal yang tersimpan akan dihapus dari perangkat. Tindakan ini tidak dapat dibatalkan.") },
            confirmButton = {
                TextButton(onClick = {
                    memory.clear()
                    messages.clear()
                    clearHistoryOpen = false
                    status = if (apiKey.isBlank()) "Hybrid • offline" else "Hybrid • cloud siap"
                }) { Text("Hapus riwayat") }
            },
            dismissButton = {
                TextButton(onClick = { clearHistoryOpen = false }) { Text("Batal") }
            }
        )
    }

    if (auditOpen) {
        AlertDialog(
            onDismissRequest = { auditOpen = false },
            title = { Text("Riwayat audit lokal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Catatan lokal, maksimal 100 entri ditampilkan. Persetujuan rencana tidak menjalankan langkah atau tindakan perangkat.",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        LazyColumn(contentPadding = PaddingValues(12.dp)) {
                            items(auditText.split("\n")) { line ->
                                Text(line, style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { auditOpen = false }) { Text("Tutup") }
            }
        )
    }

    if (settingsOpen) {
        AlertDialog(
            onDismissRequest = { settingsOpen = false },
            title = { Text("Pengaturan AI cloud") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(baseUrl, { baseUrl = it }, label = { Text("Base URL HTTPS") }, singleLine = true)
                    OutlinedTextField(model, { model = it }, label = { Text("Model") }, singleLine = true)
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API key (session only)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Kunci dihapus otomatis saat aplikasi masuk ke latar belakang.",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall
                        )
                        TextButton(onClick = {
                            apiKey = ""
                            status = "Hybrid • offline"
                        }, enabled = apiKey.isNotBlank()) { Text("Hapus key") }
                    }
                    Text(
                        "API key tidak ditulis ke database atau preferensi. Masukkan kembali setelah aplikasi kembali dari latar belakang.",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (baseUrl.startsWith("https://") && model.isNotBlank()) {
                        saveSettings(baseUrl, model)
                        status = if (apiKey.isBlank()) "Hybrid • offline" else "Hybrid • cloud siap"
                        settingsOpen = false
                    } else errorText = "Base URL wajib menggunakan HTTPS dan model tidak boleh kosong."
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { settingsOpen = false }) { Text("Tutup") } }
        )
    }
}
