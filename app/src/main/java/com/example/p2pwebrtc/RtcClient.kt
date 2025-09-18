package com.example.p2pwebrtc

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.nio.ByteBuffer
import java.util.concurrent.Executors

class RtcClient(
    context: Context,
    private val listener: Listener
) {
    interface Listener {
        fun onLocalSessionCreated(description: SessionDescription)
        fun onIceCandidateGenerated(candidate: IceCandidate)
        fun onIceGatheringStateChange(state: PeerConnection.IceGatheringState)
        fun onConnectionStateChange(state: PeerConnection.PeerConnectionState)
        fun onDataChannelStateChange(state: DataChannel.State)
        fun onMessageReceived(data: String)
        fun onError(message: String)
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val eglBase: EglBase = EglBase.create()
    private val peerConnectionFactory: PeerConnectionFactory
    private var peerConnection: PeerConnection? = null
    private var dataChannel: DataChannel? = null

    init {
        initializePeerConnectionFactory(context)
        val options = PeerConnectionFactory.Options()
        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
        peerConnectionFactory = PeerConnectionFactory.builder()
            .setOptions(options)
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
    }

    fun createOffer() {
        executor.execute {
            val pc = ensurePeerConnection()
            if (dataChannel == null) {
                createDataChannel(pc)
            }
            val constraints = mediaConstraints()
            pc.createOffer(object : SimpleSdpObserver() {
                override fun onCreateSuccess(description: SessionDescription) {
                    setLocalDescription(description)
                }
            }, constraints)
        }
    }

    fun createAnswer() {
        executor.execute {
            val pc = ensurePeerConnection()
            val constraints = mediaConstraints()
            pc.createAnswer(object : SimpleSdpObserver() {
                override fun onCreateSuccess(description: SessionDescription) {
                    setLocalDescription(description)
                }
            }, constraints)
        }
    }

    fun setRemoteDescription(description: SessionDescription, onSet: (() -> Unit)? = null) {
        executor.execute {
            val pc = ensurePeerConnection()
            pc.setRemoteDescription(object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    onSet?.let { mainHandler.post(it) }
                }

                override fun onSetFailure(error: String) {
                    reportError("Failed to set remote description: $error")
                }
            }, description)
        }
    }

    fun addRemoteIceCandidate(candidate: IceCandidate) {
        executor.execute {
            peerConnection?.addIceCandidate(candidate)
        }
    }

    fun sendMessage(payload: String) {
        executor.execute {
            val channel = dataChannel
            if (channel == null || channel.state() != DataChannel.State.OPEN) {
                reportError("Data channel is not open")
                return@execute
            }
            val buffer = ByteBuffer.wrap(payload.toByteArray(Charsets.UTF_8))
            channel.send(DataChannel.Buffer(buffer, false))
        }
    }

    fun close() {
        executor.execute {
            dataChannel?.unregisterObserver()
            dataChannel?.close()
            dataChannel = null
            peerConnection?.close()
            peerConnection?.dispose()
            peerConnection = null
            peerConnectionFactory.dispose()
            eglBase.release()
            executor.shutdown()
        }
    }

    private fun ensurePeerConnection(): PeerConnection {
        val existing = peerConnection
        if (existing != null) return existing
        val config = PeerConnection.RTCConfiguration(
            listOf(
                PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
            )
        ).apply {
            enableDtlsSrtp = true
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        val created = peerConnectionFactory.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState) {}

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState) {}

            override fun onIceConnectionReceivingChange(p0: Boolean) {}

            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState) {
                listener.onIceGatheringStateChange(newState)
            }

            override fun onIceCandidate(candidate: IceCandidate) {
                listener.onIceCandidateGenerated(candidate)
            }

            override fun onIceCandidatesRemoved(candidates: Array<IceCandidate>) {}

            override fun onAddStream(stream: org.webrtc.MediaStream?) {}

            override fun onRemoveStream(stream: org.webrtc.MediaStream?) {}

            override fun onDataChannel(channel: DataChannel) {
                dataChannel = channel
                registerDataChannelObserver(channel)
            }

            override fun onRenegotiationNeeded() {}

            override fun onAddTrack(receiver: org.webrtc.RtpReceiver?, streams: Array<out org.webrtc.MediaStream>?) {}

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
                listener.onConnectionStateChange(newState)
            }
        }) ?: throw IllegalStateException("Unable to create PeerConnection")
        peerConnection = created
        return created
    }

    private fun createDataChannel(peerConnection: PeerConnection) {
        val init = DataChannel.Init().apply {
            ordered = true
            maxRetransmits = -1
        }
        val channel = peerConnection.createDataChannel("chat", init)
        dataChannel = channel
        registerDataChannelObserver(channel)
    }

    private fun registerDataChannelObserver(channel: DataChannel) {
        channel.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) {}

            override fun onStateChange() {
                listener.onDataChannelStateChange(channel.state())
            }

            override fun onMessage(buffer: DataChannel.Buffer) {
                val data = ByteArray(buffer.data.remaining())
                buffer.data.get(data)
                val message = data.toString(Charsets.UTF_8)
                listener.onMessageReceived(message)
            }
        })
    }

    private fun setLocalDescription(description: SessionDescription) {
        peerConnection?.setLocalDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                listener.onLocalSessionCreated(description)
            }

            override fun onSetFailure(error: String) {
                reportError("Failed to set local description: $error")
            }
        }, description)
    }

    private fun mediaConstraints(): MediaConstraints = MediaConstraints().apply {
        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
    }

    private fun reportError(message: String) {
        Log.e(TAG, message)
        mainHandler.post {
            listener.onError(message)
        }
    }

    private fun initializePeerConnectionFactory(context: Context) {
        synchronized(initializationLock) {
            if (!isInitialized) {
                val options = PeerConnectionFactory.InitializationOptions.builder(context)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
                PeerConnectionFactory.initialize(options)
                isInitialized = true
            }
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sessionDescription: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String) {
            Log.e(TAG, "SDP create failure: $error")
        }
        override fun onSetFailure(error: String) {
            Log.e(TAG, "SDP set failure: $error")
        }
    }

    companion object {
        private const val TAG = "RtcClient"
        private val initializationLock = Any()
        @Volatile private var isInitialized = false
    }
}
