package com.auraos.tahir.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraos.tahir.brain.AuraMemoryStore
import com.auraos.tahir.live.LiveConnectionState
import com.auraos.tahir.swarm.SwarmTaskStatus
import com.auraos.tahir.ui.AuraViewModel
import com.auraos.tahir.ui.theme.AuraColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun HomeScreen(
    viewModel: AuraViewModel,
    onOpenHub: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestCameraPermission: () -> Unit
) {
    val settings by viewModel.settings.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()
    val activeModel by viewModel.activeModel.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val inputAmp by viewModel.inputAmplitude.collectAsState()
    val outputAmp by viewModel.outputAmplitude.collectAsState()
    val isMuted by viewModel.isMuted.collectAsState()
    val isVisionActive by viewModel.isVisionActive.collectAsState()
    val txCount by viewModel.txAudioCount.collectAsState()
    val rxCount by viewModel.rxAudioCount.collectAsState()
    val transcript by viewModel.transcript.collectAsState()
    val swarmTasks by viewModel.swarmTasks.collectAsState()

    var quickText by remember { mutableStateOf("") }
    var showQuickInput by remember { mutableStateOf(false) }

    val isLive = connectionState == LiveConnectionState.LIVE_LISTENING ||
        connectionState == LiveConnectionState.LIVE_THINKING ||
        connectionState == LiveConnectionState.LIVE_SPEAKING ||
        connectionState == LiveConnectionState.CONNECTING

    val activeSwarm = swarmTasks.any {
        it.status == SwarmTaskStatus.EXECUTING || it.status == SwarmTaskStatus.PLANNING
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFFFAF9F7), AuraColors.CanvasPearl, Color(0xFFEDF1FB))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // TOP BAR: AURA OS + Live Status Pill + Brain Hub & Settings
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "AURA OS",
                    color = AuraColors.InkPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
                Spacer(Modifier.width(10.dp))
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = when (connectionState) {
                        LiveConnectionState.ERROR -> AuraColors.RosePill
                        LiveConnectionState.LIVE_THINKING -> AuraColors.AmberPill
                        LiveConnectionState.LIVE_SPEAKING -> AuraColors.LavenderSoft
                        LiveConnectionState.LIVE_LISTENING -> AuraColors.MintPill
                        else -> AuraColors.SoftInputBg
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    when (connectionState) {
                                        LiveConnectionState.ERROR -> AuraColors.RoseText
                                        LiveConnectionState.LIVE_THINKING -> AuraColors.AmberText
                                        LiveConnectionState.LIVE_SPEAKING -> AuraColors.LavenderDeep
                                        LiveConnectionState.LIVE_LISTENING -> AuraColors.MintDot
                                        else -> AuraColors.InkMuted
                                    }
                                )
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = when (connectionState) {
                                LiveConnectionState.LIVE_SPEAKING -> "Speaking"
                                LiveConnectionState.LIVE_THINKING -> "Thinking"
                                LiveConnectionState.LIVE_LISTENING -> "Listening"
                                LiveConnectionState.CONNECTING -> "Syncing"
                                LiveConnectionState.ERROR -> "Error"
                                LiveConnectionState.OFFLINE -> "Standby"
                            },
                            color = when (connectionState) {
                                LiveConnectionState.ERROR -> AuraColors.RoseText
                                LiveConnectionState.LIVE_THINKING -> AuraColors.AmberText
                                LiveConnectionState.LIVE_SPEAKING -> AuraColors.LavenderDeep
                                LiveConnectionState.LIVE_LISTENING -> AuraColors.MintText
                                else -> AuraColors.InkSecondary
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenHub) {
                    Icon(
                        imageVector = Icons.Rounded.Dashboard,
                        contentDescription = "Brain Hub",
                        tint = AuraColors.LavenderDeep,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = AuraColors.InkPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // MOBILE MODE | PC MODE SWITCHER
        Spacer(Modifier.height(4.dp))
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = AuraColors.CardWhite,
            border = BorderStroke(1.dp, AuraColors.BorderHairline)
        ) {
            Row(modifier = Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("mobile" to "Mobile Mode", "pc" to "PC Mode").forEach { (modeId, label) ->
                    val selected = settings.operationMode == modeId
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) AuraColors.LavenderSoft else Color.Transparent,
                        modifier = Modifier.clickable { viewModel.setOperationMode(modeId) }
                    ) {
                        Text(
                            text = label,
                            color = if (selected) AuraColors.LavenderDeep else AuraColors.InkSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // CENTER HERO: Brand-New Kinetic Aurora-Glass Orb
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                KineticAuroraOrb(
                    orbStyle = settings.orbStyle,
                    connectionState = connectionState,
                    inputEnergy = inputAmp,
                    outputEnergy = outputAmp,
                    isMuted = isMuted,
                    onClick = {
                        viewModel.toggleLiveCore(
                            onNeedMicPermission = onRequestMicPermission,
                            onNeedApiKey = onOpenSettings
                        )
                    }
                )

                Spacer(Modifier.height(10.dp))

                Text(
                    text = statusMessage,
                    color = if (connectionState == LiveConnectionState.ERROR) AuraColors.RoseText else AuraColors.InkSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(6.dp))
                val activeSoul = AuraMemoryStore.getSoulById(settings.soulId)
                val activeMood = AuraMemoryStore.getMoodById(settings.moodId)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AuraColors.LavenderSoft.copy(alpha = 0.75f)
                ) {
                    Text(
                        text = "${activeSoul.title.substringBefore(" —")}  •  ${activeMood.title}  •  ${settings.voiceName}",
                        color = AuraColors.LavenderDeep,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                if (isLive && activeModel.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "$activeModel  •  TX $txCount | RX $rxCount",
                        color = AuraColors.InkMuted,
                        fontSize = 10.sp
                    )
                }

                if (activeSwarm) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = AuraColors.RosePill,
                        modifier = Modifier.clickable { viewModel.cancelAllSwarmTasks() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.StopCircle,
                                contentDescription = null,
                                tint = AuraColors.RoseText,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Halt Swarm",
                                color = AuraColors.RoseText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // ACTIVE SWARM BANNER (Only visible when a goal actually ran Swarm)
        val latestTask = swarmTasks.firstOrNull()
        if (latestTask != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 8.dp,
                        shape = RoundedCornerShape(18.dp),
                        ambientColor = AuraColors.LavenderCore.copy(alpha = 0.12f),
                        spotColor = AuraColors.LavenderCore.copy(alpha = 0.12f)
                    ),
                shape = RoundedCornerShape(18.dp),
                color = AuraColors.CardWhite,
                border = BorderStroke(1.dp, AuraColors.BorderHairline)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SWARM  •  ${latestTask.activeSubAgent}",
                            color = AuraColors.InkPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        )
                        val dotColor = when (latestTask.status) {
                            SwarmTaskStatus.EXECUTING, SwarmTaskStatus.PLANNING -> AuraColors.LavenderDeep
                            SwarmTaskStatus.COMPLETED -> AuraColors.MintDot
                            SwarmTaskStatus.FAILED -> AuraColors.RoseText
                            else -> AuraColors.InkMuted
                        }
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    val stepInfo = latestTask.finalSummary.ifBlank {
                        latestTask.steps.lastOrNull()?.let { "Step ${it.stepNumber}: ${it.action}" }
                            ?: latestTask.goal
                    }
                    Text(
                        text = stepInfo,
                        color = AuraColors.InkSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        // FLOATING FROSTED GLASS LIVE TRANSCRIPT CARD
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 10.dp,
                    shape = RoundedCornerShape(22.dp),
                    ambientColor = AuraColors.LavenderCore.copy(alpha = 0.12f),
                    spotColor = AuraColors.LavenderCore.copy(alpha = 0.12f)
                ),
            shape = RoundedCornerShape(22.dp),
            color = AuraColors.CardWhite.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, AuraColors.BorderHairline)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MiniWaveformBars(energy = if (isLive) maxOf(inputAmp, outputAmp) else 0f)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                !isLive -> "AURA  •  Standby"
                                isMuted -> "AURA  •  Mic Muted"
                                connectionState == LiveConnectionState.LIVE_SPEAKING -> "AURA  •  Speaking..."
                                connectionState == LiveConnectionState.LIVE_THINKING -> "AURA  •  Thinking..."
                                connectionState == LiveConnectionState.CONNECTING -> "AURA  •  Connecting..."
                                else -> "AURA  •  Listening..."
                            },
                            color = AuraColors.InkPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (isLive) {
                        IconButton(
                            onClick = { showQuickInput = !showQuickInput },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Keyboard,
                                contentDescription = "Type Message",
                                tint = if (showQuickInput) AuraColors.LavenderDeep else AuraColors.InkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                if (transcript.isEmpty()) {
                    Text(
                        text = if (isLive) "Speak naturally at any speed—AURA is streaming live."
                        else "Tap the Aurora Orb or power button below to start live voice.",
                        color = AuraColors.InkSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(transcript.takeLast(4)) { entry ->
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "${entry.speaker}: ",
                                    color = if (entry.speaker == "AURA") AuraColors.LavenderDeep else AuraColors.MintText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = entry.text,
                                    color = AuraColors.InkPrimary,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = isLive && showQuickInput) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = quickText,
                            onValueChange = { quickText = it },
                            placeholder = { Text("Type to AURA Live...", fontSize = 12.sp, color = AuraColors.InkMuted) },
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
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        IconButton(
                            onClick = {
                                if (quickText.isNotBlank()) {
                                    viewModel.sendQuickText(quickText)
                                    quickText = ""
                                }
                            }
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                tint = AuraColors.LavenderDeep
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // FLOATING TACTILE GLASS CONTROL DOCK: Mute | Live Mic ON/OFF | AURA Eye
        Surface(
            shape = RoundedCornerShape(34.dp),
            color = AuraColors.CardWhite.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, AuraColors.BorderHairline),
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth(0.84f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // LEFT: MUTE BUTTON
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = when {
                            !isLive -> AuraColors.SoftInputBg
                            isMuted -> AuraColors.RosePill
                            else -> AuraColors.SoftInputBg
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isLive && isMuted) AuraColors.RoseText.copy(alpha = 0.35f) else AuraColors.BorderHairline
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(enabled = isLive) { viewModel.toggleMute() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = if (isMuted) "Unmute" else "Mute",
                                tint = when {
                                    !isLive -> AuraColors.InkMuted
                                    isMuted -> AuraColors.RoseText
                                    else -> AuraColors.InkPrimary
                                },
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = if (isMuted) "Muted" else "Mute",
                        color = if (isLive && isMuted) AuraColors.RoseText else AuraColors.InkSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // CENTER: LIVE MIC ON/OFF POWER BUTTON
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .shadow(
                                elevation = if (isLive) 12.dp else 4.dp,
                                shape = CircleShape,
                                ambientColor = AuraColors.LavenderDeep.copy(alpha = 0.45f),
                                spotColor = AuraColors.LavenderDeep.copy(alpha = 0.45f)
                            )
                            .clip(CircleShape)
                            .background(
                                if (isLive) {
                                    Brush.linearGradient(
                                        listOf(Color(0xFF6366F1), Color(0xFF8B5CF6), Color(0xFF38BDF8))
                                    )
                                } else {
                                    Brush.linearGradient(
                                        listOf(Color(0xFFE2E8F0), Color(0xFFF1F5F9))
                                    )
                                }
                            )
                            .clickable {
                                viewModel.toggleLiveCore(
                                    onNeedMicPermission = onRequestMicPermission,
                                    onNeedApiKey = onOpenSettings
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = if (isLive) "Turn Live Off" else "Turn Live On",
                            tint = if (isLive) Color.White else AuraColors.InkPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = if (isLive) "Live On" else "Live Off",
                        color = if (isLive) AuraColors.LavenderDeep else AuraColors.InkSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // RIGHT: AURA EYE CAMERA VISION TOGGLE
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = when {
                            !isLive -> AuraColors.SoftInputBg
                            isVisionActive -> AuraColors.SkySoft
                            else -> AuraColors.SoftInputBg
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isLive && isVisionActive) Color(0xFF38BDF8) else AuraColors.BorderHairline
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(enabled = isLive) { viewModel.toggleVision(onRequestCameraPermission) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isVisionActive) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                contentDescription = "AURA Eye Vision",
                                tint = when {
                                    !isLive -> AuraColors.InkMuted
                                    isVisionActive -> Color(0xFF0284C7)
                                    else -> AuraColors.InkPrimary
                                },
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = if (isVisionActive) "Eye On" else "AURA Eye",
                        color = if (isLive && isVisionActive) Color(0xFF0284C7) else AuraColors.InkSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniWaveformBars(energy: Float) {
    val heights = listOf(0.35f, 0.75f, 1.0f, 0.55f, 0.85f, 0.45f)
    Canvas(modifier = Modifier.width(34.dp).height(14.dp)) {
        val barWidth = 3.dp.toPx()
        val gap = (size.width - barWidth * heights.size) / (heights.size - 1)
        val scale = 0.28f + (energy.coerceIn(0f, 1f) * 0.72f)
        heights.forEachIndexed { idx, h ->
            val bh = (size.height * h * scale).coerceAtLeast(3.dp.toPx())
            val x = idx * (barWidth + gap)
            val y = (size.height - bh) / 2f
            drawRoundRect(
                color = if (idx % 2 == 0) AuraColors.LavenderCore else Color(0xFF38BDF8),
                topLeft = Offset(x, y),
                size = Size(barWidth, bh),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

/**
 * Kinetic Aurora-Glass Orb (v3.0):
 * Translucent crystalline pearl sphere with rotating fluid cyan, periwinkle violet,
 * and rose-gold silk energy ribbons orbiting smoothly inside + concentric audio-reactive wave rings.
 */
@Composable
private fun KineticAuroraOrb(
    orbStyle: String,
    connectionState: LiveConnectionState,
    inputEnergy: Float,
    outputEnergy: Float,
    isMuted: Boolean,
    onClick: () -> Unit
) {
    val isLive = connectionState == LiveConnectionState.LIVE_LISTENING ||
        connectionState == LiveConnectionState.LIVE_THINKING ||
        connectionState == LiveConnectionState.LIVE_SPEAKING ||
        connectionState == LiveConnectionState.CONNECTING
    val isSpeaking = connectionState == LiveConnectionState.LIVE_SPEAKING
    val isThinking = connectionState == LiveConnectionState.LIVE_THINKING

    val transition = rememberInfiniteTransition(label = "kinetic_aurora_orb")

    val primaryRotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when {
                    isThinking -> 2400
                    isSpeaking -> 4000
                    isLive -> 6800
                    else -> 14000
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "rot1"
    )
    val counterRotation by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSpeaking) 5400 else if (isLive) 8600 else 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rot2"
    )
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSpeaking) 1400 else 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave"
    )
    val breath by transition.animateFloat(
        initialValue = 0.965f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isLive) 1500 else 3000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )

    val activeEnergy = when {
        !isLive -> 0f
        isSpeaking -> outputEnergy
        isThinking -> 0.45f
        isMuted -> 0f
        else -> inputEnergy
    }
    val smoothEnergy by animateFloatAsState(
        targetValue = activeEnergy.coerceIn(0f, 1f),
        animationSpec = tween(90),
        label = "smooth_energy"
    )

    val cyanSilk = when (connectionState) {
        LiveConnectionState.ERROR -> Color(0xFFFDA4AF)
        LiveConnectionState.LIVE_THINKING -> Color(0xFFFBBF24)
        else -> Color(0xFF38BDF8)
    }
    val violetSilk = when (connectionState) {
        LiveConnectionState.ERROR -> Color(0xFFFB7185)
        LiveConnectionState.LIVE_THINKING -> Color(0xFF8B5CF6)
        else -> Color(0xFF8B5CF6)
    }
    val roseGoldSilk = when (connectionState) {
        LiveConnectionState.ERROR -> Color(0xFFFECDD3)
        LiveConnectionState.LIVE_THINKING -> Color(0xFFF59E0B)
        else -> Color(0xFFF472B6)
    }
    val aquaGlow = Color(0xFF67E8F9)

    Box(
        modifier = Modifier
            .size(276.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val baseR = size.minDimension * 0.295f
            val r = baseR * breath + (smoothEnergy * 16f)

            // 1. Soft multi-hue ambient aurora halo behind the orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        violetSilk.copy(alpha = if (isLive) 0.24f + smoothEnergy * 0.16f else 0.12f),
                        cyanSilk.copy(alpha = if (isLive) 0.16f else 0.07f),
                        roseGoldSilk.copy(alpha = if (isSpeaking) 0.12f else 0.04f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = size.minDimension * 0.50f
                ),
                radius = size.minDimension * 0.50f,
                center = Offset(cx, cy)
            )

            // 2. Fluid concentric audio-reactive wave rings around the sphere
            for (ringIndex in 0..2) {
                val ringBase = r + 14f + (ringIndex * 16f) + (smoothEnergy * (12f + ringIndex * 6f))
                val wavePath = Path()
                val steps = 72
                val amp = if (isLive) (3.5f + smoothEnergy * 11f) else 2f
                val freq = 3 + ringIndex
                val phaseOffset = wavePhase + ringIndex * 1.4f
                for (i in 0..steps) {
                    val theta = (i.toFloat() / steps) * (2.0 * PI).toFloat()
                    val wobble = sin(theta * freq + phaseOffset) * amp
                    val rad = ringBase + wobble
                    val x = cx + cos(theta) * rad
                    val y = cy + sin(theta) * rad
                    if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                }
                wavePath.close()
                val ringColor = when (ringIndex) {
                    0 -> cyanSilk.copy(alpha = if (isLive) 0.55f else 0.22f)
                    1 -> violetSilk.copy(alpha = if (isLive) 0.42f else 0.16f)
                    else -> roseGoldSilk.copy(alpha = if (isSpeaking) 0.38f else if (isLive) 0.22f else 0.10f)
                }
                drawPath(
                    path = wavePath,
                    color = ringColor,
                    style = Stroke(width = if (ringIndex == 0) 2.6f else 1.8f)
                )
            }

            // 3. Crystalline pearl glass sphere base
            val sphereClip = Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r))
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFFFFF),
                        Color(0xFFEEF2FF),
                        Color(0xFFE0E7FF).copy(alpha = 0.92f),
                        Color(0xFFC7D2FE).copy(alpha = 0.85f)
                    ),
                    center = Offset(cx - r * 0.22f, cy - r * 0.25f),
                    radius = r * 1.25f
                ),
                radius = r,
                center = Offset(cx, cy)
            )

            // 4. Inside-orb Kinetic Swirling Aurora Silk Ribbons (clipped cleanly to sphere!)
            clipPath(sphereClip) {
                // Ribbon Layer 1: Cyan-Aqua Silk Orbit
                rotate(degrees = primaryRotation, pivot = Offset(cx, cy)) {
                    drawOval(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color.Transparent,
                                cyanSilk.copy(alpha = if (isLive) 0.82f else 0.45f),
                                aquaGlow.copy(alpha = if (isLive) 0.72f else 0.35f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy)
                        ),
                        topLeft = Offset(cx - r * 0.88f, cy - r * 0.44f),
                        size = Size(r * 1.76f, r * 0.88f),
                        style = Stroke(width = r * 0.26f, cap = StrokeCap.Round)
                    )
                }

                // Ribbon Layer 2: Periwinkle Violet Counter-Orbit
                rotate(degrees = counterRotation + 45f, pivot = Offset(cx, cy)) {
                    drawOval(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color.Transparent,
                                violetSilk.copy(alpha = if (isLive) 0.85f else 0.48f),
                                AuraColors.LavenderCore.copy(alpha = if (isLive) 0.75f else 0.35f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy)
                        ),
                        topLeft = Offset(cx - r * 0.82f, cy - r * 0.50f),
                        size = Size(r * 1.64f, r * 1.00f),
                        style = Stroke(width = r * 0.24f, cap = StrokeCap.Round)
                    )
                }

                // Ribbon Layer 3: Rose-Gold Silk Highlight Ribbon
                rotate(degrees = primaryRotation * 1.35f + 110f, pivot = Offset(cx, cy)) {
                    drawOval(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color.Transparent,
                                roseGoldSilk.copy(alpha = if (isSpeaking) 0.85f else if (isLive) 0.55f else 0.28f),
                                Color(0xFFFDE68A).copy(alpha = if (isSpeaking) 0.65f else 0.20f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy)
                        ),
                        topLeft = Offset(cx - r * 0.74f, cy - r * 0.38f),
                        size = Size(r * 1.48f, r * 0.76f),
                        style = Stroke(width = r * 0.18f, cap = StrokeCap.Round)
                    )
                }

                // Luminous inner pearl core bloom
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isLive) 0.88f else 0.72f),
                            Color.White.copy(alpha = 0.25f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = r * (0.55f + smoothEnergy * 0.22f)
                    ),
                    radius = r * 0.75f,
                    center = Offset(cx, cy)
                )

                // Top-left glass dome specular reflection
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.72f),
                            Color.Transparent
                        ),
                        center = Offset(cx - r * 0.34f, cy - r * 0.36f),
                        radius = r * 0.55f
                    ),
                    radius = r * 0.55f,
                    center = Offset(cx - r * 0.34f, cy - r * 0.36f)
                )
            }

            // Style-specific overlays (Liquid Core / Particle Swarm / Pulse Reactor)
            when (orbStyle) {
                "particle_swarm" -> {
                    for (p in 0 until 28) {
                        val angle = (p * 137.5f + primaryRotation * (if (p % 2 == 0) 1f else -0.7f)) * (PI / 180.0).toFloat()
                        val orbitR = r * (0.45f + (p % 5) * 0.14f) + smoothEnergy * 18f
                        val px = cx + cos(angle) * orbitR
                        val py = cy + sin(angle) * orbitR
                        val pColor = when (p % 3) {
                            0 -> cyanSilk
                            1 -> violetSilk
                            else -> roseGoldSilk
                        }
                        drawCircle(
                            color = pColor.copy(alpha = if (isLive) 0.85f else 0.45f),
                            radius = (2.5f + (p % 3) * 1.4f + smoothEnergy * 3f),
                            center = Offset(px, py)
                        )
                    }
                }
                "pulse_reactor" -> {
                    val bars = 36
                    for (b in 0 until bars) {
                        val theta = (b.toFloat() / bars) * (2.0 * PI).toFloat() + wavePhase * 0.25f
                        val barLen = 10f + (sin(theta * 4f + wavePhase) * 0.5f + 0.5f) * (12f + smoothEnergy * 34f)
                        val startR = r + 6f
                        val endR = startR + barLen
                        drawLine(
                            color = (if (b % 2 == 0) cyanSilk else violetSilk).copy(alpha = if (isLive) 0.78f else 0.35f),
                            start = Offset(cx + cos(theta) * startR, cy + sin(theta) * startR),
                            end = Offset(cx + cos(theta) * endR, cy + sin(theta) * endR),
                            strokeWidth = 3.2f,
                            cap = StrokeCap.Round
                        )
                    }
                }
                "liquid_core" -> {
                    val blobPath = Path()
                    val pts = 64
                    for (i in 0..pts) {
                        val theta = (i.toFloat() / pts) * (2.0 * PI).toFloat()
                        val morph = sin(theta * 3f + wavePhase) * (6f + smoothEnergy * 18f) +
                            cos(theta * 5f - wavePhase * 1.3f) * (4f + smoothEnergy * 10f)
                        val rad = r * 0.86f + morph
                        val bx = cx + cos(theta) * rad
                        val by = cy + sin(theta) * rad
                        if (i == 0) blobPath.moveTo(bx, by) else blobPath.lineTo(bx, by)
                    }
                    blobPath.close()
                    drawPath(
                        path = blobPath,
                        brush = Brush.radialGradient(
                            colors = listOf(
                                cyanSilk.copy(alpha = if (isLive) 0.45f else 0.22f),
                                violetSilk.copy(alpha = if (isLive) 0.35f else 0.16f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = r
                        )
                    )
                }
            }

            // 5. Crisp translucent white crystal rim
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.95f),
                        cyanSilk.copy(alpha = if (isLive) 0.65f else 0.35f),
                        violetSilk.copy(alpha = if (isLive) 0.65f else 0.35f),
                        Color.White.copy(alpha = 0.90f)
                    ),
                    start = Offset(cx - r, cy - r),
                    end = Offset(cx + r, cy + r)
                ),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 3.2f, cap = StrokeCap.Round)
            )
        }
    }
}
