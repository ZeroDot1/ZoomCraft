#!/usr/bin/env python3
"""Exercise ambiguous HTTP headers against the synthetic loopback server."""
import http.client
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

connection = http.client.HTTPConnection(url.hostname, url.port, timeout=5)
try:
    connection.request("GET", "/")
    response = connection.getresponse()
    policy = dict((parts[0], parts[1:]) for directive in response.getheader("Content-Security-Policy").split(";")
                  if (parts := directive.strip().split()))
    assert policy["default-src"] == ["'none'"]
    assert policy["script-src"] == ["'self'"]
    assert policy["form-action"] == ["'none'"]
    assert "'unsafe-inline'" in policy["style-src"]
finally:
    connection.close()
print("Content security policy checks passed")

for path in ("/stream", "/audio.wav", "/live.mkv"):
    connection = http.client.HTTPConnection(url.hostname, url.port, timeout=5)
    try:
        connection.request("GET", path)
        response = connection.getresponse()
        assert response.status == 200, (path, response.status)
        assert response.getheader("Cross-Origin-Resource-Policy") == "same-origin", path
        assert response.getheader("X-Content-Type-Options") == "nosniff", path
        assert response.getheader("Referrer-Policy") == "no-referrer", path
    finally:
        connection.close()
print("Stream response policy checks passed")
