#!/usr/bin/env bash
# Recompute the family sweep (upstream public API surface vs our shim surface).
#
#   bash tools/shim-surface/family-sweep.sh                      # all families -> libs/shim-surface/family-sweep-<date>.tsv
#   bash tools/shim-surface/family-sweep.sh --family net/fabricmc/
#
# It compiles `src/main/java` with plain javac (no gradle, no daemon):
#   1. compile `dev/unimute/host/CompileView` (the compile-view generator),
#   2. run it over `libs/minecraft-1.20.1-intermediary.jar` with the AT/AW/patch-donor inputs,
#   3. javac all of `src/main/java` against that widened view,
#   4. run `family-sweep.py` on the compiled classes.
set -euo pipefail

REPO="$(cd "$(dirname "$0")/../.." && pwd)"
LIBRARIES="${UNIMUTE_MC_LIBRARIES:-D:/Minecraft/meta/libraries}"
WORK="${UNIMUTE_WORK:-$HOME/.capy/work}"
OUTDIR="${SWEEP_OUTDIR:-$WORK/family-sweep}"
DATE="${SWEEP_DATE:-$(date +%Y%m%d)}"
JAVAC="${JAVAC:-javac}"
JAVA="${JAVA:-java}"
FAMILY=""
OUT="libs/shim-surface/family-sweep-$DATE.tsv"

while [ $# -gt 0 ]; do
  case "$1" in
    --family) FAMILY="$2"; shift 2 ;;
    --out) OUT="$2"; shift 2 ;;
    *) echo "unknown arg: $1" >&2; exit 2 ;;
  esac
done

win() { cygpath -w "$1" 2>/dev/null || echo "$1"; }
W_OUT="$(win "$OUTDIR")"
W_REPO="$(win "$REPO")"
W_WORK="$(win "$WORK")"
W_LIB="$(win "$LIBRARIES")"

mkdir -p "$OUTDIR/classes" "$OUTDIR/atview-classes"

python - "$W_REPO" "$W_LIB" "$W_WORK" "$W_OUT/cp.txt" <<'PY'
import glob, sys
from pathlib import Path
repo, libraries, work, out = sys.argv[1:5]
def win(p):
    p = str(p)
    return p.replace("\\", "/")
jars = sorted(glob.glob(str(Path(repo) / "libs" / "*.jar")))
pins = [
    "asm-9.11.1", "asm-tree-9.11.1", "asm-analysis-9.11.1", "asm-commons-9.11.1", "asm-util-9.9.1",
    "jackson-annotations-2.23", "jackson-core-2.23.0", "jackson-databind-2.23.0",
    "tiny-remapper-0.15.0", "mapping-io-0.7.1", "commons-lang3-3.14.0",
    "annotations-24.0.1", "error_prone_annotations-2.23.0",
    "jline-reader-3.12.1", "jline-terminal-3.12.1", "slf4j-api-2.0.1", "brigadier-1.1.8",
    "jsr305-3.0.2", "checker-qual-3.33.0", "fastutil-8.5.9", "logging-1.1.1",
    "datafixerupper-6.0.8", "authlib-4.0.43", "mojang-math-1.20.1", "maven-artifact-3.8.5",
    "jopt-simple-5.0.4", "lwjgl-3.3.3", "lwjgl-glfw-3.3.3", "lwjgl-opengl-3.3.3", "lwjgl-stb-3.3.3",
    "joml-1.10.5", "netty-buffer-4.1.82.Final", "netty-common-4.1.82.Final",
    "netty-transport-4.1.82.Final", "netty-handler-4.1.82.Final", "netty-codec-4.1.82.Final",
    "netty-resolver-4.1.82.Final", "sponge-mixin-0.11.4+mixin.0.8.5",
]
jar_root = Path(work) / "aw-verify" / "jars"
# imports resolve through the repo jars first; the widened view is prepended later.
jars = [win(Path(j).resolve()) for j in jars]
for pin in pins:
    exact = jar_root / (pin + ".jar")
    hits = sorted(glob.glob(str(jar_root / (pin + "*.jar"))))
    if exact.exists():
        hits = [str(exact)] + [h for h in hits if h != str(exact)]
    if hits:
        jars.append(win(hits[0]))
    else:
        print("cp: missing", pin, file=sys.stderr)
# compileOnly deps (binarypatcher / earlydisplay / coremod / opt deps): same coordinates as build.gradle.
extra_roots = [
    (Path(work) / "cpj", ["lzma-java-1.3.jar", "commons-io-2.11.0.jar", "nashorn-core-15.4.jar"]),
    (Path(libraries) / "org/apache/commons/commons-lang3/3.14.0", ["commons-lang3-3.14.0.jar"]),
    (Path(work) / "optlibs", None),
    (Path(libraries) / "org/lwjgl/lwjgl/3.3.1", ["lwjgl-3.3.1.jar"]),
    (Path(libraries) / "org/lwjgl/lwjgl-glfw/3.3.1", ["lwjgl-glfw-3.3.1.jar"]),
    (Path(libraries) / "org/lwjgl/lwjgl-opengl/3.3.1", ["lwjgl-opengl-3.3.1.jar"]),
    (Path(libraries) / "org/lwjgl/lwjgl-stb/3.3.1", ["lwjgl-stb-3.3.1.jar"]),
    (Path(libraries) / "org/lwjgl/lwjgl-tinyfd/3.3.1", ["lwjgl-tinyfd-3.3.1.jar"]),
]
for root_dir, names in extra_roots:
    if not root_dir.is_dir():
        continue
    for jar in (sorted(root_dir.glob("*.jar")) if names is None else [root_dir / n for n in names]):
        if jar.exists():
            jars.append(win(jar.resolve()))
for extra in [
    Path(work) / "aw-verify" / "jars" / "jopt-simple-5.0.4.jar",
    Path(libraries) / "com/electronwill/night-config/core/3.6.4/core-3.6.4.jar",
    Path(libraries) / "com/electronwill/night-config/toml/3.6.4/toml-3.6.4.jar",
]:
    if extra.exists():
        jars.append(win(extra.resolve()))
Path(out).write_text(";".join(dict.fromkeys(jars)), encoding="utf-8")
PY

CP="$(cat "$OUTDIR/cp.txt")"
echo "[1/4] compiling CompileView"
"$JAVAC" -nowarn -proc:none -encoding UTF-8 --add-modules jdk.compiler,java.desktop,java.xml \
  -d "$W_OUT/atview-classes" -cp "$CP" -sourcepath "$W_REPO/src/main/java" \
  "$W_REPO/src/main/java/dev/unimute/host/CompileView.java"

echo "[2/4] generating the widened compile view"
DONOR="$(ls "$REPO"/libs/patch-donors/*.jar | head -1)"
"$JAVA" -cp "$CP;$W_OUT/atview-classes;$W_REPO/src/main/resources;$(win "$DONOR")" \
  dev.unimute.host.CompileView \
  --source "$W_REPO/libs/minecraft-1.20.1-intermediary.jar" \
  --out "$W_OUT/compile-view-widened.jar" \
  --mappings-dir "$W_REPO/libs/maps" \
  --aw "$W_REPO/src/main/resources/dev/unimute/host/aw/fabric-renderer-indigo.accesswidener" \
  --shim-source "$W_REPO/src/main/java" >/dev/null

echo "[3/4] compiling src/main/java"
python - "$W_REPO" "$W_OUT/files.txt" <<'PY'
import os, sys
from pathlib import Path
repo, out = sys.argv[1:3]
exclude = [p for p in os.environ.get(
    "SWEEP_EXCLUDE", "net/neoforged/neoforge/,net/neoforged/fml/").split(",") if p]
files = sorted(
    str(p).replace("\\", "/")
    for p in Path(repo, "src", "main", "java").rglob("*.java")
    if not any(str(p.relative_to(Path(repo, "src", "main", "java"))).replace("\\", "/").startswith(e) for e in exclude)
)
Path(out).write_text("\n".join(files) + "\n", encoding="utf-8")
PY
# 1.21.1 线的壳（`net/neoforged/**` 的一部分）引用 1.20.1 视图里不存在的 MC intermediary 类，
# 整树一起 javac 会失败。逐轮把编译不过的源文件移出扫描面并打印，只留能在 1.20.1 视图下编译的文件。
for attempt in 1 2 3 4 5 6 7 8; do
  if "$JAVAC" -J-Duser.language=en -J-Duser.country=US -nowarn -proc:none -encoding UTF-8 \
      --add-modules jdk.compiler,java.desktop,java.xml -Xmaxerrs 100000 \
      -d "$W_OUT/classes" -cp "$W_OUT/compile-view-widened.jar;$CP" \
      "@$(win "$OUTDIR/files.txt")" >"$W_OUT/compile.err" 2>&1; then
    break
  fi
  dropped="$(python - "$W_OUT/files.txt" "$W_OUT/compile.err" <<'PY'
import sys
files_path, err_path = sys.argv[1:3]
err = open(err_path, encoding="utf-8", errors="replace").read()
bad = set()
for line in err.splitlines():
    if ": error:" in line:
        bad.add(line.split(": error:")[0].rsplit(":", 1)[0].replace("\\", "/"))
keep = [l for l in open(files_path, encoding="utf-8").read().splitlines() if l and l not in bad]
open(files_path, "w", encoding="utf-8").write("\n".join(keep) + "\n")
print("\n".join(sorted(l.split("src/main/java/", 1)[-1] for l in bad)))
PY
)"
  echo "[3/4] attempt $attempt: dropped from sweep compile:" >&2
  printf '%s\n' "$dropped" >&2
  if [ -z "$dropped" ]; then
    echo "[3/4] javac failed without file-attributable errors:" >&2
    cat "$W_OUT/compile.err" >&2
    exit 1
  fi
done

echo "[4/4] sweeping"
EXTRA_ARGS=()
if [ -n "$FAMILY" ]; then EXTRA_ARGS+=(--family "$FAMILY"); fi
python "$W_REPO/tools/shim-surface/family-sweep.py" --repo "$W_REPO" --classes-from "$W_OUT/classes" \
  --libraries "$W_LIB" --work "$W_WORK" --out "$W_REPO/$OUT" "${EXTRA_ARGS[@]}"
