#!/usr/bin/env bash
# 可复现闸门：**本机包 vs 云端源码构建**逐字节比。这是整条「本机构建 → 云端测试」通道的唯一防线。
#
# 为什么它必须存在：一旦允许「本机出的包直接进测试」，唯一能证明「测的那份 == 源码编出来的那份」
# 的东西就是这一比对。它红了却继续跑测试，读者看到的读数是**另一个程序**的行为——
# 那比没测更贵，因为读数会被当成证据写进报表。
#
# 比什么、不比什么：
#   比   两只 jar 的字节（sha256）。相等即「同内容同字节」。
#   不比 打包时间戳（已由 `CanonicalJar` 归一到 UTC）、条目顺序（已排序）、压缩实现（STORED）。
# 所以这条判据真的只取决于**源码 + JDK**：这正是我们想钉住的那两个变量。
#
# 不等时不许只说「sha 不同」：本仓最贵的一类观测缺失就是这种。这里逐条目 diff，
# 列出前 N 个不同的条目名与两侧摘要，让下一个人一眼能说出「是 class 变了、还是资源变了」。
#
# 用法：
#   bash scripts/dist-verify-source.sh --reference <本机包.jar> --candidate <云端源码构建.jar> [--max-diff 20]
#   bash scripts/dist-verify-source.sh --self-test
#
# 退出码：0 相同；2 参数错；3 判据失败（`DIST_REPRO_MISMATCH` / `DIST_REPRO_INPUT_MISSING`）。
# 判决行：`DIST_REPRO identical=yes|no reference_sha=… candidate_sha=… [differing=…]`
set -uo pipefail

REPO=$(cd "$(dirname "$0")/.." && pwd)
REF=""; CAND=""; MAX_DIFF=20; SELF_TEST=0

# `java` 是原生程序：Git Bash 把 `/c/…` 交给它，它当成类名去找（ClassNotFoundException）。
native_path() {
  if command -v cygpath >/dev/null 2>&1; then
    cygpath -m "$1"
  else
    printf '%s' "$1"
  fi
}
CANONICAL_JAR="$(native_path "$REPO/scripts/dist-canonical/CanonicalJar.java")"

usage() { echo "DIST_REPRO_USAGE $*" >&2; exit 2; }
fail() { echo "DIST_REPRO_FAILED kind=$1 detail=${2:-}" >&2; exit 3; }

while [ $# -gt 0 ]; do
  case "$1" in
    --reference) [ $# -ge 2 ] || usage "missing --reference value"; REF=$2; shift 2 ;;
    --candidate) [ $# -ge 2 ] || usage "missing --candidate value"; CAND=$2; shift 2 ;;
    --max-diff) [ $# -ge 2 ] || usage "missing --max-diff value"; MAX_DIFF=$2; shift 2 ;;
    --self-test) SELF_TEST=1; shift ;;
    -h|--help) sed -n '2,30p' "$0"; exit 0 ;;
    *) usage "unknown argument $1" ;;
  esac
done

if [ "$SELF_TEST" = "1" ]; then
  # 判据自己要有正反两面：同内容必须判同、差一个字节必须判不同。
  # 只做一面的判据在本仓的历史里通常是「从没触发过的那个方向」。
  # 暂存落在**仓库内的 build/ 下**，不用 /tmp：`jar` 是原生程序，Git Bash 的 `/tmp/…` 它当成相对路径，
  # 报出来是 "NoSuchFileException" 或「打包成功但产物在别处」——本仓为同一件事已经写过三处 cygpath。
  # 相对路径两边都认，最省事。
  tmp=build/dist-repro-selftest
  rm -rf "$tmp" || { echo "DIST_REPRO_SELFTEST failed reason=clean" >&2; exit 3; }
  trap 'rm -rf "$tmp"' EXIT
  mkdir -p "$tmp/a" "$tmp/b" "$tmp/c"
  printf 'alpha\n' > "$tmp/a/x.txt"; printf 'beta\n' > "$tmp/a/y.txt"
  printf 'alpha\n' > "$tmp/b/x.txt"; printf 'beta\n' > "$tmp/b/y.txt"
  printf 'alpha\n' > "$tmp/c/x.txt"; printf 'gamma\n' > "$tmp/c/y.txt"
  a_dir=$(native_path "$tmp/a")
  a_jar=$(native_path "$tmp/a.jar")
  a_canon=$(native_path "$tmp/a.canon.jar")
  b_dir=$(native_path "$tmp/b")
  b_jar=$(native_path "$tmp/b.jar")
  b_canon=$(native_path "$tmp/b.canon.jar")
  c_dir=$(native_path "$tmp/c")
  c_jar=$(native_path "$tmp/c.jar")
  c_canon=$(native_path "$tmp/c.canon.jar")
  jar --create --file "$a_jar" -C "$a_dir" --date=2020-01-01T00:00:00Z . || exit 3
  jar --create --file "$b_jar" -C "$b_dir" --date=2021-06-01T00:00:00Z . || exit 3
  jar --create --file "$c_jar" -C "$c_dir" --date=2020-01-01T00:00:00Z . || exit 3
  java "$CANONICAL_JAR" pack "$a_jar" "$a_canon" 1600000000 >/dev/null || exit 3
  java "$CANONICAL_JAR" pack "$b_jar" "$b_canon" 1600000000 >/dev/null || exit 3
  java "$CANONICAL_JAR" pack "$c_jar" "$c_canon" 1600000000 >/dev/null || exit 3
  rc_same=0; bash "$0" --reference "$tmp/a.canon.jar" --candidate "$tmp/b.canon.jar" >/dev/null 2>&1 || rc_same=$?
  rc_diff=0; bash "$0" --reference "$tmp/a.canon.jar" --candidate "$tmp/c.canon.jar" >/dev/null 2>&1 || rc_diff=$?
  [ "$rc_same" = "0" ] || { echo "DIST_REPRO_SELFTEST failed detail=同内容被判不同（rc=$rc_same）" >&2; exit 3; }
  [ "$rc_diff" = "3" ] || { echo "DIST_REPRO_SELFTEST failed detail=差一个字节没被判不同（rc=$rc_diff）" >&2; exit 3; }
  echo "DIST_REPRO_SELFTEST ok same_rc=0 diff_rc=3"
  exit 0
fi

[ -n "$REF" ] || usage "missing --reference"
[ -n "$CAND" ] || usage "missing --candidate"
[ -f "$REF" ] || fail input-missing "本机包不在：$REF"
[ -f "$CAND" ] || fail input-missing "云端构建产物不在：$CAND"

REF_SHA=$(sha256sum "$REF" | cut -d' ' -f1)
CAND_SHA=$(sha256sum "$CAND" | cut -d' ' -f1)

if [ "$REF_SHA" = "$CAND_SHA" ]; then
  echo "DIST_REPRO identical=yes reference_sha=$REF_SHA candidate_sha=$CAND_SHA"
  exit 0
fi

# 不同：列出到底哪几个条目不一样。`list` 两侧都用同一个顺序（清单最先，其余按名排序）。
RL=$(mktemp) || fail diff mktemp
CL=$(mktemp) || fail diff mktemp
trap 'rm -f "$RL" "$CL"' EXIT
java "$CANONICAL_JAR" list "$REF" > "$RL" || fail diff "列不出本机包条目表"
java "$CANONICAL_JAR" list "$CAND" > "$CL" || fail diff "列不出云端包条目表"
REF_N=$(wc -l < "$RL" | tr -d ' ')
CAND_N=$(wc -l < "$CL" | tr -d ' ')
DIFF=$(diff "$RL" "$CL" | grep -E '^[<>]' | wc -l | tr -d ' ')

echo "DIST_REPRO identical=no reference_sha=$REF_SHA candidate_sha=$CAND_SHA entries_ref=$REF_N entries_cand=$CAND_N differing_lines=$DIFF"
echo "DIST_REPRO_DIFF first $MAX_DIFF 条（左侧本机包、右侧云端构建；只看 < 与 > 两侧的条目名是否成对，成对即同名不同内容）："
diff "$RL" "$CL" | grep -E '^[<>]' | head -n "$((MAX_DIFF * 2))" || true
echo "DIST_REPRO_VERDICT 本机包不能用于测试（逐字节不同）。两种常见成因：①两边 JDK 不是同一版（见 scripts/dist-jdk-pin.txt）；②有一条源码路径没走 gradle（例如直接塞了本机生成物）。"
exit 3
