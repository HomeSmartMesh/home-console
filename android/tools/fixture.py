"""Loopback-only read fixtures for the Heating and Lights screens."""

import json
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


STARTED = int(time.time())


def reading(value, timestamp=STARTED, source="device", fresh=True):
    return {"value": value, "observedAt": timestamp, "timestampSource": source, "fresh": fresh}


def snapshot():
    return {
        "brokerConnected": True,
        "heating": {
            "temperatureC": reading(20.5, STARTED - 180),
            "targetC": reading(21.0),
            "thermostatC": reading(21.6, STARTED - 120),
            "mode": reading("auto", STARTED - 120),
        },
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
