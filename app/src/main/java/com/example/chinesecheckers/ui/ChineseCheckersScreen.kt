package com.example.chinesecheckers.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.chinesecheckers.bluetooth.BluetoothPermissionHelper
import com.example.chinesecheckers.bluetooth.BtConnectionState
import com.example.chinesecheckers.game.AiDifficulty
import com.example.chinesecheckers.game.GameMode
import com.example.chinesecheckers.game.PlayerColor
import com.example.chinesecheckers.game.SeatType
import com.example.chinesecheckers.ui.theme.toComposeColor

@Composable
fun ChineseCheckersScreen(
    viewModel: ChineseCheckersViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        viewModel.onPermissionResult(results.values.all { it })
    }

    LaunchedEffect(state.hopPulseCounter) {
        if (state.hopPulseCounter > 0) {
            triggerHopVibration(context)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val disconnected = state.disconnectedPrompt
    if (disconnected != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDisconnectedPrompt() },
            title = { Text("Player Disconnected") },
            text = {
                Text("${disconnected.playerName} (${disconnected.color.displayName()}) disconnected. Let an AI bot take over their seat?")
            },
            confirmButton = {
                Button(onClick = { viewModel.letAiTakeOverDisconnected() }) {
                    Text("Let AI Take Over")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { viewModel.dismissDisconnectedPrompt() }) {
                    Text("Wait")
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            when (state.stage) {
                ScreenStage.HOME -> HomeView(
                    onPlayVsAi = { count, diff -> viewModel.startVsAi(count, diff) },
                    onPassAndPlay = { count -> viewModel.startLocalPassAndPlay(count) },
                    onHostGame = { viewModel.openHostLobby() },
                    onJoinGame = { viewModel.openJoinLobby() }
                )
                ScreenStage.LOBBY -> BluetoothLobbyView(
                    state = state,
                    onRequestPermissions = {
                        val perms = BluetoothPermissionHelper.requiredPermissions()
                        if (perms.isNotEmpty()) {
                            permissionLauncher.launch(perms)
                        } else {
                            viewModel.onPermissionResult(true)
                        }
                    },
                    onSelectPlayerCount = { viewModel.setLobbyPlayerCount(it) },
                    onSelectDifficulty = { viewModel.setAiDifficulty(it) },
                    onStartHostedMatch = { viewModel.startHostedMatch() },
                    onConnectToHost = { viewModel.connectToHost(it) },
                    onToggleReady = { viewModel.toggleGuestReady() },
                    onRefreshDevices = { viewModel.refreshPairedDevices() },
                    onBack = { viewModel.returnToHome() }
                )
                ScreenStage.PLAYING -> PlayingView(
                    state = state,
                    onHoleTap = { viewModel.onHoleTapped(it) },
                    onUndoMove = { viewModel.undoPendingMove() },
                    onConfirmMove = { viewModel.confirmPendingMove() },
                    onNewGame = { viewModel.restartMatch() },
                    onBackToMenu = { viewModel.returnToHome() },
                    onDismissBanner = { viewModel.dismissBanner() }
                )
            }
        }
    }
}

@Composable
private fun HomeView(
    onPlayVsAi: (Int, AiDifficulty) -> Unit,
    onPassAndPlay: (Int) -> Unit,
    onHostGame: () -> Unit,
    onJoinGame: () -> Unit
) {
    var selectedCount by remember { mutableIntStateOf(2) }
    var selectedDifficulty by remember { mutableStateOf(AiDifficulty.MEDIUM) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Chinese Checkers",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Offline Classic Bluetooth (up to 4 Pixel phones) & Local Play",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Players", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(2, 3, 4, 6).forEach { count ->
                        if (selectedCount == count) {
                            Button(
                                onClick = { selectedCount = count },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("${count}P")
                            }
                        } else {
                            OutlinedButton(
                                onClick = { selectedCount = count },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("${count}P")
                            }
                        }
                    }
                }

                Text("AI Difficulty", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiDifficulty.entries.forEach { diff ->
                        if (selectedDifficulty == diff) {
                            Button(
                                onClick = { selectedDifficulty = diff },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(diff.displayName)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { selectedDifficulty = diff },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(diff.displayName)
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = { onPlayVsAi(selectedCount, selectedDifficulty) },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Text("Play vs AI", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }

        FilledTonalButton(
            onClick = { onPassAndPlay(selectedCount) },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Text("Local Pass & Play", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Bluetooth Multiplayer (Offline RFCOMM)",
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onHostGame,
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
            ) {
                Text("Host Game", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onJoinGame,
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
            ) {
                Text("Join Game", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun BluetoothLobbyView(
    state: CcUiState,
    onRequestPermissions: () -> Unit,
    onSelectPlayerCount: (Int) -> Unit,
    onSelectDifficulty: (AiDifficulty) -> Unit,
    onStartHostedMatch: () -> Unit,
    onConnectToHost: (com.example.chinesecheckers.bluetooth.PairedDevice) -> Unit,
    onToggleReady: () -> Unit,
    onRefreshDevices: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (state.mode == GameMode.BLUETOOTH_HOST) "Host Lobby" else "Join Bluetooth Game",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            OutlinedButton(onClick = onBack) {
                Text("Back")
            }
        }

        if (!state.hasBluetoothPermission) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Bluetooth permissions are required to connect Pixel phones offline.")
                    Button(
                        onClick = onRequestPermissions,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Grant Bluetooth Permission")
                    }
                }
            }
            return@Column
        }

        if (state.mode == GameMode.BLUETOOTH_HOST) {
            val connectedPhones = state.connectedPhoneCount
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Bluetooth $connectedPhones/4 • Waiting for up to 3 guests...",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(2, 3, 4, 6).forEach { count ->
                            if (state.playerCount == count) {
                                Button(
                                    onClick = { onSelectPlayerCount(count) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("${count}P")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onSelectPlayerCount(count) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("${count}P")
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiDifficulty.entries.forEach { diff ->
                            if (state.aiDifficulty == diff) {
                                Button(
                                    onClick = { onSelectDifficulty(diff) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Bot: ${diff.displayName}")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onSelectDifficulty(diff) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Bot: ${diff.displayName}")
                                }
                            }
                        }
                    }
                }
            }

            LobbySeatsCard(slots = state.slots)

            Spacer(modifier = Modifier.weight(1f))
            Button(
                onClick = onStartHostedMatch,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Text("Start Match", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        } else {
            when (val conn = state.btState) {
                is BtConnectionState.Connecting -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("Connecting to ${conn.targetName}...")
                    }
                }
                is BtConnectionState.ConnectedAsGuest -> {
                    Text(
                        text = "Connected to Host: ${conn.hostName}",
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF1E8E3E)
                    )
                    LobbySeatsCard(slots = state.slots)
                    Spacer(modifier = Modifier.weight(1f))
                    val mySlot = state.slots.firstOrNull { it.peerId == state.localPeerId }
                    Button(
                        onClick = onToggleReady,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Text(
                            if (mySlot?.isReady == true) "Ready (Tap to Unready)" else "Tap When Ready",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                else -> {
                    if (state.statusBanner != null) {
                        Text(
                            text = state.statusBanner,
                            color = Color(0xFFB3261E),
                            fontSize = 13.sp
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Paired Devices (pair with Host in Settings first):", fontSize = 13.sp)
                        TextButton(onClick = onRefreshDevices) {
                            Text("Refresh")
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(state.pairedDevices) { device ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .clickable { onConnectToHost(device) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(device.name, fontWeight = FontWeight.Medium)
                                    Text(device.address, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("Connect", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LobbySeatsCard(slots: List<com.example.chinesecheckers.game.PlayerSlot>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Seats", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            slots.forEach { slot ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ColorDot(slot.color)
                        Text("${slot.color.displayName()}: ${slot.name}", fontSize = 14.sp)
                    }
                    Text(
                        text = when {
                            slot.seatType == SeatType.AI -> "AI Bot"
                            slot.isReady -> "Ready"
                            else -> "Waiting"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (slot.isReady) Color(0xFF1E8E3E) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayingView(
    state: CcUiState,
    onHoleTap: (com.example.chinesecheckers.game.HexCoord) -> Unit,
    onUndoMove: () -> Unit,
    onConfirmMove: () -> Unit,
    onNewGame: () -> Unit,
    onBackToMenu: () -> Unit,
    onDismissBanner: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Compact Top Bar
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val turnSlot = state.currentSlot
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (turnSlot != null) {
                        ColorDot(turnSlot.color)
                    }
                    Column {
                        val title = when {
                            state.isGameOver -> "Match Complete!"
                            state.isAiThinking -> "${turnSlot?.name ?: "AI"} thinking..."
                            turnSlot != null -> "${turnSlot.color.displayName()}'s Turn (${turnSlot.name})"
                            else -> "Chinese Checkers"
                        }
                        Text(
                            text = title,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val btLabel = when (state.mode) {
                            GameMode.BLUETOOTH_HOST, GameMode.BLUETOOTH_GUEST ->
                                "Bluetooth ${state.connectedPhoneCount}/4"
                            GameMode.VS_AI -> "vs AI (${state.aiDifficulty.displayName})"
                            GameMode.PASS_AND_PLAY -> "Local Pass & Play"
                        }
                        Text(
                            text = btLabel,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                TextButton(onClick = onBackToMenu) {
                    Text("Menu")
                }
            }
        }

        if (state.statusBanner != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(state.statusBanner, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismissBanner) { Text("OK") }
                }
            }
        }

        // Rankings strip if any player finished
        val finished = state.slots.filter { it.finishRank != null }.sortedBy { it.finishRank }
        if (finished.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                finished.forEach { slot ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        ColorDot(slot.color, sizeDp = 12)
                        Text("#${slot.finishRank} ${slot.color.displayName()}", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        // 121-hole Star Board
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            StarBoardCanvas(
                board = state.board,
                currentTurnColor = state.currentSlot?.color,
                selectedMarble = state.selectedMarble,
                validMoves = state.validMoves,
                lastMovedCoord = state.lastMovedCoord,
                activeAnimation = state.activeAnimation,
                onHoleTap = onHoleTap
            )
        }

        // Thumb-friendly Bottom Controls
        if (state.pendingMove != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onUndoMove,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Undo", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onConfirmMove,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Confirm Turn", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val canRestart = state.mode != GameMode.BLUETOOTH_GUEST
                Button(
                    onClick = onNewGame,
                    enabled = canRestart,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("New Game", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ColorDot(color: PlayerColor, sizeDp: Int = 18) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(color.toComposeColor())
            .border(1.dp, Color.Black.copy(alpha = 0.25f), CircleShape)
    )
}

private fun triggerHopVibration(context: Context) {
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    vibrator?.vibrate(VibrationEffect.createOneShot(14L, VibrationEffect.DEFAULT_AMPLITUDE))
}
