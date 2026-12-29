package com.example.chinesecheckers.bluetooth

import com.example.chinesecheckers.game.HexCoord
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class LobbySlotDto(
    val colorName: String,
    val seatType: String,
    val playerName: String,
    val peerId: String?,
    val isReady: Boolean
)

sealed interface CcMessage {
    data class Hello(val playerName: String) : CcMessage
    data class ReadyToggle(val ready: Boolean) : CcMessage
    data class LobbyState(
        val playerCount: Int,
        val slots: List<LobbySlotDto>
    ) : CcMessage
    data class StartGame(
        val playerCount: Int,
        val slots: List<LobbySlotDto>
    ) : CcMessage
    data class MoveCommand(
        val colorName: String,
        val path: List<HexCoord>
    ) : CcMessage
    data object RestartGame : CcMessage
    data class AiTakeover(val colorName: String, val reason: String) : CcMessage
}

object BluetoothProtocol {

    fun encode(message: CcMessage): String {
        val json = JSONObject()
        when (message) {
            is CcMessage.Hello -> {
                json.put("type", "hello")
                json.put("playerName", message.playerName)
            }
            is CcMessage.ReadyToggle -> {
                json.put("type", "ready_toggle")
                json.put("ready", message.ready)
            }
            is CcMessage.LobbyState -> {
                json.put("type", "lobby_state")
                json.put("playerCount", message.playerCount)
                json.put("slots", encodeSlots(message.slots))
            }
            is CcMessage.StartGame -> {
                json.put("type", "start_game")
                json.put("playerCount", message.playerCount)
                json.put("slots", encodeSlots(message.slots))
            }
            is CcMessage.MoveCommand -> {
                json.put("type", "move")
                json.put("color", message.colorName)
                val pathArray = JSONArray()
                for (coord in message.path) {
                    val obj = JSONObject()
                    obj.put("q", coord.q)
                    obj.put("r", coord.r)
                    pathArray.put(obj)
                }
                json.put("path", pathArray)
            }
            CcMessage.RestartGame -> {
                json.put("type", "restart")
            }
            is CcMessage.AiTakeover -> {
                json.put("type", "ai_takeover")
                json.put("color", message.colorName)
                json.put("reason", message.reason)
            }
        }
        return json.toString()
    }

    fun decode(line: String): CcMessage? {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val json = JSONObject(trimmed)
            when (json.optString("type")) {
                "hello" -> CcMessage.Hello(json.optString("playerName", "Guest"))
                "ready_toggle" -> CcMessage.ReadyToggle(json.optBoolean("ready", true))
                "lobby_state" -> CcMessage.LobbyState(
                    playerCount = json.optInt("playerCount", 2),
                    slots = decodeSlots(json.optJSONArray("slots"))
                )
                "start_game" -> CcMessage.StartGame(
                    playerCount = json.optInt("playerCount", 2),
                    slots = decodeSlots(json.optJSONArray("slots"))
                )
                "move" -> {
                    val color = json.optString("color")
                    val pathJson = json.optJSONArray("path") ?: return null
                    val path = ArrayList<HexCoord>(pathJson.length())
                    for (i in 0 until pathJson.length()) {
                        val item = pathJson.getJSONObject(i)
                        path.add(HexCoord(item.getInt("q"), item.getInt("r")))
                    }
                    if (color.isBlank() || path.size < 2) return null
                    CcMessage.MoveCommand(color, path)
                }
                "restart" -> CcMessage.RestartGame
                "ai_takeover" -> CcMessage.AiTakeover(
                    colorName = json.optString("color"),
                    reason = json.optString("reason", "Player disconnected. AI took over.")
                )
                else -> null
            }
        } catch (_: JSONException) {
            null
        }
    }

    private fun encodeSlots(slots: List<LobbySlotDto>): JSONArray {
        val arr = JSONArray()
        for (slot in slots) {
            val obj = JSONObject()
            obj.put("color", slot.colorName)
            obj.put("seatType", slot.seatType)
            obj.put("playerName", slot.playerName)
            obj.put("peerId", slot.peerId ?: JSONObject.NULL)
            obj.put("isReady", slot.isReady)
            arr.put(obj)
        }
        return arr
    }

    private fun decodeSlots(arr: JSONArray?): List<LobbySlotDto> {
        if (arr == null) return emptyList()
        val list = ArrayList<LobbySlotDto>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val peerId = if (obj.isNull("peerId")) null else obj.optString("peerId")
            list.add(
                LobbySlotDto(
                    colorName = obj.optString("color"),
                    seatType = obj.optString("seatType", "AI"),
                    playerName = obj.optString("playerName", "Bot"),
                    peerId = peerId,
                    isReady = obj.optBoolean("isReady", true)
                )
            )
        }
        return list
    }
}
