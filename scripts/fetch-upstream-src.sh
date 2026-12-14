#!/usr/bin/env bash
# 取「上游输入」：按 tools/shim-surface/upstream-src.manifest 逐件下载到 <into>，**并按 sha256 核**。
#
# 为什么要有这只脚本：`shim-surface` 的上游面必须来自一份**固定清单**，否则「上游没取到」会以
# 「我们自己的类」的样子出现在表里（2026-12-14：设备侧 3932 类 / 28 jar，CI 侧只剩 152 类 / 2 jar，
# 于是 6 个内部类被误判成 absent-class）。清单进仓、jar 不进仓，靠这份脚本在 CI 里复现同一批输入。
#
# **不许「下不到就跳过」**：404 或 sha 不符都 exit≠0，错误行带坐标与期望 sha。
# Maven 坐标依次试三个仓（forge 官方 → 中央 → 阿里云公共镜像），三处都拿不到才失败。
#
# 用法：
#   bash scripts/fetch-upstream-src.sh --into upstream-src [--manifest <path>] [--offline]
# 退出码：0 全部到位且 sha 全对；1 有件缺失/校验不符；2 参数错。

set -uo pipefail

REPO=$(cd "$(dirname "$0")/.." && pwd)
INTO=""
MANIFEST="$REPO/tools/shim-surface/upstream-src.manifest"
OFFLINE=no
while [ $# -gt 0 ]; do
  case "$1" in
    --into) [ $# -ge 2 ] || { echo "FETCH_UPSTREAM_USAGE missing --into value" >&2; exit 2; }; INTO=$2; shift 2 ;;
    --manifest) [ $# -ge 2 ] || { echo "FETCH_UPSTREAM_USAGE missing --manifest value" >&2; exit 2; }; MANIFEST=$2; shift 2 ;;
    --offline) OFFLINE=yes; shift ;;
    -h|--help) echo "FETCH_UPSTREAM_USAGE --into <dir> [--manifest <file>] [--offline]" >&2; exit 2 ;;
    *) echo "FETCH_UPSTREAM_USAGE unknown argument $1" >&2; exit 2 ;;
  esac
done
[ -n "$INTO" ] || { echo "FETCH_UPSTREAM_USAGE missing --into" >&2; exit 2; }
[ -f "$MANIFEST" ] || { echo "FETCH_UPSTREAM_FAILED kind=manifest-missing detail=$MANIFEST" >&2; exit 2; }

mkdir -p "$INTO" || { echo "FETCH_UPSTREAM_FAILED kind=mkdir detail=$INTO" >&2; exit 2; }

sha256_of() { sha256sum "$1" | cut -d' ' -f1; }

fetch_to() { # $1 url  $2 target
  local url=$1 target=$2
  mkdir -p "$(dirname "$target")"
  if command -v curl >/dev/null 2>&1; then
    curl -fsSL --retry 2 --connect-timeout 20 -o "$target" "$url"
  else
    wget -q -O "$target" "$url"
  fi
}

TOTAL=0; OK=0; MISSING=0; BAD=0
MISSING_LIST=""
while IFS=$'\t' read -r coordinate path sha256 classes source url; do
  case "$coordinate" in ''|'#'*) continue ;; esac
  [ "$coordinate" = "coordinate" ] && continue
  TOTAL=$((TOTAL + 1))
  target="$INTO/$path"
  if [ -f "$target" ] && [ "$(sha256_of "$target")" = "$sha256" ]; then
    OK=$((OK + 1))
    continue
  fi
  if [ "$OFFLINE" = "yes" ]; then
    echo "FETCH_UPSTREAM_MISSING coordinate=$coordinate path=$path（--offline：不下载）" >&2
    MISSING=$((MISSING + 1)); MISSING_LIST="$MISSING_LIST $coordinate"
    continue
  fi
  got=no
  if [ "$source" = "cdn" ]; then
    [ -n "${url:-}" ] || { echo "FETCH_UPSTREAM_FAILED kind=manifest-url-empty coordinate=$coordinate" >&2; exit 1; }
    if fetch_to "$url" "$target"; then got=yes; fi
  else
    # 坐标 → Maven 相对路径：group 里的点换斜杠，classifier 追加 -<classifier>
    coord_noclass=${coordinate%%:*}
    IFS=':' read -r g a v classifier <<< "$coordinate"
    rel="${g//./\/}/$a/$v"
    if [ -n "${classifier:-}" ]; then
      file="$a-$v-$classifier.jar"
    else
      file="$a-$v.jar"
    fi
    for base in "https://maven.minecraftforge.net" "https://repo1.maven.org/maven2" "https://maven.aliyun.com/repository/public"; do
      if fetch_to "$base/$rel/$file" "$target"; then got=yes; break; fi
    done
  fi
  if [ "$got" != "yes" ]; then
    echo "FETCH_UPSTREAM_MISSING coordinate=$coordinate path=$path expected_sha256=$sha256 source=$source" >&2
    echo "  （三处 Maven 仓/该 CDN 直链都没取到；这件 jar 在基线上覆盖 $classes 个类）" >&2
    MISSING=$((MISSING + 1)); MISSING_LIST="$MISSING_LIST $coordinate"
    continue
  fi
  actual=$(sha256_of "$target")
  if [ "$actual" != "$sha256" ]; then
    echo "FETCH_UPSTREAM_FAILED kind=sha256-mismatch coordinate=$coordinate path=$path expected=$sha256 actual=$actual" >&2
    BAD=$((BAD + 1))
    continue
  fi
  OK=$((OK + 1))
done < "$MANIFEST"

echo "FETCH_UPSTREAM ok=$OK/$TOTAL missing=$MISSING bad-sha=$BAD into=$INTO manifest=$(sha256_of "$MANIFEST" | cut -c1-16)"
if [ "$MISSING" -ne 0 ] || [ "$BAD" -ne 0 ]; then
  echo "FETCH_UPSTREAM_FAILED kind=incomplete detail=missing=$MISSING bad-sha=$BAD coordinates:${MISSING_LIST:- none}" >&2
  exit 1
fi
