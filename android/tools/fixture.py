"""Read-only Home Console API fixture. Listen only on host loopback."""

import json
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


STARTED = time.monotonic()


def snapshot():
    changed = time.monotonic() - STARTED >= 12

    def reading(value, fresh=True):
        return {"value": value, "fresh": fresh}

    return {
        "revision": int(changed),
        "brokerConnected": True,
        "light": {"id": "poster", "on": reading(changed), "writable": False},
        "heating": {
            "id": "livingroom",
            "temperatureC": reading(20.5 if changed else 19.5),
            "targetC": reading(21.0),
            "writable": False,
        },
    }


class Fixture(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path == "/api/home/v1/state":
            payload = json.dumps(snapshot()).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(payload)))
            self.end_headers()
            self.wfile.write(payload)
        elif self.path == "/api/home/v1/events":
            self.send_response(200)
            self.send_header("Content-Type", "text/event-stream")
            self.end_headers()
            try:
                previous = None
                while True:
                    value = snapshot()
                    data = f"data: {json.dumps(value)}\n\n" if value != previous else ": heartbeat\n\n"
                    self.wfile.write(data.encode())
                    self.wfile.flush()
                    previous = value
                    time.sleep(2)
            except (BrokenPipeError, ConnectionResetError, ConnectionAbortedError):
                pass
        else:
            self.send_error(404)


if __name__ == "__main__":
    with ThreadingHTTPServer(("127.0.0.1", 8077), Fixture) as server:
        server.serve_forever()
