#!/usr/bin/env bash
# 断言取用一律 herestring（`grep -q … <<< "$VAR"`），不用 `printf … | grep -q …`：本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 没写完就拿到 EPIPE，管道状态因此非零，一条本该成立的断言会被判成失败（CI 实测 run 50586434505）。
# scripts/lib/judge-vocabulary.sh 的反例用例：**表外类别必须红，而且必须点名那一行**。
#
# 为什么需要它：闸门本身没有反例就等于没验过——一条「只认 PLAN_*」的正则如果写错成
# 「只认表内某几个」，表外值会被当成已知类别计数过去，报表上看起来一切正常。
# 本用例喂四种合成输入（不起 JVM、不碰语料）：
#   good    表内各类（PLAN_OK / NOT_MEASURED / REFUSED_MOD_CONFLICT / NOT_RUN / REFUSED_ENV） → 放行
#   legacy  旧的装载面词 `PASS`                                                  → 拒，点名 a.jar=PASS
#   unknown 记错的类别 `FROBNICATED`                                             → 拒，点名 a.jar=FROBNICATED
#   empty   类别为空                                                             → 拒，点名 a.jar=
#
# 另有两档验「词表与分类器同源」（2026-12-22 补，373 实测 7 行栽在这里）：
#   env     `REFUSED_ENV`（必需依赖落在别的分片）              → 必须放行（修前它不在表里）
#   drift   分类器产了词表没有的类别（拿一份多打一行的副本）    → 必须点名，且真树必须干净
#
# 用法：bash scripts/tests/judge-class-vocabulary.sh
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
LIB="$REPO/scripts/lib/judge-vocabulary.sh"
FAILED=0

pass() { echo "PASS  $1"; }
fail() { echo "FAIL  $1"; FAILED=$((FAILED + 1)); }

[ -f "$LIB" ] || { echo "FAIL  lib 不存在：$LIB"; exit 1; }
# shellcheck source=../lib/judge-vocabulary.sh
. "$LIB"

TMP=$(mktemp -d) || { echo "FAIL  mktemp 失败"; exit 1; }
trap 'rm -rf "$TMP"' EXIT

printf 'artifact\tclass\n' > "$TMP/good.tsv"
printf 'a.jar\tPLAN_OK\nb.jar\tNOT_MEASURED\nc.jar\tREFUSED_MOD_CONFLICT\nd.jar\tNOT_RUN\ne.jar\tREFUSED_ENV\n' >> "$TMP/good.tsv"
printf 'artifact\tclass\n' > "$TMP/legacy.tsv"
printf 'a.jar\tPASS\n' >> "$TMP/legacy.tsv"
printf 'artifact\tclass\n' > "$TMP/unknown.tsv"
printf 'a.jar\tFROBNICATED\n' >> "$TMP/unknown.tsv"
printf 'artifact\tclass\n' > "$TMP/empty.tsv"
printf 'a.jar\t\n' >> "$TMP/empty.tsv"

if judge_corpus_vocabulary_check "$TMP/good.tsv"; then
  pass "表内各类放行（含 REFUSED_ENV）"
else
  fail "表内类别被误拒"
fi

# ---- 词表与分类器同源 ----
# 373 的 7 行：分类器在「必需依赖落在别的分片」时产 `REFUSED_ENV`，词表不认它，
# 于是任何单件撞上 ENVIRONMENT 都被打成 `JUDGE_VOCABULARY_VIOLATION` 并让判分步 exit 3。
# 闸门不许改成「只警告不失败」，所以这里验的是「词表补齐之后，两种结局都还在」：
# ① 正常分类器产出的每一档都在表里；② 分类器多产一档时词表判据必须点名它。
printf 'artifact\tclass\n' > "$TMP/env.tsv"
printf 'a.jar\tREFUSED_ENV\n' >> "$TMP/env.tsv"
if judge_corpus_vocabulary_check "$TMP/env.tsv"; then
  pass "env：REFUSED_ENV 在表内（修前这一条会红，判分步因此 exit 3）"
else
  fail "env：REFUSED_ENV 仍然不在词表里"
fi

if judge_corpus_vocabulary_classifier_drift; then
  pass "drift：仓里的分类器与词表同源（分类器会产的每一档都在表内）"
else
  fail "drift：分类器产得出、词表不认的类别仍在"
fi

printf "\n  printf 'REFUSED_FROBNICATED'\n" > "$TMP/classify-drifted.sh"
cat "$REPO/scripts/lib/judge-classify.sh" >> "$TMP/classify-drifted.sh"
out=$(judge_corpus_vocabulary_classifier_drift "$TMP/classify-drifted.sh" 2>&1)
rc=$?
if [ "$rc" -eq 0 ]; then
  fail "drift：分类器多产一档时词表判据放过去了（闸门形同不存在）"
elif ! grep -q 'class=REFUSED_FROBNICATED' <<< "$out"; then
  fail "drift：报错了但没点名表外那一档（out=$out）"
else
  pass "drift：分类器多产一档时被点名（闸门能自己红）"
fi

# ---- 表外值仍然必须红（补词不等于开闸）----
for case in "legacy:a.jar=PASS" "unknown:a.jar=FROBNICATED" "empty:a.jar="; do
  file=${case%%:*}
  want=${case#*:}
  out=$(judge_corpus_vocabulary_check "$TMP/$file.tsv" 2>&1)
  rc=$?
  if [ "$rc" -eq 0 ]; then
    fail "$file：表外类别被当成已知类别放过去了"
    continue
  fi
  if ! grep -q 'JUDGE_VOCABULARY_VIOLATION' <<< "$out"; then
    fail "$file：报错了但没说清是词表违规（out=$out）"
    continue
  fi
  if ! grep -qF "$want" <<< "$out"; then
    fail "$file：没有点名违规行（want=$want out=$out）"
    continue
  fi
  pass "$file：表外类别被点名拒绝（$want）"
done

if [ "$FAILED" -eq 0 ]; then
  echo "JUDGE_CLASS_VOCABULARY ok cases=7"
  exit 0
fi
echo "JUDGE_CLASS_VOCABULARY failed=$FAILED"
exit 1
