#!/usr/bin/env bash
# 随机模组矩阵：一组 = 20 件真实制品，一趟真沙箱启动，一条结论。
#
# 这个脚本只做四件事，每件事都能单独核对：
#   1. **抽样**：从仓内清单按 (seed, group) 确定性取 20 件（scripts/mod-matrix-fetch.py）；
#   2. **取件**：逐件核 sha256 与字节数，取不到就记「未取到」，**不顶替、不换件**；
#   3. **启动**：把这 20 件放进沙箱的 run/mods，用**指定的那只产物**（--entry-jar，必须是 CI 制品，
#      不是本地手搓的 jar）拉起真客户端，走我们自己的引导链；
#   4. **判定**：scripts/mod-matrix-judge.py 读日志，四档结局 RAN_HANDOVER / REFUSED / CRASHED / UNVERIFIED。
#
# 为什么判定不读 `SANDBOX_VERDICT` 就完事：那一档回答的是「这次启动停在哪」，
# 而这里要回答的是「这 20 件里有没有进世界」。两件事的判据不同，混用会把「起得来但没交界面」记成通过。
#
# 用法：
#   bash scripts/mod-matrix.sh --group 0 --seed 20261218 --entry-jar <dist 里那只> [--prepare]
#   bash scripts/mod-matrix.sh --group 0 --seed 20261218 --no-launch        # 只抽样取件，不启动
#
# 退出码：0 产出了结论（含 CRASHED/REFUSED，结局是数据不是失败）/ 2 用法错 / 3 环境缺失（未取到）。
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/.." && pwd)
cd "$REPO" || exit 2

# Git-Bash 的 `/c/Users/…` 交给 Windows 的 python.exe 会被读成 `C:/c/Users/…`（实测：清单「不存在」）。
# 凡是交给 python 的路径都先换成原生形态；bash 侧两种形态都认，所以统一换掉最省事。
native() {
    if command -v cygpath >/dev/null 2>&1; then cygpath -m "$1"; else printf '%s' "$1"; fi
}

PY=${PYTHON:-python}
command -v "$PY" >/dev/null 2>&1 || PY=python3
command -v "$PY" >/dev/null 2>&1 || { echo "MATRIX_USAGE kind=no-python" >&2; exit 2; }

GROUP=""; SEED=""; SANDBOX="$REPO/.sandbox"; OUT="$REPO/matrix"
MANIFEST=""; COUNT=20; TIMEOUT=600; WORLD=unimute-matrix; MC_VERSION_AXIS=1.20.1
ENTRY_JAR=""; TOOLS_DIR=""; MOD_MAPPINGS=""; ARTIFACT_NOTE=""
PREPARE=0; LAUNCH=1; DISTINCT=1; MC_VERSION=1.20.1

usage() {
    cat >&2 <<'USAGE'
用法: bash scripts/mod-matrix.sh --group <0..49> --seed <s> --entry-jar <jar> [选项]
  --group N            组号（必填，0..49）
  --seed S             抽样种子（必填；同一 seed+group+清单 = 同一组 20 件）
  --entry-jar <jar>    被测产物（入口 jar）。不给就 --no-launch。
  --sandbox <dir>      沙箱根目录（默认 <repo>/.sandbox）
  --out <dir>          结论与日志目录（默认 <repo>/matrix）
  --mc-version <ver>   本组样本所属 MC 版本（默认 1.20.1）。清单默认取 scripts/corpus-<ver 去点号>.tsv，
                       例如 1.21.1 → scripts/corpus-1211.tsv；取不到就失败，不拿别的版本顶。
  --manifest <tsv>     清单（默认按 --mc-version 推导）
  --count N            每组件数（默认 20）
  --timeout <秒>       客户端上限（默认 600）
  --world <名字>       --quickPlaySingleplayer 用的世界名（默认 unimute-matrix）
  --mod-mappings <tiny> 模组字节 mojmap→intermediary 投影表（默认 libs/maps/mojmap-intermediary-*.tiny）
  --tools-dir <dir>    tool jar 来源（通常是 CI 的 loader-dist/lib）
  --artifact-note <s>  写进结论的产物自证（run id / artifact id / sha256）
  --same-mod-id-twice  允许同一 mod id 的两件制品同时入组（默认不允许，见下）
  --prepare            先把 meta / assets / mappings / 世界骨架 / 工具 jar 备齐
  --no-launch          只抽样取件并写一条 UNVERIFIED(no-launch)，不启客户端
USAGE
    exit 2
}

while [ $# -gt 0 ]; do
    case "$1" in
        --group) GROUP=${2:-}; shift 2 ;;
        --seed) SEED=${2:-}; shift 2 ;;
        --entry-jar) ENTRY_JAR=${2:-}; shift 2 ;;
        --sandbox) SANDBOX=${2:-}; shift 2 ;;
        --out) OUT=${2:-}; shift 2 ;;
        --manifest) MANIFEST=${2:-}; shift 2 ;;
        --mc-version) MC_VERSION_AXIS=${2:-}; shift 2 ;;
        --count) COUNT=${2:-}; shift 2 ;;
        --timeout) TIMEOUT=${2:-}; shift 2 ;;
        --world) WORLD=${2:-}; shift 2 ;;
        --mod-mappings) MOD_MAPPINGS=${2:-}; shift 2 ;;
        --tools-dir) TOOLS_DIR=${2:-}; shift 2 ;;
        --artifact-note) ARTIFACT_NOTE=${2:-}; shift 2 ;;
        --prepare) PREPARE=1; shift ;;
        --same-mod-id-twice) DISTINCT=0; shift ;;
        --no-launch) LAUNCH=0; shift ;;
        -h|--help) usage ;;
        *) echo "MATRIX_USAGE kind=unknown-option $1" >&2; usage ;;
    esac
done

[ -n "$GROUP" ] || usage
[ -n "$SEED" ] || usage

MANIFEST=$(native "$MANIFEST")
SANDBOX=$(native "$SANDBOX")
OUT=$(native "$OUT")
[ -n "$ENTRY_JAR" ] && ENTRY_JAR=$(native "$ENTRY_JAR")
[ -n "$TOOLS_DIR" ] && TOOLS_DIR=$(native "$TOOLS_DIR")
[ -n "$MOD_MAPPINGS" ] && MOD_MAPPINGS=$(native "$MOD_MAPPINGS")

if [ -z "$MANIFEST" ]; then
    MANIFEST="$REPO/scripts/corpus-$(printf '%s' "$MC_VERSION_AXIS" | tr -d '.').tsv"
fi
# 沙箱里的原版也要跟着版本轴走：拿 1.20.1 的客户端去装 1.21.1 的制品，测的就不是制品了。
MC_VERSION="$MC_VERSION_AXIS"
[ -f "$MANIFEST" ] || { echo "MATRIX_USAGE kind=no-manifest mc=$MC_VERSION_AXIS path=$MANIFEST（该版本没有钉住的清单；先用 scripts/mod-matrix-manifest.py 生成，不许拿别的版本顶）" >&2; exit 2; }
if [ "$LAUNCH" = "1" ]; then
    [ -n "$ENTRY_JAR" ] || { echo "MATRIX_USAGE kind=no-entry-jar（要启动就必须点名被测产物；现场自打 jar 不在本脚本的选项里）" >&2; exit 2; }
    [ -f "$ENTRY_JAR" ] || { echo "MATRIX_USAGE kind=entry-jar-missing path=$ENTRY_JAR" >&2; exit 2; }
fi

mkdir -p "$OUT" "$OUT/logs" "$SANDBOX/run" "$SANDBOX/out" "$SANDBOX/tools"
GROUP_JSON="$OUT/$GROUP.json"
LOG="$OUT/logs/$GROUP.log"
FETCH_REPORT="$OUT/logs/$GROUP.fetch.json"

if [ -z "$MOD_MAPPINGS" ]; then
    MOD_MAPPINGS=$(ls "$REPO"/libs/maps/mojmap-intermediary-*.tiny 2>/dev/null | head -n1)
fi

# ---------------------------------------------------------------- 准备
if [ "$PREPARE" = "1" ]; then
    echo "MATRIX_PREPARE sandbox=$SANDBOX version=$MC_VERSION"
    if [ -n "$TOOLS_DIR" ]; then
        [ -d "$TOOLS_DIR" ] || { echo "MATRIX_PREPARE_FAILED kind=no-tools-dir path=$TOOLS_DIR" >&2; exit 3; }
        cp "$TOOLS_DIR"/*.jar "$SANDBOX/tools/" 2>/dev/null
    fi
    tool_count=$(find "$SANDBOX/tools" -name '*.jar' | wc -l)
    if [ "$tool_count" -eq 0 ]; then
        echo "MATRIX_PREPARE_FAILED kind=no-tool-jars（没有 jackson 等运行时库，BootMain 起不来）" >&2
        exit 3
    fi
    echo "MATRIX_PREPARE tools=$tool_count"
    bash scripts/fetch-vanilla-profile.sh --meta "$SANDBOX/meta" --version "$MC_VERSION" || exit 3
    bash scripts/fetch-asset-objects.sh --meta "$SANDBOX/meta" --version "$MC_VERSION" || exit 3
    bash scripts/fetch-mappings.sh --meta "$SANDBOX/meta" --version "$MC_VERSION" || exit 3
    bash scripts/worldgen.sh --sandbox "$SANDBOX" --world "$WORLD" || exit 3
    mkdir -p "$SANDBOX/run"
    touch "$SANDBOX/run/options.txt"
    for key in renderDistance simulationDistance; do
        grep -q "^${key}:" "$SANDBOX/run/options.txt" || echo "${key}:2" >> "$SANDBOX/run/options.txt"
    done
fi

# 抽样口径：默认**同一 mod id 只收一件**。清单里 geckolib / architectury / Patchouli / create
# 各有 fabric 与 forge 两件同一模组的制品；不设这一条时，一组抽到两件就必然被我们自己的仲裁判
# `MOD_ID_DUPLICATE`（那是正确的拒绝，但它让「这 20 件有没有进世界」这个问题无从回答）。
# 要按最原始的口径（允许同 id 两件）就加 `--same-mod-id-twice`。

# ---------------------------------------------------------------- 抽样 + 取件
# 每次都清空 run/mods：上一组留下的 jar 会让「这 20 件」变成 20 件 + 别人的残留，
# 而结论上完全看不出来（模组列表是数出来的，不是点出来的）。
rm -rf "$SANDBOX/run/mods"
mkdir -p "$SANDBOX/run/mods"
echo "MATRIX_FETCH_BEGIN group=$GROUP seed=$SEED count=$COUNT distinct=$DISTINCT mc=$MC_VERSION_AXIS manifest=$MANIFEST"
distinct_arg=()
[ "$DISTINCT" = "1" ] && distinct_arg=(--distinct-mods)
"$PY" scripts/mod-matrix-fetch.py --manifest "$MANIFEST" --group "$GROUP" --seed "$SEED" \
    --count "$COUNT" --out "$SANDBOX/run/mods" --report "$FETCH_REPORT" \
    --cache "$SANDBOX/mod-cache" --mc-version "$MC_VERSION_AXIS" "${distinct_arg[@]}"
fetch_status=$?
echo "MATRIX_FETCH_END status=$fetch_status"

JUDGE_ARGS=(--log "$LOG" --out "$GROUP_JSON" --group "$GROUP" --seed "$SEED" --fetch-report "$FETCH_REPORT" --mc-version "$MC_VERSION_AXIS")
[ -n "$ARTIFACT_NOTE" ] && JUDGE_ARGS+=(--artifact "$ARTIFACT_NOTE")

if [ ! -f "$FETCH_REPORT" ]; then
    : > "$LOG"
    "$PY" scripts/mod-matrix-judge.py "${JUDGE_ARGS[@]}" --reason "fetch-report-missing(取件脚本没写出报告，exit=$fetch_status)"
    exit 0
fi

if [ "$fetch_status" -ne 0 ]; then
    : > "$LOG"
    "$PY" scripts/mod-matrix-judge.py "${JUDGE_ARGS[@]}" --reason "fetch-incomplete(20 件里有没取到的，见 mods[].state)"
    exit 0
fi

if [ "$LAUNCH" = "0" ]; then
    : > "$LOG"
    "$PY" scripts/mod-matrix-judge.py "${JUDGE_ARGS[@]}" --reason "no-launch(只抽样取件)"
    exit 0
fi

# ---------------------------------------------------------------- 启动
MAPPINGS_TABLE="$SANDBOX/meta/mappings/mappings.tiny"
[ -f "$MAPPINGS_TABLE" ] || { echo "MATRIX_PREPARE_FAILED kind=no-mappings path=$MAPPINGS_TABLE" >&2; exit 3; }

echo "MATRIX_LAUNCH group=$GROUP entry_jar=$ENTRY_JAR sha256=$(sha256sum "$ENTRY_JAR" | cut -d' ' -f1) mods=$(find "$SANDBOX/run/mods" -name '*.jar' | wc -l)"
started_at=$(date +%s)
UNIMUTE_MAPPINGS="$MAPPINGS_TABLE" \
    bash scripts/sandbox-run.sh --sandbox "$SANDBOX" --timeout "$TIMEOUT" --log "$LOG" \
        --entry-jar "$ENTRY_JAR" --quickplay "$WORLD" \
        --mod-mappings "$MOD_MAPPINGS" > "$OUT/logs/$GROUP.sandbox.txt" 2>&1 &
launch_pid=$!

# 带码拒绝之后客户端并不退出——它把失败页摆出来等窗口关掉，headless 下一直挂到 `--timeout`。
# 实测 900s 与 1800s 两种上限里，被拒的组都把整个预算烧完，而判决在头一两分钟就写进日志了。
# 所以这里做「判决一出现就收工」：等到第一行判决（拒绝 / 未捕获异常 / 沙箱判决行），再给 60 秒收拾，
# 还在跑就结束它。**判定仍只看日志**，提前结束不会伪造结论，只是不再为一张没人看的失败页付费。
GRACE=60
stop_reason=child-exit
while kill -0 "$launch_pid" 2>/dev/null; do
    if grep -aqE 'UNIMUTE_LAUNCH_REFUSED code=|Exception in thread "main"|SANDBOX_VERDICT verdict=' "$LOG" 2>/dev/null; then
        deadline=$(( $(date +%s) + GRACE ))
        while kill -0 "$launch_pid" 2>/dev/null && [ "$(date +%s)" -lt "$deadline" ]; do sleep 3; done
        if kill -0 "$launch_pid" 2>/dev/null; then
            stop_reason=early-stop
            kill -TERM "$launch_pid" 2>/dev/null
            sleep 5
            kill -KILL "$launch_pid" 2>/dev/null
            pkill -f "dev.unimute.boot.UnimuteEntry" 2>/dev/null
        fi
        break
    fi
    sleep 5
done
wait "$launch_pid" 2>/dev/null
launch_status=$?
elapsed=$(( $(date +%s) - started_at ))
echo "MATRIX_LAUNCH_END group=$GROUP exit=$launch_status elapsed=${elapsed}s stop=$stop_reason"

# ---------------------------------------------------------------- 判定
"$PY" scripts/mod-matrix-judge.py "${JUDGE_ARGS[@]}" --elapsed "$elapsed" --exit-code "$launch_status"
exit 0
