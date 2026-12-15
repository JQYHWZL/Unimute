#!/usr/bin/env bash
# scripts/release-gate-check.sh 的两条判据夹具：**能 PASS，也必须能 ABSENT/FAIL**。
#
# 为什么要它：第 3 项上一版是 `grep -m1 -E 'jar!/'`——任意一行含 `!/` 就 PASS。mixinExtras /
# twelvemonkeys / Registrate 都带 `!/` 行，于是这一项**无论实际怎样都是绿的**，等于从来没检查过（XKX-109）。
# 断言「PASS 会出现」证明不了这件事；必须同时断言「形状不对时它是 ABSENT」。
#
# 每一条都用合成日志跑真脚本（不起 JVM、不联网），逐条打印用例数。
#
# 用法：bash scripts/tests/release-gate-check.sh
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
GATE="$REPO/scripts/release-gate-check.sh"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

FAILED=0
CASES=0
PASSED=0

pass() { echo "PASS  $1"; CASES=$((CASES + 1)); PASSED=$((PASSED + 1)); }
fail() { echo "FAIL  $1"; FAILED=$((FAILED + 1)); CASES=$((CASES + 1)); }

# 跑一次判据，把目标项那一行取出来（`GATE item=<name> status=<status> detail=…`）。
run_gate() { # <logdir> <item>
    bash "$GATE" --logs "$1" 2>/dev/null | grep -a "^GATE item=$2 " || true
}

expect_status() { # <case> <line> <status>
    if printf '%s' "$2" | grep -q "status=$3"; then
        pass "$1 → $3"
    else
        fail "$1 期望 status=$3，实际：${2:-<无该行>}"
    fi
}

# —— A 形状对：外层 jar + 内层 fabric-api 模块在同一行 → nest-provider PASS
A="$WORK/a"
mkdir -p "$A"
cat >"$A/load.log" <<'EOS'
LOAD_SIDE artifact=fabric-api-0.92.12+1.20.1.jar class=PARTIAL_LOAD
nested source=fabric-api-0.92.12+1.20.1.jar!/fabric-api-base-0.92.12.jar entries=41
exclusive-prefix-from-mod name=dev/unimute/probe/Thing definedBy=mod:mixinproba
EOS
expect_status "A 嵌套形状正确" "$(run_gate "$A" nest-provider)" PASS
expect_status "A exclusive 两字段齐" "$(run_gate "$A" exclusive-prefix)" PASS

# —— B 只有 `!/` 但没有 fabric-api 模块名 → 必须 ABSENT（上一版这里会 PASS，这就是那条假绿）
B="$WORK/b"
mkdir -p "$B"
cat >"$B/load.log" <<'EOS'
LOAD_SIDE artifact=mixinextras-forge-0.4.1.jar class=PARTIAL_LOAD
nested source=mixinextras-forge-0.4.1.jar!/com/llamalad7/mixinextras/MixinExtrasBootstrap.class
nested source=twelvemonkeys-3.10.1.jar!/com/twelvemonkeys/image/BufferedImageFactory.class
EOS
expect_status "B 有 !/ 但不是嵌套模块当提供者" "$(run_gate "$B" nest-provider)" ABSENT

# —— C 明确「没有任何制品提供 fabric-api-base」→ FAIL
C="$WORK/c"
mkdir -p "$C"
cat >"$C/load.log" <<'EOS'
REFUSED
refusal MOD_DEFECT/DEPENDENCY_MISSING clause=CLS-006 subject=demo detail=没有任何制品提供 fabric-api-base
EOS
expect_status "C 依赖没人提供" "$(run_gate "$C" nest-provider)" FAIL

# —— D exclusive-prefix 行缺 definedBy → ABSENT（字段不全是证据不全）
D="$WORK/d"
mkdir -p "$D"
cat >"$D/load.log" <<'EOS'
exclusive-prefix-from-mod name=dev/unimute/probe/Thing
EOS
expect_status "D exclusive 缺 definedBy" "$(run_gate "$D" exclusive-prefix)" ABSENT

# —— E 空日志：两项都 ABSENT，且脚本退出码为 0（ABSENT 不是失败）
E="$WORK/e"
mkdir -p "$E"
: >"$E/empty.log"
expect_status "E 空日志 nest-provider" "$(run_gate "$E" nest-provider)" ABSENT
expect_status "E 空日志 exclusive-prefix" "$(run_gate "$E" exclusive-prefix)" ABSENT
bash "$GATE" --logs "$E" >/dev/null 2>&1
rc=$?
if [ "$rc" -eq 0 ]; then pass "E 全 ABSENT 时退出码 0"; else fail "E 全 ABSENT 时退出码应为 0，实际 $rc"; fi

# —— F 有 FAIL 项时退出码必须是 1
rc=0
bash "$GATE" --logs "$C" >/dev/null 2>&1 || rc=$?
if [ "$rc" -eq 1 ]; then pass "F 出现 FAIL 时退出码 1"; else fail "F 出现 FAIL 时退出码应为 1，实际 $rc"; fi

# —— G 摘要行与逐项计数一致（三项分开计数，不出总分）
sum=$(bash "$GATE" --logs "$B" 2>/dev/null | grep -a '^GATE summary ' || true)
if printf '%s' "$sum" | grep -qE '^GATE summary pass=[0-9]+ absent=[0-9]+ fail=[0-9]+$'; then
    pass "G 摘要行格式"
else
    fail "G 摘要行缺失或格式不对：${sum:-<无>}"
fi

if [ "$FAILED" -gt 0 ]; then
    echo "RELEASE_GATE_CHECK TEST FAILED=$FAILED cases=$CASES passed=$PASSED"
    exit 1
fi
echo "RELEASE_GATE_CHECK OK cases=$CASES passed=$PASSED"
