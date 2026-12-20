#!/usr/bin/env bash
# 断言取用一律 herestring（`grep -q … <<< "$VAR"`），不用 `printf … | grep -q …`：本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 没写完就拿到 EPIPE，管道状态因此非零，一条本该成立的断言会被判成失败（CI 实测 run 50586434505）。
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
      if ! grep -qE '^[0-9]+$' <<< "$id"; then
        fail notes-evidence-incomplete "$ph 的 run id 不是纯数字（'$id'）"
      fi
      if ! grep -qE '^[0-9a-f]{40}$' <<< "$head"; then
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

# ---- 已知缺口表：**只搬「缺口索引」那一张**，两个字表分开核 ----
#
# 这里踩过一次：`docs/known-gaps.md` 里有**两张**以 `| G-NN |` 开头的表——缺口索引（28~30 行）与
# 「无入口：N 条」汇总（12 行）。上一版用「所有 `| G-` 行」这种粗判据，把两张表都搬进了发布说明，
# 于是 `known_gaps_rows=41` 看起来「对上了」，其实是把**无入口汇总**当成了缺口索引的一部分。
# 单一总数会让「搬了两张表」看起来像「搬对了」，所以现在**两段各核各的**，并且按节界取表，不按行形取。
GAPS_IN="$REPO/docs/known-gaps.md"
[ -n "$KNOWN_GAPS" ] && GAPS_IN=$KNOWN_GAPS
GAPS_ROWS=0
GAPS_NO_ENTRY_ROWS=0
if [ -f "$GAPS_IN" ]; then
  # 节标题里的中文**不能出现在「命令词」位置**：`VAR=$(awk '/^## 中文/…')` 在 lint 眼里整段是命令词，
  # CMD-NON-ASCII 会判红（这条规则是对的——它防的正是中文被 shell 当命令解析）。所以标题先写进临时文件，
  # 用 `grep -F -f` 定位行号，再用 awk 按**行号**切节。中文只作为 printf 的参数出现。
  ANCHOR_INDEX=$(mktemp 2>/dev/null) || fail notes-tmp "mktemp 失败（节标题锚点）"
  ANCHOR_NOENTRY=$(mktemp 2>/dev/null) || fail notes-tmp "mktemp 失败（节标题锚点）"
  printf '%s
' '## 缺口索引' > "$ANCHOR_INDEX"
  printf '%s
' '## 无入口' > "$ANCHOR_NOENTRY"
  section_of() { # $1 = 锚点文件, $2 = 源文件 → 打印该节正文（标题行之后、下一个 `## ` 之前）
    local start end
    start=$(grep -n -F -f "$1" "$2" 2>/dev/null | head -n1 | cut -d: -f1)
    [ -n "${start:-}" ] || return 1
    end=$(awk -v s="$start" 'NR>s && /^## /{print NR; exit}' "$2")
    [ -n "${end:-}" ] || end=$(( $(wc -l < "$2") + 1 ))
    awk -v s="$start" -v e="$end" 'NR>s && NR<e' "$2"
  }
  INDEX_SECTION=$(section_of "$ANCHOR_INDEX" "$GAPS_IN")     || fail notes-known-gaps-section "在 $GAPS_IN 里找不到缺口索引节的标题（标题文字变了？）"
  NOENTRY_SECTION=$(section_of "$ANCHOR_NOENTRY" "$GAPS_IN" || true)
  rm -f "$ANCHOR_INDEX" "$ANCHOR_NOENTRY"
  SRC_INDEX_ROWS=$(printf '%s
' "$INDEX_SECTION" | grep -cE '^\| G-[0-9][0-9] \|' || true)
  SRC_NOENTRY_ROWS=$(printf '%s
' "$NOENTRY_SECTION" | grep -cE '^\| G-[0-9][0-9] \|' || true)
  [ "${SRC_INDEX_ROWS:-0}" -gt 0 ] || fail notes-known-gaps-empty "在 $GAPS_IN 里找不到「## 缺口索引」节下的表格行（节标题变了？）"
  {
    echo ""
    echo "## 已知缺口（索引原样摘自 \`$(basename "$GAPS_IN")\`，未改一字）"
    echo ""
    printf '%s
' "$INDEX_SECTION" | grep -E '^\| (编号|---)' || true
    printf '%s
' "$INDEX_SECTION" | grep -E '^\| G-[0-9][0-9] \|' || true
    echo ""
    echo "来源：\`$(basename "$GAPS_IN")@$(manifest_field headSha)\`"
  } >> "$OUT"
  GAPS_ROWS=$(grep -cE '^\| G-[0-9][0-9] \|' "$OUT" || true)
  GAPS_NO_ENTRY_ROWS=${SRC_NOENTRY_ROWS:-0}
  [ "${GAPS_ROWS:-0}" -eq "${SRC_INDEX_ROWS:-0}" ]     || fail notes-known-gaps-rows "搬过去的索引行数($GAPS_ROWS) ≠ 源索引行数($SRC_INDEX_ROWS)：搬的时候漏了行或多搬了表"
  # 同一编号不许在生成件里出现两次：两张表都搬进来时，G-02/G-04/G-06… 会各出现两次——这是「搬错表」的机械特征。
  dup=$(grep -oE '^\| G-[0-9][0-9] \|' "$OUT" | sort | uniq -d | tr '
' ' ')
  [ -z "$dup" ] || fail notes-known-gaps-duplicate "生成件里同一缺口编号出现两次（多半是把「无入口」汇总也搬进来了）：$dup"
  echo "NOTES known_gaps_rows=$GAPS_ROWS known_gaps_no_entry_rows=$GAPS_NO_ENTRY_ROWS（无入口汇总**不进**发布说明，只报计数）"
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

# ---- 说明里的 sha 必须可校验：与发布件同目录的 SHA256SUMS 里必须 grep 得到 ------------------
# 说明里的产物 sha256 来自清单，`SHA256SUMS` 来自产物字节；两者是两条路径算出来的同一个主张。
# 这条判据放在「说明被写出来的地方」，所以**不存在一份引用了校验和不认识的 sha 的说明**：
# 要么它通过，要么说明根本没被产出（而不是产出了一份没人能核的）。
SUMS_OUT="$(dirname "$OUT")/SHA256SUMS"
bash "$REPO/scripts/verify-notes-sha.sh" --root "$REPO" --sums "$SUMS_OUT" --notes "$OUT" \
  || fail notes-sha-unverifiable "发布文档里有 sha 在 $SUMS_OUT 里 grep 不到（见上面 NOTES_SHA_MISSING 行）"

echo "NOTES ok version=$VERSION placeholders_resolved=$RESOLVED remaining=0 evidence_absent=$ABSENT known_gaps_rows=$GAPS_ROWS known_gaps_no_entry_rows=$GAPS_NO_ENTRY_ROWS signing_disclaimer=present notes_sha=verified out=$OUT"
