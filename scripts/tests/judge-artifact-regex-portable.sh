#!/usr/bin/env bash
# 断言取用一律 herestring（`grep -q … <<< "$VAR"`），不用 `printf … | grep -q …`：本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 没写完就拿到 EPIPE，管道状态因此非零，一条本该成立的断言会被判成失败（CI 实测 run 50586434505）。
# `scripts/mod-matrix-judge.py` 里那条**被 Java 读**的逐件行正则：必须是两种方言都认的写法。
#
# 事故（ci run 51088096705）：`ARTIFACT_LINE_RE` 写成 `(?P<name>…)`——Python 的具名组方言，
# Java 只认 `(?<name>…)`。Java 侧的 `ArtifactLinePrefixTest#theMatrixJudgeReadsTheNewSummaryPrefix`
# 把它取出来 `Pattern.compile` 一次，于是红在 `PatternSyntaxException: Unknown inline modifier`。
# 只改一侧就会永远有一侧红：Python 不认 `(?<`，Java 不认 `(?P<`。所以判据是「**两边都编译得通、
# 且都在真实摘要行上命中同一组值**」，而这条判据要能自己红——所以下面用**旧写法**做负例。
#
# 这一条与 Java 侧那条用例分工：Java 侧证明「Java 能编译、能命中」，本脚本证明「Python 也能编译、
# 能命中」，并且拦下任一家的具名组写法（只验一边等于没验：真正坏掉的正是另一边）。
#
# 用法：bash scripts/tests/judge-artifact-regex-portable.sh
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
JUDGE="$REPO/scripts/mod-matrix-judge.py"
FAILED=0

pass() { echo "PASS  $1"; }
fail() { echo "FAIL  $1"; FAILED=$((FAILED + 1)); }

# `command -v python3` 不算「有 python」：Windows 上那是 Microsoft Store 的占位程序，
# 存在、可执行、**什么都不输出**（本机实测）。所以要真跑一句再认。
PY=
for candidate in python3 python; do
  found=$(command -v "$candidate" 2>/dev/null || true)
  [ -n "$found" ] || continue
  if [ "$("$found" -c 'print("ok")' 2>/dev/null)" = "ok" ]; then
    PY=$found
    break
  fi
done
if [ -z "$PY" ]; then
  echo "FAIL  没有可用的 python（这条用例要真的用 Python 方言编译一次，不能只做文本比对）"
  exit 1
fi
[ -f "$JUDGE" ] || { echo "FAIL  找不到 $JUDGE"; exit 1; }

# 从判分脚本里取出正则原文——与 Java 侧那条用例用同一条抽取规则（同一个字面量，两个方言各编译一次）。
regex=$(sed -n 's/^ARTIFACT_LINE_RE = re\.compile(r"\(.*\)")$/\1/p' "$JUDGE" | head -1)
if [ -z "$regex" ]; then
  echo "FAIL  判分脚本里找不到 ARTIFACT_LINE_RE 的单行字面量（抽取规则变了，先对齐两侧）"
  exit 1
fi

# 方言探针：$1 = 正则原文。返回 0 表示「两边都认的写法」。
portable() {
  local text=$1
  # Python 具名组 `(?P<x>` 与 Java 具名组 `(?<x>` 都不能出现；`(?<=` / `(?<!` 是两种方言共有的 lookbehind，不算。
  if grep -qF '(?P<' <<< "$text"; then
    echo "    Python 具名组 (?P<…> 是 Java 不认的方言"
    return 1
  fi
  if grep -qE '\(\?<[A-Za-z]' <<< "$text"; then
    echo "    Java 具名组 (?<…> 是 Python 不认的方言"
    return 1
  fi
  return 0
}

if portable "$regex"; then
  pass "方言：不是任何一家的具名组写法（$regex）"
else
  fail "方言：写成了别家语言的方言——一边编译得通、另一边必红"
fi

# 真编译一次 + 在真实摘要行上取组：`?` 之后的次序就是字段次序（Java 侧读的是同一次序）。
out=$("$PY" - "$regex" <<'PY' 2>&1
import re, sys
pattern = re.compile(sys.argv[1])
line = "artifact-summary mod=c2me-fabric-mc1.20.1-0.2.0+alpha.11.18.jar gaps=3 verdict=PARTIALLY_EFFECTIVE"
hit = pattern.match(line)
if hit is None:
    print("MISS")
    sys.exit(1)
print("GROUPS name=%s gaps=%s verdict=%s" % (hit.group(1), hit.group(2), hit.group(3)))
PY
)
if grep -q 'GROUPS name=c2me-fabric-mc1.20.1-0.2.0+alpha.11.18.jar gaps=3 verdict=PARTIALLY_EFFECTIVE' <<< "$out"; then
  pass "Python：真编译得通，且在真实摘要行上取到三个字段"
else
  fail "Python：编译或取组失败（out=$out）"
fi

# 负例：旧写法必须被同一条判据拦下——否则这道闸门只是「恰好这一次通过」。
legacy='^artifact-summary mod=(?P<name>.+?) gaps=(?P<gaps>\d+) verdict=(?P<verdict>[A-Z_]+)'
if portable "$legacy"; then
  fail "负例：Python 具名组旧写法被放行了（判据形同不存在）"
else
  pass "负例：Python 具名组旧写法被拦下"
fi
# 负例的**前提**：那种写法在 Python 里是合法的——所以它在 Java 侧红，是方言问题，不是笔误。
# 前提不成立就说明本用例在验别的病，要停下来看，不许当通过。
if "$PY" -c "import re,sys; re.compile(sys.argv[1])" "$legacy" >/dev/null 2>&1; then
  pass "负例前提：旧写法 Python 认、Java 不认（所以「只验一边」必然放过它）"
else
  fail "负例前提失效：本机 python 编译不了自己的具名组方言（用例假设变了）"
fi

if [ "$FAILED" -eq 0 ]; then
  echo "JUDGE_ARTIFACT_REGEX ok cases=4"
  exit 0
fi
echo "JUDGE_ARTIFACT_REGEX failed=$FAILED"
exit 1
