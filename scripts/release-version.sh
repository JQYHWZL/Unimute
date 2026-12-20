#!/usr/bin/env bash
# 断言取用一律 herestring（`grep -q … <<< "$VAR"`），不用 `printf … | grep -q …`：本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 没写完就拿到 EPIPE，管道状态因此非零，一条本该成立的断言会被判成失败（CI 实测 run 50586434505）。
# 版本号的**唯一来源**：`build.gradle` 的 `version = '…'` 那一行。
#
# 为什么要有这只脚本：发布件名（`unimute-libs-<version>.zip`）、`build-manifest.json` 的 `version`、
# 发布说明的文件名与正文、git tag 名，四处必须同源。四处各写一份解析的结果不是「一样不一样」的问题，
# 而是「哪天改了一处、另一处还是旧值，产物名与清单说的版本不同」——那种发行件谁也说不清它是哪个版本。
#
# 所以：**其它脚本一律调这个，不许自己 sed**。它只读，不写 `build.gradle`（那是冻结根，只有 `主` 能改）。
#
# 用法：
#   bash scripts/release-version.sh                 # 打印版本号
#   bash scripts/release-version.sh --self-test     # 三条反例/正例自检（读写临时文件，不碰仓库）
#
# 退出码：0 正常；2 参数错；3 判据失败（`RELEASE_FAILED kind=…`）。

set -uo pipefail

REPO=$(cd "$(dirname "$0")/.." && pwd)
FILE=${VERSION_FILE:-$REPO/build.gradle}

fail() { echo "RELEASE_FAILED kind=$1 detail=${2:-}" >&2; exit 3; }
usage() { echo "RELEASE_VERSION_USAGE $*" >&2; exit 2; }

read_version() { # $1 = 文件
  local f=$1 count lines value
  [ -f "$f" ] || fail version-file-missing "找不到 $f"
  # 多来源判定放在最前面：两条 `version =` 时「取第一条」会静默忽略第二条，
  # 而第二条往往才是别人刚改的那一行——这就是「唯一来源」这条判据唯一真正的反例。
  count=$(grep -cE '^version[[:space:]]*=' "$f" || true)
  if [ "${count:-0}" -gt 1 ]; then
    lines=$(grep -nE '^version[[:space:]]*=' "$f" | sed 's/^/    /')
    echo "RELEASE_FAILED kind=version-multisource detail=$f 里有 $count 条 version 声明：" >&2
    printf '%s\n' "$lines" >&2
    exit 3
  fi
  [ "${count:-0}" -eq 1 ] || fail version-missing "$f 里没有 version = '…' 那一行"
  value=$(sed -n "s/^version[[:space:]]*=[[:space:]]*'\(.*\)'[[:space:]]*$/\1/p" "$f" | head -n1)
  [ -n "${value:-}" ] || fail version-unparsable "$f 的 version 行解析不出值（格式必须是 version = '…'）"
  printf '%s\n' "$value"
}

self_test() {
  local tmp rc out
  tmp=$(mktemp -d 2>/dev/null) || fail self-test "mktemp -d 失败"
  # 1) 正常：一条
  printf "plugins { id 'java' }\nversion = '1.2.3'\n" > "$tmp/one.gradle"
  out=$(VERSION_FILE="$tmp/one.gradle" bash "$0" 2>/dev/null); rc=$?
  [ "$rc" = "0" ] && [ "$out" = "1.2.3" ] || fail self-test "单 source 应得 0/1.2.3，实际 rc=$rc out=$out"
  # 2) 反例：两条 → 必须 multisource
  printf "version = '1.2.3'\nversion = '1.2.4'\n" > "$tmp/two.gradle"
  out=$(VERSION_FILE="$tmp/two.gradle" bash "$0" 2>&1); rc=$?
  [ "$rc" = "3" ] || fail self-test "多 source 必须 rc=3，实际 rc=$rc"
  grep -q 'kind=version-multisource' <<< "$out"|| fail self-test "多 source 的报错行不是 kind=version-multisource：$out"
  # 3) 反例：零条 → 必须 missing
  printf "plugins { id 'java' }\n" > "$tmp/none.gradle"
  out=$(VERSION_FILE="$tmp/none.gradle" bash "$0" 2>&1); rc=$?
  [ "$rc" = "3" ] || fail self-test "零 source 必须 rc=3，实际 rc=$rc"
  grep -q 'kind=version-missing' <<< "$out"|| fail self-test "零 source 的报错行不是 kind=version-missing：$out"
  rm -rf "$tmp"
  echo "VERSION_SELFTEST ok cases=3 (single=1.2.3 multisource=red missing=red)"
}

case "${1:-}" in
  "") read_version "$FILE" ;;
  --self-test) self_test ;;
  -h|--help) usage "help" ;;
  *) usage "unknown argument $1" ;;
esac
