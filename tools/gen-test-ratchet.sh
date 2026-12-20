#!/usr/bin/env bash
# 生成 contracts/test-ratchet.json：测试面的包级棘轮。
#
# 为什么需要它：src/test 下有九百多个文件，其中判据本体与证据夹具逐字节冻在清单里
# （见 TestFreezeSurface#BYTE_FROZEN_PREFIXES），其余按「包 → 文件数 + @Test 方法名集合」
# 登记。没有这一层，收窄冻结面就等于把九百个文件一次性从「看得见改动」变成「没人看」。
#
# 棘轮是单调的：登记的数只能涨。文件数少于登记、或登记过的 @Test 名字在树里消失，都红。
# 新增用例不需要动它；改名/删用例要在冻结笔里更新本文件，并在冻结理由里写清「旧名 → 新名」
# 或「删了哪条、为什么」——机判读不到 PR 正文，理由栏读得到。
#
# 扫描本体在 tools/gen-test-ratchet.py（剥注释 + 认注解后面的 void 方法名），因为原来的
# awk 写法有三个真实漏数形态：注解与方法声明同行、签名跨行、注解参数块跨行（`@CsvSource({…})`
# 是多行常态）。**漏数不报错**，只会让「只许增不许减」对那一整类用例静默失效——所以这里不再
# 用「下一行有没有 void name(」这种行级判据。Python 侧的规则与
# `TestFreezeSurface#testMethodNames` 一致，改一处必须同步另一处。
#
# 用法：bash tools/gen-test-ratchet.sh <repo-root> [输出文件]
set -uo pipefail
if [ $# -lt 1 ]; then
  echo "用法: bash tools/gen-test-ratchet.sh <repo-root> [输出文件]" >&2
  exit 2
fi
HERE=$(cd "$(dirname "$0")" && pwd)
# Windows 上 `python3` 常是应用商店占位符（退出码 49、不执行任何东西），所以逐个试跑一次再定，
# 不许只按 `command -v` 认：占位符也能被找到。
PY=""
for candidate in python python3; do
  if command -v "$candidate" >/dev/null 2>&1 && "$candidate" -c "pass" >/dev/null 2>&1; then
    PY=$(command -v "$candidate")
    break
  fi
done
if [ -z "$PY" ]; then
  echo "需要一个可用的 python（python 或 python3）来生成棘轮" >&2
  exit 2
fi
SCRIPT="$HERE/gen-test-ratchet.py"
# Git-Bash 的 /c/... 形态原生 python 打不开，先用 cygpath 换成 Windows 形态。
if command -v cygpath >/dev/null 2>&1; then
  SCRIPT=$(cygpath -w "$SCRIPT")
fi
exec "$PY" "$SCRIPT" "$@"
