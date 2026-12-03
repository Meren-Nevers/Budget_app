package com.merennevers.budget.feature.more

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.merennevers.budget.R
import com.merennevers.budget.data.db.SettingsEntity
import com.merennevers.budget.data.exporter.ExportPayload
import com.merennevers.budget.data.exporter.ExportService
import com.merennevers.budget.data.exporter.ImportPreview
import com.merennevers.budget.data.exporter.MergeStrategy
import com.merennevers.budget.data.prefs.AppPreferences
import com.merennevers.budget.data.repository.BudgetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class ImportExportUiState(
    val settings: SettingsEntity? = null,
    val profileId: Long? = null,
)

data class PendingImport(
    val preview: ImportPreview,
    val rawJson: String?,
    val payload: ExportPayload?,
)

@HiltViewModel
class ImportExportViewModel @Inject constructor(
    private val repo: BudgetRepository,
    private val exportService: ExportService,
    prefs: AppPreferences,
) : ViewModel() {

    val profileId: StateFlow<Long?> = prefs.activeProfileId
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val uiState: StateFlow<ImportExportUiState> = profileId.flatMapLatest { pid ->
        if (pid == null) flowOf(ImportExportUiState())
        else combine(repo.settings(pid), flowOf(pid)) { settings, p ->
            ImportExportUiState(settings = settings, profileId = p)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ImportExportUiState())

    fun exportAll(context: Context, onDone: (Uri?) -> Unit) {
        viewModelScope.launch {
            val file = exportService.exportAll()
            onDone(writeToCache(context, "budget-export.json", exportService.encodeFile(file)))
        }
    }

    fun exportProfile(context: Context, profileId: Long, onDone: (Uri?) -> Unit) {
        viewModelScope.launch {
            val file = exportService.exportProfile(profileId)
            onDone(writeToCache(context, "budget-profil-$profileId.json", exportService.encodeFile(file)))
        }
    }

    fun exportCsv(context: Context, profileId: Long, onDone: (Uri?) -> Unit) {
        viewModelScope.launch {
            val transactions = repo.transactionsSnapshot(profileId)
            val csv = exportService.transactionsToCsv(transactions)
            onDone(writeToCache(context, "operations.csv", csv))
        }
    }

    fun exportCsvAll(context: Context, onDone: (Uri?) -> Unit) {
        viewModelScope.launch {
            onDone(writeToCache(context, "budget-complet.csv", exportService.exportCsvAll()))
        }
    }

    fun exportXlsx(context: Context, onDone: (Uri?) -> Unit) {
        viewModelScope.launch {
            val bytes = exportService.exportXlsxBytes()
            onDone(writeBytesToCache(context, "budget-complet.xlsx", bytes))
        }
    }

    fun importFile(context: Context, uri: Uri): PendingImport? {
        return runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            if (bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
                val payload = exportService.xlsxToPayload(bytes)
                if (payload != null) return PendingImport(exportService.previewForPayload(payload), null, payload)
                return null
            }
            val raw = bytes.toString(Charsets.UTF_8)
            val file = exportService.decodeFile(raw)
            PendingImport(exportService.preview(file), raw, null)
        }.getOrNull()
    }

    fun applyImport(pending: PendingImport, strategy: MergeStrategy, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val payload = pending.payload ?: runCatching {
                exportService.parsePayload(exportService.decodeFile(pending.rawJson ?: ""))
            }.getOrNull()
            if (payload == null) {
                onDone(false)
                return@launch
            }
            exportService.importPayload(payload, strategy)
            onDone(true)
        }
    }

    fun setAutoBackup(profileId: Long, enabled: Boolean) {
        viewModelScope.launch {
            val current = repo.settingsSnapshot(profileId) ?: SettingsEntity(profileId)
            repo.upsertSettings(current.copy(autoBackup = enabled))
        }
    }

    fun setExportDir(profileId: Long, uri: String?) {
        viewModelScope.launch {
            val current = repo.settingsSnapshot(profileId) ?: SettingsEntity(profileId)
            repo.upsertSettings(current.copy(exportDirUri = uri))
        }
    }

    private suspend fun writeToCache(context: Context, name: String, content: String): Uri {
        return withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, name)
            file.writeText(content)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
    }

    private suspend fun writeBytesToCache(context: Context, name: String, bytes: ByteArray): Uri {
        return withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, name)
            file.writeBytes(bytes)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
    }
}

@Composable
fun ImportExportScreen(
    onBack: () -> Unit,
    viewModel: ImportExportViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var preview by remember { mutableStateOf<PendingImport?>(null) }
    var strategy by remember { mutableStateOf(MergeStrategy.MERGE) }
    var importOk by remember { mutableStateOf<Boolean?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            preview = viewModel.importFile(context, uri)
            importOk = null
        }
    }
    val dirLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            state.profileId?.let { viewModel.setExportDir(it, uri.toString()) }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                Text(stringResource(R.string.more_import_export), style = MaterialTheme.typography.titleLarge)
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Button(
                        onClick = { viewModel.exportAll(context) { uri -> uri?.let { share(context, it, "application/json") } } },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.io_export_all)) }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            state.profileId?.let { pid ->
                                viewModel.exportProfile(context, pid) { uri -> uri?.let { share(context, it, "application/json") } }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.io_export_profile)) }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            state.profileId?.let { pid ->
                                viewModel.exportCsv(context, pid) { uri -> uri?.let { share(context, it, "text/csv") } }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.io_export_csv)) }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { viewModel.exportCsvAll(context) { uri -> uri?.let { share(context, it, "text/csv") } } },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.io_export_csv_all)) }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            viewModel.exportXlsx(context) { uri ->
                                uri?.let { share(context, it, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.io_export_xlsx)) }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { importLauncher.launch(arrayOf("application/json", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/zip", "application/octet-stream", "text/csv", "text/comma-separated-values")) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.io_import)) }
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.io_auto_backup), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = state.settings?.autoBackup ?: true,
                            onCheckedChange = { state.profileId?.let { pid -> viewModel.setAutoBackup(pid, it) } },
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.io_choose_folder), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { dirLauncher.launch(null) }) { Text("…") }
                    }
                    if (state.settings?.exportDirUri != null) {
                        Text(state.settings!!.exportDirUri!!, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            Text(
                text = stringResource(R.string.more_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }

    if (preview != null) {
        val pending = preview!!
        val p = pending.preview
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(stringResource(R.string.io_import)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.io_preview_contains, p.monthCount, p.profileCount, p.operationCount),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = if (p.checksumValid) stringResource(R.string.io_checksum_ok) else stringResource(R.string.io_checksum_bad),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (p.checksumValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(stringResource(R.string.io_duplicates), style = MaterialTheme.typography.titleSmall)
                    MergeStrategy.entries.forEach { s ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = strategy == s, onClick = { strategy = s })
                            Text(
                                when (s) {
                                    MergeStrategy.MERGE -> stringResource(R.string.io_merge)
                                    MergeStrategy.OVERWRITE -> stringResource(R.string.io_overwrite)
                                    MergeStrategy.IGNORE -> stringResource(R.string.io_ignore)
                                }
                            )
                        }
                    }
                    if (importOk != null) {
                        Text(
                            text = if (importOk == true) "OK" else "Échec",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (importOk == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = p.checksumValid,
                    onClick = { viewModel.applyImport(pending, strategy) { ok -> importOk = ok } },
                ) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = { TextButton(onClick = { preview = null }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

private fun share(context: Context, uri: Uri, mime: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, null))
}
