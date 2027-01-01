#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
./gradlew :app:compileDebugJavaWithJavac
classes=app/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes
dir=$(mktemp -d)
javac -cp "$classes" -d "$dir" tests/Loopback.java tests/Rotation.java tests/ControlValidation.java tests/StreamGuardTest.java tests/GuideBoundsTest.java tests/VideoDemandTest.java tests/ImageTuningTest.java
java -cp "$dir:$classes" org.zerodot1.zoomcraft.ImageTuningTest
java -cp "$dir:$classes" org.zerodot1.zoomcraft.VideoDemandTest
java -cp "$dir:$classes" org.zerodot1.zoomcraft.GuideBoundsTest
java -cp "$dir:$classes" org.zerodot1.zoomcraft.StreamGuardTest
java -cp "$dir:$classes" org.zerodot1.zoomcraft.Rotation
java -cp "$dir:$classes" org.zerodot1.zoomcraft.ControlValidation
java -cp "$dir:$classes" org.zerodot1.zoomcraft.Loopback > "$dir/url" &
pid=$!
trap 'kill "$pid" 2>/dev/null || true; rm -rf "$dir"' EXIT
for i in {1..50}; do [ -s "$dir/url" ] && break; sleep .1; done
url=$(cat "$dir/url")
echo "$url"
python3 tests/http_validation.py "$url"
python3 tests/websocket.py "$url"
for path in audio.wav stream live.mkv; do
  result=$(timeout 10 ffprobe -v error -analyzeduration 500000 -probesize 65536 -show_entries stream=codec_name -of csv=p=0 "$url/$path")
  echo "$path $result"
  case "$path" in
    audio.wav) test "$result" = pcm_s16le ;;
    stream) test "$result" = mjpeg ;;
    live.mkv) test "$result" = $'mjpeg\npcm_s16le' ;;
  esac
done
for enabled in false true; do
  curl -fsS -H "Origin: $url" -d "mic=$enabled" "$url/control"
  curl -fsS "$url/state" | grep -q "\"mic\":$enabled"
  if [ "$enabled" = false ]; then
    for path in audio.wav live.mkv; do
      test "$(curl -s -o /dev/null -w '%{http_code}' "$url/$path")" = 404
    done
  fi
done
python3 tests/stream_matrix.py "$classes" "$dir"
echo "Stream checks passed"
if [ "${PLAYERS:-}" = yes ]; then
  for path in audio.wav live.mkv; do
    timeout 15 mpv --no-config --ao=null --vo=null --length=1 "$url/$path"
    timeout 15 cvlc -I dummy --aout=dummy --vout=dummy --no-media-library --play-and-exit --run-time=1 "$url/$path"
  done
fi
