#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
java_bin="${JAVA_HOME:+$JAVA_HOME/bin/}java"
javac_bin="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
if [ -n "${GSON_JAR:-}" ]; then
  gson="$GSON_JAR"
else
  gson="$work/gson.jar"
  curl -fsSL --retry 2 https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.11.0/gson-2.11.0.jar -o "$gson"
fi
printf '527175ca6d81050b53bdd4c457a6d6e017626b0e  %s\n' "$gson" | sha1sum -c -
"$javac_bin" -encoding UTF-8 --release 21 -cp "$gson" -d "$work/classes" \
  src/main/java/com/visionmod/{LrcTimeline,LyricsResult,LyricsSearch,LyricVersions,RepostTitle,MediaClock,SystemMediaTrack,SystemMediaReader,BoundedLyricsBody,MenuScale,DashboardLayout,ModuleLayout,PanelLayout,EffectMath,HudPacking,HotbarTween,FastScrollGesture,PetMotion,WorldLyricMotion,LyricEntrance,SpearLungeTrigger,TapeInterval,ZoomMotion}.java tests/CoreRegressionTest.java tests/MediaClockTest.java tests/SoundCloudMediaTest.java tests/ModuleLayoutTest.java tests/PetMotionRegressionTest.java tests/WorldLyricMotionTest.java tests/LyricEntranceTest.java tests/SpearLungeTriggerTest.java tests/TapeIntervalTest.java tests/ZoomMotionTest.java
"$java_bin" -ea -cp "$work/classes:$gson" CoreRegressionTest "$@"
"$java_bin" -ea -cp "$work/classes" com.visionmod.ModuleLayoutTest
"$java_bin" -ea -cp "$work/classes" com.visionmod.MediaClockTest
"$java_bin" -ea -cp "$work/classes:$gson" com.visionmod.SoundCloudMediaTest
"$java_bin" -ea -cp "$work/classes" PetMotionRegressionTest
"$java_bin" -ea -cp "$work/classes" WorldLyricMotionTest
"$java_bin" -ea -cp "$work/classes" LyricEntranceTest
"$java_bin" -ea -cp "$work/classes" SpearLungeTriggerTest
"$java_bin" -ea -cp "$work/classes" com.visionmod.TapeIntervalTest
"$java_bin" -ea -cp "$work/classes" com.visionmod.ZoomMotionTest

"$javac_bin" -encoding UTF-8 --release 21 -cp "$gson:$work/classes" -d "$work/classes" \
  tests/stubs/net/minecraft/client/Minecraft.java tests/stubs/net/fabricmc/loader/api/FabricLoader.java \
  src/main/java/com/visionmod/{VisionLyricsSource,VisionLyricsLookup,LyricsHttp,LyricsDiscovery,NaizustLyrics,SoundCloudLyrics,NetEaseLyrics,YandexLyricsClient,YandexMusicAccess}.java tests/LyricsSourceTest.java tests/LyricsLookupRegressionTest.java tests/MultiLyricsRegressionTest.java tests/LyricVersionsTest.java tests/LyricsCoverageTest.java tests/NaizustLyricsTest.java tests/LyricsDiscoveryTest.java tests/SoundCloudLyricsTest.java
"$java_bin" -ea -Dvisionmod.test.config="$work/config" -cp "$work/classes:$gson" LyricsSourceTest
"$java_bin" -ea -cp "$work/classes:$gson" com.visionmod.LyricsLookupRegressionTest
"$java_bin" -ea -cp "$work/classes:$gson" com.visionmod.MultiLyricsRegressionTest
"$java_bin" -ea -Dvisionmod.test.config="$work/config" -cp "$work/classes:$gson" com.visionmod.LyricVersionsTest
"$java_bin" -ea -Dvisionmod.test.config="$work/config" -cp "$work/classes:$gson" com.visionmod.LyricsCoverageTest
"$java_bin" -ea -cp "$work/classes:$gson" com.visionmod.NaizustLyricsTest
"$java_bin" -ea -cp "$work/classes:$gson" com.visionmod.LyricsDiscoveryTest
"$java_bin" -ea -cp "$work/classes:$gson" com.visionmod.SoundCloudLyricsTest

"$javac_bin" -encoding UTF-8 --release 21 -cp "$work/classes" -d "$work/classes" \
  tests/stubs/com/mojang/blaze3d/vertex/*.java tests/stubs/net/minecraft/resources/Identifier.java \
  tests/stubs/net/minecraft/client/renderer/rendertype/RenderTypes.java \
  tests/stubs/net/minecraft/client/renderer/texture/OverlayTexture.java \
  src/main/java/com/visionmod/VisionGeometry.java tests/MeshRegressionTest.java
"$java_bin" -ea -cp "$work/classes" MeshRegressionTest

"$javac_bin" -encoding UTF-8 --release 21 -cp "$gson" -d "$work/classes" src/main/java/com/visionmod/PackLibrary.java tests/PackLibraryTest.java
"$java_bin" -ea -cp "$work/classes:$gson:src/main/resources" com.visionmod.PackLibraryTest "$work"
