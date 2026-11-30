package io.github.tweeter042.alarmclock.feature.connected.smartthings

import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsCommands
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsJson
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.StDevice
import io.github.tweeter042.alarmclock.feature.connected.sunrise.SunriseCommands
import io.github.tweeter042.alarmclock.feature.connected.sunrise.SunriseStep
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartThingsJsonTest {

    @Test
    fun `devices page parses labels, rooms, components and the next link`() {
        val page = SmartThingsJson.devicesPage(Fixtures.DEVICES_PAGE_1)
        assertEquals(listOf("dev-bedside", "dev-ceiling"), page.items.map { it.deviceId })
        assertEquals("https://api.smartthings.com/v1/devices?page=1", page.links?.next?.href)
        val lamp = page.items[0]
        assertEquals("Bedside lamp", lamp.displayName)
        assertEquals("room-bedroom", lamp.roomId)
        assertEquals(setOf("switch", "switchLevel", "colorTemperature", "refresh"), lamp.capabilityIds)
        // A blank label falls back to the device name.
        assertEquals("Ceiling light", page.items[1].displayName)
    }

    @Test
    fun `last page has no next link`() {
        val page = SmartThingsJson.devicesPage(Fixtures.DEVICES_PAGE_2)
        assertNull(page.links?.next)
        assertEquals(2, page.items.size)
    }

    @Test
    fun `devices map to the app model with room names and capabilities of every component, sorted by room`() {
        val raw = SmartThingsJson.devicesPage(Fixtures.DEVICES_PAGE_1).items + SmartThingsJson.devicesPage(Fixtures.DEVICES_PAGE_2).items
        val rooms = SmartThingsJson.roomNames(SmartThingsJson.roomsPage(Fixtures.ROOMS).items)
        assertEquals(mapOf("room-bedroom" to "Bedroom", "room-living" to "Living room"), rooms)

        val devices = SmartThingsJson.toSmartDevices(raw, rooms)
        // Bedroom (lamp, strip), Living room (ceiling), then devices without a room (coffee).
        assertEquals(listOf("Bedside lamp", "Desk strip", "Ceiling light", "Coffee machine"), devices.map { it.name })
        assertEquals(listOf("Bedroom", "Bedroom", "Living room", null), devices.map { it.roomName })
        val strip = devices.first { it.id == "dev-strip" }
        assertEquals(setOf("refresh", "switch", "switchLevel", "colorControl"), strip.capabilities)
    }

    @Test
    fun `duplicate device ids are listed once`() {
        val raw = SmartThingsJson.devicesPage(Fixtures.DEVICES_PAGE_1).items
        assertEquals(2, SmartThingsJson.toSmartDevices(raw + raw, emptyMap()).size)
    }

    @Test
    fun `component for a capability prefers main, else the component that has it`() {
        val strip = SmartThingsJson.devicesPage(Fixtures.DEVICES_PAGE_2).items.first { it.deviceId == "dev-strip" }
        assertEquals("light", strip.componentFor(SmartThingsCommands.SWITCH_LEVEL))
        assertEquals(StDevice.MAIN, strip.componentFor("refresh"))
        assertEquals(StDevice.MAIN, strip.componentFor("unknownCapability"))
    }

    @Test
    fun `locations and scenes parse, unnamed scenes use their id and the list is sorted by name`() {
        assertEquals(listOf("Home"), SmartThingsJson.locationsPage(Fixtures.LOCATIONS).items.map { it.name })
        val scenes = SmartThingsJson.toSmartScenes(SmartThingsJson.scenesPage(Fixtures.SCENES).items)
        assertEquals(listOf("All off", "Good morning", "scene-unnamed"), scenes.map { it.name })
        assertEquals("204", scenes.first { it.id == "scene-morning" }.icon)
    }

    @Test
    fun `token response and OAuth errors parse`() {
        val token = SmartThingsJson.token(Fixtures.TOKEN)
        assertEquals("new-access", token.accessToken)
        assertEquals("new-refresh", token.refreshToken)
        assertEquals(86_399L, token.expiresIn)
        assertEquals("invalid_grant", SmartThingsJson.oauthError(Fixtures.INVALID_GRANT))
        assertNull(SmartThingsJson.oauthError("not json"))
    }

    @Test
    fun `broken JSON is an invalid response`() {
        val error = assertThrows(SmartThingsException::class.java) { SmartThingsJson.devicesPage("{\"items\": [") }
        assertEquals(SmartThingsException.Kind.INVALID_RESPONSE, error.kind)
        val blank = assertThrows(SmartThingsException::class.java) { SmartThingsJson.token("""{"access_token":""}""") }
        assertEquals(SmartThingsException.Kind.INVALID_RESPONSE, blank.kind)
    }

    // --- commands --------------------------------------------------------------------------------

    @Test
    fun `switch command is exactly the documented JSON`() {
        val body = SmartThingsCommands.body(listOf(SmartThingsCommands.switch(true)))
        assertEquals("""{"commands":[{"component":"main","capability":"switch","command":"on"}]}""", body)
        assertEquals(
            """{"component":"main","capability":"switch","command":"off"}""",
            SmartThingsCommands.switch(false).toString(),
        )
    }

    @Test
    fun `level and colour temperature carry their argument, clamped`() {
        assertEquals(
            """{"component":"main","capability":"switchLevel","command":"setLevel","arguments":[42]}""",
            SmartThingsCommands.setLevel(42).toString(),
        )
        assertEquals(100, argument(SmartThingsCommands.setLevel(140)))
        assertEquals(0, argument(SmartThingsCommands.setLevel(-3)))
        assertEquals(
            """{"component":"light","capability":"colorTemperature","command":"setColorTemperature","arguments":[2700]}""",
            SmartThingsCommands.setColorTemperature(2_700, component = "light").toString(),
        )
        assertEquals(1_000, argument(SmartThingsCommands.setColorTemperature(10)))
    }

    @Test
    fun `several commands share one body`() {
        val body = Json.parseToJsonElement(
            SmartThingsCommands.body(listOf(SmartThingsCommands.switch(true), SmartThingsCommands.setLevel(1))),
        ).jsonObject
        val commands = body["commands"]!!.jsonArray
        assertEquals(listOf("on", "setLevel"), commands.map { it.jsonObject["command"]!!.jsonPrimitive.content })
    }

    @Test
    fun `sunrise step switches on first, then only brightness and colour where supported`() {
        val step = SunriseStep(at = 0L, levelPercent = 12, kelvin = 2_600)
        val full = setOf("switch", "switchLevel", "colorTemperature")
        val first = SunriseCommands.forStep(step, last = false, capabilities = full, alreadyOn = false, colourAllowed = true)
        assertEquals(listOf("on", "setLevel", "setColorTemperature"), first.map(::command))
        val later = SunriseCommands.forStep(step, last = false, capabilities = full, alreadyOn = true, colourAllowed = true)
        assertEquals(listOf("setLevel", "setColorTemperature"), later.map(::command))
        // Colour refused before (HTTP 422): brightness only.
        assertEquals(listOf("setLevel"), SunriseCommands.forStep(step, false, full, alreadyOn = true, colourAllowed = false).map(::command))
        // No colour capability: brightness only.
        assertEquals(listOf("setLevel"), SunriseCommands.forStep(step, false, setOf("switch", "switchLevel"), true, true).map(::command))
        // Unknown capabilities: assume dimmable, never send colour.
        assertEquals(listOf("on", "setLevel"), SunriseCommands.forStep(step, false, null, false, true).map(::command))
    }

    @Test
    fun `a light that only switches is switched on at the alarm time, not before`() {
        val step = SunriseStep(at = 0L, levelPercent = 50, kelvin = null)
        val plug = setOf("switch")
        assertTrue(SunriseCommands.forStep(step, last = false, capabilities = plug, alreadyOn = false, colourAllowed = true).isEmpty())
        assertEquals(listOf("on"), SunriseCommands.forStep(step, last = true, capabilities = plug, alreadyOn = false, colourAllowed = true).map(::command))
    }

    @Test
    fun `sunrise commands go to the component with the capability`() {
        val step = SunriseStep(at = 0L, levelPercent = 30, kelvin = null)
        val commands = SunriseCommands.forStep(step, false, setOf("switch", "switchLevel"), false, true) { if (it == "switchLevel") "light" else "main" }
        assertEquals(listOf("main", "light"), commands.map { it["component"]!!.jsonPrimitive.content })
    }

    @Test
    fun `a light's status gives whether it is on and how bright`() {
        assertEquals(LightReading(on = true, levelPercent = 70), SmartThingsJson.lightReading(Fixtures.STATUS_ON_70))
        // Read from the components that offer the switch and the level.
        assertEquals(LightReading(on = false, levelPercent = 55), SmartThingsJson.lightReading(Fixtures.STATUS_LIGHT_COMPONENT_OFF, "light", "light"))
        assertEquals(LightReading(on = null, levelPercent = null), SmartThingsJson.lightReading(Fixtures.STATUS_LIGHT_COMPONENT_OFF))
        // Values SmartThings left empty or sent as text.
        assertEquals(
            LightReading(on = null, levelPercent = 40),
            SmartThingsJson.lightReading("""{"components":{"main":{"switch":{"switch":{"value":null}},"switchLevel":{"level":{"value":"40"}}}}}"""),
        )
        assertEquals(LightReading(on = null, levelPercent = null), SmartThingsJson.lightReading("""{"components":{}}"""))
        for (body in listOf("not json", "[]", "")) {
            val error = assertThrows(SmartThingsException::class.java) { SmartThingsJson.lightReading(body) }
            assertEquals(body, SmartThingsException.Kind.INVALID_RESPONSE, error.kind)
        }
    }

    private fun command(json: JsonObject): String = json["command"]!!.jsonPrimitive.content

    private fun argument(json: JsonObject): Int = json["arguments"]!!.jsonArray[0].jsonPrimitive.content.toInt()
}
