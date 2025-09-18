package com.example.p2pwebrtc

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.SessionDescription
import java.util.concurrent.ConcurrentHashMap

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val encryptionManager = EncryptionManager()
    private val localIceSet = ConcurrentHashMap.newKeySet<String>()
    private val localIce = mutableListOf<IceCandidatePayload>()

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()

    private var localDescription: SessionDescription? = null
    private var remoteKeyAvailable = false
    private var dataChannelState: DataChannel.State = DataChannel.State.CLOSED

    private val rtcClient = RtcClient(application.applicationContext, object : RtcClient.Listener {
        override fun onLocalSessionCreated(description: SessionDescription) {
            localDescription = description
            updateLocalSignal()
        }

        override fun onIceCandidateGenerated(candidate: IceCandidate) {
            if (localIceSet.add(candidate.sdp)) {
                localIce += IceCandidatePayload(candidate.sdpMid, candidate.sdpMLineIndex, candidate.sdp)
                updateLocalSignal()
            }
        }

        override fun onIceGatheringStateChange(state: org.webrtc.PeerConnection.IceGatheringState) {
            _uiState.update { it.copy(iceState = state.name) }
        }

        override fun onConnectionStateChange(state: org.webrtc.PeerConnection.PeerConnectionState) {
            _uiState.update { it.copy(connectionState = state.name) }
        }

        override fun onDataChannelStateChange(state: DataChannel.State) {
            dataChannelState = state
            updateChannelState()
        }

        override fun onMessageReceived(data: String) {
            viewModelScope.launch {
                try {
                    val decrypted = encryptionManager.decrypt(data)
                    val payload = CommandPayload.fromJson(decrypted)
                    appendEvent(CommandDirection.RECEIVED, payload.commandId, payload.payload)
                    handleIncomingCommand(payload)
                } catch (error: Exception) {
                    _events.tryEmit("Failed to process incoming command: ${error.message}")
                }
            }
        }

        override fun onError(message: String) {
            _events.tryEmit(message)
        }
    })

    init {
        encryptionManager.ensureLocalKey()
    }

    fun createOffer() {
        beginNewSession(regenerateKey = true)
        rtcClient.createOffer()
    }

    fun sendCommand(command: RemoteCommand) {
        viewModelScope.launch {
            try {
                val payload = CommandPayload(command.id, command.payload)
                val encrypted = encryptionManager.encrypt(payload.toJson())
                rtcClient.sendMessage(encrypted)
                appendEvent(CommandDirection.SENT, command.id, command.payload)
            } catch (error: Exception) {
                _events.tryEmit(error.message ?: "Unable to send command")
            }
        }
    }

    fun applyRemoteSignal(raw: String) {
        viewModelScope.launch {
            try {
                val bundle = SignalBundle.fromJson(raw)
                val type = SessionDescription.Type.fromCanonicalForm(bundle.type)
                if (type == SessionDescription.Type.OFFER) {
                    beginNewSession(regenerateKey = true)
                }

                encryptionManager.resetRemoteKey(bundle.encryptionKey)
                remoteKeyAvailable = true
                updateChannelState()

                val description = SessionDescription(type, bundle.sdp)
                rtcClient.setRemoteDescription(description) {
                    if (type == SessionDescription.Type.OFFER) {
                        rtcClient.createAnswer()
                    }
                }
                bundle.iceCandidates.forEach { payload ->
                    rtcClient.addRemoteIceCandidate(
                        IceCandidate(payload.sdpMid, payload.sdpMLineIndex, payload.candidate)
                    )
                }
                _events.tryEmit("Remote description applied")
            } catch (error: Exception) {
                _events.tryEmit("Failed to apply remote data: ${error.message}")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        rtcClient.close()
        encryptionManager.clearSharedSecret()
    }

    private fun appendEvent(direction: CommandDirection, commandId: String, payload: String) {
        val label = RemoteCommands.labelFor(commandId)
        val timestamp = System.currentTimeMillis()
        val event = CommandEvent(
            id = timestamp,
            direction = direction,
            commandId = commandId,
            label = label,
            payload = payload,
            timestamp = timestamp
        )
        _uiState.update { current ->
            current.copy(commandLog = current.commandLog + event)
        }
    }

    private fun beginNewSession(regenerateKey: Boolean) {
        localIceSet.clear()
        localIce.clear()
        localDescription = null
        remoteKeyAvailable = false
        if (regenerateKey) {
            encryptionManager.regenerateLocalKey()
        }
        updateChannelState()
        _uiState.update { it.copy(localSignal = "", commandLog = emptyList()) }
    }

    private fun updateChannelState() {
        val canSend = dataChannelState == DataChannel.State.OPEN && remoteKeyAvailable
        _uiState.update {
            it.copy(
                dataChannelState = dataChannelState.name,
                canSendCommands = canSend
            )
        }
    }

    private fun updateLocalSignal() {
        val description = localDescription ?: return
        val bundle = SignalBundle(
            type = description.type.canonicalForm(),
            sdp = description.description,
            iceCandidates = localIce.toList(),
            encryptionKey = encryptionManager.ensureLocalKey()
        )
        _uiState.update { it.copy(localSignal = bundle.toJson()) }
    }

    private fun handleIncomingCommand(payload: CommandPayload) {
        // Hook for device-specific execution. Replace with actual control integration.
        _events.tryEmit("Execute command: ${payload.commandId} (${payload.payload})")
    }
}
