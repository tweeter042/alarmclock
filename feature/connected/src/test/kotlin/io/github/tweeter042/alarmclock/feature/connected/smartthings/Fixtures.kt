package io.github.tweeter042.alarmclock.feature.connected.smartthings

/** Recorded-style SmartThings API answers (shapes as documented; ids shortened). */
object Fixtures {

    const val DEVICES_PAGE_1 = """
{
  "items": [
    {
      "deviceId": "dev-bedside",
      "name": "c2c-color-temperature-bulb",
      "label": "Bedside lamp",
      "manufacturerName": "SmartThingsCommunity",
      "presentationId": "ST_bulb",
      "locationId": "loc-home",
      "ownerId": "owner-1",
      "roomId": "room-bedroom",
      "components": [
        {
          "id": "main",
          "label": "main",
          "capabilities": [
            {"id": "switch", "version": 1},
            {"id": "switchLevel", "version": 1},
            {"id": "colorTemperature", "version": 1},
            {"id": "refresh", "version": 1}
          ],
          "categories": [{"name": "Light", "categoryType": "manufacturer"}]
        }
      ],
      "createTime": "2024-01-10T08:00:00.000Z",
      "profile": {"id": "profile-1"},
      "type": "VIPER",
      "restrictionTier": 0,
      "allowed": []
    },
    {
      "deviceId": "dev-ceiling",
      "name": "Ceiling light",
      "label": "",
      "locationId": "loc-home",
      "roomId": "room-living",
      "components": [
        {"id": "main", "capabilities": [{"id": "switch", "version": 1}, {"id": "switchLevel", "version": 1}]}
      ]
    }
  ],
  "_links": {"next": {"href": "https://api.smartthings.com/v1/devices?page=1"}, "previous": null}
}
"""

    const val DEVICES_PAGE_2 = """
{
  "items": [
    {
      "deviceId": "dev-coffee",
      "name": "smart-plug",
      "label": "Coffee machine",
      "locationId": "loc-home",
      "components": [
        {"id": "main", "capabilities": [{"id": "switch", "version": 1}, {"id": "powerMeter", "version": 1}]}
      ]
    },
    {
      "deviceId": "dev-strip",
      "name": "led-strip",
      "label": "Desk strip",
      "locationId": "loc-home",
      "roomId": "room-bedroom",
      "components": [
        {"id": "main", "capabilities": [{"id": "refresh", "version": 1}]},
        {"id": "light", "capabilities": [{"id": "switch", "version": 1}, {"id": "switchLevel", "version": 1}, {"id": "colorControl", "version": 1}]}
      ]
    }
  ],
  "_links": {"next": null, "previous": {"href": "https://api.smartthings.com/v1/devices?page=0"}}
}
"""

    const val LOCATIONS = """
{"items":[{"locationId":"loc-home","name":"Home","parent":{"type":"ACCOUNT","id":"acct"}}],"_links":null}
"""

    const val ROOMS = """
{"items":[
  {"roomId":"room-bedroom","locationId":"loc-home","name":"Bedroom","backgroundImage":null,"created":"2024-01-01T00:00:00Z"},
  {"roomId":"room-living","locationId":"loc-home","name":"Living room"}
],"_links":{}}
"""

    const val SCENES = """
{"items":[
  {"sceneId":"scene-morning","sceneName":"Good morning","sceneIcon":"204","sceneColor":null,"locationId":"loc-home","createdBy":"owner-1","createdDate":1700000000000,"lastUpdatedDate":1700000000000,"lastExecutedDate":1700000000000,"editable":false,"apiVersion":"20200501"},
  {"sceneId":"scene-off","sceneName":"All off","sceneIcon":"300","locationId":"loc-home"},
  {"sceneId":"scene-unnamed","locationId":"loc-home"}
],"_links":{"next":null,"previous":null}}
"""

    const val TOKEN = """
{"access_token":"new-access","token_type":"bearer","refresh_token":"new-refresh","expires_in":86399,"scope":"r:devices:* x:devices:*","access_tier":0,"installed_app_id":"app-1"}
"""

    const val INVALID_GRANT = """{"error":"invalid_grant","error_description":"Invalid refresh token"}"""
}
