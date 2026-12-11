package com.auraos.tahir.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraos.tahir.ui.components.ProceduralBot3D
import com.auraos.tahir.ui.AuraViewModel
import com.auraos.tahir.ui.theme.AuraColors
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HubScreen(
    viewModel: AuraViewModel,
    onBack: (() -> Unit)? = null
) {
    val clipboard = LocalClipboardManager.current
    val settings by viewModel.settings.collectAsState()
    val tasks by viewModel.tasks.collectAsState()
    val notes by viewModel.notes.collectAsState()
    val memories by viewModel.memories.collectAsState()
    val skills by viewModel.skills.collectAsState()
    val brainSyncStatus by viewModel.brainSyncStatus.collectAsState()

    var selectedTab by rememberSaveable { mutableStateOf("Graph") }
    val tabs = listOf("Graph", "Tasks", "Notes", "Memory", "Skills")

    var inputPrimary by remember { mutableStateOf("") }
    var inputSecondary by remember { mutableStateOf("") }
    var showSyncSheet by remember { mutableStateOf(false) }

    var cloudSyncEnabled by remember(settings) { mutableStateOf(settings.brainCloudSyncEnabled) }
    var brainFirebaseUrl by remember(settings) { mutableStateOf(settings.brainFirebaseUrl) }
    var brainFirebaseToken by remember(settings) { mutableStateOf(settings.brainFirebaseToken) }
    var backupJsonInput by remember { mutableStateOf("") }
    var backupStatusMsg by remember { mutableStateOf("") }

    val infiniteTransition = rememberInfiniteTransition(label = "neural_brain")
    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart),
        label = "neural_pulse"
    )
    val flowPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "synapse_flow"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AuraColors.CanvasPearl)
            .statusBarsPadding()
    ) {
        // HEADER
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (onBack != null) {
                    IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = AuraColors.InkPrimary)
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Column {
                    Text(
                        text = "Neural Brain",
                        color = AuraColors.InkPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (settings.brainCloudSyncEnabled) "Firebase Cloud Sync Active" else "Auto-Learning Synaptic Memory",
                        color = AuraColors.InkSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = AuraColors.InkPrimary,
                modifier = Modifier.clickable { showSyncSheet = true }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Sync & Backup", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // LIVE SYNAPTIC NETWORK GRAPH CARD (PROPERLY DP-SCALED!)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = AuraColors.CardWhite,
            border = BorderStroke(1.dp, AuraColors.LavenderCore.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .shadow(10.dp, RoundedCornerShape(24.dp), ambientColor = AuraColors.LavenderCore.copy(alpha = 0.14f))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(AuraColors.SkyMist)
                        )
                        Spacer(Modifier.width(7.dp))
                        Column {
                            Text("Live Synaptic Network", color = AuraColors.InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("Core · ${tasks.size + notes.size + memories.size + skills.size} Linked Nodes", color = AuraColors.InkSecondary, fontSize = 10.sp)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (settings.brainCloudSyncEnabled) AuraColors.MintPill else AuraColors.LavenderSoft
                    ) {
                        Text(
                            text = if (settings.brainCloudSyncEnabled) "Cloud Synced" else "Local Core",
                            color = if (settings.brainCloudSyncEnabled) AuraColors.MintText else AuraColors.LavenderDeep,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(225.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.radialGradient(listOf(Color(0xFFF6F9FF), Color(0xFFE7EEFF))))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val dpUnit = density
                        val core = Offset(w * 0.42f, h * 0.50f)

                        val nodes = listOf(
                            Offset(w * 0.17f, h * 0.24f) to AuraColors.SkyMist,
                            Offset(w * 0.62f, h * 0.20f) to AuraColors.LavenderCore,
                            Offset(w * 0.14f, h * 0.62f) to AuraColors.LavenderDeep,
                            Offset(w * 0.27f, h * 0.84f) to AuraColors.MintDot,
                            Offset(w * 0.57f, h * 0.84f) to AuraColors.SkyMist,
                            Offset(w * 0.70f, h * 0.68f) to AuraColors.LavenderCore
                        )

                        // Glowing synaptic filaments + traveling pulses (properly dp-scaled)
                        nodes.forEachIndexed { idx, (pt, col) ->
                            val wobble = Offset(pt.x + cos(pulsePhase + idx) * (3.5f * dpUnit), pt.y + sin(pulsePhase + idx) * (3.5f * dpUnit))
                            val ctrl = Offset((core.x + wobble.x) / 2f + sin(idx.toFloat()) * (14f * dpUnit), (core.y + wobble.y) / 2f - (8f * dpUnit))
                            val path = Path().apply {
                                moveTo(core.x, core.y)
                                quadraticTo(ctrl.x, ctrl.y, wobble.x, wobble.y)
                            }
                            drawPath(
                                path = path,
                                color = col.copy(alpha = 0.52f),
                                style = Stroke(width = 2.6f * dpUnit, cap = StrokeCap.Round)
                            )
                            drawPath(
                                path = path,
                                color = col.copy(alpha = 0.28f),
                                style = Stroke(width = 1.4f * dpUnit, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f * dpUnit, 5f * dpUnit), -flowPhase * 22f * dpUnit))
                            )
                            // Glossy 3D Node sphere
                            drawCircle(
                                brush = Brush.radialGradient(listOf(Color.White, col.copy(alpha = 0.82f)), center = wobble, radius = 11f * dpUnit),
                                radius = 7.5f * dpUnit,
                                center = wobble
                            )
                            // Traveling energy pulse dot
                            val t = (flowPhase + idx * 0.16f) % 1f
                            val px = (1 - t) * (1 - t) * core.x + 2 * (1 - t) * t * ctrl.x + t * t * wobble.x
                            val py = (1 - t) * (1 - t) * core.y + 2 * (1 - t) * t * ctrl.y + t * t * wobble.y
                            drawCircle(color = Color.White, radius = 3.2f * dpUnit, center = Offset(px, py))
                        }

                        // Large Radiant Central AURA Core Orb
                        val coreR = (31f + sin(pulsePhase * 2f) * 2f) * dpUnit
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(AuraColors.SkyMist.copy(alpha = 0.35f), Color.Transparent),
                                center = core,
                                radius = coreR * 1.75f
                            ),
                            radius = coreR * 1.75f,
                            center = core
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color.White, Color(0xFFBAE6FD), AuraColors.LavenderCore),
                                center = Offset(core.x - coreR * 0.22f, core.y - coreR * 0.22f),
                                radius = coreR * 1.35f
                            ),
                            radius = coreR,
                            center = core
                        )
                        drawCircle(
                            color = AuraColors.LavenderDeep.copy(alpha = 0.40f),
                            radius = coreR * 1.18f,
                            center = core,
                            style = Stroke(width = 1.6f * dpUnit)
                        )

                        // Glowing memory orb being synced into AURA Core
                        val memOrbPos = Offset(w * 0.68f, h * 0.48f + sin(pulsePhase * 1.6f) * (3f * dpUnit))
                        drawLine(
                            color = AuraColors.SkyMist.copy(alpha = 0.72f),
                            start = Offset(core.x + coreR, core.y),
                            end = memOrbPos,
                            strokeWidth = 2.4f * dpUnit
                        )
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color.White, AuraColors.SkyMist, AuraColors.LavenderCore), center = memOrbPos, radius = 13f * dpUnit),
                            radius = 9.5f * dpUnit,
                            center = memOrbPos
                        )
                    }

                    // Overlay crisp node labels
                    Box(modifier = Modifier.fillMaxSize()) {
                        Text(
                            text = "AURA\nCore",
                            color = AuraColors.InkPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 13.sp,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(end = 52.dp)
                        )
                        NodePill("Tasks (${tasks.size})", Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = 12.dp)) { selectedTab = "Tasks" }
                        NodePill("Notes (${notes.size})", Modifier.align(Alignment.TopCenter).padding(start = 66.dp, top = 10.dp)) { selectedTab = "Notes" }
                        NodePill("Memory (${memories.size})", Modifier.align(Alignment.CenterStart).padding(start = 6.dp, top = 34.dp)) { selectedTab = "Memory" }
                        NodePill("Skills (${skills.size})", Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = 10.dp)) { selectedTab = "Skills" }
                        ProceduralBot3D(
                            agentId = "file_media",
                            isActive = true,
                            animPhase = pulsePhase,
                            showWalkingLegs = true,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 4.dp)
                                .size(96.dp)
                                .offset(y = (sin(pulsePhase * 1.6f) * 3f).dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // SEGMENTED PILL TABS
        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(tabs) { tab ->
                val selected = selectedTab == tab
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) AuraColors.LavenderDeep else AuraColors.CardWhite,
                    border = BorderStroke(1.dp, if (selected) AuraColors.LavenderDeep else AuraColors.BorderHairline),
                    modifier = Modifier.clickable {
                        selectedTab = tab
                        inputPrimary = ""
                        inputSecondary = ""
                    }
                ) {
                    Text(
                        text = tab,
                        color = if (selected) Color.White else AuraColors.InkPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // TAB CONTENT
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (selectedTab) {
                "Graph" -> {
                    item {
                        Text("RECENTLY SYNAPTIC AUTO-SAVES", color = AuraColors.InkSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    if (memories.isEmpty() && skills.isEmpty() && notes.isEmpty()) {
                        item {
                            EmptyBrainCard("Talk to AURA or add Tasks, Notes, Memories & Skills—everything links here automatically.")
                        }
                    } else {
                        items(memories.take(4), key = { "mem_${it.id}" }) { m ->
                            SynapticFeedCard(title = m.fact, meta = "Memory Node · #${m.id}")
                        }
                        items(skills.take(3), key = { "sk_${it.id}" }) { s ->
                            SynapticFeedCard(title = "${s.name}: ${s.instruction}", meta = "Learned Skill · #${s.id}")
                        }
                        items(notes.take(3), key = { "nt_${it.id}" }) { n ->
                            SynapticFeedCard(title = "${n.title} — ${n.content}", meta = "Note Node · #${n.id}")
                        }
                    }
                }

                "Tasks" -> {
                    item {
                        BrainInputCard(
                            placeholder = "Add a new task...",
                            value = inputPrimary,
                            onValueChange = { inputPrimary = it },
                            onAdd = {
                                viewModel.addTask(inputPrimary)
                                inputPrimary = ""
                            }
                        )
                    }
                    items(tasks, key = { it.id }) { task ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = AuraColors.CardWhite,
                            border = BorderStroke(1.dp, AuraColors.BorderHairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = task.isDone,
                                    onCheckedChange = { viewModel.toggleTask(task.id) },
                                    colors = CheckboxDefaults.colors(checkedColor = AuraColors.LavenderDeep)
                                )
                                Text(
                                    text = task.title,
                                    color = if (task.isDone) AuraColors.InkMuted else AuraColors.InkPrimary,
                                    fontSize = 13.sp,
                                    textDecoration = if (task.isDone) TextDecoration.LineThrough else TextDecoration.None,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { viewModel.deleteTask(task.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, null, tint = AuraColors.InkMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                "Notes" -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = AuraColors.CardWhite,
                            border = BorderStroke(1.dp, AuraColors.BorderHairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = inputPrimary,
                                    onValueChange = { inputPrimary = it },
                                    label = { Text("Note Title") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = brainFieldColors(),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = inputSecondary,
                                    onValueChange = { inputSecondary = it },
                                    label = { Text("Note Content") },
                                    minLines = 2,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = brainFieldColors(),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        viewModel.addNote(inputPrimary, inputSecondary)
                                        inputPrimary = ""
                                        inputSecondary = ""
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AuraColors.LavenderDeep),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Save Note", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    items(notes, key = { it.id }) { n ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = AuraColors.CardWhite,
                            border = BorderStroke(1.dp, AuraColors.BorderHairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(n.title, color = AuraColors.InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(3.dp))
                                    Text(n.content, color = AuraColors.InkSecondary, fontSize = 12.sp)
                                }
                                IconButton(onClick = { viewModel.deleteNote(n.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, null, tint = AuraColors.InkMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                "Memory" -> {
                    item {
                        BrainInputCard(
                            placeholder = "Teach AURA a new permanent fact...",
                            value = inputPrimary,
                            onValueChange = { inputPrimary = it },
                            onAdd = {
                                viewModel.addMemory(inputPrimary)
                                inputPrimary = ""
                            }
                        )
                    }
                    items(memories, key = { it.id }) { m ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = AuraColors.CardWhite,
                            border = BorderStroke(1.dp, AuraColors.BorderHairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(m.fact, color = AuraColors.InkPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                IconButton(onClick = { viewModel.deleteMemory(m.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, null, tint = AuraColors.InkMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                "Skills" -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = AuraColors.CardWhite,
                            border = BorderStroke(1.dp, AuraColors.BorderHairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = inputPrimary,
                                    onValueChange = { inputPrimary = it },
                                    label = { Text("Skill Name") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = brainFieldColors(),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = inputSecondary,
                                    onValueChange = { inputSecondary = it },
                                    label = { Text("Behavior / Training Instruction") },
                                    minLines = 2,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = brainFieldColors(),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        viewModel.addSkill(inputPrimary, inputSecondary)
                                        inputPrimary = ""
                                        inputSecondary = ""
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AuraColors.LavenderDeep),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Train Skill", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    items(skills, key = { it.id }) { s ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = AuraColors.CardWhite,
                            border = BorderStroke(1.dp, AuraColors.BorderHairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.name, color = AuraColors.InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(s.instruction, color = AuraColors.InkSecondary, fontSize = 11.sp)
                                }
                                Switch(
                                    checked = s.enabled,
                                    onCheckedChange = { viewModel.toggleSkill(s.id) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AuraColors.LavenderCore)
                                )
                                IconButton(onClick = { viewModel.deleteSkill(s.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, null, tint = AuraColors.InkMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    // CLOUD BRAIN SYNC & JSON BACKUP SHEET
    if (showSyncSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSyncSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AuraColors.CardWhite,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Firebase Neural Cloud & Backup", color = AuraColors.InkPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("Store all learned skills, memories & notes in Firebase so phone storage stays clean.", color = AuraColors.InkSecondary, fontSize = 11.sp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-Sync to Firebase Cloud", color = AuraColors.InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Switch(
                        checked = cloudSyncEnabled,
                        onCheckedChange = { cloudSyncEnabled = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AuraColors.LavenderCore)
                    )
                }

                OutlinedTextField(
                    value = brainFirebaseUrl,
                    onValueChange = { brainFirebaseUrl = it },
                    label = { Text("Separate Brain Firebase URL (Optional)") },
                    placeholder = { Text("Leave blank to use PC Bridge Firebase URL", color = AuraColors.InkMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = brainFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = brainFirebaseToken,
                    onValueChange = { brainFirebaseToken = it },
                    label = { Text("Firebase Auth Token (Optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = brainFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                val updatedForSync = settings.copy(
                    brainCloudSyncEnabled = cloudSyncEnabled,
                    brainFirebaseUrl = brainFirebaseUrl,
                    brainFirebaseToken = brainFirebaseToken
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            viewModel.saveSettings(updatedForSync)
                            viewModel.pushBrainToCloud(updatedForSync)
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, AuraColors.LavenderCore),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.CloudUpload, null, tint = AuraColors.LavenderDeep, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Push Cloud", color = AuraColors.LavenderDeep, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            viewModel.saveSettings(updatedForSync)
                            viewModel.pullBrainFromCloud(updatedForSync)
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AuraColors.LavenderDeep),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.CloudDownload, null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Pull Cloud", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (brainSyncStatus.isNotBlank()) {
                    Text(brainSyncStatus, color = AuraColors.MintText, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }

                HorizontalDivider(color = AuraColors.BorderHairline, thickness = 0.8.dp, modifier = Modifier.padding(vertical = 4.dp))
                Text("LOCAL JSON BACKUP", color = AuraColors.InkSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val exported = viewModel.exportBackupJson()
                            clipboard.setText(AnnotatedString(exported))
                            backupJsonInput = exported
                            backupStatusMsg = "Copied backup JSON to clipboard."
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy JSON", fontSize = 11.sp)
                    }
                    Button(
                        onClick = {
                            val (_, msg) = viewModel.importBackupJson(backupJsonInput)
                            backupStatusMsg = msg
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AuraColors.InkPrimary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Restore, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Restore", color = Color.White, fontSize = 11.sp)
                    }
                }
                OutlinedTextField(
                    value = backupJsonInput,
                    onValueChange = { backupJsonInput = it },
                    placeholder = { Text("Paste backup JSON here...", color = AuraColors.InkMuted) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    colors = brainFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (backupStatusMsg.isNotBlank()) {
                    Text(backupStatusMsg, color = AuraColors.MintText, fontSize = 11.sp)
                }
                Spacer(Modifier.height(22.dp))
            }
        }
    }
}

@Composable
private fun NodePill(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = AuraColors.CardWhite.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, AuraColors.BorderHairline),
        modifier = modifier
            .shadow(4.dp, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = AuraColors.InkPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SynapticFeedCard(title: String, meta: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AuraColors.CardWhite,
        border = BorderStroke(1.dp, AuraColors.BorderHairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = AuraColors.InkPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(meta, color = AuraColors.InkSecondary, fontSize = 10.sp)
            }
            Spacer(Modifier.width(8.dp))
            Surface(shape = RoundedCornerShape(10.dp), color = AuraColors.MintPill) {
                Text("Linked to Core", color = AuraColors.MintText, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }
    }
}

@Composable
private fun BrainInputCard(
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    onAdd: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, fontSize = 12.sp, color = AuraColors.InkMuted) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = brainFieldColors(),
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = onAdd,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AuraColors.LavenderDeep)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add", tint = Color.White)
        }
    }
}

@Composable
private fun EmptyBrainCard(text: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AuraColors.CardWhite,
        border = BorderStroke(1.dp, AuraColors.BorderHairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(text, color = AuraColors.InkSecondary, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
    }
}

@Composable
private fun brainFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = AuraColors.SoftInputBg,
    unfocusedContainerColor = AuraColors.SoftInputBg,
    focusedBorderColor = AuraColors.LavenderCore,
    unfocusedBorderColor = AuraColors.BorderHairline,
    focusedTextColor = AuraColors.InkPrimary,
    unfocusedTextColor = AuraColors.InkPrimary,
    cursorColor = AuraColors.LavenderDeep
)
