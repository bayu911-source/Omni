package com.omniagent.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omniagent.app.domain.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { OmniAgentScreen() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OmniAgentScreen() {
    var goal by remember { mutableStateOf("") }
    var run by remember { mutableStateOf<RunSnapshot?>(null) }
    val runner = remember { SequentialAgentRunner(emptyMap()) }
    MaterialTheme {
        Scaffold(topBar = { TopAppBar(title = { Text("OmniAgent 0.5.0") }) }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Hybrid Android agent · bounded sequential runtime", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(goal, { goal = it }, label = { Text("Tujuan tugas") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    if (goal.isNotBlank()) {
                        run = runner.advance(runner.createRun(
                            id = System.currentTimeMillis().toString(), goal = goal,
                            steps = listOf(
                                PlannedStep("understand", "Pahami tujuan", "Validasi tujuan yang dimasukkan."),
                                PlannedStep("decompose", "Pecah tugas", "Buat alur langkah yang dapat diperiksa."),
                                PlannedStep("verify", "Verifikasi", "Tandai hasil rencana sebagai selesai.")
                            )
                        ))
                    }
                }, enabled = goal.isNotBlank()) { Text("Susun dan jalankan rencana") }
                run?.let { snapshot ->
                    Text("Status: ${snapshot.status}", style = MaterialTheme.typography.titleMedium)
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(snapshot.records) { record ->
                            ElevatedCard(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(record.step.title, style = MaterialTheme.typography.titleSmall)
                                    Text(record.step.description)
                                    Text(record.status.name, style = MaterialTheme.typography.labelMedium)
                                    record.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
