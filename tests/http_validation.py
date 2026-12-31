#!/usr/bin/env python3
"""Exercise ambiguous HTTP headers against the synthetic loopback server."""
import socket
import sys
from urllib.parse import urlsplit

url = urlsplit(sys.argv[1])
host = url.netloc
def status(headers):
    with socket.create_connection((url.hostname, url.port), timeout=3) as client:
        client.sendall(("GET /state HTTP/1.1\r\n" + headers + "\r\n\r\n").encode("ascii"))
        return client.makefile("rb").readline().split()[1]

assert status("Host: " + host) == b"200"
for extra in ("Host: " + host, "Origin: http://" + host + "\r\nOrigin: http://" + host,
              "Transfer-Encoding: chunked\r\nContent-Length: 1", "Content-Length: -1",
              "Bad Header: value", "Missing-Colon"):
    assert status("Host: " + host + "\r\n" + extra) == b"400", extra
print("HTTP header validation checks passed")
