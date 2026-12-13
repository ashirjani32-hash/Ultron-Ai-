package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.BlueprintData
import com.example.data.model.HologramProject
import com.example.data.model.UiState
import com.example.ui.components.Hologram3DCanvas
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloPanelDark
import com.example.ui.theme.LocalHologramPalette
import com.example.ui.theme.StatusOnline
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import com.example.ui.viewmodel.UltronViewModel

@Composable
fun BlueprintGalleryScreen(
    viewModel: UltronViewModel,
    onProjectedToHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalHologramPalette.current
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    var projectPrompt by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(VoidBlack, DeepObsidian, VoidBlack)))
            .padding(16.dp)
    ) {
        Text(
            text = "3D HOLOGRAM BLUEPRINTS",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.glow
        )
        Text(
            text = "Generate 3D meshes, inspect engineering specs, project in center box, or export to Gallery.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Spacer(Modifier.height(12.dp))

        // Generator Card
        Card(
            colors = CardDefaults.cardColors(containerColor = HoloPanelDark),
            border = BorderStroke(1.dp, palette.secondary.copy(alpha = 0.4f))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                OutlinedTextField(
                    value = projectPrompt,
                    onValueChange = { projectPrompt = it },
                    label = { Text("Describe 3D project to synthesize") },
                    placeholder = { Text("e.g. Solar fusion reactor core or autonomous drone") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.secondary,
                        unfocusedBorderColor = HoloBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("blueprint_prompt_input")
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (projectPrompt.isNotBlank()) {
                            val p = projectPrompt
                            projectPrompt = ""
                            viewModel.create3DProjectBlueprint(p)
                        }
                    },
                    enabled = !isThinking && projectPrompt.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = VoidBlack
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("generate_blueprint_button")
                ) {
                    if (isThinking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = VoidBlack,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Synthesizing 3D Mesh...")
                    } else {
                        Icon(Icons.Default.AddBox, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Generate 3D Hologram Blueprint")
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        when (val state = projectsState) {
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = palette.primary)
                }
            }
            is UiState.Error -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = HoloPanelDark),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                ) {
                    Text(
                        text = state.message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.ViewInAr,
                                contentDescription = null,
                                tint = palette.secondary,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "No 3D Blueprints Yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.glow
                            )
                            Text(
                                text = "Describe any invention above to generate & view it in 3D.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        itemsIndexed(
                            items = state.data,
                            key = { index, project -> project.id.ifBlank { "bp_$index" } }
                        ) { _, project ->
                            BlueprintProjectCard(
                                project = project,
                                onProjectInCenter = {
                                    viewModel.selectProjectInHologram(project)
                                    onProjectedToHub()
                                },
                                onSaveGallery = { viewModel.exportProjectToGallery(project) },
                                onDelete = { viewModel.deleteProject(project.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlueprintProjectCard(
    project: HologramProject,
    onProjectInCenter: () -> Unit,
    onSaveGallery: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalHologramPalette.current
    val blueprint = remember(project.blueprintJson) {
        BlueprintData.fromJsonString(project.blueprintJson, project.geometryType)
    }
    var expanded by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = HoloPanelDark),
        border = BorderStroke(1.dp, HoloBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(VoidBlack)
                ) {
                    Hologram3DCanvas(
                        palette = palette,
                        geometryType = project.geometryType,
                        blueprintData = blueprint,
                        interactive = false,
                        animate = false
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = palette.primary.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = project.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (project.savedToGallery) {
                            Text(
                                text = "GALLERY SAVED",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusOnline
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.glow
                    )
                    Text(
                        text = "${blueprint.dimensions} • ${blueprint.vertices.size} pts",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = project.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = if (expanded) 10 else 2
                    )
                }
            }

            if (expanded) {
                Spacer(Modifier.height(10.dp))
                if (blueprint.components.isNotEmpty()) {
                    Text("Components:", style = MaterialTheme.typography.labelLarge, color = palette.secondary)
                    blueprint.components.forEach { comp ->
                        Text("• $comp", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                    Spacer(Modifier.height(6.dp))
                }
                if (blueprint.buildSteps.isNotEmpty()) {
                    Text("Build Protocol:", style = MaterialTheme.typography.labelLarge, color = palette.secondary)
                    blueprint.buildSteps.forEach { step ->
                        Text("• $step", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onProjectInCenter,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = VoidBlack
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Project 3D", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = onSaveGallery,
                    border = BorderStroke(1.dp, palette.secondary)
                ) {
                    Icon(Icons.Default.SaveAlt, contentDescription = "Save to Gallery", tint = palette.secondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Gallery", color = palette.secondary, style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = { expanded = !expanded },
                    border = BorderStroke(1.dp, HoloBorder)
                ) {
                    Text(if (expanded) "Less" else "Specs", style = MaterialTheme.typography.labelLarge)
                }

                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete blueprint", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
