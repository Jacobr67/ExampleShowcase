#!/bin/sh
# Builds the Showcase Example mod: models, colliders, descriptors, sounds and example-showcase.jar.
# Required:
#   - Python 3 with numpy                (models, descriptors, sounds)
#   - ffmpeg with libvorbis              (WAV -> Ogg Vorbis)
#   - JDK 17+ (javac, jar, java)
#   - GAME_JAR   = a local copy of the game's jar (never redistribute it, never commit it)
#   - LOADER_JAR = EdenModLoader.jar 0.7.2 or newer
# Usage:
#   GAME_JAR=/path/to/AlchemistPG.jar LOADER_JAR=/path/to/EdenModLoader.jar ./build.sh
# Output: pkg/EdenMods/mods/example-showcase/  (copy that folder to C:\EdenMods\mods\ with the game closed)
set -e
cd "$(dirname "$0")"

[ -n "$GAME_JAR" ] && [ -f "$GAME_JAR" ] || { echo "Set GAME_JAR to your local game jar (not included, do not redistribute)." >&2; exit 1; }
[ -n "$LOADER_JAR" ] && [ -f "$LOADER_JAR" ] || { echo "Set LOADER_JAR to EdenModLoader.jar 0.7.2 or newer." >&2; exit 1; }
command -v python3 >/dev/null || { echo "Python 3 is required." >&2; exit 1; }
command -v javac >/dev/null || { echo "JDK 17 or newer is required." >&2; exit 1; }
command -v ffmpeg >/dev/null || { echo "ffmpeg (with libvorbis) is required for the sounds." >&2; exit 1; }

MOD=pkg/EdenMods/mods/example-showcase
rm -rf pkg build
mkdir -p "$MOD/data/models" "$MOD/sounds" build/tools build/game build/classes build/wav

echo "1/6 models + colliders"
python3 models/gen_models.py "$MOD/data/models"
echo "2/6 descriptors"
python3 tools/gen_descriptors.py "$MOD/data/descriptors"
echo "3/6 sounds"
python3 sound/gen_sounds.py build/wav
for s in chime musicbox; do ffmpeg -y -loglevel error -i "build/wav/$s.wav" -c:a libvorbis -q:a 5 "$MOD/sounds/$s.ogg"; done
cp mod.json showcase.properties "$MOD/"
cp data/menu.json data/menu-extra.json "$MOD/data/"
cp README.md CREDITS-LICENSE.txt LICENSE "$MOD/"

echo "4/6 compile"
LIB=tools/lib
ASM="$LIB/asm-9.7.1.jar:$LIB/asm-commons-9.7.1.jar:$LIB/asm-tree-9.7.1.jar"
javac --release 17 -encoding UTF-8 -cp "$ASM" -d build/tools tools/Unclash.java
# A few game class names equal package names (e.g. class net.osaris.alchemist.e.a next to package ...e.a);
# javac cannot name such classes. Unclash renames them in a PRIVATE copy (x.a -> x.a_K), the mod compiles
# against that copy, and "Unclash --back" maps the compiled references back to the real names.
java -cp "build/tools:$ASM" Unclash "$GAME_JAR" build/game/game-unclashed.jar
javac --release 17 -encoding UTF-8 -Xlint:-options -d build/classes -cp "build/game/game-unclashed.jar:$LOADER_JAR" $(find src -name '*.java')
java -cp "build/tools:$ASM" Unclash --back build/classes
cp -r src "$MOD/src"

echo "5/6 jar"
jar --create --file "$MOD/example-showcase.jar" -C build/classes .
rm -f build/game/game-unclashed.jar          # do not leave the game copy behind

echo "6/6 check against the real game jar"
javac --release 17 -encoding UTF-8 -cp "$ASM" -d build/tools tools/CheckRefs.java
java -cp "build/tools:$ASM" CheckRefs "$MOD/example-showcase.jar" "$GAME_JAR" "$LOADER_JAR" > build/checkrefs.log || { cat build/checkrefs.log; exit 1; }
tail -2 build/checkrefs.log
echo "Built $MOD"
