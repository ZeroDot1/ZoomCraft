#!/usr/bin/env python3
"""Check that buffered WebSocket control frames survive the HTTP upgrade."""
import base64
import os
import socket
import struct
import sys
from urllib.parse import urlsplit

url = urlsplit(sys.argv[1])
key = base64.b64encode(os.urandom(16)).decode()
mask = b"abcd"
payload = b"ping"
ping = bytes([0x89, 0x80 | len(payload)]) + mask + bytes(v ^ mask[i % 4] for i, v in enumerate(payload))
with socket.create_connection((url.hostname, url.port), timeout=5) as client:
    client.settimeout(5)
    request = (f"GET /audio HTTP/1.1\r\nHost: {url.netloc}\r\nOrigin: {sys.argv[1]}\r\n"
               f"Upgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: {key}\r\n"
               "Sec-WebSocket-Version: 13\r\n\r\n").encode()
    # Coalescing deliberately exercises bytes buffered beyond the HTTP headers.
    client.sendall(request + ping)
    with client.makefile("rb") as stream:
        assert b"101" in stream.readline()
        while stream.readline() != b"\r\n":
            pass
        for _ in range(100):
            first, second = stream.read(2)
            length = second & 127
            if length == 126:
                length = struct.unpack("!H", stream.read(2))[0]
            elif length == 127:
                length = struct.unpack("!Q", stream.read(8))[0]
            data = stream.read(length)
            if first == 0x8a:
                assert data == payload
                break
        else:
            raise AssertionError("Missing WebSocket pong")
print("WebSocket buffered control checks passed")
