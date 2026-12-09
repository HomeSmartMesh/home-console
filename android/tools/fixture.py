"""Loopback-only thermostat fixture for the Android debug build."""

import json
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from threading import Lock


MINIMUM, MAXIMUM = 5, 27
TARGET = 20.0
COMMAND = None
PENDING = None
LOCK = Lock()


def snapshot():
    global TARGET, PENDING, COMMAND
    with LOCK:
        if PENDING and time.monotonic() >= PENDING[1]:
            TARGET = PENDING[0]
            PENDING = None
            COMMAND = {**COMMAND, "status": "confirmed"}
        return {
            "brokerConnected": True,
            "heating": {
                "id": "livingroom",
                "temperatureC": {"value": 20.5, "fresh": True},
                "targetC": {"value": TARGET, "fresh": True},
                "minC": MINIMUM,
                "maxC": MAXIMUM,
                "stepC": 1,
                "writable": PENDING is None,
                "command": COMMAND,
            },
        }


class Fixture(BaseHTTPRequestHandler):
    def send_json(self, status, data):
        body = json.dumps(data).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if self.path == "/api/home/v1/health":
            self.send_json(200, {"brokerConnected": True})
        elif self.path == "/api/home/v1/state":
            self.send_json(200, snapshot())
        else:
            self.send_error(404)

    def do_POST(self):
        global COMMAND, PENDING
        if self.path != "/api/home/v1/commands":
            self.send_error(404)
            return
        request = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        target = request.get("value")
        if (request.get("entityId") != "livingroom" or type(target) not in (int, float)
                or not MINIMUM <= target <= MAXIMUM or int(target) != target):
            self.send_json(400, {"error": "Unsupported heating target"})
            return
        with LOCK:
            if PENDING is not None:
                self.send_json(409, {"error": "Waiting for thermostat confirmation"})
                return
            COMMAND = {"requestId": request["requestId"], "status": "pending"}
            PENDING = (target, time.monotonic() + 2.5)
        self.send_json(202, COMMAND)


if __name__ == "__main__":
    with ThreadingHTTPServer(("127.0.0.1", 8077), Fixture) as server:
        server.serve_forever()
