package com.example.p2pwebrtc

import org.json.JSONObject

data class RemoteCommand(
    val id: String,
    val label: String,
    val payload: String,
    val description: String
)

object RemoteCommands {
    val presets: List<RemoteCommand> = listOf(
        RemoteCommand(
            id = "tv_power_toggle",
            label = "TV Power",
            payload = "toggle",
            description = "Toggle the television power state"
        ),
        RemoteCommand(
            id = "tv_volume_up",
            label = "Volume +",
            payload = "step_up",
            description = "Increase the television volume"
        ),
        RemoteCommand(
            id = "tv_volume_down",
            label = "Volume -",
            payload = "step_down",
            description = "Decrease the television volume"
        ),
        RemoteCommand(
            id = "tv_input_next",
            label = "Input",
            payload = "cycle",
            description = "Switch to the next television input source"
        )
    )

    fun labelFor(id: String): String = presets.firstOrNull { it.id == id }?.label ?: id
}

data class CommandPayload(
    val commandId: String,
    val payload: String
) {
    fun toJson(): String {
        val root = JSONObject()
        root.put("commandId", commandId)
        root.put("payload", payload)
        return root.toString()
    }

    companion object {
        fun fromJson(raw: String): CommandPayload {
            val json = JSONObject(raw)
            return CommandPayload(
                commandId = json.getString("commandId"),
                payload = json.optString("payload", "")
            )
        }
    }
}
