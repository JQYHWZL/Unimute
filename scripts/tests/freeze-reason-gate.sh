#!/usr/bin/env bash
# 断言取用一律 herestring（`grep -q … <<< "$VAR"`），不用 `printf … | grep -q …`：本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 没写完就拿到 EPIPE，管道状态因此非零，一条本该成立的断言会被判成失败（CI 实测 run 50586434505）。
# scripts/freeze-reason-gate.sh 的用例：freeze 的理由**必须在跑 gradle 之前**就有码有话说。
#
# 为什么要有它：ci run 51088096705 的 freeze 作业死在
# `java.lang.IllegalArgumentException: 重算理由不合格`——判据对，说法全缺。而「说法」这类东西
# 最容易在改判据时无声退化（码改了名字、样例没跟着改），所以每一档结局都钉一条：
#
#   blank      空理由                    → rc 2 + FREEZE_REASON_MISSING + 填写样例，**不启动 gradle**
#   spaces     纯空白理由                → 同上（空白等于没填，不许被当成「填过了」）
#   invalid    权威判据拒了这条理由      → rc 3 + FREEZE_REASON_INVALID + 原话 + 填写样例
#   invalid-gbk 同一句话被 JDK 按 GBK 写成 stderr（Windows 上的真实形态）→ 同一档 rc 3，不许退化成 rc 1
#   otherfail  gradle 因别的原因失败     → rc 原样透出，**不许**伪装成理由问题
#   ok         真合格的理由               → rc 0 + FREEZE_REASON_OK
#   default    默认 runner 指向仓里真有的脚本（那个缝不许指向不存在的路径）
#
# 用例不起 JVM、不碰网络、不碰语料：gradle 那一次由 stub 代替（`FREEZE_GRADLE_RUNNER`）。
#
# 用法：bash scripts/tests/freeze-reason-gate.sh
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
GATE="$REPO/scripts/freeze-reason-gate.sh"
FAILED=0

pass() { echo "PASS  $1"; }
fail() { echo "FAIL  $1"; FAILED=$((FAILED + 1)); }

[ -f "$GATE" ] || { echo "FAIL  gate 不存在：$GATE"; exit 1; }
# shellcheck source=../freeze-reason-gate.sh
. "$GATE"

TMP=$(mktemp -d) || { echo "FAIL  mktemp 失败"; exit 1; }
trap 'rm -rf "$TMP"' EXIT

# 三只 stub：把 gradle 那一次的**日志与退出码**喂成三种真实形态。
cat > "$TMP/invalid-reason.sh" <<'STUB'
#!/usr/bin/env bash
echo "GRADLE_ATTEMPT n=1 of=3 log=build/gradle-attempt-1.log"
echo 'Exception in thread "main" java.lang.IllegalArgumentException: 重算理由不合格，拒绝重算: [重算理由必须写出增删改数量（例如「新增 3 项、变更 1 项」），否则无法核对本次改了什么: "arch-audit round3: merges + freeze", 重算理由必须点名受影响的契约条款（CLS-NNN），否则不知道哪条契约被动过: "arch-audit round3: merges + freeze"]'
echo '	at dev.unimute.contract.ContractFreezer.freeze(ContractFreezer.java:101)'
exit 1
STUB
cat > "$TMP/compile-failure.sh" <<'STUB'
#!/usr/bin/env bash
echo "> Task :compileJava FAILED"
echo '* What went wrong:'
echo "Execution failed for task ':compileJava'."
exit 1
STUB
cat > "$TMP/ok.sh" <<'STUB'
#!/usr/bin/env bash
echo "OK: 已重算冻结清单，新增 2 项 / 变更 1 项 / 移除 0 项"
exit 0
STUB
chmod +x "$TMP"/*.sh

run_gate() { # $1 = reason, $2 = runner
  CONTRACT_CHANGE_REASON=$1 FREEZE_GRADLE_RUNNER="bash $2" bash "$GATE" 2>&1
  echo "RC=$?"
}

# ---- blank / spaces ----
out=$(run_gate "" "$TMP/ok.sh")
if [ "$(tail -1 <<< "$out")" = "RC=2" ] && grep -q 'FREEZE_REASON_MISSING' <<< "$out"; then
  pass "blank：空理由带码失败（rc 2）"
else
  fail "blank：空理由没有被带码拒绝（out=$out）"
fi
if grep -q 'CLS-NNN' <<< "$out" && grep -q 'gh workflow run ci.yml' <<< "$out"; then
  pass "blank：说明里写清了要填什么（数量 + CLS-NNN + 下发样例）"
else
  fail "blank：只报了码，没说清要填什么（out=$out）"
fi
if grep -q 'GRADLE_ATTEMPT\|Task :' <<< "$out"; then
  fail "blank：理由为空却还是启动了 gradle（$out）"
else
  pass "blank：没启动 gradle"
fi
out=$(run_gate "   " "$TMP/ok.sh")
if [ "$(tail -1 <<< "$out")" = "RC=2" ] && grep -q 'FREEZE_REASON_MISSING' <<< "$out"; then
  pass "spaces：纯空白理由与空理由同一档（rc 2）"
else
  fail "spaces：纯空白理由被当成了「填过了」（out=$out）"
fi

# ---- invalid：判据说不行，必须是码 + 原话 + 样例 ----
INVALID_REASON="arch-audit round3: merges + freeze"
out=$(run_gate "$INVALID_REASON" "$TMP/invalid-reason.sh")
if [ "$(tail -1 <<< "$out")" = "RC=3" ] && grep -q "FREEZE_REASON_INVALID reason=\"$INVALID_REASON\"" <<< "$out"; then
  pass "invalid：理由被权威判据拒绝时带码失败（rc 3）"
else
  fail "invalid：理由被拒但没带码（out=$out）"
fi
if grep -q '必须写出增删改数量' <<< "$out"; then
  pass "invalid：保留了判据自己的原话（不改写成我们的说法）"
else
  fail "invalid：把判据的原话丢了，读的人只能猜缺哪一条（out=$out）"
fi
if grep -q 'CLS-NNN' <<< "$out"; then
  pass "invalid：附了填写样例"
else
  fail "invalid：没附填写样例（out=$out）"
fi

# ---- invalid（GBK）：判据的原话按平台代码页写出时，分类器不许沉默 ----
# 2026-12-22 本机实测的形态：Windows 上 JDK 把异常消息按 GBK 写进 stderr，按 UTF-8 字节 grep 找不到它，
# 于是同一条不合格理由退化成 rc 1（没有码、没有样例）。这条用例就是钉住那一次。
if ! command -v iconv >/dev/null 2>&1; then
  fail "invalid-gbk：本机没有 iconv，这条用例造不出 GBK 日志（缺口不许被跳过）"
else
  # 日志按 GBK 字节落到一个文件里，stub 原样 `cat` 出来：模拟 Windows 上 JDK 的写出口径。
  printf 'Exception in thread "main" java.lang.IllegalArgumentException: 重算理由不合格，拒绝重算: [重算理由必须写出增删改数量]
'     | iconv -f UTF-8 -t GBK > "$TMP/gbk-message.bin"
  {
    echo '#!/usr/bin/env bash'
    printf 'cat "%s"
' "$TMP/gbk-message.bin"
    printf 'printf "\tat dev.unimute.contract.ContractFreezer.freeze(ContractFreezer.java:101)\n"
'
    echo 'exit 1'
  } > "$TMP/invalid-reason-gbk.sh"
  out=$(run_gate "$INVALID_REASON" "$TMP/invalid-reason-gbk.sh")
  if [ "$(tail -1 <<< "$out")" = "RC=3" ] && grep -q 'FREEZE_REASON_INVALID' <<< "$out"; then
    pass "invalid-gbk：GBK 写出的理由不合格仍是 rc 3（不退化成 rc 1）"
  else
    fail "invalid-gbk：GBK 写出的拒绝被判成了普通失败（out=$out）"
  fi
  if grep -q '必须写出增删改数量' <<< "$out"; then
    pass "invalid-gbk：转码后仍保留了判据原话"
  else
    fail "invalid-gbk：GBK 日志的原话没能读出来（out=$out）"
  fi
fi

# ---- invalid（原话被代码页吃掉）：仍要带码，但不许把乱码当成判据原话 ----
# gradle 转述子进程输出时会把不可映射字节换成 U+FFFD（Windows 实测）。这时 rc 必须是 3，
# 并且那一行要换成「原话被吃掉、原文见日志」的说明，而不是把乱码贴出来冒充证据。
cat > "$TMP/invalid-reason-lossy.sh" <<'STUB'
#!/usr/bin/env bash
printf 'Exception in thread "main" java.lang.IllegalArgumentException: ���
'
printf '	at dev.unimute.contract.ContractFreezer.freeze(ContractFreezer.java:101)
'
exit 1
STUB
out=$(run_gate "$INVALID_REASON" "$TMP/invalid-reason-lossy.sh")
if [ "$(tail -1 <<< "$out")" = "RC=3" ] && grep -q 'FREEZE_REASON_INVALID' <<< "$out"; then
  pass "invalid-lossy：原话被代码页吃掉时仍带码（rc 3）"
else
  fail "invalid-lossy：原话不可读就退化成普通失败（out=$out）"
fi
# 原始 gradle 日志本来就会照原样透出（不吞日志），所以判的是**引用行**：缩进两格、以判据原话自居的那几行，
# 在乱码形态下必须一条都没有，取而代之的是一句「原话被吃掉、原文见日志」。
quoted=$(grep -cE '^  .*IllegalArgumentException' <<< "$out")
if grep -q '已被代码页吃掉' <<< "$out" && [ "$quoted" -eq 0 ]; then
  pass "invalid-lossy：没有把乱码当成判据原话（改印说明 + 原文位置）"
else
  fail "invalid-lossy：乱码被当成证据引用了（quoted=$quoted out=$out）"
fi

# ---- otherfail：非理由类失败不许被分类器吞掉 ----
reason="新增 2 项（contracts/compat.json、records/x.json）、变更 1 项、移除 0 项；影响 CLS-012"
out=$(run_gate "$reason" "$TMP/compile-failure.sh")
if [ "$(tail -1 <<< "$out")" = "RC=1" ] && ! grep -q 'FREEZE_REASON_INVALID' <<< "$out"; then
  pass "otherfail：编译失败原样透出（rc 1），没被伪装成理由问题"
else
  fail "otherfail：分类器把非理由类失败改写掉了（out=$out）"
fi
if grep -q 'compileJava FAILED' <<< "$out"; then
  pass "otherfail：gradle 日志原文保留"
else
  fail "otherfail：gradle 日志被吞（out=$out）"
fi

# ---- ok ----
reason="新增 2 项（contracts/compat.json、records/x.json）、变更 1 项、移除 0 项；影响 CLS-012"
out=$(run_gate "$reason" "$TMP/ok.sh")
if [ "$(tail -1 <<< "$out")" = "RC=0" ] && grep -q 'FREEZE_REASON_OK' <<< "$out"; then
  pass "ok：合格理由重算成功（rc 0）"
else
  fail "ok：合格理由没走通（out=$out）"
fi

# ---- default runner 指向仓里真有的脚本 ----
default_runner=$(FREEZE_GRADLE_RUNNER= bash -c '. "$1"; freeze_reason_runner' _ "$GATE")
runner_path=${default_runner#bash }
if [ -f "$REPO/$runner_path" ]; then
  pass "default：默认 runner 指向仓里真有的脚本（$runner_path）"
else
  fail "default：默认 runner 指向不存在的路径（$default_runner）"
fi

if [ "$FAILED" -eq 0 ]; then
  echo "FREEZE_REASON_GATE ok cases=12"
  exit 0
fi
echo "FREEZE_REASON_GATE failed=$FAILED"
exit 1
