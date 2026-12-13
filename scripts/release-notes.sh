#!/usr/bin/env bash
# 从「骨架 + 清单 + 已知缺口表」拼一版发布说明。**机器只拼装与校验，不产任何数字。**
#
# 三种占位（骨架里手写，脚本只认这三种）：
#   {{from-manifest:<key>}}        从 build-manifest.json 取值（见 §映射表）——产物自己的属性
#   {{run:<run-id>|<40 位 head>|<值>}}  实测读数：run id 与 head 必须同时给，缺一个就红
#   {{未取到:<理由>}}               允许出现，但会逐条打印 `NOTES_EVIDENCE_ABSENT key=…` 并计数
#
# 为什么把「读数必须带 run/head」做成机械判据：`docs/release-notes-v1.md` 骨架里早就写了这句话，
# 但自然语言的规矩挡不住「先填个好听的数、回头补出处」——而补出处的人往往不是填数的人。
#
# 用法：
#   bash scripts/release-notes.sh --manifest build/release/build-manifest.json \
#        --skeleton docs/release-notes-v1.md --known-gaps docs/known-gaps.md \
#        --out build/release/RELEASE-NOTES-<version>.md
#
# 退出码：0 通过（可能带 evidence_absent>0，但每条都在正文里可见）；2 参数错；3 判据失败。

set -uo pipefail

REPO=$(cd "$(dirname "$0")/.." && pwd)
MANIFEST=
SKELETON=
KNOWN_GAPS=
OUT=
while [ $# -gt 0 ]; do
  case "$1" in
    --manifest) [ $# -ge 2 ] || { echo "NOTES_USAGE missing --manifest value" >&2; exit 2; }; MANIFEST=$2; shift 2 ;;
    --skeleton) [ $# -ge 2 ] || { echo "NOTES_USAGE missing --skeleton value" >&2; exit 2; }; SKELETON=$2; shift 2 ;;
    --known-gaps) [ $# -ge 2 ] || { echo "NOTES_USAGE missing --known-gaps value" >&2; exit 2; }; KNOWN_GAPS=$2; shift 2 ;;
    --out) [ $# -ge 2 ] || { echo "NOTES_USAGE missing --out value" >&2; exit 2; }; OUT=$2; shift 2 ;;
    -h|--help) echo "NOTES_USAGE --manifest f --skeleton f --known-gaps f --out f" >&2; exit 2 ;;
    *) echo "NOTES_USAGE unknown argument $1" >&2; exit 2 ;;
  esac
done
[ -n "$MANIFEST" ] && [ -f "$MANIFEST" ] || { echo "RELEASE_FAILED kind=notes-manifest-missing detail=${MANIFEST:-<none>}" >&2; exit 3; }
[ -n "$SKELETON" ] && [ -f "$SKELETON" ] || { echo "RELEASE_FAILED kind=notes-skeleton-missing detail=${SKELETON:-<none>}" >&2; exit 3; }
[ -n "$OUT" ] || { echo "NOTES_USAGE missing --out" >&2; exit 2; }

fail() { echo "RELEASE_FAILED kind=$1 detail=${2:-}" >&2; exit 3; }

# ---- 从清单取值：清单是我们自己按固定格式写出来的，所以用固定模式读，不引 jq/python ----
manifest_field() { # $1 = 逻辑键
  case "$1" in
    version)          sed -n 's/.*"version": "\([^"]*\)".*/\1/p' "$MANIFEST" | head -n1 ;;
    product)          sed -n 's/.*"product": "\([^"]*\)".*/\1/p' "$MANIFEST" | head -n1 ;;
    headSha)          sed -n 's/.*"headSha": "\([^"]*\)".*/\1/p' "$MANIFEST" | head -n1 ;;
    branch)           sed -n 's/.*"branch": "\([^"]*\)".*/\1/p' "$MANIFEST" | head -n1 ;;
    sourceEpochUtc)   sed -n 's/.*"sourceEpochUtc": "\([^"]*\)".*/\1/p' "$MANIFEST" | head -n1 ;;
    jarDate)          sed -n 's/.*"jarDate": "\([^"]*\)".*/\1/p' "$MANIFEST" | head -n1 ;;
    loader-sha256)    sed -n 's/.*"name": "unimute-loader.jar", "sha256": "\([^"]*\)".*/\1/p' "$MANIFEST" | head -n1 ;;
    loader-bytes)     sed -n 's/.*"name": "unimute-loader.jar", "sha256": "[^"]*", "bytes": \([0-9]*\).*/\1/p' "$MANIFEST" | head -n1 ;;
    libs-sha256)      sed -n 's/.*"name": "unimute-libs-[^"]*", "sha256": "\([^"]*\)".*/\1/p' "$MANIFEST" | head -n1 ;;
    libs-bytes)       sed -n 's/.*"name": "unimute-libs-[^"]*", "sha256": "[^"]*", "bytes": \([0-9]*\).*/\1/p' "$MANIFEST" | head -n1 ;;
    libraries-count)  sed -n 's/.*"libraries": { "count": \([0-9]*\).*/\1/p' "$MANIFEST" | head -n1 ;;
    *) printf '' ;;
  esac
}

VERSION=$(manifest_field version)
[ -n "${VERSION:-}" ] || fail notes-manifest-version "清单里取不到 version（清单格式变了？）"

# ---- 字面替换（awk index：占位里含 `|` `{` `}`，用 sed 会被当正则） ----
replace_all() { # $1 file $2 pattern $3 replacement
  local f=$1 pat=$2 rep=$3 tmp
  tmp=$(mktemp 2>/dev/null) || fail notes-tmp "mktemp 失败"
  awk -v pat="$pat" -v rep="$rep" '
    { out=""; s=$0
      while ((i = index(s, pat)) > 0) { out = out substr(s, 1, i-1) rep; s = substr(s, i+length(pat)) }
      print out s }' "$f" > "$tmp" || fail notes-replace "替换失败：$pat"
  mv "$tmp" "$f"
}

# ---- 骨架里的所有占位：先登记，再逐个解析 ----
PLACEHOLDERS=$(grep -o '{{[^}]*}}' "$SKELETON" | sort -u)
[ -n "$PLACEHOLDERS" ] || fail notes-no-placeholder "$SKELETON 里一个占位都没有：这份骨架不会产出任何可校验的内容"

RESOLVED=0
ABSENT=0
cp "$SKELETON" "$OUT" || fail notes-write "写不出 $OUT"

while IFS= read -r ph; do
  [ -n "$ph" ] || continue
  inner=${ph#\{\{}; inner=${inner%\}\}}
  case "$inner" in
    from-manifest:*)
      key=${inner#from-manifest:}
      val=$(manifest_field "$key")
      [ -n "${val:-}" ] || fail notes-manifest-field "清单里没有可用的 $key"
      replace_all "$OUT" "$ph" "$val"; RESOLVED=$((RESOLVED + 1)) ;;
    run:*)
      body=${inner#run:}
      id=${body%%|*}; rest=${body#*|}
      head=${rest%%|*}; value=${rest#*|}
      # run id 必须是纯数字、head 必须是 40 位十六进制：缺一个就红——「读数带出处」就是这条的全部意义。
      if ! printf '%s' "$id" | grep -qE '^[0-9]+$'; then
        fail notes-evidence-incomplete "$ph 的 run id 不是纯数字（'$id'）"
      fi
      if ! printf '%s' "$head" | grep -qE '^[0-9a-f]{40}$'; then
        fail notes-evidence-incomplete "$ph 的 head 不是 40 位十六进制（'$head'）"
      fi
      [ -n "${value:-}" ] || fail notes-evidence-incomplete "$ph 没有值"
      replace_all "$OUT" "$ph" "$value（run $id / head $head）"; RESOLVED=$((RESOLVED + 1)) ;;
    未取到:*)
      reason=${inner#未取到:}
      [ -n "${reason:-}" ] || fail notes-evidence-incomplete "$ph 缺理由（未取到也要写清为什么）"
      echo "NOTES_EVIDENCE_ABSENT key=$reason"
      ABSENT=$((ABSENT + 1))
      replace_all "$OUT" "$ph" "**未取到**（$reason）" ;;
    *)
      fail notes-placeholder-unknown "$ph 不是已知占位（只认 from-manifest/run/未取到）" ;;
  esac
done <<< "$PLACEHOLDERS"

# 所有占位都必须被替换掉；剩下一个就是「填了一半」。
LEFT=$(grep -o '{{[^}]*}}' "$OUT" | sort -u | tr '\n' ' ')
[ -z "$LEFT" ] || fail notes-placeholder-left "还有没解析的占位：$LEFT"

# ---- 已知缺口表：原样搬（一个字都不改），并核对行数 ----
GAPS_IN="$REPO/docs/known-gaps.md"
[ -n "$KNOWN_GAPS" ] && GAPS_IN=$KNOWN_GAPS
GAPS_ROWS=0
if [ -f "$GAPS_IN" ]; then
  SRC_ROWS=$(grep -cE '^\| G-[0-9][0-9] \|' "$GAPS_IN" || true)
  {
    echo ""
    echo "## 已知缺口（原样摘自 \`$(basename "$GAPS_IN")\`，未改一字）"
    echo ""
    echo "| 编号 | 一句话缺口 | 归属线程/层 | 证伪形态 | 验证入口 | 状态 |"
    echo "| --- | --- | --- | --- | --- | --- |"
    grep -E '^\| G-[0-9][0-9] \|' "$GAPS_IN" || true
    echo ""
    echo "来源：\`$(basename "$GAPS_IN")@$(manifest_field headSha)\`"
  } >> "$OUT"
  GAPS_ROWS=$(grep -cE '^\| G-[0-9][0-9] \|' "$OUT" || true)
  [ "${GAPS_ROWS:-0}" -eq "${SRC_ROWS:-0}" ] \
    || fail notes-known-gaps-rows "搬过去的行数($GAPS_ROWS) ≠ 源行数($SRC_ROWS)：搬的时候漏了行"
else
  fail notes-known-gaps-missing "找不到 $GAPS_IN"
fi

# ---- 不签名声明：固定写入，不依赖人工 ----
{
  echo ""
  echo "## 校验与签名"
  echo ""
  echo "本版不签名。\`SHA256SUMS\` 只防传输损坏，不防篡改；需要防篡改请自行从源码重建，"
  echo "并与 \`build-manifest.json\` 的 \`git.headSha\` 对账。"
} >> "$OUT"

grep -q '本版不签名' "$OUT" || fail notes-signing-disclaimer-missing "发布说明里没有「本版不签名」那一句"

echo "NOTES ok version=$VERSION placeholders_resolved=$RESOLVED remaining=0 evidence_absent=$ABSENT known_gaps_rows=$GAPS_ROWS signing_disclaimer=present out=$OUT"
