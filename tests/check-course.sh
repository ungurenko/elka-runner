#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/com/ungurenko/elkarunner
sdk=${ANDROID_HOME:-$(sed -n 's/^sdk.dir=//p' local.properties)}
javac -encoding UTF-8 -cp "$sdk/platforms/android-34/android.jar" -d "$tmp" "$src"/{GameState,Course,Landmarks,WorldBuilder,MeshBuilder,Cableway,CharacterBuilder,Sfx,RideInput,PadInput,MeshBounds,RideStats}.java tests/CourseCheck.java tests/RideCheck.java tests/RenderCheck.java
java -cp "$tmp:$sdk/platforms/android-34/android.jar" com.ungurenko.elkarunner.CourseCheck
