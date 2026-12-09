"""Loopback-only read fixtures for the Heating and Lights screens."""

import json
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


STARTED = int(time.time())


def reading(value, timestamp=STARTED, source="device", fresh=True):
    return {"value": value, "observedAt": timestamp, "timestampSource": source, "fresh": fresh}


def room(room_id, name, measured, target, thermostat):
    return {
        "id": room_id,
        "name": name,
        "temperatureC": reading(measured, STARTED - 180) if measured is not None
        else reading(None, None, "unknown", fresh=False),
        "targetC": reading(target, STARTED - 60),
        "thermostatC": reading(thermostat, STARTED - 120),
        "mode": reading("auto", STARTED - 120),
    }


def snapshot():
    rooms = [
        room("livingroom", "Living room", 20.5, 21.0, 21.6),
        room("bedroom", "Bedroom", 16.8, 19.0, 18.0),
        room("kitchen", "Kitchen", 22.8, 21.0, 22.4),
        room("bathroom", "Bathroom", None, 21.0, 20.3),
        room("office", "Office", 20.2, 20.0, 20.7),
    ]
    return {
        "brokerConnected": True,
        "heating": rooms[0],
        "heatingRooms": rooms,
        "outlets": [
            {"id": "poster", "name": "Poster Light", "on": reading(True, source="server")},
            {"id": "sonos-front", "name": "Sonos Front", "on": reading(False, STARTED - 10_800, fresh=False)},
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
        elif self.path == "/api/home/v1/state":
            data = snapshot()
        else:
            self.send_error(404)
            return
        body = json.dumps(data).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


if __name__ == "__main__":
    with ThreadingHTTPServer(("127.0.0.1", 8077), Fixture) as server:
        server.serve_forever()
