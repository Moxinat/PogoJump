#!/bin/sh
# Same as build.bat for Linux/macOS.
set -e
cd "$(dirname "$0")"
VERSION=0.4.50
SERVER_JAR=../libs/HytaleServer.jar; [ -f libs/HytaleServer.jar ] && SERVER_JAR=libs/HytaleServer.jar
rm -rf build && mkdir -p build/classes
javac --release 25 -nowarn -d build/classes -cp "$SERVER_JAR" src/main/java/dev/moxinatdel/pogojump/*.java
cp -r src/main/resources/. build/classes/
# 0.3.38: the lean/flip poses ship zipped (Grid.zip); unpack them and keep the zip out of the jar.
LEAN=build/classes/Common/Characters/Animations/PogoJump/Lean
if [ -f "$LEAN/Grid.zip" ]; then
  [ -d "$LEAN/Grid" ] || unzip -q "$LEAN/Grid.zip" -d "$LEAN"
  rm -f "$LEAN/Grid.zip"
fi
[ -f "$LEAN/Grid/PogoLean_F40_L0.blockyanim" ] || { echo "Lean poses missing from the build"; exit 1; }
jar --create --file PogoJump-$VERSION.jar -C build/classes .
echo "Built PogoJump-$VERSION.jar"
