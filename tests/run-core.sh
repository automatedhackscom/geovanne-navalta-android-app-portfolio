#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
run(){
 local app="$1"; shift
 local classes="$1"; shift
 local dir="$tmp/$app"; mkdir -p "$dir"
 local paths=()
 for file in "$@"; do paths+=("$(find "apps/$app/source" -name "$file" -type f)"); done
 java com.sun.tools.javac.Main -source 17 -target 17 -d "$dir" "${paths[@]}"
 for cls in $classes; do java -cp "$dir" "$cls"; done
}
run countdown-pro 'com.geo.countdown.SecondsMathTest com.geo.countdown.TaskPresentationTest' SecondsMath.java SessionMath.java TaskPresentation.java SecondsMathTest.java TaskPresentationTest.java
run neon-blocks 'com.geo.neonblocks.EngineTest' Engine.java EngineTest.java
run smart-flashlight 'EngineTest' Engine.java EngineTest.java
run camera-recorder 'KeyframeTest com.geo.camerarecorder.ScreenSizeTest ZoomMathTest ZoomPatternTest' ZoomMath.java ScreenSize.java KeyframeTest.java ScreenSizeTest.java ZoomMathTest.java ZoomPatternTest.java
run remote-control 'com.geo.remotecontrol.ViewportTest' Viewport.java ViewportTest.java
