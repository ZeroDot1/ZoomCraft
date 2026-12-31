#!/usr/bin/env python3
"""Exercise synthetic stream modes and lifecycle against the real LAN server."""
import http.client
import json
import select
import socket
import struct
import subprocess
import sys
import time
from contextlib import contextmanager
from urllib.parse import urlsplit

CLASSES, FIXTURE = sys.argv[1:3]
CP = FIXTURE + ":" + CLASSES


@contextmanager
def fixture(video, audio):
    process = subprocess.Popen(
        ["java", "-cp", CP, "org.zerodot1.zoomcraft.Loopback", str(video).lower(), str(audio).lower()],
        stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
    try:
        assert select.select([process.stdout], [], [], 10)[0], "fixture startup timed out"
        url = process.stdout.readline().strip()
        address = urlsplit(url)
        assert address.hostname and address.port, url
        yield process, url, (address.hostname, address.port)
    finally:
        if process.poll() is None:
            process.stdin.write("close\n")
            process.stdin.flush()
            try:
                process.wait(timeout=5)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait()
                raise AssertionError("fixture failed to shut down")
        assert process.returncode == 0, process.stderr.read()
        process.stdin.close()
        process.stdout.close()
        process.stderr.close()


def connect(address, path):
    conn = http.client.HTTPConnection(*address, timeout=5)
    conn.request("GET", path)
    return conn, conn.getresponse()


def status(address, path):
    conn, response = connect(address, path)
    try:
        return response.status
    finally:
        response.close()
        conn.close()


def command(process, text):
    process.stdin.write(text + "\n")
    process.stdin.flush()


def wait_status(address, path, expected):
    for _ in range(50):
        if status(address, path) == expected:
            return
        time.sleep(.1)
    raise AssertionError(f"{path} did not return {expected}")


def probe(url, expected, size=None, rate=None):
    result = subprocess.run(
        ["ffprobe", "-v", "error", "-analyzeduration", "500000", "-probesize", "65536",
         "-show_entries", "stream=codec_name,width,height,sample_rate", "-of", "json", url],
        capture_output=True, text=True, timeout=12)
    assert result.returncode == 0, result.stderr
    streams = json.loads(result.stdout)["streams"]
    assert [s["codec_name"] for s in streams] == expected
    if size:
        video = next(s for s in streams if s["codec_name"] == "mjpeg")
        assert (video["width"], video["height"]) == size
    if rate:
        audio = next(s for s in streams if s["codec_name"] == "pcm_s16le")
        assert int(audio["sample_rate"]) == rate


for video, audio in [(True, True), (True, False), (False, True), (False, False)]:
    with fixture(video, audio) as (process, url, address):
        assert status(address, "/state") == 200
        for path, enabled, codecs in [
            ("/stream", video, ["mjpeg"]),
            ("/audio.wav", audio, ["pcm_s16le"]),
            ("/live.mkv", video and audio, ["mjpeg", "pcm_s16le"]),
        ]:
            if enabled:
                wait_status(address, path, 200)
                # Disconnect and reconnect before probing the stream.
                for _ in range(3):
                    conn, response = connect(address, path)
                    assert response.status == 200 and response.read(16)
                    response.close()
                    conn.close()
                    time.sleep(.1)
                # Give the server time to observe the closed clients.
                time.sleep(.2)
                probe(url + path, codecs)
                time.sleep(.2)
            else:
                assert status(address, path) == 404, (video, audio, path)
        if audio:
            subprocess.run([sys.executable, "tests/websocket.py", url], check=True, timeout=8)

with fixture(True, False) as (process, url, address):
    time.sleep(.25)  # Allow the first synthetic frame to be published.
    # Frozen streams have no new frames. Disconnected readers must still
    # release their slots within the heartbeat interval.
    conn = http.client.HTTPConnection(*address, timeout=5)
    conn.request("POST", "/control", "freeze=true", {"Origin": url})
    response = conn.getresponse()
    assert response.status == 204
    response.close()
    conn.close()
    frozen_readers = []
    for _ in range(8):
        conn, response = connect(address, "/stream")
        assert response.status == 200 and response.read(16)
        frozen_readers.append((conn, response))
    for conn, response in frozen_readers:
        if conn.sock:
            conn.sock.setsockopt(socket.SOL_SOCKET, socket.SO_LINGER, struct.pack("ii", 1, 0))
        response.close()
        conn.close()
    deadline = time.monotonic() + 9
    while time.monotonic() < deadline:
        if status(address, "/stream") == 200:
            break
        time.sleep(.2)
    else:
        raise AssertionError("Disconnected frozen streams retained all slots")
    conn = http.client.HTTPConnection(*address, timeout=5)
    conn.request("POST", "/control", "freeze=false", {"Origin": url})
    response = conn.getresponse()
    assert response.status == 204
    response.close()
    conn.close()
    time.sleep(.2)


with fixture(True, False) as (process, url, address):
    command(process, "noise=on")
    time.sleep(.3)
    stalled = []
    try:
        # Small receive windows and no further reads force actual blocked writes.
        for _ in range(8):
            client = socket.socket()
            client.setsockopt(socket.SOL_SOCKET, socket.SO_RCVBUF, 4096)
            client.settimeout(5)
            client.connect(address)
            client.sendall(f"GET /stream HTTP/1.1\r\nHost: {urlsplit(url).netloc}\r\n\r\n".encode())
            header = bytearray()
            while not header.endswith(b"\r\n\r\n"):
                chunk = client.recv(1)
                assert chunk, "Stream closed before headers"
                header.extend(chunk)
            assert b"200 OK" in header
            stalled.append(client)
        assert status(address, "/state") == 200
        assert status(address, "/stream") == 503
        deadline = time.monotonic() + 22
        while time.monotonic() < deadline:
            if status(address, "/stream") == 200:
                break
            time.sleep(.5)
        else:
            raise AssertionError("Stalled writers did not release stream slots")
    finally:
        for client in stalled:
            client.close()

with fixture(True, True) as (process, url, address):
    # A slow reader occupies only its own stream slot; control remains available.
    readers = []
    try:
        for _ in range(8):
            conn, response = connect(address, "/stream")
            assert response.status == 200
            readers.append((conn, response))
        assert status(address, "/stream") == 503
        assert status(address, "/state") == 200
        time.sleep(.3)
    finally:
        for conn, response in readers:
            # Reset rather than wait for buffered video to drain.
            if conn.sock:
                conn.sock.setsockopt(socket.SOL_SOCKET, socket.SO_LINGER, struct.pack("ii", 1, 0))
            response.close()
            conn.close()
    wait_status(address, "/stream", 200)

    conn, mixed = connect(address, "/live.mkv")
    assert mixed.status == 200 and mixed.read(32)
    command(process, "size=640x360")
    mixed.read()  # Ends when the fixed-dimension track no longer matches.
    mixed.close()
    conn.close()
    probe(url + "/live.mkv", ["mjpeg", "pcm_s16le"], size=(640, 360), rate=16000)
    time.sleep(.2)
    conn, wav = connect(address, "/audio.wav")
    header = wav.read(44)
    assert struct.unpack_from("<I", header, 24)[0] == 16000
    command(process, "rate=44100")
    wav.read()  # Ends rather than mixing sample rates under one WAV header.
    wav.close()
    conn.close()
    conn, wav = connect(address, "/audio.wav")
    header = wav.read(44)
    assert struct.unpack_from("<I", header, 24)[0] == 44100
    command(process, "close")
    wav.read()
    wav.close()
    conn.close()
    process.wait(timeout=5)

print("Stream mode, reconnect, format, load and shutdown checks passed")
