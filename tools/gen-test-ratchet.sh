#!/usr/bin/env bash
# 生成 contracts/test-ratchet.json：测试面的包级棘轮。
#
# 为什么需要它：src/test 下有八百多个文件，其中判据本体与证据夹具逐字节冻在清单里
# （见 TestFreezeSurface#BYTE_FROZEN_PREFIXES），其余按「包 → 文件数 + @Test 方法名集合」
# 登记。没有这一层，收窄冻结面就等于把八百个文件一次性从「看得见改动」变成「没人看」。
#
# 棘轮是单调的：登记的数只能涨。文件数少于登记、或登记过的 @Test 名字在树里消失，都红。
# 新增用例不需要动它；改名/删用例要在冻结笔里更新本文件，并在冻结理由里写清「旧名 → 新名」
# 或「删了哪条、为什么」——机判读不到 PR 正文，理由栏读得到。
#
# 用法：bash tools/gen-test-ratchet.sh <repo-root> [输出文件]
set -uo pipefail
ROOT="${1:?用法: bash tools/gen-test-ratchet.sh <repo-root> [输出文件]}"
OUT="${2:-contracts/test-ratchet.json}"
cd "$ROOT" || exit 2

TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT

find src/test/java -name '*.java' -type f | tr '\\' '/' | sort > "$TMP/files.txt"
sed 's|^src/test/java/||' "$TMP/files.txt" | sed 's|/[^/]*$||' | sort -u > "$TMP/packages.txt"
: > "$TMP/rows.tsv"
while IFS= read -r file; do
  rel="${file#src/test/java/}"
  pkg=$(dirname "$rel")
  # @Test / @ParameterizedTest / @RepeatedTest / @TestFactory 之后的第一个 void 方法名。
  names=$(awk '
    /@(Test|ParameterizedTest|RepeatedTest|TestFactory)([^A-Za-z]|$)/ { want = 1; next }
    want == 1 {
      if (match($0, /void[ \t]+[A-Za-z0-9_]+[ \t]*\(/)) {
        name = substr($0, RSTART, RLENGTH)
        sub(/^void[ \t]+/, "", name); sub(/[ \t]*\($/, "", name)
        print name; want = 0; next
      }
      if ($0 !~ /^[ \t]*$/ && $0 !~ /^[ \t]*@/) { want = 0 }
    }' "$file" | sed "s|^|${pkg}\t|")
  [ -n "$names" ] && printf '%s\n' "$names" >> "$TMP/rows.tsv"
done < "$TMP/files.txt"

file_count=$(wc -l < "$TMP/files.txt" | tr -d ' ')
method_count=$(grep -c . "$TMP/rows.tsv" | tr -d ' ')
package_count=$(wc -l < "$TMP/packages.txt" | tr -d ' ')
commit=$(git rev-parse HEAD)

{
  echo '{'
  echo '  "version": 1,'
  echo '  "semantics": "包 → 文件数 + @Test 方法名集合，单调棘轮：文件数只许涨（实测 < 登记即红），登记过的 @Test 名字在树里找不到即红。新增用例不必更新本文件；改名/删用例必须在冻结笔里更新本文件，并在冻结理由里写清「旧名 → 新名」或「删了哪条、为什么」——机判读不到 PR 正文，理由栏读得到。",'
  echo '  "generation": {'
  echo '    "command": "bash tools/gen-test-ratchet.sh <repo-root> contracts/test-ratchet.json",'
  printf '    "treeCommit": "%s",\n' "$commit"
  printf '    "files": %s,\n' "$file_count"
  printf '    "packages": %s,\n' "$package_count"
  printf '    "testMethods": %s\n' "$method_count"
  echo '  },'
  echo '  "packages": {'
  first=1
  while IFS= read -r pkg; do
    cnt=$(grep -cE "^src/test/java/${pkg}/[^/]+$" "$TMP/files.txt" | tr -d ' ')
    [ $first -eq 1 ] || printf ',\n'
    first=0
    printf '    "%s": {\n      "files": %s,\n      "tests": [' "$pkg" "$cnt"
    awk -F'\t' -v p="$pkg" '$1 == p { print $2 }' "$TMP/rows.tsv" | sort -u \
      | awk 'NF { printf "%s\"%s\"", (n++ ? ", " : ""), $0 }'
    printf ']\n    }'
  done < "$TMP/packages.txt"
  printf '\n  }\n}\n'
} > "$OUT"

echo "packages=$package_count files=$file_count testMethods=$method_count"
