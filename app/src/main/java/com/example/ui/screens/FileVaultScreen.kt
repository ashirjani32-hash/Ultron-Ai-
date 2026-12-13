package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.VaultFile
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloPanelDark
import com.example.ui.theme.LocalHologramPalette
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import com.example.ui.viewmodel.UltronViewModel

@Composable
fun FileVaultScreen(
    viewModel: UltronViewModel,
    modifier: Modifier = Modifier
) {
    val palette = LocalHologramPalette.current
    val currentPath by viewModel.currentVaultPath.collectAsStateWithLifecycle()
    val files by viewModel.vaultFiles.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    var showCreateFileDialog by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var viewingFile by remember { mutableStateOf<VaultFile?>(null) }
    var editingContent by remember { mutableStateOf("") }
    var movingFile by remember { mutableStateOf<VaultFile?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(VoidBlack, DeepObsidian, VoidBlack)))
            .padding(16.dp)
    ) {
        Text(
            text = "ULTRON FILE VAULT",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.glow
        )
        Text(
            text = "Create, read, edit, move, rename, and delete project & blueprint files.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (currentPath.isNotBlank()) {
                IconButton(
                    onClick = {
                        val parent = currentPath.substringBeforeLast('/', "")
                        viewModel.refreshVaultFiles(parent)
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Parent folder", tint = palette.secondary)
                }
            }
            Text(
                text = "vault/${currentPath}",
                style = MaterialTheme.typography.labelLarge,
                color = palette.secondary,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { showCreateFolderDialog = true },
                border = BorderStroke(1.dp, HoloBorder)
            ) {
                Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Folder")
            }
            Button(
                onClick = { showCreateFileDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = VoidBlack),
                modifier = Modifier.testTag("create_vault_file_button")
            ) {
                Icon(Icons.Default.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("New File")
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(files, key = { it.relativePath }) { item ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = HoloPanelDark),
                    border = BorderStroke(1.dp, HoloBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (item.isDirectory) {
                                viewModel.refreshVaultFiles(item.relativePath)
                            } else {
                                scope.launch {
                                    editingContent = viewModel.readVaultFileAsync(item.relativePath)
                                    viewingFile = item
                                }
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (item.isDirectory) Icons.Default.Folder else Icons.Default.Description,
                            contentDescription = null,
                            tint = if (item.isDirectory) palette.primary else palette.secondary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (item.isDirectory) "${item.sizeBytes} items • ${item.lastModifiedFormatted}"
                                else "${item.sizeBytes} bytes • ${item.lastModifiedFormatted}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        IconButton(
                            onClick = { movingFile = item },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "Move or rename", tint = palette.secondary)
                        }
                        IconButton(
                            onClick = { viewModel.deleteVaultFile(item.relativePath) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete file", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    if (showCreateFileDialog) {
        var name by remember { mutableStateOf("protocol.txt") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFileDialog = false },
            title = { Text("Create Workspace File") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Filename") })
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Content") },
                        minLines = 3
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        viewModel.createVaultFile(name.trim(), body)
                        showCreateFileDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFileDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showCreateFolderDialog) {
        var folderName by remember { mutableStateOf("schematics") }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("Create Folder") },
            text = {
                OutlinedTextField(value = folderName, onValueChange = { folderName = it }, label = { Text("Folder name") })
            },
            confirmButton = {
                Button(onClick = {
                    if (folderName.isNotBlank()) {
                        viewModel.createVaultFolder(folderName.trim())
                        showCreateFolderDialog = false
                    }
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    viewingFile?.let { file ->
        AlertDialog(
            onDismissRequest = { viewingFile = null },
            title = { Text(file.name) },
            text = {
                OutlinedTextField(
                    value = editingContent,
                    onValueChange = { editingContent = it },
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.createVaultFile(file.relativePath.substringAfterLast('/'), editingContent)
                    viewingFile = null
                }) { Text("Save Changes") }
            },
            dismissButton = {
                TextButton(onClick = { viewingFile = null }) { Text("Close") }
            }
        )
    }

    movingFile?.let { file ->
        var targetPath by remember(file) { mutableStateOf(file.relativePath) }
        AlertDialog(
            onDismissRequest = { movingFile = null },
            title = { Text("Move / Rename") },
            text = {
                OutlinedTextField(
                    value = targetPath,
                    onValueChange = { targetPath = it },
                    label = { Text("New relative path (e.g. notes/new.txt)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (targetPath.isNotBlank()) {
                        viewModel.moveOrRenameVaultFile(file.relativePath, targetPath.trim())
                        movingFile = null
                    }
                }) { Text("Move") }
            },
            dismissButton = {
                TextButton(onClick = { movingFile = null }) { Text("Cancel") }
            }
        )
    }
}
