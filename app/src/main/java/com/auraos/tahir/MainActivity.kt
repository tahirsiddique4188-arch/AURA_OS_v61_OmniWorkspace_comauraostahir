package com.auraos.tahir

import android.Manifest
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraos.tahir.ui.AuraViewModel
import com.auraos.tahir.ui.screens.HomeScreen
import com.auraos.tahir.ui.screens.HubScreen
import com.auraos.tahir.ui.screens.SettingsScreen
import com.auraos.tahir.ui.screens.SwarmScreen
import com.auraos.tahir.ui.theme.AuraColors
import com.auraos.tahir.ui.theme.AuraOSTheme

class MainActivity : ComponentActivity() {

    private val viewModel: AuraViewModel by viewModels()

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissions()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        setContent {
            AuraOSTheme {
                var currentPanel by rememberSaveable { mutableStateOf("home") }
                var dismissedUpdateStamp by rememberSaveable { mutableStateOf("") }

                val updateInfo by viewModel.updateInfo.collectAsState()
                val isDownloadingUpdate by viewModel.isDownloadingUpdate.collectAsState()
                val downloadProgress by viewModel.downloadProgress.collectAsState()
                val updateActionMsg by viewModel.updateActionMsg.collectAsState()

                val activeUpdate = updateInfo
                if (activeUpdate != null && activeUpdate.available && activeUpdate.buildStamp != dismissedUpdateStamp) {
                    AlertDialog(
                        onDismissRequest = {
                            if (!isDownloadingUpdate) dismissedUpdateStamp = activeUpdate.buildStamp
                        },
                        containerColor = AuraColors.CardWhite,
                        shape = RoundedCornerShape(24.dp),
                        icon = {
                            Icon(
                                Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                tint = AuraColors.LavenderDeep,
                                modifier = Modifier.size(30.dp)
                            )
                        },
                        title = {
                            Text(
                                text = "Update Available (${activeUpdate.versionName})",
                                color = AuraColors.InkPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            )
                        },
                        text = {
                            Column {
                                Text(
                                    text = activeUpdate.notes.ifBlank { "A new AURA OS release is ready to install." },
                                    color = AuraColors.InkSecondary,
                                    fontSize = 13.sp
                                )
                                if (isDownloadingUpdate) {
                                    Spacer(Modifier.height(12.dp))
                                    LinearProgressIndicator(
                                        progress = { downloadProgress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        color = AuraColors.LavenderDeep,
                                        trackColor = AuraColors.SoftInputBg
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Downloading ${(downloadProgress * 100).toInt()}%...",
                                        color = AuraColors.LavenderDeep,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (updateActionMsg.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(updateActionMsg, color = AuraColors.MintText, fontSize = 11.sp)
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = { viewModel.installAvailableUpdate() },
                                enabled = !isDownloadingUpdate,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AuraColors.LavenderDeep)
                            ) {
                                Text(
                                    text = if (isDownloadingUpdate) "Downloading..." else "Update Now",
                                    color = androidx.compose.ui.graphics.Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        },
                        dismissButton = {
                            if (!isDownloadingUpdate) {
                                TextButton(onClick = { dismissedUpdateStamp = activeUpdate.buildStamp }) {
                                    Text("Later", color = AuraColors.InkSecondary)
                                }
                            }
                        }
                    )
                }

                Scaffold(
                    containerColor = AuraColors.CanvasPearl,
                    bottomBar = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(
                                        14.dp,
                                        RoundedCornerShape(28.dp),
                                        ambientColor = AuraColors.LavenderCore.copy(alpha = 0.16f)
                                    ),
                                shape = RoundedCornerShape(28.dp),
                                color = AuraColors.CardWhite,
                                border = BorderStroke(1.dp, AuraColors.BorderHairline)
                            ) {
                                val navItems = listOf(
                                    Triple("home", "Home", Icons.Rounded.Home),
                                    Triple("swarm", "Swarm", Icons.Rounded.AutoAwesome),
                                    Triple("hub", "Brain", Icons.Rounded.Dashboard),
                                    Triple("settings", "Control", Icons.Rounded.Tune)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    navItems.forEach { (id, label, icon) ->
                                        val selected = currentPanel == id
                                        Surface(
                                            shape = RoundedCornerShape(22.dp),
                                            color = if (selected) AuraColors.LavenderSoft else androidx.compose.ui.graphics.Color.Transparent,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable {
                                                    if (id == "settings") viewModel.refreshPermissions()
                                                    if (id == "hub") viewModel.refreshBrainData()
                                                    currentPanel = id
                                                }
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(vertical = 7.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = label,
                                                    tint = if (selected) AuraColors.LavenderDeep else AuraColors.InkSecondary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = label,
                                                    color = if (selected) AuraColors.LavenderDeep else AuraColors.InkSecondary,
                                                    fontSize = 10.sp,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = innerPadding.calculateBottomPadding())
                    ) {
                        when (currentPanel) {
                            "swarm" -> SwarmScreen(viewModel = viewModel)
                            "hub" -> HubScreen(viewModel = viewModel)
                            "settings" -> SettingsScreen(
                                viewModel = viewModel,
                                onRequestRuntimePermissions = { perms ->
                                    if (perms.isNotEmpty()) {
                                        permissionsLauncher.launch(perms)
                                    }
                                }
                            )
                            else -> HomeScreen(
                                viewModel = viewModel,
                                onOpenHub = {
                                    viewModel.refreshBrainData()
                                    currentPanel = "hub"
                                },
                                onOpenSettings = {
                                    viewModel.refreshPermissions()
                                    currentPanel = "settings"
                                },
                                onRequestMicPermission = {
                                    permissionsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                },
                                onRequestCameraPermission = {
                                    permissionsLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
        viewModel.refreshBrainData()
    }
}
