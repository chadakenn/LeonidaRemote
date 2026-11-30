package dev.leonidaremote.bridge

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

enum class ModKind { TOGGLE, ACTION }
enum class ModCategory { PLAYER, VEHICLES, WEAPONS, TELEPORTATION, WORLD }

data class ModDefinition(
    val id: String,
    val title: String,
    val detail: String,
    val category: ModCategory,
    val kind: ModKind,
    /** 1 when bridge.py allowlists the id. Null means phone-only and never transmitted. */
    val protocolVersion: Int?,
) {
    val onWire: Boolean get() = protocolVersion == 1
}

object Catalog {
    val wireIds = setOf(
        "player.god",
        "player.never_wanted",
        "vehicle.god",
        "vehicle.repair",
        "world.teleport_waypoint",
    )
    val all = listOf(
        ModDefinition("player.god", "God mode", "Protocol v1 toggle. The control changes only after the bridge confirms.", ModCategory.PLAYER, ModKind.TOGGLE, 1),
        ModDefinition("player.never_wanted", "Never wanted", "Protocol v1 toggle.", ModCategory.PLAYER, ModKind.TOGGLE, 1),
        ModDefinition("player.super_jump", "Super jump", "Phone-only proposal. Not sent to a bridge.", ModCategory.PLAYER, ModKind.TOGGLE, null),
        ModDefinition("player.fast_run", "Fast run", "Phone-only proposal. Not sent to a bridge.", ModCategory.PLAYER, ModKind.TOGGLE, null),
        ModDefinition("vehicle.god", "Vehicle god mode", "Protocol v1 toggle.", ModCategory.VEHICLES, ModKind.TOGGLE, 1),
        ModDefinition("vehicle.repair", "Repair vehicle", "Protocol v1 action.", ModCategory.VEHICLES, ModKind.ACTION, 1),
        ModDefinition("vehicle.boost", "Speed boost", "Phone-only proposal. Not sent to a bridge.", ModCategory.VEHICLES, ModKind.ACTION, null),
        ModDefinition("weapon.unlimited_ammo", "Unlimited ammo", "Phone-only proposal. Not sent to a bridge.", ModCategory.WEAPONS, ModKind.TOGGLE, null),
        ModDefinition("weapon.no_reload", "No reload", "Phone-only proposal. Not sent to a bridge.", ModCategory.WEAPONS, ModKind.TOGGLE, null),
        ModDefinition("world.teleport_waypoint", "Teleport to waypoint", "Protocol v1 action. Wire id stays world.teleport_waypoint.", ModCategory.TELEPORTATION, ModKind.ACTION, 1),
        ModDefinition("world.freeze_time", "Freeze time", "Phone-only proposal. Not sent to a bridge.", ModCategory.WORLD, ModKind.TOGGLE, null),
    )

    fun find(id: String) = all.firstOrNull { it.id == id }
}

@Serializable
data class BridgeStatus(
    val mode: String,
    @SerialName("ps5_connected") val ps5Connected: Boolean? = null,
    val state: Map<String, Boolean> = emptyMap(),
    @SerialName("last_action") val lastAction: String? = null,
    @SerialName("adapter_ready") val adapterReady: Boolean? = null,
)

@Serializable
private data class WireCommand(
    val id: String,
    val value: Boolean? = null,
    @SerialName("request_id") val requestId: String? = null,
)

@Serializable
private data class WireError(val error: String? = null)

data class CommandEnvelope(val id: String, val value: Boolean? = null, val requestId: String? = null)

data class ProtocolFeatures(val includeRequestIds: Boolean = false)

class ProtocolCodec(private val features: ProtocolFeatures = ProtocolFeatures()) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = false }
    fun encodeCommand(command: CommandEnvelope): String = json.encodeToString(
        WireCommand.serializer(),
        WireCommand(
            id = command.id,
            value = command.value,
            requestId = if (features.includeRequestIds) command.requestId else null,
        ),
    )
    fun decodeStatus(text: String): BridgeStatus = json.decodeFromString(BridgeStatus.serializer(), text)
    fun decodeError(text: String): String? = runCatching {
        json.decodeFromString(WireError.serializer(), text).error
    }.getOrNull()
}

class SimulatorEngine {
    private val state = Catalog.wireIds.filter { Catalog.find(it)?.kind == ModKind.TOGGLE }.associateWith { false }.toMutableMap()
    private var lastAction: String? = null
    fun status(): BridgeStatus = BridgeStatus("in-app-simulator", false, state.toMap(), lastAction, adapterReady = false)
    fun execute(command: CommandEnvelope): BridgeStatus {
        val entry = Catalog.find(command.id)
        if (entry == null || !entry.onWire) throw IllegalArgumentException("Unknown command")
        if (entry.kind == ModKind.TOGGLE && command.value == null) throw IllegalArgumentException("Toggle requires a boolean value")
        if (entry.kind == ModKind.TOGGLE) state[entry.id] = command.value!! else lastAction = entry.id
        return status()
    }
    fun reset() {
        state.keys.forEach { state[it] = false }
        lastAction = null
    }
}

sealed class BridgeCall {
    data class Confirmed(val status: BridgeStatus) : BridgeCall()
    data class Rejected(val code: Int, val message: String) : BridgeCall()
    data class Transport(val message: String) : BridgeCall()
}

class HttpBridgeApi(private val client: OkHttpClient, private val codec: ProtocolCodec = ProtocolCodec()) {
    fun status(baseUrl: String, token: String): BridgeCall = call(baseUrl, "/api/v1/status", token, null)
    fun command(baseUrl: String, token: String, body: String): BridgeCall =
        call(baseUrl, "/api/v1/command", token, body)

    private fun call(baseUrl: String, path: String, token: String, body: String?): BridgeCall {
        val builder = Request.Builder()
            .url(baseUrl.trimEnd('/') + path)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
        if (body == null) builder.get() else builder.post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
        return try {
            client.newCall(builder.build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                when (response.code) {
                    200 -> try {
                        BridgeCall.Confirmed(codec.decodeStatus(text))
                    } catch (_: Exception) {
                        BridgeCall.Transport("Bridge returned JSON that does not match protocol v1")
                    }
                    else -> BridgeCall.Rejected(response.code, codec.decodeError(text) ?: "HTTP ${response.code}")
                }
            }
        } catch (e: Exception) {
            BridgeCall.Transport(e.message ?: "Bridge did not answer")
        }
    }
}

fun newBridgeClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(4, TimeUnit.SECONDS)
    .readTimeout(6, TimeUnit.SECONDS)
    .writeTimeout(6, TimeUnit.SECONDS)
    .followRedirects(false)
    .followSslRedirects(false)
    .retryOnConnectionFailure(false)
    .build()

fun bridgeMessage(status: BridgeStatus, simulatedLocally: Boolean): String = when {
    simulatedLocally -> "Simulated on this phone. Nothing was sent to a bridge or a console."
    status.ps5Connected == true -> "The bridge confirmed this request and reports a PS5 link. This phone did not verify the game."
    status.ps5Connected == false && status.mode == "native-probe" -> "The read-only probe answered. Mode is native-probe and it is not game-connected. The command was not applied."
    status.ps5Connected == false -> "The bridge confirmed this request. Reported mode is \"${status.mode}\" and PS5 is not connected."
    else -> "The bridge confirmed this request. It did not report whether a PS5 is connected."
}
