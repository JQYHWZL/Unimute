#!/usr/bin/env bash
# 断言取用一律 herestring（`grep -q … <<< "$VAR"`），不用 `printf … | grep -q …`：本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 没写完就拿到 EPIPE，管道状态因此非零，一条本该成立的断言会被判成失败（CI 实测 run 50586434505）。
# Acceptance runner: one artifact, or one of the five release groups.
#
# This is a THIN driver. It does not judge anything itself: the judging entry is
# scripts/judge-corpus.sh (product path: LoaderMain -- convert + preflight + static plan), and the
# stability group is scripts/consecutive-starts.sh (sandbox launches). Everything here is
# selection + fixed output paths + the three-item verdict lines, so a release report can be
# reproduced from one command per group.
#
# Groups (never merged into one number; each group gets its own table):
#   all        45 real artifacts (scripts/corpus-1201.tsv groups overall/render/create/maid)
#   maid       Touhou Little Maid + addons
#   create     Create 6.0.8 + addons
#   render     Sodium / Iris family (separate on purpose: breaks first)
#   stability  3 consecutive sandbox launches (delegates to scripts/consecutive-starts.sh)
#
# Usage:
#   bash scripts/acceptance-run.sh --group all --corpus <dir> --dist <dir> --libraries <dir> \
#        --host <client.jar> --mappings <tiny> [--version-json <vanilla.json>] [--out <dir>]
#   bash scripts/acceptance-run.sh --artifact <jar> (same --dist/--libraries/--host/--mappings)
#   bash scripts/acceptance-run.sh --group stability --entry-jar <jar> [--sandbox <dir>] [--out <dir>]
#
# Output (per run, under <out>):
#   <group>/corpus/            staged artifact set that was actually fed (hardlinks when possible)
#   <group>/judge/             judge-corpus.sh products: summary.tsv, codes.tsv, table.txt, logs/
#   <group>/verdict-lines.txt  one block per artifact: exit code / judgement lines / crash line
#   <group>/README.txt         inputs fingerprint + the exact command that produced this table
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/.." && pwd)
TSV="$REPO/scripts/corpus-1201.tsv"

GROUP=""
ARTIFACT=""
CORPUS=""
DIST=""
LIBRARIES=""
HOST=""
MAPPINGS=""
VERSION_JSON=""
ENTRY_JAR=""
SANDBOX=""
OUT="build/acceptance"
STAMP=$(date +%Y%m%d-%H%M%S)

usage() {
    cat <<'EOS'
usage:
  acceptance-run.sh --group <all|maid|create|render> --corpus <dir> --dist <dir> --libraries <dir>
                    --host <client.jar> --mappings <tiny> [--out <dir>]
  acceptance-run.sh --artifact <jar> --dist <dir> --libraries <dir> --host <client.jar>
                    --mappings <tiny> [--out <dir>]
  acceptance-run.sh --group stability --entry-jar <jar> [--sandbox <dir>] [--out <dir>]
EOS
}

while [ $# -gt 0 ]; do
    case "$1" in
        --group) [ $# -ge 2 ] || { usage >&2; exit 2; }; GROUP=$2; shift 2 ;;
        --artifact) [ $# -ge 2 ] || { usage >&2; exit 2; }; ARTIFACT=$2; shift 2 ;;
        --corpus) [ $# -ge 2 ] || { usage >&2; exit 2; }; CORPUS=$2; shift 2 ;;
        --dist) [ $# -ge 2 ] || { usage >&2; exit 2; }; DIST=$2; shift 2 ;;
        --libraries) [ $# -ge 2 ] || { usage >&2; exit 2; }; LIBRARIES=$2; shift 2 ;;
        --version-json) [ $# -ge 2 ] || { usage >&2; exit 2; }; VERSION_JSON=$2; shift 2 ;;
        --host) [ $# -ge 2 ] || { usage >&2; exit 2; }; HOST=$2; shift 2 ;;
        --mappings) [ $# -ge 2 ] || { usage >&2; exit 2; }; MAPPINGS=$2; shift 2 ;;
        --entry-jar) [ $# -ge 2 ] || { usage >&2; exit 2; }; ENTRY_JAR=$2; shift 2 ;;
        --sandbox) [ $# -ge 2 ] || { usage >&2; exit 2; }; SANDBOX=$2; shift 2 ;;
        --out) [ $# -ge 2 ] || { usage >&2; exit 2; }; OUT=$2; shift 2 ;;
        -h|--help) usage; exit 0 ;;
        *) echo "unknown option: $1" >&2; usage >&2; exit 2 ;;
    esac
done

if [ -n "$ARTIFACT" ] && [ -n "$GROUP" ]; then
    echo "ACCEPTANCE_FAILED kind=usage detail=give either --artifact or --group" >&2
    exit 2
fi
if [ -z "$ARTIFACT" ] && [ -z "$GROUP" ]; then
    usage >&2
    exit 2
fi

case "$GROUP" in
    ""|all|overall|overall-family-dedup|maid|create|render|stability) : ;;
    *) echo "ACCEPTANCE_FAILED kind=usage detail=unknown-group $GROUP" >&2; exit 2 ;;
esac

LABEL=${GROUP:-single}
RUN_DIR="$OUT/$STAMP/$LABEL"
mkdir -p "$RUN_DIR" || { echo "ACCEPTANCE_FAILED kind=out detail=$RUN_DIR" >&2; exit 3; }

# ---------------------------------------------------------------- stability group
if [ "$GROUP" = "stability" ]; then
    [ -n "$ENTRY_JAR" ] || { echo "ACCEPTANCE_FAILED kind=usage detail=stability-needs-entry-jar" >&2; exit 2; }
    [ -f "$ENTRY_JAR" ] || { echo "ACCEPTANCE_FAILED kind=input detail=entry-jar-absent $ENTRY_JAR" >&2; exit 3; }
    CMD=(bash "$HERE/consecutive-starts.sh" --entry-jar "$ENTRY_JAR")
    [ -n "$SANDBOX" ] && CMD+=(--sandbox "$SANDBOX")
    {
        echo "# acceptance group=stability"
        echo "# command: ${CMD[*]}"
        echo "# entry_jar sha256: $(sha256sum "$ENTRY_JAR" | cut -d' ' -f1)"
        echo "# gate: 3/3 runs verdict=RAN with atlas=12, spawn >= floor, zero main exceptions"
    } > "$RUN_DIR/README.txt"
    "${CMD[@]}" > "$RUN_DIR/stability.log" 2>&1
    rc=$?
    cp "$RUN_DIR/stability.log" "$RUN_DIR/verdict-lines.txt"
    echo "ACCEPTANCE_GROUP group=stability out=$RUN_DIR exit=$rc"
    echo "stability: see $RUN_DIR/stability.log (3 consecutive launches; each must be RAN)"
    exit "$rc"
fi

# ---------------------------------------------------------------- judge-delegating groups
for required in DIST LIBRARIES HOST MAPPINGS; do
    if [ -z "${!required}" ]; then
        echo "ACCEPTANCE_FAILED kind=usage detail=missing-$required" >&2
        exit 2
    fi
done
[ -f "$DIST/unimute-loader.jar" ] || { echo "ACCEPTANCE_FAILED kind=input detail=dist-absent $DIST" >&2; exit 3; }
[ -f "$HOST" ] || { echo "ACCEPTANCE_FAILED kind=input detail=host-absent $HOST" >&2; exit 3; }
[ -f "$MAPPINGS" ] || { echo "ACCEPTANCE_FAILED kind=input detail=mappings-absent $MAPPINGS" >&2; exit 3; }

STAGE="$RUN_DIR/corpus"
JUDGE_OUT="$RUN_DIR/judge"
mkdir -p "$STAGE"

stage() { # $1 source jar
    local src=$1 name
    name=$(basename "$src")
    ln "$src" "$STAGE/$name" 2>/dev/null || cp "$src" "$STAGE/$name"
}

# 规则见 docs/acceptance-runbook.md §4.9（手册只留一处；这里是实现）。
# `fabric-api` 已不是平台身份（用户 2026-12-13 口径：它由独立模组提供，我们不再垫类）。
# 于是「声明 REQUIRED fabric-api 而集合里没有它」会被按依赖缺失拒绝——**这是正确行为**；
# 但如果语料没配套，读数会把「语料缺件」报成「产品变差」。所以组内只要有制品在 depends 里要它，
# 就额外 stage 一份 `fabric-api-0.92.12+1.20.1.jar`（语料里已有），并在 README / ACCEPTANCE_BATCH 里写明。
# 两条不许：不许把它塞回平台身份；不许在缺件时「忽略该依赖」——缺件就报缺件。
FABRIC_API_JAR="fabric-api-0.92.12+1.20.1.jar"

needs_fabric_api() { # 只看 fabric.mod.json 的 depends 段，不看 breaks/provides 里出现的同名字样
    local jar depends
    for jar in "$STAGE"/*.jar; do
        [ -f "$jar" ] || continue
        depends=$(unzip -p "$jar" 'fabric.mod.json' 2>/dev/null | tr -d '
'             | sed -n 's/.*"depends"[[:space:]]*:[[:space:]]*{\([^}]*\)}.*/\1/p')
        [ -n "$depends" ] || continue
        # 两种写法都是「依赖 Fabric API」：显式 `"fabric-api"` 与 Fabric API 的虚拟 id `"fabric"`
        # （supplementaries 等写的是后者；只认前者的当场会把 fabric-api 漏 stage——r45o 的
        # supplementaries 就因缺 PacketSender 被拒）。只匹配 depends 段的键位，不看 provides/breaks。
        grep -qE '"fabric-api"|"fabric"[[:space:]]*:' <<< "$depends" && return 0
    done
    return 1
}

stage_fabric_api_if_needed() {
    # 三态，**不许把「不需要」折进「缺件」**（审计 B）：规范要求不许拿两个值表达三种事实。
    #   not-needed = 本组没有任何制品在 depends 里要 fabric-api —— 这一栏对该组不适用
    #   yes        = 需要，且已放进集合
    #   no         = 需要，但语料里没有这一件（缺件就是缺件，同时进 MISSING 由 ACCEPTANCE_MISSING 报）
    # 旧写法初值是 no：不需要的组也被印成 no，而 no 在报表里带一句「读点不可比」，
    # 于是每一个不含 fabric-api 依赖的组都被诬告了一次不可比。
    FABRIC_API_STAGED=not-needed
    needs_fabric_api || return 0
    FABRIC_API_STAGED=no
    if [ -f "$STAGE/$FABRIC_API_JAR" ]; then FABRIC_API_STAGED=yes; return 0; fi
    local found
    found=$(resolve "$FABRIC_API_JAR")
    if [ -n "$found" ]; then
        stage "$found"
        STAGED=$((STAGED + 1))
        FABRIC_API_STAGED=yes
    else
        MISSING+=("$FABRIC_API_JAR")
    fi
}

# 语料根可以是扁平的（CI mc-inputs 落盘形态），也可以是「一件一个子目录」（本机 refm-jars 形态）。
# 两种都只按**文件名**定位，不猜别的层级；找不到就是「输入缺」，记 NOT STAGED，不记判决。
resolve() { # $1 file name -> prints path or nothing
    local name=$1 candidate
    if [ -f "$CORPUS/$name" ]; then printf '%s' "$CORPUS/$name"; return; fi
    candidate=$(find "$CORPUS" -maxdepth 2 -type f -name "$name" 2>/dev/null | sort | head -1)
    [ -n "$candidate" ] && printf '%s' "$candidate"
}

# Family key: strip the extension, cut at the first "-<digit>" (version start), then drop a trailing
# loader token. Examples: Patchouli-1.20.1-85-FABRIC -> Patchouli; create-fabric-6.0.8.1+build.1744
# -> create; geckolib-forge-1.20.1-4.8.6 -> geckolib. Same modId family => one denominator entry.
family_key() {
    local n=$1
    n=${n%.jar}
    n=${n%%-[0-9]*}
    n=${n%-fabric}; n=${n%-forge}; n=${n%-neoforge}
    printf '%s' "$n"
}

# Loader priority for picking the family representative: forge > neoforge > fabric > no token.
loader_rank() {
    case "$1" in
        *[Ff][Oo][Rr][Gg][Ee]*) case "$1" in *[Nn][Ee][Oo][Ff][Oo][Rr][Gg][Ee]*) printf '1' ;; *) printf '0' ;; esac ;;
        *[Nn][Ee][Oo][Ff][Oo][Rr][Gg][Ee]*) printf '1' ;;
        *[Ff][Aa][Bb][Rr][Ii][Cc]*) printf '2' ;;
        *) printf '3' ;;
    esac
}

MISSING=()
# overall-family-dedup: same denominator rule as overall, but one representative per modId family.
# The rule is written down on purpose: forge > neoforge > fabric > no-loader-token; ties keep the
# first row in corpus-1201.tsv order. This changes ONLY the denominator's composition, never a verdict.
KEEPER_FILE=""
if [ "$GROUP" = "overall-family-dedup" ]; then
    KEEPER_FILE="$RUN_DIR/family-keepers.tsv"
    : > "$KEEPER_FILE"
    declare -A KEEPER=()
    while IFS=$'	' read -r row_group row_file _rest; do
        [ "$row_group" = "overall" ] || continue
        [ -n "$row_file" ] || continue
        key=$(family_key "$row_file")
        current=${KEEPER[$key]:-}
        if [ -z "$current" ] || [ "$(loader_rank "$row_file")" -lt "$(loader_rank "$current")" ]; then
            KEEPER[$key]=$row_file
        fi
    done < "$TSV"
    for key in $(printf '%s
' "${!KEEPER[@]}" | sort); do
        printf '%s	%s
' "$key" "${KEEPER[$key]}" >> "$KEEPER_FILE"
    done
fi

if [ -n "$ARTIFACT" ]; then
    [ -f "$ARTIFACT" ] || { echo "ACCEPTANCE_FAILED kind=input detail=artifact-absent $ARTIFACT" >&2; exit 3; }
    stage "$ARTIFACT"
    stage_fabric_api_if_needed
    MODE=single
else
    [ -f "$TSV" ] || { echo "ACCEPTANCE_FAILED kind=input detail=tsv-absent $TSV" >&2; exit 3; }
    while IFS=$'\t' read -r row_group row_file _rest; do
        [ "$row_group" = "group" ] && continue
        [ -n "$row_file" ] || continue
        if [ "$GROUP" = "overall-family-dedup" ]; then
            [ "$row_group" = "overall" ] || continue
            if [ "${KEEPER[$(family_key "$row_file")]:-}" != "$row_file" ]; then
                continue
            fi
        elif [ "$GROUP" != "all" ] && [ "$row_group" != "$GROUP" ]; then
            continue
        fi
        found=$(resolve "$row_file")
        if [ -n "$found" ]; then
            stage "$found"
        else
            MISSING+=("$row_file")
        fi
    done < "$TSV"
    stage_fabric_api_if_needed
    MODE=single
fi

STAGED=$(find "$STAGE" -maxdepth 1 -name '*.jar' | wc -l | tr -d ' ')
if [ "$STAGED" = "0" ]; then
    echo "ACCEPTANCE_FAILED kind=input detail=no-artifacts-staged group=$LABEL corpus=$CORPUS missing=${#MISSING[@]}" >&2
    for name in ${MISSING[@]+"${MISSING[@]}"}; do echo "  missing: $name" >&2; done
    exit 3
fi

CMD=(bash "$HERE/judge-corpus.sh" --corpus "$STAGE" --dist "$DIST" --libraries "$LIBRARIES"
     --host "$HOST" --mappings "$MAPPINGS" --out "$JUDGE_OUT" --mode "$MODE")
# 判据面必须知道「这一版声明了几个库」：没有它 coverage 只能 INCOMPLETE，
# 于是「类没解析到」会被一律降级成我方债——那是口径错，不是制品的错。
if [ -n "${VERSION_JSON:-}" ]; then CMD+=(--version-json "$VERSION_JSON"); fi

{
    echo "# acceptance group=$LABEL"
    echo "# command: ${CMD[*]}"
    echo "# loader_jar sha256: $(sha256sum "$DIST/unimute-loader.jar" | cut -d' ' -f1)"
    echo "# host_jar sha256: $(sha256sum "$HOST" | cut -d' ' -f1)"
    echo "# mappings sha256: $(sha256sum "$MAPPINGS" | cut -d' ' -f1)"
    echo "# staged artifacts: $STAGED fabric-api-staged=${FABRIC_API_STAGED:-unset}（not-needed=组内没有制品 depends fabric-api；no=需要但语料缺件；yes=需要且已放入）"
    if [ -n "$KEEPER_FILE" ]; then
        echo "# family dedup rule: forge > neoforge > fabric > no-loader-token (ties: corpus-1201.tsv order)"
        echo "# family keepers (family<TAB>kept artifact): $KEEPER_FILE"
    fi
    if [ "${#MISSING[@]}" -gt 0 ]; then
        echo "# NOT STAGED (input missing, not a verdict): ${MISSING[*]}"
    fi
    echo "# judging entry: scripts/judge-corpus.sh (LoaderMain: convert + preflight + static plan)"
    echo "# verdict rule: exit code / stdout judgement line / uncaught exception -- all three, per artifact"
    echo "#   no judgement line => DID_NOT_RUN (not a refusal)"
} > "$RUN_DIR/README.txt"

"${CMD[@]}" > "$RUN_DIR/judge.out" 2>&1
judge_rc=$?

# Three-item verdict lines, one block per artifact, copied out of judge logs.
: > "$RUN_DIR/verdict-lines.txt"
for log in "$JUDGE_OUT"/logs/*.stdout; do
    [ -f "$log" ] || continue
    name=$(basename "$log" .stdout)
    # selfcheck 是 classpath 的探针（无参数跑主类，期望 exit=2），不是一件制品。
    [ "$name" = "selfcheck" ] && continue
    judgement=$(grep -a -m1 -E '^(PASS|REFUSED)([[:space:]]|$)|^refusal ' "$log" 2>/dev/null)
    crash=$(grep -a -m1 'Exception in thread "main"' "$log" 2>/dev/null)
    {
        echo "artifact=$name"
        echo "  judgement=${judgement:-<none>}"
        echo "  crash=${crash:-<none>}"
        grep -a -E '^refusal ' "$log" 2>/dev/null | sed 's/^/  /'
        if [ -z "$judgement" ]; then
            echo "  note=DID_NOT_RUN (no judgement line: not refused)"
        fi
    } >> "$RUN_DIR/verdict-lines.txt"
done

# 每批一行汇总。硬规则：DID_NOT_RUN（judge 里叫 NOT_RUN）单独一栏；它 > 0 时**不出通过率**——
# 连分母都不成立（没跑起来既不是通过也不是拒绝），只能说「本批分母不成立」。
SUMMARY="$JUDGE_OUT/summary.tsv"
if [ -f "$SUMMARY" ]; then
    batch_line=$(awk -F'	' 'NR>1 {
            total++
            if ($2=="PLAN_OK") pass++
            else if ($2=="PLAN_PARTIAL") partial++
            else if ($2=="REFUSED_OURS") ours++
            else if ($2 ~ /^REFUSED_MOD_/) mod++
            else if ($2=="NOT_RUN") notrun++
            else if ($2=="NOT_MEASURED") notmeasured++
        }
        END {
            printf "total=%d PLAN_OK=%d PLAN_PARTIAL=%d REFUSED_OURS=%d REFUSED_MOD=%d DID_NOT_RUN=%d NOT_MEASURED=%d",
                total, pass, partial, ours, mod, notrun, notmeasured
            if (notrun>0) printf " plan_rate=NOT_APPLICABLE(denominator-invalid: DID_NOT_RUN=%d)", notrun
            else if (total>0) printf " plan_ok_rate=%.4f(仅计划阶段，不是装载通过率)", pass/total
        }' "$SUMMARY")
    echo "ACCEPTANCE_BATCH group=$LABEL fabric-api-staged=${FABRIC_API_STAGED:-unset} $batch_line"
fi
echo "ACCEPTANCE_GROUP group=$LABEL staged=$STAGED fabric-api-staged=${FABRIC_API_STAGED:-unset} out=$RUN_DIR judge_exit=$judge_rc"
if [ "${#MISSING[@]}" -gt 0 ]; then
    echo "ACCEPTANCE_MISSING count=${#MISSING[@]} names=${MISSING[*]}"
fi
[ -f "$JUDGE_OUT/table.txt" ] && sed -n '1,200p' "$JUDGE_OUT/table.txt"
exit "$judge_rc"
