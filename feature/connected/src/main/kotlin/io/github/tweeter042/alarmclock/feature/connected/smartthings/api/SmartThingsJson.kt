package io.github.tweeter042.alarmclock.feature.connected.smartthings.api

import io.github.tweeter042.alarmclock.core.model.service.SmartDevice
import io.github.tweeter042.alarmclock.core.model.service.SmartScene
import io.github.tweeter042.alarmclock.feature.connected.smartthings.LightReading
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.math.roundToInt

/*
 * Wire format of the SmartThings REST API (https://api.smartthings.com/v1), only the fields the
 * app uses. Unknown fields are ignored so API additions never break parsing.
 */

/** One page of a list endpoint: `{"items":[…],"_links":{"next":{"href":"…"}}}`. */
@Serializable
internal data class StPage<T>(
    val items: List<T> = emptyList(),
    @SerialName("_links") val links: StLinks? = null,
)

@Serializable
internal data class StLinks(val next: StLink? = null)

@Serializable
internal data class StLink(val href: String? = null)

@Serializable
internal data class StDevice(
    val deviceId: String,
    /** The device type's name ("c2c-dimmer"); [label] is what the user called it. */
    val name: String? = null,
    val label: String? = null,
    val roomId: String? = null,
    val locationId: String? = null,
    val components: List<StComponent> = emptyList(),
) {
    val displayName: String
        get() = label?.takeIf { it.isNotBlank() } ?: name?.takeIf { it.isNotBlank() } ?: deviceId

    val capabilityIds: Set<String>
        get() = components.flatMapTo(LinkedHashSet()) { component -> component.capabilities.map { it.id } }

    /** The component that offers [capability]: "main" when it does (or nothing does). */
    fun componentFor(capability: String): String =
        when {
            components.any { it.id == MAIN && it.capabilities.any { c -> c.id == capability } } -> MAIN
            else -> components.firstOrNull { c -> c.capabilities.any { it.id == capability } }?.id ?: MAIN
        }

    companion object {
        const val MAIN = "main"
    }
}

@Serializable
internal data class StComponent(
    val id: String = StDevice.MAIN,
    val capabilities: List<StCapabilityRef> = emptyList(),
)

@Serializable
internal data class StCapabilityRef(val id: String, val version: Int = 1)

@Serializable
internal data class StLocation(val locationId: String, val name: String? = null)

@Serializable
internal data class StRoom(val roomId: String, val locationId: String? = null, val name: String? = null)

@Serializable
internal data class StScene(
    val sceneId: String,
    val sceneName: String? = null,
    val sceneIcon: String? = null,
    val locationId: String? = null,
)

/** `POST https://auth-global.api.smartthings.com/oauth/token` response. */
@Serializable
internal data class StTokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String? = null,
    /** Seconds. */
    @SerialName("expires_in") val expiresIn: Long? = null,
    @SerialName("token_type") val tokenType: String? = null,
    val scope: String? = null,
)

/** OAuth error body, e.g. `{"error":"invalid_grant","error_description":"…"}`. */
@Serializable
internal data class StOAuthError(val error: String? = null)

/** Parsing and building of SmartThings JSON (pure, unit tested with recorded fixtures). */
internal object SmartThingsJson {

    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }

    fun devicesPage(body: String): StPage<StDevice> = decode(StPage.serializer(StDevice.serializer()), body)

    fun locationsPage(body: String): StPage<StLocation> = decode(StPage.serializer(StLocation.serializer()), body)

    fun roomsPage(body: String): StPage<StRoom> = decode(StPage.serializer(StRoom.serializer()), body)

    fun scenesPage(body: String): StPage<StScene> = decode(StPage.serializer(StScene.serializer()), body)

    fun token(body: String): StTokenResponse = decode(StTokenResponse.serializer(), body).also {
        if (it.accessToken.isBlank()) throw SmartThingsException(SmartThingsException.Kind.INVALID_RESPONSE)
    }

    fun oauthError(body: String): String? = runCatching { json.decodeFromString(StOAuthError.serializer(), body).error }.getOrNull()

    /**
     * Whether a light is on and how bright, from its `GET /devices/{id}/status`:
     * `{"components":{"main":{"switch":{"switch":{"value":"on"}},"switchLevel":{"level":{"value":70,"unit":"%"}}}}}`,
     * read from the components that offer `switch` and `switchLevel`. What the device does not
     * report is null.
     */
    fun lightReading(body: String, switchComponent: String = StDevice.MAIN, levelComponent: String = StDevice.MAIN): LightReading {
        val root = try {
            json.parseToJsonElement(body) as? JsonObject
        } catch (e: SerializationException) {
            throw SmartThingsException(SmartThingsException.Kind.INVALID_RESPONSE, cause = e)
        } catch (e: IllegalArgumentException) {
            throw SmartThingsException(SmartThingsException.Kind.INVALID_RESPONSE, cause = e)
        } ?: throw SmartThingsException(SmartThingsException.Kind.INVALID_RESPONSE)
        fun value(component: String, capability: String, attribute: String): JsonPrimitive? {
            val components = root["components"] as? JsonObject ?: return null
            val capabilities = components[component] as? JsonObject ?: return null
            val attributes = capabilities[capability] as? JsonObject ?: return null
            return (attributes[attribute] as? JsonObject)?.get("value") as? JsonPrimitive
        }
        val on = when (value(switchComponent, SmartThingsCommands.SWITCH, "switch")?.contentOrNull?.lowercase()) {
            "on" -> true
            "off" -> false
            else -> null
        }
        val level = value(levelComponent, SmartThingsCommands.SWITCH_LEVEL, "level")
            ?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }
            ?.takeIf { it.isFinite() }
            ?.roundToInt()
            ?.coerceIn(0, 100)
        return LightReading(on = on, levelPercent = level)
    }

    private fun <T> decode(serializer: KSerializer<T>, body: String): T = try {
        json.decodeFromString(serializer, body)
    } catch (e: SerializationException) {
        throw SmartThingsException(SmartThingsException.Kind.INVALID_RESPONSE, cause = e)
    } catch (e: IllegalArgumentException) {
        throw SmartThingsException(SmartThingsException.Kind.INVALID_RESPONSE, cause = e)
    }

    /**
     * App model of the devices: the user's label, the room's name (from [roomNames], by room id)
     * and the capability ids of all components; sorted by room, then name (devices without a room
     * last).
     */
    fun toSmartDevices(devices: List<StDevice>, roomNames: Map<String, String>): List<SmartDevice> =
        devices
            .distinctBy { it.deviceId }
            .map { d ->
                SmartDevice(
                    id = d.deviceId,
                    name = d.displayName,
                    roomName = d.roomId?.let(roomNames::get)?.takeIf { it.isNotBlank() },
                    capabilities = d.capabilityIds,
                )
            }
            .sortedWith(
                compareBy<SmartDevice> { it.roomName == null }
                    .thenBy { it.roomName?.lowercase() }
                    .thenBy { it.name.lowercase() },
            )

    fun toSmartScenes(scenes: List<StScene>): List<SmartScene> =
        scenes
            .distinctBy { it.sceneId }
            .map { SmartScene(id = it.sceneId, name = it.sceneName?.takeIf { n -> n.isNotBlank() } ?: it.sceneId, icon = it.sceneIcon) }
            .sortedBy { it.name.lowercase() }

    /** Room id → room name. */
    fun roomNames(rooms: List<StRoom>): Map<String, String> =
        rooms.mapNotNull { room -> room.name?.takeIf { it.isNotBlank() }?.let { room.roomId to it } }.toMap()
}

/**
 * Device commands (`POST /devices/{id}/commands`), e.g.
 * `{"commands":[{"component":"main","capability":"switch","command":"on"}]}`.
 */
internal object SmartThingsCommands {
    const val SWITCH = "switch"
    const val SWITCH_LEVEL = "switchLevel"
    const val COLOR_TEMPERATURE = "colorTemperature"

    /** Colour temperatures most bulbs accept. */
    val KELVIN_RANGE = 1_000..30_000

    fun switch(on: Boolean, component: String = StDevice.MAIN): JsonObject =
        command(component, SWITCH, if (on) "on" else "off")

    fun setLevel(percent: Int, component: String = StDevice.MAIN): JsonObject =
        command(component, SWITCH_LEVEL, "setLevel", JsonPrimitive(percent.coerceIn(0, 100)))

    fun setColorTemperature(kelvin: Int, component: String = StDevice.MAIN): JsonObject =
        command(component, COLOR_TEMPERATURE, "setColorTemperature", JsonPrimitive(kelvin.coerceIn(KELVIN_RANGE)))

    fun command(component: String, capability: String, command: String, vararg arguments: JsonElement): JsonObject = buildJsonObject {
        put("component", component)
        put("capability", capability)
        put("command", command)
        if (arguments.isNotEmpty()) put("arguments", JsonArray(arguments.toList()))
    }

    /** The request body for one device. */
    fun body(commands: List<JsonObject>): String = buildJsonObject {
        putJsonArray("commands") { commands.forEach { add(it) } }
    }.toString()
}
