package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PixelEngine
import com.example.model.CanvasConstraints
import com.example.model.DefaultPalette
import com.example.model.MemoryCheckResult
import com.example.model.ProjectMeta
import com.example.ui.theme.CheckerDarkA
import com.example.ui.theme.CheckerDarkB
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SilkscreenFontFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCardBg
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioHairline
import com.example.ui.theme.StudioInk
import com.example.ui.theme.StudioMint
import com.example.ui.theme.StudioMintDark
import com.example.ui.theme.StudioMuted
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectsSheetContent(
    activeProject: ProjectMeta,
    projects: List<ProjectMeta>,
    onSaveActive: () -> Unit,
    onCreateProject: (name: String, width: Int, height: Int) -> Unit,
    onOpenProject: (String) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var creatingNew by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ProjectMeta?>(null) }
    var deleteTarget by remember { mutableStateOf<ProjectMeta?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = { if (creatingNew) creatingNew = false else onDismiss() },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("projects_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (creatingNew) "New Project" else "Projects",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = if (creatingNew) "Custom size — no hard-coded limit" else "Saved automatically on this device",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!creatingNew) {
                TextButton(onClick = onDismiss) { Text("Done") }
            }
        }

        if (creatingNew) {
            NewProjectForm(
                defaultName = "Project ${projects.size + 1}",
                onCancel = { creatingNew = false },
                onCreate = { name, w, h ->
                    onCreateProject(name, w, h)
                    creatingNew = false
                    onDismiss()
                }
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { creatingNew = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("new_project_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Project")
                }
                OutlinedButton(
                    onClick = onSaveActive,
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("save_project_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Now")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            projects.forEach { proj ->
                val isActive = proj.id == activeProject.id
                ProjectCardRow(
                    project = proj,
                    isActive = isActive,
                    onOpen = {
                        onOpenProject(proj.id)
                        onDismiss()
                    },
                    onRename = { renameTarget = proj },
                    onDuplicate = { onDuplicateProject(proj.id) },
                    onDelete = { deleteTarget = proj }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }

    renameTarget?.let { target ->
        var draftName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it.take(40) },
                    label = { Text("Project name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameProject(target.id, draftName)
                        renameTarget = null
                    }
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete \"${target.name}\"?") },
            text = { Text("This removes the project and its frames from this device. This cannot be undone.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCoral, contentColor = Color.White),
                    onClick = {
                        onDeleteProject(target.id)
                        deleteTarget = null
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewProjectForm(
    defaultName: String,
    onCancel: () -> Unit,
    onCreate: (name: String, width: Int, height: Int) -> Unit
) {
    var name by remember { mutableStateOf(defaultName) }
    var widthText by remember { mutableStateOf("32") }
    var heightText by remember { mutableStateOf("32") }
    var width by remember { mutableStateOf(32) }
    var height by remember { mutableStateOf(32) }

    val memCheck = remember(width, height) {
        PixelEngine.checkMemoryBudget(width, height, frameCount = 1)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            label = { Text("Project Name") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("new_project_name_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = widthText,
                onValueChange = { raw ->
                    val filtered = raw.filter { it.isDigit() }.take(6)
                    widthText = filtered
                    filtered.toIntOrNull()?.let { if (it >= CanvasConstraints.MIN_SIZE) width = it }
                },
                label = { Text("Width (px)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = heightText,
                onValueChange = { raw ->
                    val filtered = raw.filter { it.isDigit() }.take(6)
                    heightText = filtered
                    filtered.toIntOrNull()?.let { if (it >= CanvasConstraints.MIN_SIZE) height = it }
                },
                label = { Text("Height (px)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DefaultPalette.canvasPresets.forEach { preset ->
                val selected = width == preset && height == preset
                FilterChip(
                    selected = selected,
                    onClick = {
                        width = preset
                        height = preset
                        widthText = preset.toString()
                        heightText = preset.toString()
                    },
                    label = {
                        Text(
                            text = "${preset}×${preset}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp
                        )
                    }
                )
            }
        }

        MemoryWarningBanner(memCheck = memCheck)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) { Text("Cancel") }
            Button(
                onClick = {
                    val finalW = widthText.toIntOrNull()?.coerceAtLeast(CanvasConstraints.MIN_SIZE) ?: width
                    val finalH = heightText.toIntOrNull()?.coerceAtLeast(CanvasConstraints.MIN_SIZE) ?: height
                    onCreate(name, finalW, finalH)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (memCheck is MemoryCheckResult.TooLarge) StudioAmber else StudioMint,
                    contentColor = Color(0xFF0B1410)
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("confirm_create_project_button")
            ) {
                Text(
                    text = if (memCheck is MemoryCheckResult.TooLarge) "Create Anyway" else "Create",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun MemoryWarningBanner(memCheck: MemoryCheckResult) {
    when (memCheck) {
        MemoryCheckResult.Ok -> Unit
        is MemoryCheckResult.Warning -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StudioAmber.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, StudioAmber.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = StudioAmber, modifier = Modifier.size(18.dp))
                    Text(memCheck.message, style = MaterialTheme.typography.bodySmall, color = StudioInk)
                }
            }
        }
        is MemoryCheckResult.TooLarge -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StudioCoral.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, StudioCoral.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = StudioCoral, modifier = Modifier.size(18.dp))
                    Text(memCheck.message, style = MaterialTheme.typography.bodySmall, color = StudioInk)
                }
            }
        }
    }
}

@Composable
private fun ProjectCardRow(
    project: ProjectMeta,
    isActive: Boolean,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val thumbBitmap = remember(project.thumbnailPath, project.updatedAt) {
        val path = project.thumbnailPath ?: return@remember null
        runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
    }
    val dateLabel = remember(project.updatedAt) {
        if (project.updatedAt <= 0L) "" else SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(project.updatedAt))
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) StudioMintDark.copy(alpha = 0.35f) else StudioCardBg,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) StudioMint else StudioHairline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
            .testTag("project_row_${project.id}")
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, StudioHairline, RoundedCornerShape(10.dp))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val tile = 7.dp.toPx()
                        val cols = ceil(size.width / tile).toInt()
                        val rows = ceil(size.height / tile).toInt()
                        for (r in 0 until rows) {
                            for (c in 0 until cols) {
                                drawRect(
                                    color = if ((r + c) % 2 == 0) CheckerDarkA else CheckerDarkB,
                                    topLeft = Offset(c * tile, r * tile),
                                    size = Size(tile + 0.5f, tile + 0.5f)
                                )
                            }
                        }
                    }
                    if (thumbBitmap != null) {
                        Image(
                            bitmap = thumbBitmap,
                            contentDescription = project.name,
                            contentScale = ContentScale.Fit,
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = project.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isActive) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Active project",
                                tint = StudioMint,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = "${project.width}×${project.height} • ${project.frameCount} frame${if (project.frameCount == 1) "" else "s"}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = StudioMint
                    )
                    if (dateLabel.isNotEmpty()) {
                        Text(
                            text = "Updated $dateLabel",
                            fontSize = 11.sp,
                            color = StudioMuted
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onRename, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Rename ${project.name}", tint = StudioInk, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDuplicate, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate ${project.name}", tint = StudioInk, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete ${project.name}", tint = StudioCoral, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
