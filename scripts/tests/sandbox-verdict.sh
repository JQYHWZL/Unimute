#!/usr/bin/env bash
# 断言取用一律 herestring（`grep -q … <<< "$VAR"`），不用 `printf … | grep -q …`：本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 没写完就拿到 EPIPE，管道状态因此非零，一条本该成立的断言会被判成失败（CI 实测 run 50586434505）。
# scripts/lib/verdict.sh 的正反两面：**拒绝与崩溃不许同形**。
#
# 为什么需要它：`EXIT_REFUSED=1` 与 JVM 未捕获崩溃的默认退出码是同一个数。旧脚本看退出码归因，
# 于是「带码拒绝」和「我们崩了」在报表上是同一个 `REFUSED`——真实教训：classpath 写错时
# 13 件制品全部 exit=1 且零 refusal 行，那个分布与「13 件全部被拒」一模一样。
#
# 本用例只喂合成日志（不起 JVM、不碰沙箱），每条日志对应一种真实形态：
#   A 拒绝：有 `REFUSED` + 逐条 `refusal <类别>/<码> …`          → REFUSED，且**不**出现「没跑起来」
#   B 崩溃：只有 `Exception in thread "main"` 首帧、零判决行      → CRASHED，且**不**出现 REFUSED
#   C 没跑起来：零判决行、零崩溃、零进度行（classpath 写错）      → DID_NOT_RUN，打印命令行/退出码/stderr 首行
#   D 正常：`PASS` + 进度行 + 退出码 0                            → RAN
#   E 参数错：零判决行 + 退出码 2                                 → USAGE（不是拒绝，也不是没跑起来）
#
# 用法：bash scripts/tests/sandbox-verdict.sh
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
LIB="$REPO/scripts/lib/verdict.sh"
FAILED=0
CASES=0
PASSED=0

pass() { echo "PASS  $1"; CASES=$((CASES + 1)); PASSED=$((PASSED + 1)); }
fail() { echo "FAIL  $1"; FAILED=$((FAILED + 1)); CASES=$((CASES + 1)); }

WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

# 一次调用把 lib 的两条入口都跑出来：`fields` 是归因结果，`report` 是给人看的那几行。
run_case() {
    local log=$1 exit_code=$2 recipe=$3
    bash -c '
        . "$1"
        unimute_verdict "$2" "$3"
        unimute_no_judgement_report "$2" "$3" "$4" "$5"
    ' _ "$LIB" "$log" "$exit_code" "$recipe" "$log.stderr"
}

expect_has() { # <name> <text> <needle>
    if grep -qF -- "$3" <<< "$2"; then pass "$1 含「$3」"; else fail "$1 缺「$3」（实际：$2）"; fi
}
expect_lacks() { # <name> <text> <needle>
    if grep -qF -- "$3" <<< "$2"; then fail "$1 不该含「$3」（实际：$2）"; else pass "$1 不含「$3」"; fi
}

# 契约 §3.1 的形态判据：每条 `refusal` 明细必须带 code= / clause= / subject= / reason= / detail=，
# 顺序固定、值非空。**缺段按解析失败处理**——空串与「这一格没有」在报表里长得一样，所以这里不替它补。
# 这一条是「判据不许迎合代码」的落点：旧形态（桶/码 clause subject detail，缺 code= 与 reason=）在这里必红。
refusal_shape_problems() { # <log>
    grep -a '^refusal ' "$1" 2>/dev/null | awk '
        BEGIN { split("code= clause= subject= reason= detail=", cells, " ") }
        {
            line = $0
            prev = 0
            for (i = 1; i <= 5; i++) {
                pos = index(line, " " cells[i])
                if (pos == 0) { printf "缺 %s｜%s\n", cells[i], line; next }
                if (pos <= prev) { printf "顺序错 %s｜%s\n", cells[i], line; next }
                prev = pos
                rest = substr(line, pos + length(cells[i]) + 1)
                if (rest == "" || substr(rest, 1, 1) == " ") { printf "空值 %s｜%s\n", cells[i], line; next }
            }
        }'
}

expect_refusal_shape_ok() { # <name> <log>
    local problems
    problems=$(refusal_shape_problems "$2")
    if [ -z "$problems" ]; then
        pass "$1 拒绝行五格齐全（契约 §3.1）"
    else
        fail "$1 拒绝行形态不合契约：$problems"
    fi
}

# —— A 拒绝：判决行在 stdout，退出码 1（与崩溃同码），必须按判决行归因。
A="$WORK/refused.log"
cat >"$A" <<'EOS'
UNIMUTE_PROGRESS step=CONVERT mod=demo
REFUSED
refusal MOD_DEFECT/MOD_METADATA_MISSING code=MOD_METADATA_MISSING clause=CLS-006 subject=demo.jar#/version reason=这个模组没有加载器能读懂的描述文件，因此装不上；这是模组本身的问题，请向该模组作者报告。 detail=fabric.mod.json 缺 version
tally CAPABILITY_GAP=0 LOADER_SELF_DEFECT=0 LOADER_DEFECT=0 MOD_DEFECT=1 MOD_CONFLICT=0 total=1
EOS
: >"$A.stderr"
printf '%s\n' "$REPO/tools/java -cp cp dev.unimute.boot.BootMain run --entry-jar dist/x.jar" >"$WORK/a.recipe"
out=$(run_case "$A" 1 "$WORK/a.recipe")
expect_has "A 拒绝" "$out" "verdict=REFUSED"
expect_has "A 拒绝" "$out" "judgement=refused"
expect_has "A 拒绝" "$out" "refusal=MOD_METADATA_MISSING"
expect_lacks "A 拒绝" "$out" "没跑起来"
expect_lacks "A 拒绝" "$out" "NO_JUDGEMENT"
# 契约 §3.1：这一行必须五格齐全。取码只认 code= 那一格（行头是同一个码的另一个视角）。
expect_refusal_shape_ok "A 拒绝" "$A"

# —— B 崩溃：JVM 未捕获异常，退出码同为 1，但零判决行 → 崩了，不是拒绝。
B="$WORK/crashed.log"
cat >"$B" <<'EOS'
UNIMUTE_PROGRESS step=CONVERT mod=demo
Exception in thread "main" java.lang.NullPointerException: Cannot invoke "java.net.URL.getPath()" because "location" is null
	at dev.unimute.boot.UnimuteEntry.asmVersion(UnimuteEntry.java:113)
EOS
printf 'Exception in thread "main" java.lang.NullPointerException: location is null\n' >"$B.stderr"
printf '%s\n' "$REPO/tools/java -cp cp dev.unimute.boot.BootMain run --entry-jar dist/x.jar" >"$WORK/b.recipe"
out=$(run_case "$B" 1 "$WORK/b.recipe")
expect_has "B 崩溃" "$out" "verdict=CRASHED"
expect_has "B 崩溃" "$out" "crash=main"
expect_has "B 崩溃" "$out" "没跑起来"
expect_lacks "B 崩溃" "$out" "verdict=REFUSED"
expect_lacks "B 崩溃" "$out" "judgement=refused"

# —— C 没跑起来：零判决行、零崩溃、零进度行（classpath 写错就是这个形态）。
C="$WORK/did-not-run.log"
printf 'SANDBOX_JAVA java=/d/jdk/bin/java source=JAVA_HOME\n' >"$C"
printf 'Error: Could not find or load main class dev.unimute.boot.BootMain\n' >"$C.stderr"
printf '%s\n' "$REPO/tools/java -cp build/classes/java/main dev.unimute.boot.BootMain run --meta meta" >"$WORK/c.recipe"
out=$(run_case "$C" 1 "$WORK/c.recipe")
expect_has "C 没跑起来" "$out" "verdict=DID_NOT_RUN"
expect_has "C 没跑起来" "$out" "judgement=none"
expect_has "C 没跑起来" "$out" "没跑起来"
expect_has "C 没跑起来" "$out" "Could not find or load main class"
expect_has "C 没跑起来" "$out" "command: "
expect_has "C 没跑起来" "$out" "exit:    1"
expect_lacks "C 没跑起来" "$out" "verdict=REFUSED"

# —— D 正常：PASS 判决行 + 进度行 + 退出码 0。
D="$WORK/ran.log"
cat >"$D" <<'EOS'
UNIMUTE_PROGRESS step=BOOT
PASS demo.jar mods=demo
Created: 256x256x4 minecraft:textures/atlas/blocks.png-atlas
Preparing spawn area: 97%
EOS
: >"$D.stderr"
out=$(run_case "$D" 0 "$WORK/d.recipe")
expect_has "D 正常" "$out" "verdict=RAN"
expect_has "D 正常" "$out" "judgement=pass"
expect_lacks "D 正常" "$out" "没跑起来"

# —— E 参数错：零判决行、退出码 2。参数错是我们这一侧的判决，不是制品被拒，也不是「没跑起来」。
E="$WORK/usage.log"
printf 'usage: java -cp <classpath> dev.unimute.host.LoaderMain <hostJar> [<modJar>...]\n' >"$E"
printf 'missing host jar: 参数错\n' >"$E.stderr"
out=$(run_case "$E" 2 "$WORK/e.recipe")
expect_has "E 参数错" "$out" "verdict=USAGE"
expect_lacks "E 参数错" "$out" "verdict=REFUSED"

# —— F 判决行优先级：逐件 `PASS` 之后 `--strict` 打出的 `REFUSED strict: …` 才是判决。
# `--strict` **只加行**：它加自己的汇总行，逐条明细仍是契约 §3.1 那一套（此前它是另一套形态：
# `refusal STRICT/码 subject= detail=`，缺 clause= 与 reason=，而闸门把这一套钉成了期望值）。
F="$WORK/strict.log"
cat >"$F" <<'EOS'
PASS demo.jar mods=demo
REFUSED strict: 1 条能力缺口（--strict）
refusal STRICT/UNMAPPED_DECLARATIONS code=UNMAPPED_DECLARATIONS clause=CLS-006 subject=demo reason=这个模组有一些声明，加载器还没能承接；游戏可以继续，那几项声明不会生效。 detail=accessWidener artifact=demo.jar
EOS
: >"$F.stderr"
out=$(run_case "$F" 1 "$WORK/f.recipe")
expect_has "F strict" "$out" "verdict=REFUSED"
expect_has "F strict" "$out" "refusal=UNMAPPED_DECLARATIONS"
expect_lacks "F strict" "$out" "没跑起来"
expect_refusal_shape_ok "F strict" "$F"

# —— G 崩溃报告形态：没有 main 异常，只有原版崩在渲染线程留下的那一行，同样不许记成拒绝。
G="$WORK/game-crash.log"
cat >"$G" <<'EOS'
UNIMUTE_PROGRESS step=BOOT
#@!@# Game crashed! Crash report saved to: ./crash-reports/crash-2026-12-12_01.00.00-client.txt
EOS
: >"$G.stderr"
out=$(run_case "$G" 1 "$WORK/g.recipe")
expect_has "G 游戏崩溃" "$out" "verdict=CRASHED"
expect_has "G 游戏崩溃" "$out" "crash=game"
expect_lacks "G 游戏崩溃" "$out" "verdict=REFUSED"

# —— H 目标式停止：`STOP_GOAL` 是一个判决（不是「没判决」）。进世界 + 够刻数后我们主动停，
# 退出码是 6（EXIT_GOAL）。这一条守的是「healthy 客户端默认结局是 judgement=none」那个坑：
# 没有它，`stop=goal` 与 `stop=deadline` 在报表上又会长得一样。
H="$WORK/goal.log"
cat >"$H" <<'EOS'
UNIMUTE_PROGRESS step=BOOT outcome=success handover=title-screen
Preparing spawn area: 0%
Preparing spawn area: 62%
Preparing spawn area: 95%
[18:52:18] [Server thread/INFO]: Player joined the game
[18:52:48] [Render thread/INFO]: client-tick point=END_CLIENT_TICK dispatched=0 hooks=0 unresolved=0 failures=0 n=2397
STOP_GOAL reached=world-ticks:20 ticks=2397 after=100s note=进世界并累计走够 20 个客户端刻之后主动停；停点之后的运行本次未观察
EOS
# atlas 一轮是 12 条（判据口径），少一条 `unimute_handover_ok` 就不成立、verdict 会掉成 UNKNOWN_STOP。
for i in $(seq 1 12); do echo "Created: 256x256x4 minecraft:textures/atlas/atlas$i.png-atlas" >>"$H"; done
: >"$H.stderr"
out=$(run_case "$H" 6 "$WORK/h.recipe")
expect_has "H 目标达成" "$out" "judgement=goal"
expect_has "H 目标达成" "$out" "verdict=RAN_HANDOVER"
expect_has "H 目标达成" "$out" "JUDGEMENT goal"
expect_lacks "H 目标达成" "$out" "NO_JUDGEMENT"
expect_lacks "H 目标达成" "$out" "judgement=none"

# —— I 超时：同样进了世界、同样是 RAN_HANDOVER，但**没有** STOP_GOAL → 判决必须是 none。
# 与 H 唯一的变量就是有没有那一行：夹具要能证明 `goal` 不是「凡走过路过都算」。
I="$WORK/deadline.log"
cat >"$I" <<'EOS'
UNIMUTE_PROGRESS step=BOOT outcome=success handover=title-screen
Preparing spawn area: 0%
Preparing spawn area: 62%
Preparing spawn area: 95%
[18:52:18] [Server thread/INFO]: Player joined the game
[18:52:48] [Render thread/INFO]: client-tick point=END_CLIENT_TICK dispatched=0 hooks=0 unresolved=0 failures=0 n=2397
EOS
for i in $(seq 1 12); do echo "Created: 256x256x4 minecraft:textures/atlas/atlas$i.png-atlas" >>"$I"; done
: >"$I.stderr"
out=$(run_case "$I" 4 "$WORK/i.recipe")
expect_has "I 超时无目标" "$out" "judgement=none"
expect_has "I 超时无目标" "$out" "verdict=RAN_HANDOVER"
expect_has "I 超时无目标" "$out" "NO_JUDGEMENT"

# —— J 次序：拒绝永远压过 goal。没有这一条，一次「先拒绝再停」的启动会被记成 phase-ok。
J="$WORK/refused-after-goal.log"
cat >"$J" <<'EOS'
STOP_GOAL reached=world-ticks:20 ticks=2397 after=100s note=停点之后的运行本次未观察
REFUSED
refusal LOADER_DEFECT/TRACE_INVALID code=TRACE_INVALID clause=CLS-010 subject=demo.jar reason=装载期的证据链不成立 detail=装载期证据不足
EOS
: >"$J.stderr"
out=$(run_case "$J" 1 "$WORK/j.recipe")
expect_has "J 拒绝压过 goal" "$out" "judgement=refused"
expect_has "J 拒绝压过 goal" "$out" "verdict=REFUSED"
expect_lacks "J 拒绝压过 goal" "$out" "judgement=goal"
expect_refusal_shape_ok "J 拒绝压过 goal" "$J"

# —— K 带日志前缀的引导链拒绝：经 `[STDOUT]`/时间戳转一手的日志里，判决词不在行首。
# 2026-12-17 实测缺陷：同一份日志里有 `UNIMUTE_LAUNCH_REFUSED code=GAME_MAIN_THREW …`，
# 旧正则 `^` 锚定认不出来 → 一条**有判决行的拒绝**被记成 `UNKNOWN_STOP`（「没判决」）。
K="$WORK/prefixed-refusal.log"
cat >"$K" <<'EOS'
[20:01:02] [main/INFO]: UNIMUTE_PROGRESS step=CONVERT mod=demo
[STDOUT] UNIMUTE_LAUNCH_REFUSED code=GAME_MAIN_THREW detail=GAME_MAIN_THREW: java.lang.IncompatibleClassChangeError
EOS
: >"$K.stderr"
out=$(run_case "$K" 1 "$WORK/k.recipe")
expect_has "K 前缀拒绝" "$out" "verdict=REFUSED"
expect_has "K 前缀拒绝" "$out" "judgement=refused"
expect_has "K 前缀拒绝" "$out" "refusal=GAME_MAIN_THREW"
expect_lacks "K 前缀拒绝" "$out" "UNKNOWN_STOP"

# —— L 反方向：有进度证据但**零判决行**的，仍必须是「跑到一半停住」而不是拒绝。
# 两条一起才有意义：只做 K 的话，把 `UNKNOWN_STOP` 整段删掉也能让 K 通过。
L="$WORK/evidence-no-judgement.log"
cat >"$L" <<'EOS'
[20:01:02] [main/INFO]: Created: 512x512x4 minecraft:textures/atlas/blocks.png-atlas
[20:01:03] [main/INFO]: Preparing spawn area: 12%
[20:01:04] [main/INFO]: Preparing spawn area: 96%
EOS
: >"$L.stderr"
out=$(run_case "$L" 5 "$WORK/l.recipe")
expect_has "L 有证据零判决" "$out" "verdict=UNKNOWN_STOP"
expect_has "L 有证据零判决" "$out" "judgement=none"
expect_lacks "L 有证据零判决" "$out" "verdict=REFUSED"

# —— M 缺段就是解析失败：一条少写一格的拒绝行**不许**被当成合格明细放过。
# 这一条是 A/F/J 三条正例的对价：只做正例时，把形态判据整段删掉也能让那三条通过。
M="$WORK/truncated-refusal.log"
cat >"$M" <<'EOS'
REFUSED
refusal MOD_DEFECT/MOD_METADATA_MISSING code=MOD_METADATA_MISSING clause=CLS-006 reason=描述文件没读懂 detail=fabric.mod.json 缺 version
EOS
: >"$M.stderr"
out=$(run_case "$M" 1 "$WORK/m.recipe")
# 判决本身仍认得出（它有 code=）：少的那一格不该把一条真拒绝吞成「没跑起来」。
expect_has "M 缺段" "$out" "verdict=REFUSED"
if [ -n "$(refusal_shape_problems "$M")" ]; then
    pass "M 缺段 形态判据报出了缺的那一格：$(refusal_shape_problems "$M" | head -1)"
else
    fail "M 缺段 少写 subject= 的行被判成了合格明细：判据在迎合代码"
fi
# 反方向：把缺的那一格补回去，同一条判据必须放行——否则「报红」可能只是因为判据恒真。
M2="$WORK/complete-refusal.log"
cat >"$M2" <<'EOS'
REFUSED
refusal MOD_DEFECT/MOD_METADATA_MISSING code=MOD_METADATA_MISSING clause=CLS-006 subject=demo.jar reason=描述文件没读懂 detail=fabric.mod.json 缺 version
EOS
if [ -z "$(refusal_shape_problems "$M2")" ]; then
    pass "M 缺段 补上 subject= 之后同一判据放行"
else
    fail "M 缺段 补齐后仍被判红，说明判据恒真：$(refusal_shape_problems "$M2")"
fi

if [ "$FAILED" -gt 0 ]; then
    echo "SANDBOX_VERDICT TEST FAILED=$FAILED cases=$CASES passed=$PASSED"
    exit 1
fi
echo "SANDBOX_VERDICT OK cases=$CASES passed=$PASSED"
