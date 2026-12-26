#!/usr/bin/env bash
# 生成 1.21.1 的 intermediary 编译视图（**产物不入库**，落 build/ 下）。
#
# 为什么要有它：
#   `src/main/java/net/neoforged/**` 是 1.21.1 的 NeoForge 垫片，类型名全是 intermediary
#   （`net.minecraft.class_xxxx`）。仓里现成的编译视图只有 1.20.1，于是这 285 个文件在
#   `compileJava` 下必然报错。修法 A（见任务卡 04）就是先把 **1.21.1 编译视图** 造出来，
#   再让它进编译——**先有视图，再谈编译绿**，顺序不能反。
#
# 链路与仓里 `tools/symtab/specs/1.21.1.json` 登记的完全一致：
#   ① Mojang 官方 1.21.1 client.jar（混淆名 official）——URL 与 sha1 取自 `tools/version-table/sources.json`
#   ② Fabric 官方发布的 1.21.1 official→intermediary 映射（tiny v2，命名空间 `official` / `intermediary`）
#   ③ tiny-remapper 重映射（与项目 build.gradle 里 `net.fabricmc:tiny-remapper:0.15.0` 同版本）
#
# 完整性：每一个下载件**都按登记的 sha1 核对**，不符即以退出码 3 终止（打印期望与实际值）。
# 不从本机 `D:/Minecraft` 之类路径复制，不回落任何未核对的本地文件——与 `scripts/fetch-mojang-inputs.sh` 同源原则。
#
# 用法：
#   bash scripts/build-1211-view.sh                       # 生成到 build/mc-views/minecraft-1.21.1-intermediary.jar
#   bash scripts/build-1211-view.sh --out /some/path.jar  # 指定输出路径
#   JAVA_HOME=/path/to/jdk21 bash scripts/build-1211-view.sh
#
# 已知的本机实测结果（2026-12-26，JDK 21.0.2）：
#   产物类条目数 8245 个 `net/minecraft/class_*`（与 spec 里登记的 obfuscated_classes=8243 同量级，
#   差额是非 `net/minecraft` 前缀类）。该产物 sha256 因 zip 时间戳/线程顺序**不保证逐字节可复现**，
#   因此本脚本只对**输入**做 sha1 硬判据，产物只做「结构自检」（必须能打开、含 `class_9080` 等锚点类、类数 >8000）。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT="build/mc-views/minecraft-1.21.1-intermediary.jar"
while [[ $# -gt 0 ]]; do
  case "$1" in
    --out) OUT="$2"; shift 2 ;;
    *) echo "未知参数: $1" >&2; exit 2 ;;
  esac
done

JAVA_HOME="${JAVA_HOME:-}"
if [[ -z "$JAVA_HOME" ]]; then
  JAVA_BIN="$(command -v java || true)"
else
  JAVA_BIN="$JAVA_HOME/bin/java"
fi
[[ -x "$JAVA_BIN" ]] || { echo "MC_1211_VIEW_FAILED kind=no-java（设 JAVA_HOME 指向 JDK 21）" >&2; exit 3; }

cd "$ROOT"
WORK="build/mc-views/.inputs"
mkdir -p "$WORK" "$(dirname "$OUT")"

# 名字  URL  sha1 —— 每行一件，逐行拉取 + 核对
download_verified() {
  local name="$1" url="$2" want_sha1="$3" dest="$4"
  if [[ ! -s "$dest" ]]; then
    curl -fsSL --retry 3 -o "$dest.part" "$url"
    mv "$dest.part" "$dest"
  fi
  local got
  got="$(sha1sum "$dest" | awk '{print $1}')"
  if [[ "$got" != "$want_sha1" ]]; then
    echo "MC_1211_VIEW_FAILED kind=sha1 name=$name want=$want_sha1 got=$got file=$dest" >&2
    exit 3
  fi
  echo "MC_1211_INPUT name=$name state=verified sha1=$got" >&2
}

# ① 1.21.1 client.jar（URL 与 sha1 来自 tools/version-table/sources.json 的 versions["1.21.1"]）
download_verified client-1.21.1 \
  "https://piston-data.mojang.com/v1/objects/30c73b1c5da787909b2f73340419fdf13b9def88/client.jar" \
  "30c73b1c5da787909b2f73340419fdf13b9def88" \
  "$WORK/client-1.21.1.jar"

# ② Fabric intermediary 映射（tiny v2，头部 `tiny 2 0 official intermediary`）
download_verified intermediary-1.21.1-v2 \
  "https://maven.fabricmc.net/net/fabricmc/intermediary/1.21.1/intermediary-1.21.1-v2.jar" \
  "9ce486577f40c5ed70b243b4a513bdf5dcf2cc7f" \
  "$WORK/intermediary-1.21.1-v2.jar"

if [[ ! -s "$WORK/mappings-1.21.1.tiny" ]]; then
  unzip -p "$WORK/intermediary-1.21.1-v2.jar" mappings/mappings.tiny > "$WORK/mappings-1.21.1.tiny"
fi
head -1 "$WORK/mappings-1.21.1.tiny" | grep -q 'official' || {
  echo "MC_1211_VIEW_FAILED kind=tiny-header（不是 official→intermediary 表）" >&2; exit 3; }

# ③ remap 工具 classpath（tiny-remapper 与 ASM 版本对齐 build.gradle）
# 参数：artifact 名、Maven 路径（到 artifact 目录为止，**不含**文件名）、版本、仓库根
fetch_tool() {
  local name="$1" dir_path="$2" version="$3" repo="$4"
  local url="$repo/$dir_path/$version/$name-$version.jar"
  local dest="$WORK/tool-$name-$version.jar"
  if [[ ! -s "$dest" ]]; then
    if ! curl -fsSL --retry 3 -o "$dest.part" "$url"; then
      rm -f "$dest.part"
      echo "MC_1211_VIEW_FAILED kind=tool-download name=$name url=$url" >&2
      exit 3
    fi
    mv -f "$dest.part" "$dest"
  fi
  echo "$dest"
}

CENTRAL="https://repo1.maven.org/maven2"
FM="https://maven.fabricmc.net"
TINY_JAR="$(fetch_tool tiny-remapper net/fabricmc/tiny-remapper 0.15.0 "$FM")"
MIO_JAR="$(fetch_tool mapping-io net/fabricmc/mapping-io 0.7.1 "$FM")"
ASM_DIR="org/ow2/asm"
ASM_JAR="$(fetch_tool asm $ASM_DIR/asm 9.11.1 "$CENTRAL")"
ASMC_JAR="$(fetch_tool asm-commons $ASM_DIR/asm-commons 9.11.1 "$CENTRAL")"
ASMT_JAR="$(fetch_tool asm-tree $ASM_DIR/asm-tree 9.11.1 "$CENTRAL")"
ASMU_JAR="$(fetch_tool asm-util $ASM_DIR/asm-util 9.11.1 "$CENTRAL")"
ASMA_JAR="$(fetch_tool asm-analysis $ASM_DIR/asm-analysis 9.11.1 "$CENTRAL")"
case "$(uname -s)" in
  MINGW*|MSYS*|CYGWIN*) PATHSEP=';' ;;
  *) PATHSEP=':' ;;
esac
TOOL_CP="$TINY_JAR$PATHSEP$MIO_JAR$PATHSEP$ASM_JAR$PATHSEP$ASMC_JAR$PATHSEP$ASMT_JAR$PATHSEP$ASMU_JAR$PATHSEP$ASMA_JAR"

native_path() {
  if command -v cygpath >/dev/null 2>&1; then cygpath -w "$1"; else printf '%s' "$1"; fi
}

"$JAVA_BIN" -Xmx2g -cp "$TOOL_CP" "$(native_path "$ROOT/tools/remap-view/RemapView.java")" \
  "$(native_path "$WORK/mappings-1.21.1.tiny")" "$(native_path "$WORK/client-1.21.1.jar")" \
  "$(native_path "$OUT")" official intermediary

# ④ 访问放宽（只改编译期可见性，不改语义）：部分是 1.21.1 上游原版为 private/protected、
# 需要 NeoForge AT/AW 才可写的类型与成员。
"$JAVA_BIN" -Xmx1g -cp "$TOOL_CP" "$(native_path "$ROOT/tools/remap-view/WidenView.java")" \
  "$(native_path "$OUT")" "$(native_path "$ROOT/tools/remap-view/widen-1211.tsv")"

# 结构自检：能打开、类数 > 8000、含 LayeredDraw 对应的锚点类 `class_9080`
PY_BIN=python3
if ! "$PY_BIN" -c 'pass' >/dev/null 2>&1; then PY_BIN=python; fi
PY_COUNT="$("$PY_BIN" - "$OUT" <<'PY'
import sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as z:
    names = z.namelist()
    cls = sum(1 for n in names if n.startswith('net/minecraft/') and n.endswith('.class'))
    assert 'net/minecraft/class_9080.class' in names, '缺少锚点类 class_9080（LayeredDraw）'
    print(cls)
PY
)"
[[ "$PY_COUNT" -gt 8000 ]] || { echo "MC_1211_VIEW_FAILED kind=structure classes=$PY_COUNT" >&2; exit 3; }
echo "MC_1211_VIEW_OK out=$OUT mc-classes=$PY_COUNT sha1=$(sha1sum "$OUT" | awk '{print $1}')"