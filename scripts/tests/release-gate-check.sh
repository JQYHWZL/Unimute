#!/usr/bin/env bash
# 断言取用一律 herestring（`grep -q … <<< "$VAR"`），不用 `printf … | grep -q …`：本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 没写完就拿到 EPIPE，管道状态因此非零，一条本该成立的断言会被判成失败（CI 实测 run 50586434505）。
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
    if grep -q "status=$3" <<< "$2"; then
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

# —— J 产品说明文字里出现 `NoSuchMethodError` 这个词 → 不许判 FAIL ——
# 这是 UNIM-172 实测的假 FAIL：`host/patch/HostPatches.java:31` 那行说明写着
# 「…需要它们的模组会在链接期撞 NoSuchMethodError」，旧版按关键词把它当成运行期链接失败。
J="$WORK/j"
mkdir -p "$J"
cat >"$J/load.log" <<'EOS'
MEMBER_RENAMED owner=class_1234 name=a->field_1
UNIMUTE_MEMBER_PROBE ok side=client value=7
static-member-patch unavailable code=STATIC_MEMBER_PATCH_UNAVAILABLE table-rows=12 donors=absent note=表里有 12 行要补，但本次分发没带 donor 产物（META-INF/unimute-patch-donors.properties 不在）：这些成员一个都不会长出来，需要它们的模组会在链接期撞 NoSuchMethodError
EOS
expect_status "J 说明文字里的 NoSuchMethodError 不算异常" "$(run_gate "$J" p5-readback)" PASS

# —— K 真实异常（java.lang 完整头 + 栈帧）→ 必须 FAIL ——
# 真实日志的栈帧以制表符缩进，这里用空格等价表示（判据只要求 `at ` 前有空白）。
K="$WORK/k"
mkdir -p "$K"
cat >"$K/load.log" <<'EOS'
MEMBER_RENAMED owner=class_1234 name=a->field_1
UNIMUTE_MEMBER_PROBE ok side=client value=7
Exception in thread "main" java.lang.NoSuchFieldError: field_1
  at com.example.examplemod.Thing.<clinit>(Thing.java:12)
EOS
expect_status "K java.lang 完整异常头 + 栈帧" "$(run_gate "$K" p5-readback)" FAIL

# —— K2 裸异常头（无 java.lang 前缀）但有栈帧 → 也必须 FAIL ——
K2="$WORK/k2"
mkdir -p "$K2"
cat >"$K2/load.log" <<'EOS'
NoSuchMethodError: 'void com.example.examplemod.Thing.tick()'
  at com.example.examplemod.Thing.tick(Thing.java:30)
EOS
expect_status "K2 裸异常头 + 栈帧" "$(run_gate "$K2" p5-readback)" FAIL

# —— A2 产品真实形状：`!/` 之后还有一层 `META-INF/jars/`（UNIM-172 那一发的原行）→ 必须 PASS
#    只要求 `X.jar!/fabric-api*.jar` 的那一版在这里会判 ABSENT，也就是把真证据判掉（假红）。
A2="$WORK/a2"
mkdir -p "$A2"
cat >"$A2/load.log" <<'EOS'
modclass mod=fabric-api-base artifact=fabric-api-0.92.12+1.20.1.jar!/META-INF/jars/fabric-api-base-0.92.12.jar container=fabric-api-0.92.12+1.20.1.jar!/META-INF/jars/fabric-api-base-0.92.12.jar set=own classes=14 entrypoint=- present=none
EOS
expect_status "A2 真实形状（!/ + META-INF/jars/）" "$(run_gate "$A2" nest-provider)" PASS

# —— A3 合法嵌套但不是提供者：BadOptimizations 的 `jarjar` 嵌套（同一发原行）→ ABSENT。
#    旧版 `grep 'jar!/'` 正是拿这一行判 PASS 的，也就是假绿；这里同时钉住「不许把形状当通过」。
A3="$WORK/a3"
mkdir -p "$A3"
cat >"$A3/load.log" <<'EOS'
modclass mod=badoptimizations artifact=BadOptimizations-3.0.1-1.20.1.jar container=BadOptimizations-3.0.1-1.20.1.jar+BadOptimizations-3.0.1-1.20.1.jar!/META-INF/jarjar/mixinextras-forge-0.2.1.jar set=own classes=87 entrypoint=me.thosea.bado
EOS
expect_status "A3 合法嵌套但不是 fabric-api 提供者" "$(run_gate "$A3" nest-provider)" ABSENT

# —— H 第 2 项：日志里明确有 MixinExtras 载体、但没有任何 `@com.llamalad7.mixinextras.` 带码行 →
#    ABSENT，但 detail 必须按日志说「在装载里」，不许写「没有这个制品」（两者读者要做的事不同）。
H="$WORK/h"
mkdir -p "$H"
cat >"$H/load.log" <<'EOS'
modclass mod=com_github_llamalad7_mixinextras artifact=BadOptimizations-3.0.1-1.20.1.jar!/META-INF/jars/mixinextras-fabric-0.2.1.jar container=BadOptimizations-3.0.1-1.20.1.jar!/META-INF/jars/mixinextras-fabric-0.2.1.jar set=own classes=105 entrypoint=- present=none
injection applied=4 located=4 refused=0 classes=105
EOS
h_line=$(run_gate "$H" mixinextras)
expect_status "H 有载体、无带码行" "$h_line" ABSENT
if grep -q 'MixinExtras 在本次装载里' <<< "$h_line"; then
    pass "H detail 按日志说「在装载里」"
else
    fail "H detail 与日志不符：${h_line:-<无该行>}"
fi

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
if grep -qE '^GATE summary pass=[0-9]+ absent=[0-9]+ fail=[0-9]+$' <<< "$sum"; then
    pass "G 摘要行格式"
else
    fail "G 摘要行缺失或格式不对：${sum:-<无>}"
fi

if [ "$FAILED" -gt 0 ]; then
    echo "RELEASE_GATE_CHECK TEST FAILED=$FAILED cases=$CASES passed=$PASSED"
    exit 1
fi
echo "RELEASE_GATE_CHECK OK cases=$CASES passed=$PASSED"
