"""A small HTTP API on this machine.

    python -m yazgi_tts.serve --port 8000 [--key SECRET]

    GET  /voices                                   -> ["female-01", ...]
    POST /tts  {"text": "...", "voice": "male-01", "seed": 1}   -> audio/wav (24 kHz, 16-bit)
    POST /tts/stream  (same body)                   -> raw 16-bit PCM at 24 kHz, sent while it is being made

With --key, requests need the header `Authorization: Bearer SECRET`.
"""

import argparse
import io
import json
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

import numpy as np
import soundfile as sf

from . import DEFAULT_VOICE, RATE, YazgiTTS


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--host", default="127.0.0.1")
    p.add_argument("--port", type=int, default=8000)
    p.add_argument("--key")
    p.add_argument("--model", help="weights folder, if not bundled with the package")
    args = p.parse_args()
    tts = YazgiTTS(args.model)
    tts.say("Merhaba.")                           # records the CUDA graph now, not on the first request
    lock = threading.Lock()                      # one generation at a time: the fast generator reuses its buffers

    class Handler(BaseHTTPRequestHandler):
        def _send(self, code, body, kind="application/json", headers=()):
            self.send_response(code)
            self.send_header("Content-Type", kind)
            self.send_header("Content-Length", str(len(body)))
            for k, v in headers:
                self.send_header(k, v)
            self.end_headers()
            self.wfile.write(body)

        def _error(self, code, message):
            self._send(code, json.dumps({"error": message}).encode())

        def _allowed(self):
            if args.key and self.headers.get("Authorization") != f"Bearer {args.key}":
                self._error(401, "missing or wrong API key")
                return False
            return True

        def do_GET(self):
            if not self._allowed():
                return
            if self.path == "/voices":
                return self._send(200, json.dumps(list(tts.voices)).encode())
            self._error(404, "not found")

        def _request(self):
            try:
                body = json.loads(self.rfile.read(int(self.headers.get("Content-Length", 0))) or b"{}")
            except json.JSONDecodeError:
                return self._error(400, "body must be JSON")
            text, voice, seed = str(body.get("text", "")).strip(), body.get("voice", DEFAULT_VOICE), body.get("seed")
            if not text:
                return self._error(400, "text is required")
            if voice not in tts.voices:
                return self._error(400, f"unknown voice; choose one of {list(tts.voices)}")
            if seed is not None and (not isinstance(seed, int) or isinstance(seed, bool)):
                return self._error(400, "seed must be an integer")
            return text, voice, seed

        def do_POST(self):
            if not self._allowed():
                return
            if self.path not in ("/tts", "/tts/stream"):
                return self._error(404, "not found")
            request = self._request()
            if request is None:
                return
            text, voice, seed = request
            if self.path == "/tts/stream":
                return self._stream(text, voice, seed)
            start = time.perf_counter()
            with lock:
                audio = tts.say(text, voice=voice, seed=seed)
            took = time.perf_counter() - start
            buf = io.BytesIO()
            sf.write(buf, audio, RATE, format="WAV", subtype="PCM_16")
            self._send(200, buf.getvalue(), "audio/wav",
                       [("X-Audio-Seconds", f"{len(audio) / RATE:.2f}"), ("X-Generation-Seconds", f"{took:.2f}")])

        def _stream(self, text, voice, seed):
            """Raw 16-bit mono PCM at 24 kHz, sent as it is made; the response ends when the connection closes."""
            with lock:
                self.send_response(200)
                self.send_header("Content-Type", f"audio/L16; rate={RATE}; channels=1")
                self.end_headers()
                for chunk in tts.stream(text, voice=voice, seed=seed):
                    try:
                        self.wfile.write((np.clip(chunk, -1, 1) * 32767).astype("<i2").tobytes())
                        self.wfile.flush()
                    except (BrokenPipeError, ConnectionResetError):
                        break

    server = ThreadingHTTPServer((args.host, args.port), Handler)
    print(f"yazgı-tts API on http://{args.host}:{args.port} (voices: {', '.join(tts.voices)})", flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
