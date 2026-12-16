"""Loopback-only fixture for Home Console screens and commands."""

import json
import time
from threading import Lock
from datetime import datetime
from urllib.parse import parse_qs, urlsplit
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


STARTED = int(time.time())


def reading(value, timestamp=STARTED, source="device", fresh=True):
    return {"value": value, "observedAt": timestamp, "timestampSource": source, "fresh": fresh}


def room(room_id, name, measured, target, thermostat, humidity):
    return {
        "id": room_id,
        "name": name,
        "temperatureC": reading(measured, STARTED - 180) if measured is not None
        else reading(None, None, "unknown", fresh=False),
        "targetC": reading(target, STARTED - 60),
        "humidityPct": humidity,
        "thermostatC": reading(thermostat, STARTED - 120),
        "mode": reading("auto", STARTED - 120),
    }


def lamp(entity, name, on, brightness=None):
    return {
        "id": entity, "name": name, "on": reading(on),
        "dimmable": brightness is not None, "writable": True,
        **({"brightness": reading(brightness)} if brightness is not None else {}),
    }


LIGHTING = [
    {"id": "livingroom", "name": "Living room",
     "lights": [lamp("hue:1", "Ceiling", True, 50)]},
    {"id": "bedroom", "name": "Bedroom",
     "lights": [lamp("hue:2", "Bed lamp", True, 50), lamp("poster", "Poster Light", True)]},
    {"id": "office", "name": "Office", "lights": [lamp("hue:27", "office main", True, 60)]},
    {"id": "kitchen", "name": "Kitchen", "lights": [lamp("hue:4", "Ceiling", True)]},
    {"id": "bathroom", "name": "Bathroom", "lights": [lamp("hue:5", "Ceiling", False)]},
    {"id": "hallway", "name": "Hallway", "lights": [lamp("hue:6", "Entrance", False)]},
]
LOCK = Lock()
HEATING_TARGETS = {}
PRESETS = {
    "livingroom": [("Unoccupied", 16), ("Cosy", 19), ("Warm", 21)],
    "bedroom": [("Day", 18), ("Night", 21)],
    "kitchen": [("Unoccupied", 16), ("Warm", 20)],
    "office": [("Cold", 16), ("Cosy", 20), ("Warm", 22)],
}


def meter(entity, name, room_name, watts=None, configured=True):
    return {
        "id": entity, "name": name, "room": room_name, "configured": configured,
        "powerW": reading(watts) if watts is not None else reading(None, None, "unknown", fresh=False),
    }


SOCKETS = [
    meter("washing-machine", "Washing machine", "Bathroom", 0),
    meter("dryer", "Dryer", "Bathroom", 0),
    meter("dishwasher", "Dishwasher", "Kitchen", 0),
    meter("microwave", "Microwave", "Kitchen", 0),
    meter("fridge", "Fridge", "Kitchen", configured=False),
    meter("freezer", "Freezer", "Kitchen", configured=False),
    meter("wifi-mesh", "Wi-Fi mesh", "Living room", 5),
    meter("routers-servers", "Routers and servers", "Living room", 13),
    meter("pc", "PC", "Office", 72.5),
]


def socket_history():
    varying = [0, 0, 0, 5, 800, 450, None, 2, 0, 0, 320, 25] * 2
    with_history = {
        "washing-machine": (0.32, 6.28, varying),
        "dryer": (0.46, 8.53, varying[-7:] + varying[:-7]),
        "dishwasher": (0.68, 13.77, varying[8:] + varying[:8]),
        "pc": (0.24, 4.42, [65, 72, 0, 102, 43, 62] * 4),
        "wifi-mesh": (0.12, 3.60, []),
        "routers-servers": (0.32, 9.83, []),
    }
    return {"available": True, "energyPeriods": True, "end": int(time.time()) // 3600 * 3600, "meters": [
        {"id": entity, "day": {"kWh": day, "partial": False}, "month": {"kWh": month, "partial": False},
         "trendW": trend} for entity, (day, month, trend) in with_history.items()
    ]}


def energy_history(period):
    step = 86_400 if period == "30d" else 30 * 86_400
    end = int(time.time()) // step * step
    usage = (0.32, 0.1, 0.55, 0.0, None, 0.22)
    return {
        "available": True,
        "total": {"kWh": sum(value for value in usage if value is not None)},
        "energyBars": [{"start": end - step * (len(usage) - i), "kWh": value}
                       for i, value in enumerate(usage)],
    }


def snapshot():
    rooms = [
        room("livingroom", "Living room", 20.5, 21.0, 21.6, reading(47, int(time.time()))),
        room("bedroom", "Bedroom", 16.8, 19.0, 18.0, reading(27, STARTED - 180)),
        room("kitchen", "Kitchen", 22.8, 21.0, 22.4, reading(68, STARTED - 120)),
        room("bathroom", "Bathroom", None, 21.0, 20.3, reading(None, None, fresh=False)),
        room("office", "Office", 20.2, 20.0, 20.7, reading(52, STARTED - 3_600, fresh=False)),
    ]
    demand = {"livingroom": 42, "bedroom": 0, "kitchen": 100, "office": 26}
    for zone in rooms:
        entity = zone["id"]
        zone["valveDemandPct"] = (reading(demand[entity], int(time.time())) if entity in demand
                                  else reading(None, None, fresh=False))
        zone["control"] = {
            "minC": 5, "maxC": 27, "stepC": 0.5, "writable": True,
            "presets": [{"name": name, "targetC": value} for name, value in PRESETS.get(entity, [])],
        }
        if entity in HEATING_TARGETS:
            zone["targetC"] = reading(HEATING_TARGETS[entity], int(time.time()))
    return {
        "brokerConnected": True,
        "heating": rooms[0],
        "heatingAway": {"targetC": 12, "writable": True},
        "heatingRooms": rooms,
        "roomClimate": [
            {"id": "hallway", "temperatureC": reading(19.4), "humidityPct": reading(45)},
            {"id": "balcony", "temperatureC": reading(7.2), "humidityPct": reading(76)},
        ],
        "outdoorWeather": {
            "temperatureC": 5.2, "humidityPct": 82, "weatherCode": 2, "daylight": True,
            "observedAt": int(time.time()),
            "sunsetAt": int(datetime.now().replace(hour=16, minute=19, second=0).timestamp()),
            "zone": "Europe/Berlin",
        },
        "socketMeters": SOCKETS,
        "lightingRooms": LIGHTING,
        "outlets": [
            {"id": "poster", "name": "Poster Light", "on": reading(True, source="server")},
            {"id": "sonos-front", "name": "Sonos Front", "on": reading(False, STARTED - 10_800, fresh=False)},
            {"id": "pc", "name": "PC", "on": reading(True), "powerW": reading(72.5)},
            {"id": "sonos-rear", "name": "Sonos Rear",
             "on": reading(None, None, "unknown", fresh=False)},
        ],
        "hue": {
            "configured": True,
            "reachable": True,
            "lights": [
                {"id": "1", "name": "Hallway", "on": reading(True, int(time.time()), "bridge")},
                {"id": "2", "name": "Living room", "on": reading(False, int(time.time()), "bridge")},
            ],
        },
    }


class Fixture(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path == "/api/home/v1/health":
            data = {"brokerConnected": True}
        elif urlsplit(self.path).path == "/api/home/v1/sockets/history":
            query = parse_qs(urlsplit(self.path).query)
            period = query.get("period", ["24h"])[0]
            data = energy_history(period) if period in ("30d", "365d") else socket_history()
        elif self.path == "/api/home/v1/state":
            with LOCK:
                body = json.dumps(snapshot()).encode()
            return self.respond(body)
        else:
            self.send_error(404)
            return
        self.respond(json.dumps(data).encode())

    def do_POST(self):
        command = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        if self.path == "/api/home/v1/heating/commands":
            with LOCK:
                away = command["scope"] == "away"
                entities = [room["id"] for room in snapshot()["heatingRooms"]] if away else [command["id"]]
                value = 12 if away else command["valueC"]
                HEATING_TARGETS.update(dict.fromkeys(entities, value))
            self.respond(json.dumps({"results": [
                {"id": entity, "status": "confirmed"} for entity in entities
            ]}).encode())
            return
        if self.path != "/api/home/v1/lighting/commands":
            self.send_error(404)
            return
        time.sleep(3)  # Keep a visible in-flight window for the UI layout check.
        scope, entity, field, value = (command[key] for key in ("scope", "id", "field", "value"))
        with LOCK:
            results = []
            for room in LIGHTING:
                for light in room["lights"]:
                    if not (scope == "all" or (scope == "room" and room["id"] == entity)
                            or (scope == "light" and light["id"] == entity)):
                        continue
                    if field == "brightness" and not light["dimmable"]:
                        continue
                    light[field] = reading(value, int(time.time()))
                    if field == "brightness":
                        light["on"] = reading(True, int(time.time()))
                    results.append({"id": light["id"], "status": "confirmed"})
        self.respond(json.dumps({"results": results}).encode())

    def respond(self, body):
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


if __name__ == "__main__":
    with ThreadingHTTPServer(("127.0.0.1", 8077), Fixture) as server:
        server.serve_forever()
