package com.example.chinesecheckers.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.chinesecheckers.bluetooth.BluetoothPermissionHelper
import com.example.chinesecheckers.bluetooth.BluetoothStarManager
import com.example.chinesecheckers.bluetooth.BtConnectionState
import com.example.chinesecheckers.bluetooth.CcMessage
import com.example.chinesecheckers.bluetooth.LobbySlotDto
import com.example.chinesecheckers.bluetooth.PairedDevice
import com.example.chinesecheckers.bluetooth.PeerEvent
import com.example.chinesecheckers.game.AiDifficulty
import com.example.chinesecheckers.game.AiEngine
import com.example.chinesecheckers.game.GameMode
import com.example.chinesecheckers.game.HexCoord
import com.example.chinesecheckers.game.MoveEngine
import com.example.chinesecheckers.game.PlayerColor
import com.example.chinesecheckers.game.PlayerSlot
import com.example.chinesecheckers.game.SeatType
import com.example.chinesecheckers.game.StarBoard
import com.example.chinesecheckers.game.ValidMove
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ScreenStage {
    HOME,
    LOBBY,
    PLAYING
}

data class ActiveAnimation(
    val color: PlayerColor,
    val path: List<HexCoord>,
    val stepIndex: Int,
    val progress: Float
)

data class DisconnectedPrompt(
    val color: PlayerColor,
    val playerName: String
)

data class CcUiState(
    val stage: ScreenStage = ScreenStage.HOME,
    val mode: GameMode = GameMode.VS_AI,
    val playerCount: Int = 2,
    val aiDifficulty: AiDifficulty = AiDifficulty.MEDIUM,
    val slots: List<PlayerSlot> = emptyList(),
    val board: Map<HexCoord, PlayerColor> = emptyMap(),
    val currentTurnIndex: Int = 0,
    val selectedMarble: HexCoord? = null,
    val validMoves: List<ValidMove> = emptyList(),
    val pendingMove: ValidMove? = null,
    val lastMovedCoord: HexCoord? = null,
    val activeAnimation: ActiveAnimation? = null,
    val isAiThinking: Boolean = false,
    val isGameOver: Boolean = false,
    val btState: BtConnectionState = BtConnectionState.Idle,
    val localPeerId: String? = null,
    val pairedDevices: List<PairedDevice> = emptyList(),
    val hasBluetoothPermission: Boolean = false,
    val statusBanner: String? = null,
    val disconnectedPrompt: DisconnectedPrompt? = null,
    val hopPulseCounter: Int = 0
) {
    val currentSlot: PlayerSlot?
        get() = slots.getOrNull(currentTurnIndex)

    val connectedPhoneCount: Int
        get() = when (val s = btState) {
            is BtConnectionState.Hosting -> s.connectedPhones
            is BtConnectionState.ConnectedAsGuest -> slots.count { it.seatType == SeatType.HUMAN }
            else -> 1
        }
}

class ChineseCheckersViewModel(application: Application) : AndroidViewModel(application) {

    private val btManager = BluetoothStarManager(application.applicationContext)
    private var aiJob: Job? = null
    private var animJob: Job? = null

    private val _uiState = MutableStateFlow(
        CcUiState(
            hasBluetoothPermission = BluetoothPermissionHelper.hasAllPermissions(application)
        )
    )
    val uiState: StateFlow<CcUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            btManager.connectionState.collect { conn ->
                _uiState.update { it.copy(btState = conn) }
                if (conn is BtConnectionState.Disconnected || conn is BtConnectionState.Error) {
                    val msg = when (conn) {
                        is BtConnectionState.Disconnected -> conn.reason
                        is BtConnectionState.Error -> conn.message
                        else -> null
                    }
                    _uiState.update { it.copy(statusBanner = msg) }
                }
            }
        }

        viewModelScope.launch {
            btManager.peerEvents.collect { event ->
                when (event) {
                    is PeerEvent.Connected -> {
                        if (_uiState.value.mode == GameMode.BLUETOOTH_HOST) {
                            assignGuestToSlot(event.peerId, event.peerName)
                        }
                    }
                    is PeerEvent.Disconnected -> {
                        if (_uiState.value.mode == GameMode.BLUETOOTH_HOST) {
                            handleGuestDisconnectedOnHost(event.peerId, event.peerName)
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            btManager.incomingPackets.collect { packet ->
                handleIncomingMessage(packet.senderPeerId, packet.message)
            }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasBluetoothPermission = granted) }
        if (granted) {
            refreshPairedDevices()
        }
    }

    fun refreshPairedDevices() {
        val ctx = getApplication<Application>()
        val granted = BluetoothPermissionHelper.hasAllPermissions(ctx)
        val devices = if (granted) btManager.getPairedDevices() else emptyList()
        _uiState.update {
            it.copy(
                hasBluetoothPermission = granted,
                pairedDevices = devices
            )
        }
    }

    fun startLocalPassAndPlay(playerCount: Int) {
        cancelBackgroundJobs()
        btManager.disconnectAll()
        val colors = StarBoard.activeColorsForCount(playerCount)
        val slots = colors.mapIndexed { idx, color ->
            PlayerSlot(
                color = color,
                seatType = SeatType.HUMAN,
                name = "Player ${idx + 1}"
            )
        }
        beginMatch(
            mode = GameMode.PASS_AND_PLAY,
            playerCount = playerCount,
            slots = slots,
            localPeerId = null
        )
    }

    fun startVsAi(playerCount: Int, difficulty: AiDifficulty) {
        cancelBackgroundJobs()
        btManager.disconnectAll()
        val colors = StarBoard.activeColorsForCount(playerCount)
        val slots = colors.mapIndexed { idx, color ->
            if (idx == 0) {
                PlayerSlot(color = color, seatType = SeatType.HUMAN, name = "You")
            } else {
                PlayerSlot(color = color, seatType = SeatType.AI, name = "AI ${color.displayName()}")
            }
        }
        _uiState.update { it.copy(aiDifficulty = difficulty) }
        beginMatch(
            mode = GameMode.VS_AI,
            playerCount = playerCount,
            slots = slots,
            localPeerId = null
        )
    }

    fun openHostLobby() {
        cancelBackgroundJobs()
        refreshPairedDevices()
        val localName = btManager.getLocalDeviceName()
        val colors = StarBoard.activeColorsForCount(4)
        val initialSlots = colors.mapIndexed { idx, color ->
            if (idx == 0) {
                PlayerSlot(
                    color = color,
                    seatType = SeatType.HUMAN,
                    name = "$localName (Host)",
                    peerId = BluetoothStarManager.HOST_PEER_ID,
                    isReady = true
                )
            } else {
                PlayerSlot(
                    color = color,
                    seatType = SeatType.AI,
                    name = "AI ${color.displayName()}",
                    peerId = null,
                    isReady = true
                )
            }
        }
        _uiState.update {
            it.copy(
                stage = ScreenStage.LOBBY,
                mode = GameMode.BLUETOOTH_HOST,
                playerCount = 4,
                slots = initialSlots,
                localPeerId = BluetoothStarManager.HOST_PEER_ID,
                statusBanner = null
            )
        }
        btManager.startHosting()
    }

    fun openJoinLobby() {
        cancelBackgroundJobs()
        refreshPairedDevices()
        _uiState.update {
            it.copy(
                stage = ScreenStage.LOBBY,
                mode = GameMode.BLUETOOTH_GUEST,
                slots = emptyList(),
                localPeerId = null,
                statusBanner = null
            )
        }
    }

    fun connectToHost(device: PairedDevice) {
        btManager.connectToHost(device)
    }

    fun setLobbyPlayerCount(count: Int) {
        if (_uiState.value.mode != GameMode.BLUETOOTH_HOST) return
        val oldSlots = _uiState.value.slots
        val existingHumans = oldSlots.filter { it.seatType == SeatType.HUMAN }
        val colors = StarBoard.activeColorsForCount(count)
        val newSlots = colors.mapIndexed { idx, color ->
            val human = existingHumans.getOrNull(idx)
            if (human != null) {
                human.copy(color = color)
            } else {
                PlayerSlot(
                    color = color,
                    seatType = SeatType.AI,
                    name = "AI ${color.displayName()}",
                    peerId = null,
                    isReady = true
                )
            }
        }
        _uiState.update { it.copy(playerCount = count, slots = newSlots) }
        broadcastLobbyState()
    }

    fun setAiDifficulty(difficulty: AiDifficulty) {
        _uiState.update { it.copy(aiDifficulty = difficulty) }
    }

    fun toggleGuestReady() {
        val state = _uiState.value
        if (state.mode != GameMode.BLUETOOTH_GUEST) return
        val mySlot = state.slots.firstOrNull { it.peerId == state.localPeerId } ?: return
        btManager.sendToHost(CcMessage.ReadyToggle(!mySlot.isReady))
    }

    fun startHostedMatch() {
        val state = _uiState.value
        if (state.mode != GameMode.BLUETOOTH_HOST) return
        val dtos = state.slots.map { it.toDto() }
        btManager.broadcastFromHost(CcMessage.StartGame(state.playerCount, dtos))
        beginMatch(
            mode = GameMode.BLUETOOTH_HOST,
            playerCount = state.playerCount,
            slots = state.slots,
            localPeerId = BluetoothStarManager.HOST_PEER_ID
        )
    }

    fun returnToHome() {
        cancelBackgroundJobs()
        btManager.disconnectAll()
        _uiState.update {
            it.copy(
                stage = ScreenStage.HOME,
                board = emptyMap(),
                slots = emptyList(),
                selectedMarble = null,
                validMoves = emptyList(),
                pendingMove = null,
                activeAnimation = null,
                isAiThinking = false,
                isGameOver = false,
                statusBanner = null,
                disconnectedPrompt = null
            )
        }
    }

    fun onHoleTapped(coord: HexCoord) {
        val state = _uiState.value
        if (state.stage != ScreenStage.PLAYING || state.isGameOver) return
        if (state.activeAnimation != null || state.isAiThinking) return
        if (state.pendingMove != null) return

        val currentSlot = state.currentSlot ?: return
        if (!canLocalControlSlot(state, currentSlot)) return

        val tappedColor = state.board[coord]
        if (tappedColor == currentSlot.color) {
            val moves = MoveEngine.getValidMoves(state.board, coord)
            _uiState.update {
                it.copy(
                    selectedMarble = coord,
                    validMoves = moves
                )
            }
            return
        }

        val matchingMove = state.validMoves.firstOrNull { it.to == coord } ?: return
        executeAnimatedMove(currentSlot.color, matchingMove, isPendingHumanMove = true)
    }

    fun undoPendingMove() {
        val state = _uiState.value
        val pending = state.pendingMove ?: return
        if (state.activeAnimation != null) return

        val restoredBoard = state.board.toMutableMap()
        val color = restoredBoard.remove(pending.to) ?: return
        restoredBoard[pending.from] = color

        val moves = MoveEngine.getValidMoves(restoredBoard, pending.from)
        _uiState.update {
            it.copy(
                board = restoredBoard,
                pendingMove = null,
                selectedMarble = pending.from,
                validMoves = moves
            )
        }
    }

    fun confirmPendingMove() {
        val state = _uiState.value
        val pending = state.pendingMove ?: return
        val currentSlot = state.currentSlot ?: return

        _uiState.update {
            it.copy(
                pendingMove = null,
                selectedMarble = null,
                validMoves = emptyList(),
                lastMovedCoord = pending.to
            )
        }

        when (state.mode) {
            GameMode.BLUETOOTH_HOST -> {
                btManager.broadcastFromHost(
                    CcMessage.MoveCommand(currentSlot.color.name, pending.path)
                )
            }
            GameMode.BLUETOOTH_GUEST -> {
                btManager.sendToHost(
                    CcMessage.MoveCommand(currentSlot.color.name, pending.path)
                )
            }
            else -> Unit
        }

        finalizeTurn(currentSlot.color)
    }

    fun restartMatch() {
        val state = _uiState.value
        if (state.stage != ScreenStage.PLAYING) return
        if (state.mode == GameMode.BLUETOOTH_GUEST) return

        cancelBackgroundJobs()
        val resetSlots = state.slots.map { it.copy(finishRank = null) }
        if (state.mode == GameMode.BLUETOOTH_HOST) {
            btManager.broadcastFromHost(CcMessage.RestartGame)
        }
        beginMatch(
            mode = state.mode,
            playerCount = state.playerCount,
            slots = resetSlots,
            localPeerId = state.localPeerId
        )
    }

    fun letAiTakeOverDisconnected() {
        val prompt = _uiState.value.disconnectedPrompt ?: return
        val updatedSlots = _uiState.value.slots.map { slot ->
            if (slot.color == prompt.color) {
                slot.copy(
                    seatType = SeatType.AI,
                    name = "AI ${slot.color.displayName()}",
                    peerId = null
                )
            } else {
                slot
            }
        }
        val reason = "${prompt.playerName} disconnected. AI took over ${prompt.color.displayName()}."
        _uiState.update {
            it.copy(
                slots = updatedSlots,
                disconnectedPrompt = null,
                statusBanner = reason
            )
        }
        btManager.broadcastFromHost(CcMessage.AiTakeover(prompt.color.name, reason))
        maybeTriggerAiTurn()
    }

    fun dismissDisconnectedPrompt() {
        _uiState.update { it.copy(disconnectedPrompt = null) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    private fun beginMatch(
        mode: GameMode,
        playerCount: Int,
        slots: List<PlayerSlot>,
        localPeerId: String?
    ) {
        val activeColors = slots.map { it.color }
        val initialBoard = StarBoard.createInitialBoard(activeColors)
        _uiState.update {
            it.copy(
                stage = ScreenStage.PLAYING,
                mode = mode,
                playerCount = playerCount,
                slots = slots.map { s -> s.copy(finishRank = null) },
                board = initialBoard,
                currentTurnIndex = 0,
                selectedMarble = null,
                validMoves = emptyList(),
                pendingMove = null,
                lastMovedCoord = null,
                activeAnimation = null,
                isAiThinking = false,
                isGameOver = false,
                localPeerId = localPeerId,
                statusBanner = null,
                disconnectedPrompt = null
            )
        }
        maybeTriggerAiTurn()
    }

    private fun canLocalControlSlot(state: CcUiState, slot: PlayerSlot): Boolean {
        if (slot.seatType != SeatType.HUMAN || slot.finishRank != null) return false
        return when (state.mode) {
            GameMode.PASS_AND_PLAY, GameMode.VS_AI -> true
            GameMode.BLUETOOTH_HOST -> slot.peerId == BluetoothStarManager.HOST_PEER_ID
            GameMode.BLUETOOTH_GUEST -> slot.peerId == state.localPeerId
        }
    }

    private fun executeAnimatedMove(
        color: PlayerColor,
        move: ValidMove,
        isPendingHumanMove: Boolean
    ) {
        animJob?.cancel()
        animJob = viewModelScope.launch {
            // Remove marble from start while animating hop-by-hop
            val boardWithoutStart = _uiState.value.board.toMutableMap()
            boardWithoutStart.remove(move.from)

            _uiState.update {
                it.copy(
                    board = boardWithoutStart,
                    selectedMarble = null,
                    validMoves = emptyList()
                )
            }

            val totalHops = (move.path.size - 1).coerceAtLeast(1)
            val stepDurationMs = if (totalHops > 1) 160L else 140L
            val framesPerHop = 8

            for (hop in 0 until totalHops) {
                for (f in 1..framesPerHop) {
                    val t = f.toFloat() / framesPerHop.toFloat()
                    _uiState.update {
                        it.copy(
                            activeAnimation = ActiveAnimation(
                                color = color,
                                path = move.path,
                                stepIndex = hop,
                                progress = t
                            )
                        )
                    }
                    delay(stepDurationMs / framesPerHop)
                }
                _uiState.update { it.copy(hopPulseCounter = it.hopPulseCounter + 1) }
            }

            val finalBoard = _uiState.value.board.toMutableMap()
            finalBoard[move.to] = color

            if (isPendingHumanMove) {
                _uiState.update {
                    it.copy(
                        board = finalBoard,
                        activeAnimation = null,
                        pendingMove = move
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        board = finalBoard,
                        activeAnimation = null,
                        lastMovedCoord = move.to
                    )
                }
                finalizeTurn(color)
            }
        }
    }

    private fun finalizeTurn(movedColor: PlayerColor) {
        val state = _uiState.value
        val board = state.board
        var updatedSlots = state.slots
        var banner: String? = state.statusBanner

        if (StarBoard.hasPlayerWon(board, movedColor)) {
            val nextRank = updatedSlots.count { it.finishRank != null } + 1
            updatedSlots = updatedSlots.map { slot ->
                if (slot.color == movedColor && slot.finishRank == null) {
                    slot.copy(finishRank = nextRank)
                } else {
                    slot
                }
            }
            banner = "${movedColor.displayName()} finished #$nextRank!"
        }

        val unfinishedCount = updatedSlots.count { it.finishRank == null }
        if (unfinishedCount <= 1) {
            // Assign final rank to the remaining player if 1 left
            val finalRank = updatedSlots.count { it.finishRank != null } + 1
            updatedSlots = updatedSlots.map { slot ->
                if (slot.finishRank == null) slot.copy(finishRank = finalRank) else slot
            }
            _uiState.update {
                it.copy(
                    slots = updatedSlots,
                    isGameOver = true,
                    statusBanner = banner
                )
            }
            return
        }

        val nextIdx = findNextActiveTurnIndex(updatedSlots, state.currentTurnIndex)
        _uiState.update {
            it.copy(
                slots = updatedSlots,
                currentTurnIndex = nextIdx,
                statusBanner = banner
            )
        }
        maybeTriggerAiTurn()
    }

    private fun findNextActiveTurnIndex(slots: List<PlayerSlot>, currentIdx: Int): Int {
        if (slots.isEmpty()) return 0
        for (offset in 1..slots.size) {
            val candidate = (currentIdx + offset) % slots.size
            if (slots[candidate].finishRank == null) {
                return candidate
            }
        }
        return 0
    }

    private fun maybeTriggerAiTurn() {
        val state = _uiState.value
        if (state.stage != ScreenStage.PLAYING || state.isGameOver) return
        if (state.mode == GameMode.BLUETOOTH_GUEST) return // Host drives AI turns

        val slot = state.currentSlot ?: return
        if (slot.seatType != SeatType.AI || slot.finishRank != null) return

        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update { it.copy(isAiThinking = true) }
            delay(280L)
            val chosenMove = withContext(Dispatchers.Default) {
                AiEngine.chooseMove(_uiState.value.board, slot.color, _uiState.value.aiDifficulty)
            }
            _uiState.update { it.copy(isAiThinking = false) }
            if (chosenMove != null && _uiState.value.stage == ScreenStage.PLAYING && !_uiState.value.isGameOver) {
                if (_uiState.value.mode == GameMode.BLUETOOTH_HOST) {
                    btManager.broadcastFromHost(
                        CcMessage.MoveCommand(slot.color.name, chosenMove.path)
                    )
                }
                executeAnimatedMove(slot.color, chosenMove, isPendingHumanMove = false)
            }
        }
    }

    private fun assignGuestToSlot(peerId: String, peerName: String) {
        val slots = _uiState.value.slots.toMutableList()
        val aiIndex = slots.indexOfFirst { it.seatType == SeatType.AI }
        if (aiIndex != -1) {
            slots[aiIndex] = slots[aiIndex].copy(
                seatType = SeatType.HUMAN,
                name = peerName,
                peerId = peerId,
                isReady = false
            )
            _uiState.update { it.copy(slots = slots) }
            broadcastLobbyState()
        }
    }

    private fun handleGuestDisconnectedOnHost(peerId: String, peerName: String) {
        val state = _uiState.value
        if (state.stage == ScreenStage.LOBBY) {
            val updated = state.slots.map { slot ->
                if (slot.peerId == peerId) {
                    slot.copy(
                        seatType = SeatType.AI,
                        name = "AI ${slot.color.displayName()}",
                        peerId = null,
                        isReady = true
                    )
                } else {
                    slot
                }
            }
            _uiState.update {
                it.copy(
                    slots = updated,
                    statusBanner = "$peerName left the lobby."
                )
            }
            broadcastLobbyState()
        } else if (state.stage == ScreenStage.PLAYING) {
            val slot = state.slots.firstOrNull { it.peerId == peerId }
            if (slot != null && slot.finishRank == null) {
                _uiState.update {
                    it.copy(disconnectedPrompt = DisconnectedPrompt(slot.color, peerName))
                }
            }
        }
    }

    private fun handleIncomingMessage(senderPeerId: String, message: CcMessage) {
        val state = _uiState.value
        when (message) {
            is CcMessage.Hello -> {
                if (state.mode == GameMode.BLUETOOTH_HOST) {
                    val updated = state.slots.map { slot ->
                        if (slot.peerId == senderPeerId) {
                            slot.copy(name = message.playerName)
                        } else {
                            slot
                        }
                    }
                    _uiState.update { it.copy(slots = updated) }
                    broadcastLobbyState()
                }
            }
            is CcMessage.ReadyToggle -> {
                if (state.mode == GameMode.BLUETOOTH_HOST) {
                    val updated = state.slots.map { slot ->
                        if (slot.peerId == senderPeerId) slot.copy(isReady = message.ready) else slot
                    }
                    _uiState.update { it.copy(slots = updated) }
                    broadcastLobbyState()
                }
            }
            is CcMessage.LobbyState -> {
                if (state.mode == GameMode.BLUETOOTH_GUEST) {
                    val localName = btManager.getLocalDeviceName()
                    val slots = message.slots.map { it.toSlot() }
                    val myPeerId = slots.firstOrNull {
                        it.seatType == SeatType.HUMAN && it.name == localName && it.peerId != BluetoothStarManager.HOST_PEER_ID
                    }?.peerId ?: slots.lastOrNull { it.seatType == SeatType.HUMAN }?.peerId
                    _uiState.update {
                        it.copy(
                            playerCount = message.playerCount,
                            slots = slots,
                            localPeerId = myPeerId ?: it.localPeerId
                        )
                    }
                }
            }
            is CcMessage.StartGame -> {
                if (state.mode == GameMode.BLUETOOTH_GUEST) {
                    val slots = message.slots.map { it.toSlot() }
                    beginMatch(
                        mode = GameMode.BLUETOOTH_GUEST,
                        playerCount = message.playerCount,
                        slots = slots,
                        localPeerId = state.localPeerId
                    )
                }
            }
            is CcMessage.MoveCommand -> {
                val color = PlayerColor.entries.firstOrNull { it.name == message.colorName } ?: return
                val path = message.path
                if (path.size < 2) return
                val move = ValidMove(
                    from = path.first(),
                    to = path.last(),
                    path = path,
                    isJump = StarBoard.hexDistance(path.first(), path[1]) > 1
                )

                if (state.mode == GameMode.BLUETOOTH_HOST) {
                    // Relay guest's move to all other guests and execute locally
                    btManager.broadcastFromHost(message)
                }

                // Avoid double-applying our own move
                val currentSlot = state.currentSlot
                if (currentSlot != null && currentSlot.color == color) {
                    executeAnimatedMove(color, move, isPendingHumanMove = false)
                }
            }
            CcMessage.RestartGame -> {
                if (state.mode == GameMode.BLUETOOTH_GUEST) {
                    beginMatch(
                        mode = GameMode.BLUETOOTH_GUEST,
                        playerCount = state.playerCount,
                        slots = state.slots.map { it.copy(finishRank = null) },
                        localPeerId = state.localPeerId
                    )
                }
            }
            is CcMessage.AiTakeover -> {
                if (state.mode == GameMode.BLUETOOTH_GUEST) {
                    val color = PlayerColor.entries.firstOrNull { it.name == message.colorName } ?: return
                    val updated = state.slots.map { slot ->
                        if (slot.color == color) {
                            slot.copy(seatType = SeatType.AI, name = "AI ${color.displayName()}", peerId = null)
                        } else {
                            slot
                        }
                    }
                    _uiState.update { it.copy(slots = updated, statusBanner = message.reason) }
                }
            }
        }
    }

    private fun broadcastLobbyState() {
        val state = _uiState.value
        btManager.broadcastFromHost(
            CcMessage.LobbyState(
                playerCount = state.playerCount,
                slots = state.slots.map { it.toDto() }
            )
        )
    }

    private fun cancelBackgroundJobs() {
        aiJob?.cancel()
        aiJob = null
        animJob?.cancel()
        animJob = null
    }

    override fun onCleared() {
        super.onCleared()
        cancelBackgroundJobs()
        btManager.disconnectAll()
    }

    private fun PlayerSlot.toDto(): LobbySlotDto = LobbySlotDto(
        colorName = color.name,
        seatType = seatType.name,
        playerName = name,
        peerId = peerId,
        isReady = isReady
    )

    private fun LobbySlotDto.toSlot(): PlayerSlot = PlayerSlot(
        color = PlayerColor.entries.firstOrNull { it.name == colorName } ?: PlayerColor.RED,
        seatType = if (seatType == "HUMAN") SeatType.HUMAN else SeatType.AI,
        name = playerName,
        peerId = peerId,
        isReady = isReady
    )
}
