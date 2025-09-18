package com.example.p2pwebrtc

import org.json.JSONArray
import org.json.JSONObject

data class IceCandidatePayload(
    val sdpMid: String?,
    val sdpMLineIndex: Int,
    val candidate: String
)

data class SignalBundle(
    val type: String,
    val sdp: String,
    val iceCandidates: List<IceCandidatePayload>,
    val encryptionKey: String
) {
    fun toJson(): String {
        val root = JSONObject()
        root.put("type", type)
        root.put("sdp", sdp)
        root.put("encryptionKey", encryptionKey)
        val candidates = JSONArray()
        iceCandidates.forEach { candidate ->
            val jsonCandidate = JSONObject()
            jsonCandidate.put("sdpMid", candidate.sdpMid)
            jsonCandidate.put("sdpMLineIndex", candidate.sdpMLineIndex)
            jsonCandidate.put("candidate", candidate.candidate)
            candidates.put(jsonCandidate)
        }
        root.put("iceCandidates", candidates)
        return root.toString()
    }

    companion object {
        fun fromJson(raw: String): SignalBundle {
            val json = JSONObject(raw)
            val candidatesJson = json.optJSONArray("iceCandidates") ?: JSONArray()
            val candidates = buildList {
                for (index in 0 until candidatesJson.length()) {
                    val item = candidatesJson.getJSONObject(index)
                    add(
                        IceCandidatePayload(
                            sdpMid = item.optString("sdpMid", null),
                            sdpMLineIndex = item.getInt("sdpMLineIndex"),
                            candidate = item.getString("candidate")
                        )
                    )
                }
            }
            return SignalBundle(
                type = json.getString("type"),
                sdp = json.getString("sdp"),
                iceCandidates = candidates,
                encryptionKey = json.getString("encryptionKey")
            )
        }
    }
}

enum class CommandDirection {
    SENT,
    RECEIVED
}

data class CommandEvent(
    val id: Long,
    val direction: CommandDirection,
    val commandId: String,
    val label: String,
    val payload: String,
    val timestamp: Long
)

data class UiState(
    val connectionState: String = "Idle",
    val iceState: String = "New",
    val dataChannelState: String = "Closed",
    val localSignal: String = "",
    val canSendCommands: Boolean = false,
    val commandLog: List<CommandEvent> = emptyList()
)
