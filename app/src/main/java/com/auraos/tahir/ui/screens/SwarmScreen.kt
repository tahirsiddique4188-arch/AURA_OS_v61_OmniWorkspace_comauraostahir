package com.auraos.tahir.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraos.tahir.swarm.SwarmAgentProfile
import com.auraos.tahir.swarm.SwarmAgentRegistry
import com.auraos.tahir.swarm.SwarmTaskStatus
import com.auraos.tahir.ui.AuraViewModel
import com.auraos.tahir.ui.components.ProceduralBot3D
import com.auraos.tahir.ui.components.botPaletteFor
import com.auraos.tahir.ui.theme.AuraColors
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SwarmScreen(viewModel: AuraViewModel) {
    val settings by viewModel.settings.collectAsState()
    val swarmTasks by viewModel.swarmTasks.collectAsState()
    val macros by viewModel.macros.collectAsState()
    val socialDraft by viewModel.socialDraft.collectAsState()
    val socialStageMsg by viewModel.socialStageMsg.collectAsState()
    val isRunningSocial by viewModel.isRunningSocial.collectAsState()
    val creatorActionMsg by viewModel.creatorActionMsg.collectAsState()

    var goalInput by remember { mutableStateOf("") }
    var creatorNiche by remember(settings.creatorNiche) { mutableStateOf(settings.creatorNiche) }
    var creatorPlatform by remember { mutableStateOf("YouTube Shorts") }
    var showAddMacro by remember { mutableStateOf(false) }
    var macroName by remember { mutableStateOf("") }
    var macroGoal by remember { mutableStateOf("") }

    val runningTask = swarmTasks.firstOrNull {
        it.status == SwarmTaskStatus.EXECUTING || it.status == SwarmTaskStatus.PLANNING
    }
    val activeSwarm = runningTask != null
    val activeAgentId = runningTask?.let {
        SwarmAgentRegistry.resolveAgentId(it.goal, settings.operationMode == "pc")
    } ?: ""

    val infiniteTransition = rememberInfiniteTransition(label = "swarm_arena")
    val animPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "arena_phase"
    )
    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "beam_pulse"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AuraColors.CanvasPearl)
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // HEADER
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Swarm Agents",
                        color = AuraColors.InkPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Master Gemini · 8 Full-Body 3D Bots",
                        color = AuraColors.InkSecondary,
                        fontSize = 11.sp
                    )
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (settings.swarmProvider == "gemini") AuraColors.LavenderSoft else AuraColors.MintPill
                ) {
                    Text(
                        text = if (settings.swarmProvider == "gemini") "GEMINI MASTER" else settings.swarmProvider.uppercase(),
                        color = if (settings.swarmProvider == "gemini") AuraColors.LavenderDeep else AuraColors.MintText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // LIVE 3D SWARM ARENA — 100% PURE KOTLIN PROCEDURAL 3D ROBOTS (ZERO PNGs)
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = AuraColors.CardWhite,
                border = BorderStroke(1.dp, AuraColors.LavenderCore.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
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
                                    .background(if (activeSwarm) AuraColors.MintDot else AuraColors.LavenderCore)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Live 3D Swarm Arena",
                                color = AuraColors.InkPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = if (activeSwarm) "Executing: ${activeAgentId.replace("_", " ").uppercase()}" else "Master Gemini Ready",
                            color = if (activeSwarm) AuraColors.MintText else AuraColors.InkSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFFF3F6FF), Color(0xFFE4ECFF))
                                )
                            )
                    ) {
                        val boxW = maxWidth
                        val boxH = maxHeight

                        // 8 procedural 3D bots positioned neatly across the isometric diamond stage
                        val stageBots = listOf(
                            Triple("ui_navigator", 0.34f, 0.46f),
                            Triple("comms_agent", 0.66f, 0.46f),
                            Triple("pc_commander", 0.19f, 0.61f),
                            Triple("vision_sense", 0.50f, 0.60f),
                            Triple("web_research", 0.81f, 0.61f),
                            Triple("file_media", 0.33f, 0.76f),
                            Triple("scheduler", 0.67f, 0.76f),
                            Triple("system_guard", 0.50f, 0.86f)
                        )

                        // Glowing Isometric Floor + Master Gemini 3D Orb + Command Beams
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            val dpUnit = density

                            val stagePath = Path().apply {
                                moveTo(w * 0.5f, h * 0.28f)
                                lineTo(w * 0.96f, h * 0.62f)
                                lineTo(w * 0.5f, h * 0.96f)
                                lineTo(w * 0.04f, h * 0.62f)
                                close()
                            }
                            drawPath(
                                path = stagePath,
                                brush = Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.96f), Color(0xFFD8E4FF).copy(alpha = 0.84f))
                                )
                            )
                            drawPath(
                                path = stagePath,
                                color = AuraColors.LavenderCore.copy(alpha = 0.48f),
                                style = Stroke(width = 1.6f * dpUnit)
                            )

                            for (g in 1..3) {
                                val t = g / 4f
                                drawLine(
                                    color = AuraColors.LavenderCore.copy(alpha = 0.16f),
                                    start = Offset(w * (0.5f - 0.46f * t), h * (0.28f + 0.34f * t)),
                                    end = Offset(w * (0.96f - 0.46f * t), h * (0.62f + 0.34f * t)),
                                    strokeWidth = 1f * dpUnit
                                )
                                drawLine(
                                    color = AuraColors.LavenderCore.copy(alpha = 0.16f),
                                    start = Offset(w * (0.5f + 0.46f * t), h * (0.28f + 0.34f * t)),
                                    end = Offset(w * (0.04f + 0.46f * t), h * (0.62f + 0.34f * t)),
                                    strokeWidth = 1f * dpUnit
                                )
                            }

                            val masterCenter = Offset(w * 0.5f, h * 0.15f)
                            val orbRadius = (19f + sin(animPhase * 2f) * 2f) * dpUnit
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(AuraColors.SkyMist.copy(alpha = 0.44f), Color.Transparent),
                                    center = masterCenter,
                                    radius = orbRadius * 1.95f
                                ),
                                radius = orbRadius * 1.95f,
                                center = masterCenter
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(Color.White, Color(0xFFBAE6FD), AuraColors.LavenderCore, AuraColors.LavenderDeep),
                                    center = Offset(masterCenter.x - orbRadius * 0.25f, masterCenter.y - orbRadius * 0.25f),
                                    radius = orbRadius * 1.35f
                                ),
                                radius = orbRadius,
                                center = masterCenter
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.74f),
                                radius = orbRadius * 0.68f,
                                center = masterCenter,
                                style = Stroke(width = 1.4f * dpUnit)
                            )

                            stageBots.forEachIndexed { idx, (id, bx, by) ->
                                val isThisActive = activeSwarm && (id == activeAgentId)
                                val walkX = cos(animPhase + idx * 0.9f) * (6f * dpUnit)
                                val walkY = sin(animPhase * 2f + idx * 1.1f) * (3f * dpUnit)
                                val target = Offset(w * bx + walkX, h * by + walkY)
                                val palette = botPaletteFor(id)

                                drawLine(
                                    color = if (isThisActive) palette.accent.copy(alpha = 0.92f) else palette.accent.copy(alpha = 0.32f),
                                    start = Offset(masterCenter.x, masterCenter.y + orbRadius * 0.8f),
                                    end = Offset(target.x, target.y - 16f * dpUnit),
                                    strokeWidth = (if (isThisActive) 2.4f else 1.2f) * dpUnit,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f * dpUnit, 4f * dpUnit), -pulsePhase * 24f * dpUnit)
                                )
                                if (isThisActive || idx % 2 == 0) {
                                    val t = (pulsePhase + idx * 0.14f) % 1f
                                    val px = masterCenter.x + (target.x - masterCenter.x) * t
                                    val py = (masterCenter.y + orbRadius * 0.8f) + ((target.y - 16f * dpUnit) - (masterCenter.y + orbRadius * 0.8f)) * t
                                    drawCircle(color = palette.accentGlow, radius = (if (isThisActive) 3.4f else 2.2f) * dpUnit, center = Offset(px, py))
                                }
                            }
                        }

                        // 8 Pure-Kotlin Procedural 3D Bots Patroling the Isometric Stage
                        stageBots.forEachIndexed { idx, (id, bx, by) ->
                            val isThisActive = activeSwarm && (id == activeAgentId)
                            val walkXdp = (cos(animPhase + idx * 0.9f) * 6f).dp
                            val walkYdp = (sin(animPhase * 2f + idx * 1.1f) * 3f).dp
                            val botSize = if (isThisActive) 62.dp else 54.dp

                            ProceduralBot3D(
                                agentId = id,
                                isActive = isThisActive,
                                animPhase = animPhase,
                                phaseOffset = idx * 0.85f,
                                showWalkingLegs = true,
                                modifier = Modifier
                                    .size(botSize)
                                    .offset(
                                        x = (boxW * bx) - (botSize / 2) + walkXdp,
                                        y = (boxH * by) - (botSize / 2) + walkYdp
                                    )
                            )
                        }
                    }
                }
            }
        }

        // 8 SPECIALIZED PROCEDURAL 3D ROBOT AGENT BENTO CARDS
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SwarmAgentRegistry.ALL_AGENTS.chunked(2).forEachIndexed { rowIdx, pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEachIndexed { colIdx, agent ->
                            val isRunningThis = activeSwarm && activeAgentId == agent.id
                            AgentBentoCard(
                                agent = agent,
                                isRunning = isRunningThis,
                                animPhase = animPhase,
                                phaseOffset = (rowIdx * 2 + colIdx) * 0.75f,
                                modifier = Modifier.weight(1f),
                                onClick = { goalInput = agent.sampleGoal }
                            )
                        }
                    }
                }
            }
        }

        // SOCIAL CREATOR STUDIO & 1-TAP APPROVAL DESK (v6.0)
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = AuraColors.CardWhite,
                border = BorderStroke(1.dp, AuraColors.LavenderCore.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(8.dp, RoundedCornerShape(22.dp), ambientColor = AuraColors.LavenderCore.copy(alpha = 0.12f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Social Creator Studio", color = AuraColors.InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("Trend · Competitor · Script · 1-Tap Approval", color = AuraColors.InkSecondary, fontSize = 10.sp)
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isRunningSocial) AuraColors.AmberPill else AuraColors.MintPill
                        ) {
                            Text(
                                text = if (isRunningSocial) "RUNNING" else "OMNI v6",
                                color = if (isRunningSocial) AuraColors.AmberText else AuraColors.MintText,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("YouTube Shorts", "Instagram Reels", "Facebook").forEach { plat ->
                            val sel = creatorPlatform == plat
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (sel) AuraColors.LavenderDeep else AuraColors.SoftInputBg,
                                modifier = Modifier.clickable { creatorPlatform = plat }
                            ) {
                                Text(
                                    text = plat,
                                    color = if (sel) Color.White else AuraColors.InkPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = creatorNiche,
                        onValueChange = { creatorNiche = it },
                        placeholder = { Text("Enter niche (e.g. AI Tools, Fashion CAD, Tech)", fontSize = 12.sp, color = AuraColors.InkMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = AuraColors.SoftInputBg,
                            unfocusedContainerColor = AuraColors.SoftInputBg,
                            focusedBorderColor = AuraColors.LavenderCore,
                            unfocusedBorderColor = AuraColors.BorderHairline,
                            focusedTextColor = AuraColors.InkPrimary,
                            unfocusedTextColor = AuraColors.InkPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = { viewModel.runSocialCreatorPipeline(creatorNiche, creatorPlatform) },
                        enabled = !isRunningSocial,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AuraColors.LavenderDeep),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isRunningSocial) "Agents Working..." else "Generate Viral Package",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }

                    if (socialStageMsg.isNotBlank()) {
                        Text(socialStageMsg, color = AuraColors.LavenderDeep, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }

                    socialDraft?.let { draft ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = AuraColors.SoftInputBg,
                            border = BorderStroke(1.dp, AuraColors.LavenderCore.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("1-TAP APPROVAL DESK", color = AuraColors.LavenderDeep, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                Text(draft.viralTopic, color = AuraColors.InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                if (draft.competitorFormatInsight.isNotBlank()) {
                                    Text("Format: ${draft.competitorFormatInsight}", color = AuraColors.InkSecondary, fontSize = 11.sp)
                                }
                                Text("SCORED HOOKS", color = AuraColors.InkSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                draft.hooks.forEachIndexed { i, h ->
                                    Text("${i + 1}. [${h.score}/100] ${h.hookText}", color = AuraColors.InkPrimary, fontSize = 11.sp)
                                }
                                Text("SCRIPT", color = AuraColors.InkSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(draft.fullScript, color = AuraColors.InkPrimary, fontSize = 11.sp)
                                if (draft.hashtags.isNotBlank()) {
                                    Text(draft.hashtags, color = AuraColors.LavenderDeep, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { viewModel.approveSocialDraft(autoPublish = false) },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = AuraColors.MintText),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Approve & Save", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = { viewModel.approveSocialDraft(autoPublish = true) },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = AuraColors.LavenderDeep),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Auto-Publish", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    if (creatorActionMsg.isNotBlank()) {
                        Text(creatorActionMsg, color = AuraColors.MintText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // MANUAL GOAL DISPATCHER
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = AuraColors.CardWhite,
                border = BorderStroke(1.dp, AuraColors.BorderHairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(6.dp, RoundedCornerShape(20.dp), ambientColor = AuraColors.LavenderCore.copy(alpha = 0.1f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("DISPATCH MASTER GEMINI GOAL", color = AuraColors.InkSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = goalInput,
                        onValueChange = { goalInput = it },
                        placeholder = { Text("Command Master Gemini & Swarm bots...", fontSize = 12.sp, color = AuraColors.InkMuted) },
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = AuraColors.SoftInputBg,
                            unfocusedContainerColor = AuraColors.SoftInputBg,
                            focusedBorderColor = AuraColors.LavenderCore,
                            unfocusedBorderColor = AuraColors.BorderHairline,
                            focusedTextColor = AuraColors.InkPrimary,
                            unfocusedTextColor = AuraColors.InkPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (goalInput.isNotBlank()) {
                                    viewModel.dispatchManualSwarm(goalInput.trim())
                                    goalInput = ""
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AuraColors.LavenderDeep),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Run Swarm", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        if (activeSwarm) {
                            Button(
                                onClick = { viewModel.cancelAllSwarmTasks() },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AuraColors.RosePill)
                            ) {
                                Icon(Icons.Rounded.StopCircle, contentDescription = null, tint = AuraColors.RoseText, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Halt", color = AuraColors.RoseText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // QUICK MACROS
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = AuraColors.CardWhite,
                border = BorderStroke(1.dp, AuraColors.BorderHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("QUICK MACROS", color = AuraColors.InkSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = AuraColors.LavenderSoft,
                            modifier = Modifier.clickable { showAddMacro = !showAddMacro }
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = AuraColors.LavenderDeep, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("New", color = AuraColors.LavenderDeep, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    AnimatedVisibility(visible = showAddMacro) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = macroName,
                                onValueChange = { macroName = it },
                                label = { Text("Macro Name") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = macroGoal,
                                onValueChange = { macroGoal = it },
                                label = { Text("Goal Prompt") },
                                minLines = 2,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    viewModel.addMacro(macroName, macroGoal)
                                    macroName = ""
                                    macroGoal = ""
                                    showAddMacro = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AuraColors.LavenderDeep),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Save Macro", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }

                    if (macros.isEmpty()) {
                        Text("No saved macros yet.", color = AuraColors.InkMuted, fontSize = 11.sp)
                    } else {
                        macros.forEach { m ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AuraColors.SoftInputBg)
                                    .clickable { viewModel.dispatchManualSwarm(m.goalPrompt) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.name, color = AuraColors.InkPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(m.goalPrompt, color = AuraColors.InkSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { viewModel.deleteMacro(m.id) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = AuraColors.InkMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // EXECUTION TIMELINE
        if (swarmTasks.isNotEmpty()) {
            item {
                Text("EXECUTION TIMELINE", color = AuraColors.InkSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            items(swarmTasks, key = { it.taskId }) { task ->
                val pillBg = when (task.status) {
                    SwarmTaskStatus.COMPLETED -> AuraColors.MintPill
                    SwarmTaskStatus.FAILED, SwarmTaskStatus.CANCELLED -> AuraColors.RosePill
                    SwarmTaskStatus.EXECUTING, SwarmTaskStatus.PLANNING -> AuraColors.LavenderSoft
                    SwarmTaskStatus.QUEUED -> AuraColors.SoftInputBg
                }
                val pillFg = when (task.status) {
                    SwarmTaskStatus.COMPLETED -> AuraColors.MintText
                    SwarmTaskStatus.FAILED, SwarmTaskStatus.CANCELLED -> AuraColors.RoseText
                    SwarmTaskStatus.EXECUTING, SwarmTaskStatus.PLANNING -> AuraColors.LavenderDeep
                    SwarmTaskStatus.QUEUED -> AuraColors.InkSecondary
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = AuraColors.CardWhite,
                    border = BorderStroke(1.dp, AuraColors.BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = task.goal,
                                color = AuraColors.InkPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(shape = RoundedCornerShape(8.dp), color = pillBg) {
                                Text(
                                    text = task.status.name,
                                    color = pillFg,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (task.finalSummary.isNotBlank()) {
                            Text(task.finalSummary, color = AuraColors.InkSecondary, fontSize = 11.sp)
                        }
                        task.steps.takeLast(4).forEach { step ->
                            Text(
                                text = "${step.stepNumber}. [${step.action}] ${step.detail}",
                                color = if (step.succeeded) AuraColors.InkSecondary else AuraColors.RoseText,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun AgentBentoCard(
    agent: SwarmAgentProfile,
    isRunning: Boolean,
    animPhase: Float,
    phaseOffset: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = botPaletteFor(agent.id)
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = AuraColors.CardWhite,
        border = BorderStroke(
            1.2.dp,
            if (isRunning) palette.accent else AuraColors.BorderHairline
        ),
        modifier = modifier
            .shadow(8.dp, RoundedCornerShape(22.dp), ambientColor = palette.accent.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    palette.shellTint,
                                    Color(0xFFF8FAFF)
                                )
                            )
                        )
                ) {
                    ProceduralBot3D(
                        agentId = agent.id,
                        isActive = isRunning || agent.badge == "Active",
                        animPhase = animPhase,
                        phaseOffset = phaseOffset,
                        showWalkingLegs = true,
                        modifier = Modifier
                            .size(68.dp)
                            .scale(if (isRunning) 1.07f else 1f)
                    )
                }

                val pillBg = when {
                    isRunning -> palette.accent
                    agent.badge == "Active" -> AuraColors.MintPill
                    agent.badge == "Firebase" -> AuraColors.SkySoft
                    else -> AuraColors.LavenderSoft
                }
                val pillFg = when {
                    isRunning -> Color.White
                    agent.badge == "Active" -> AuraColors.MintText
                    agent.badge == "Firebase" -> AuraColors.LavenderDeep
                    else -> AuraColors.LavenderDeep
                }
                Surface(shape = RoundedCornerShape(10.dp), color = pillBg) {
                    Text(
                        text = if (isRunning) "Running" else agent.badge,
                        color = pillFg,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            Column {
                Text(
                    text = agent.name,
                    color = AuraColors.InkPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = agent.role,
                    color = AuraColors.InkSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
