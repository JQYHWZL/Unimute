#!/usr/bin/env bash
# 断言取用一律 herestring（`grep -q … <<< "$VAR"`），不用 `printf … | grep -q …`：本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 没写完就拿到 EPIPE，管道状态因此非零，一条本该成立的断言会被判成失败（CI 实测 run 50586434505）。
# 判定面的**封闭词表**：类别只用 PLAN_OK / PLAN_PARTIAL / REFUSED_* / NOT_RUN / NOT_MEASURED。
#
# 为什么要有它：`PASS` 一度同时指「计划算得出来」和「装上了且零缺口」两件事，
# 同一批生态在计划面报 PASS 30、在装载面报 PASS 1，读者以为都是「通过了」（2026-12-12）。
# 词表之外的值一律红，并把那一行点名——被当成已知类别计数过去的表外值，等于这个位置没有检查。
#
# `judge_corpus_vocabulary_check`：返回 0 表示全部在表内；否则把违规行打到 stderr 并返回 1。
# `judge_corpus_vocabulary_self_test`：反例自测（喂 PASS / FROBNICATED / 空类别），
#   不通过就返回 1。judge-corpus.sh 每次运行都会先跑它——闸门本身也要被验过。

# `REFUSED_ENV`（必需依赖落在别的分片：安装侧临界，不是我们的债）在 2026-12-22 之前**不在表里**，
# 而 `judge-classify.sh` 的 `ENVIRONMENT` 那一支一直在产它——单件判分撞上这一档就被判成
# `JUDGE_VOCABULARY_VIOLATION` 并让判分步 exit 3（373 实测 7 行，产物靠 `always()` 才拿到）。
# 补词不是「放宽闸门」：它让词表与分类器说的同一件事，而「表外值一律红」的判据一个字没动。
# 再往下那一条 `judge_corpus_vocabulary_classifier_drift` 就是防这个缝再裂开。
JUDGE_VOCABULARY_ALLOWED_RE='^(PLAN_OK|PLAN_PARTIAL|REFUSED_OURS|REFUSED_ENV|REFUSED_MOD_CONFLICT|REFUSED_MOD_DEPENDENCY|REFUSED_MOD_DEFECT|NOT_RUN|NOT_MEASURED)$'

# $@ = summary tsv 文件（可多个）。表头以 # 开头的行不算数据行。
judge_corpus_vocabulary_check() {
  local file bad rc=0
  for file in "$@"; do
    [ -f "$file" ] || continue
    bad=$(awk -F'\t' -v re="$JUDGE_VOCABULARY_ALLOWED_RE" '
      /^#/ { next }
      NR == 1 { next }
      $2 !~ re { printf "%s=%s ", $1, $2 }' "$file")
    if [ -n "$bad" ]; then
      echo "JUDGE_VOCABULARY_VIOLATION file=$(basename "$file") rows=$bad" >&2
      rc=1
    fi
  done
  return "$rc"
}

# 词表与分类器**同源**：`judge-classify.sh` 里 `printf '<类别>'` 出现过的每一个值，都必须在上面那张表里。
#
# 为什么要有这条判据：词表与分类器是两份文件，`REFUSED_ENV` 就是从这个缝里掉出去的——
# 分类器产它、词表不认它，于是「任何撞上 ENVIRONMENT 的单件被判成词表违规」。这形态最贵的地方在于
# 它在报表上长得像「零违规」：闸门红了，但红的原因被读成「输入有问题」而不是「词表只有一半」。
#
# 只验一个方向（分类器 → 词表）。反方向（词表里有、分类器从不产）不在这里判：`summary.tsv` 的
# 类别列不止一个产出者（`acceptance-ci-report.sh` 会补 `NOT_MEASURED` 行），拿分类器单文件反推它会误报。
JUDGE_VOCABULARY_CLASSIFIER_LIB="${BASH_SOURCE[0]%/*}/judge-classify.sh"

# $1 = 分类器源码路径（默认本目录的 judge-classify.sh）。返回 0 表示词表覆盖了分类器能产的所有类别。
judge_corpus_vocabulary_classifier_drift() {
  local source=${1:-$JUDGE_VOCABULARY_CLASSIFIER_LIB} value drift=0
  if [ ! -f "$source" ]; then
    echo "JUDGE_VOCABULARY_CLASSIFIER_DRIFT source=missing path=$source" >&2
    return 1
  fi
  while read -r value; do
    [ -n "$value" ] || continue
    if ! grep -qE "$JUDGE_VOCABULARY_ALLOWED_RE" <<< "$value"; then
      echo "JUDGE_VOCABULARY_CLASSIFIER_DRIFT class=$value source=$(basename "$source") why=分类器会产出它、词表不认它（表外值会让判分步 exit 3）" >&2
      drift=1
    fi
  done < <(grep -oE "printf '(PLAN_[A-Z_]+|REFUSED_[A-Z_]+|NOT_[A-Z_]+)'" "$source"              | sed "s/printf '//;s/'$//" | sort -u)
  return "$drift"
}

# 反例自测：三条坏输入必须被拒（且点名那一行），一条好输入必须被放行。
judge_corpus_vocabulary_self_test() {
  local dir rc=0 out
  dir=$(mktemp -d) || { echo "VOCAB_SELFTEST failed reason=mktemp" >&2; return 1; }
  printf 'artifact\tclass\n' > "$dir/good.tsv"
  # `REFUSED_ENV` 就在这一行里：它在 2026-12-22 之前不在表里，于是这条「好输入必须放行」当场红——
  # 这正是要的形态（词表漏一档时，自测先红，而不是等 45 件判分跑到一半 exit 3）。
  printf 'a.jar\tPLAN_OK\nb.jar\tNOT_MEASURED\nc.jar\tREFUSED_MOD_CONFLICT\ne.jar\tREFUSED_ENV\n' >> "$dir/good.tsv"
  printf 'artifact\tclass\n' > "$dir/legacy.tsv"
  printf 'a.jar\tPASS\n' >> "$dir/legacy.tsv"
  printf 'artifact\tclass\n' > "$dir/unknown.tsv"
  printf 'a.jar\tFROBNICATED\n' >> "$dir/unknown.tsv"
  printf 'artifact\tclass\n' > "$dir/empty.tsv"
  printf 'a.jar\t\n' >> "$dir/empty.tsv"

  if ! judge_corpus_vocabulary_check "$dir/good.tsv"; then
    echo "VOCAB_SELFTEST failed case=good-should-pass" >&2
    rc=1
  fi
  for case in "legacy:a.jar=PASS" "unknown:a.jar=FROBNICATED" "empty:a.jar=" ; do
    file=${case%%:*}
    want=${case#*:}
    out=$(judge_corpus_vocabulary_check "$dir/$file.tsv" 2>&1)
    if [ "$?" -eq 0 ]; then
      echo "VOCAB_SELFTEST failed case=$file-should-fail detail=接受了表外类别" >&2
      rc=1
      continue
    fi
    if ! grep -q 'JUDGE_VOCABULARY_VIOLATION' <<< "$out"; then
      echo "VOCAB_SELFTEST failed case=$file-should-fail detail=没有点名违规行 out=$out" >&2
      rc=1
      continue
    fi
    if ! grep -qF "$want" <<< "$out"; then
      echo "VOCAB_SELFTEST failed case=$file-should-fail detail=点名内容不符 want=$want out=$out" >&2
      rc=1
    fi
  done
  # 词表要覆盖分类器真的会产出的每一档（这条抓的是「词表只有一半」，人工比对抓不住）。
  if ! judge_corpus_vocabulary_classifier_drift; then
    echo "VOCAB_SELFTEST failed case=classifier-drift detail=分类器产出的类别里有词表不认的" >&2
    rc=1
  fi
  # 反例：分类器多产一档而词表没跟上时，上面那条判据必须点名它——否则它只是「恰好这一次通过」。
  printf "\n  printf 'REFUSED_FROBNICATED'\n" > "$dir/classify-drifted.sh"
  cat "$JUDGE_VOCABULARY_CLASSIFIER_LIB" >> "$dir/classify-drifted.sh"
  out=$(judge_corpus_vocabulary_classifier_drift "$dir/classify-drifted.sh" 2>&1)
  if [ "$?" -eq 0 ] || ! grep -q 'class=REFUSED_FROBNICATED' <<< "$out"; then
    echo "VOCAB_SELFTEST failed case=classifier-drift-should-fail detail=词表外的分类器产出没有被点名 out=$out" >&2
    rc=1
  fi
  rm -rf "$dir"
  [ "$rc" -eq 0 ] && echo "VOCAB_SELFTEST ok cases=good,legacy,unknown,empty,classifier-drift"
  return "$rc"
}
