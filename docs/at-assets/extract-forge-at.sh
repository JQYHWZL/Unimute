#!/usr/bin/env bash
# Access Transformer 数据资产的抽取与对账（Forge universal jar 里的 META-INF/accesstransformer.cfg）。
#
# 两种模式：
#   extract-forge-at.sh extract <universal.jar> <mc-version> <loader-version> <out-dir>
#       从一个 universal jar 抽出 cfg（**字节与 jar 内条目完全一致，不加任何头注释**），
#       按内容寻址命名（<loader>-<entry sha8>.cfg），并写出同名 .properties 自述。
#       jar 不进仓：这一步只在有 jar 的机器上跑（开发机 / 发布机）。
#
#   extract-forge-at.sh verify <properties 文件>
#       不需要 jar：核对仓里那份 cfg 与它的自述是否自洽（file.sha256 == 文件字节 sha ==
#       upstream.entry.sha256，字节数、规则条数一致，六项来源齐全）。CI 跑这个。
#
# 为什么抽取这一侧要「字节一致」：这样 `unzip -p <jar> META-INF/accesstransformer.cfg | sha256sum`
# 就能与仓里那份直接对账；一旦在文件里加头注释，名字里的 sha8 就只对得上注释里的字符串，
# 而对不上任何可直接复算的字节。
#
# 退出码：0 = 成功/一致；1 = 对账失败（带一条点名是哪一项的行）；2 = 参数或输入缺失。
set -u

PROG="$(basename "$0")"
ENTRY="META-INF/accesstransformer.cfg"
REQUIRED_KEYS="file file.sha256 upstream.artifact upstream.url upstream.jar.sha256 upstream.entry upstream.entry.sha256 upstream.entry.bytes upstream.entry.rules license generator"

die() { printf '%s: %s\n' "$PROG" "$1" >&2; exit "${2:-2}"; }

sha256_of_file() { sha256sum "$1" | awk '{print $1}'; }

# 规则条数：去掉 `#` 之后仍非空的行。与 AccessTransformerParser 的读法一致。
rules_of_file() {
    awk '{ sub(/#.*/, ""); gsub(/^[ \t]+|[ \t]+$/, ""); if ($0 != "") n++ } END { print n + 0 }' "$1"
}

extract() {
    local jar="${1:-}" mc="${2:-}" loader="${3:-}" out="${4:-}"
    [ -n "$jar" ] && [ -n "$mc" ] && [ -n "$loader" ] && [ -n "$out" ] \
        || die "usage: $PROG extract <universal.jar> <mc-version> <loader-version> <out-dir>" 2
    [ -f "$jar" ] || die "universal jar 不存在：$jar" 2
    command -v unzip >/dev/null 2>&1 || die "没有 unzip" 2

    unzip -l "$jar" "$ENTRY" >/dev/null 2>&1 || die "jar 里没有 $ENTRY：$jar" 2

    local jar_sha entry_sha8 tmp
    jar_sha="$(sha256_of_file "$jar")"
    tmp="$(mktemp)"
    unzip -p "$jar" "$ENTRY" > "$tmp" || die "抽不出 $ENTRY" 2
    entry_sha8="$(sha256_of_file "$tmp" | cut -c1-8)"

    mkdir -p "$out" || die "建不了目录：$out" 2
    local cfg="$out/forge-$loader-$entry_sha8.cfg"
    local props="$out/forge-$loader-$entry_sha8.properties"
    cp "$tmp" "$cfg" || die "写不了 $cfg" 2

    # 独立对账：再抽一次，与刚落盘的那份比字节。两条路径同源，但这一步防的是「写盘这一侧出了事」。
    unzip -p "$jar" "$ENTRY" > "$tmp" || die "二次抽取失败" 2
    [ "$(sha256_of_file "$tmp")" = "$(sha256_of_file "$cfg")" ] \
        || die "落盘的 cfg 与 jar 内条目字节不同：$cfg" 2

    local file_sha bytes rules
    file_sha="$(sha256_of_file "$cfg")"
    bytes="$(wc -c < "$cfg" | tr -d ' ')"
    rules="$(rules_of_file "$cfg")"

    {
        printf 'file=%s\n' "forge-$loader-$entry_sha8.cfg"
        printf 'file.sha256=%s\n' "$file_sha"
        printf 'upstream.artifact=%s\n' "net.minecraftforge:forge:$mc-$loader:universal"
        printf 'upstream.url=%s\n' "https://maven.minecraftforge.net/net/minecraftforge/forge/$mc-$loader/forge-$mc-$loader-universal.jar"
        printf 'upstream.jar.sha256=%s\n' "$jar_sha"
        printf 'upstream.entry=%s\n' "$ENTRY"
        printf 'upstream.entry.sha256=%s\n' "$file_sha"
        printf 'upstream.entry.bytes=%s\n' "$bytes"
        printf 'upstream.entry.rules=%s\n' "$rules"
        printf 'license=%s\n' "LGPL-2.1（jar 内 LICENSE.txt）"
        printf 'generator=%s extract %s %s %s\n' "$PROG" "<universal.jar>" "$mc" "$loader"
    } > "$props" || die "写不了 $props" 2

    rm -f "$tmp"
    printf 'extracted cfg=%s\n' "$cfg"
    printf 'extracted properties=%s\n' "$props"
    printf 'reconcile jar.sha256=%s entry.sha256=%s bytes=%s rules=%s\n' "$jar_sha" "$file_sha" "$bytes" "$rules"
    verify "$props"
}

verify() {
    local props="${1:-}"
    [ -n "$props" ] || die "usage: $PROG verify <properties>" 2
    [ -f "$props" ] || die "自述文件不存在：$props" 2
    local dir file cfg
    dir="$(dirname "$props")"

    local missing=""
    local key
    for key in $REQUIRED_KEYS; do
        grep -q "^$key=" "$props" || missing="$missing $key"
    done
    [ -z "$missing" ] || { printf 'MISMATCH %s 缺字段:%s\n' "$props" "$missing"; return 1; }

    file="$(sed -n 's/^file=//p' "$props" | head -1)"
    cfg="$dir/$file"
    [ -f "$cfg" ] || { printf 'MISMATCH %s 点名的 %s 不在\n' "$props" "$file"; return 1; }

    # header.lines=N：这份文件在上游正文之前有 N 行我们自己写的头注释（来源/语法说明）。
    # 有它，对账基准就是**正文**而不是整份文件：sha256(去掉前 N 行) == upstream.entry.sha256。
    # 没有它（默认 0），基准是整份文件本身——那是「字节完全一致」的形态。
    local header
    header="$(sed -n 's/^header\.lines=//p' "$props" | head -1)"
    header="${header:-0}"
    case "$header" in
        ''|*[!0-9]*) printf 'MISMATCH %s header.lines 不是非负整数：%s\n' "$props" "$header"; return 1 ;;
    esac

    local body_tmp
    body_tmp="$(mktemp)"
    if [ "$header" -gt 0 ]; then
        tail -n "+$((header + 1))" "$cfg" > "$body_tmp"
    else
        cat "$cfg" > "$body_tmp"
    fi

    local declared actual body_actual entry_declared bytes_declared bytes_actual rules_declared rules_actual
    declared="$(sed -n 's/^file\.sha256=//p' "$props" | head -1)"
    entry_declared="$(sed -n 's/^upstream\.entry\.sha256=//p' "$props" | head -1)"
    actual="$(sha256_of_file "$cfg")"
    body_actual="$(sha256_of_file "$body_tmp")"
    bytes_declared="$(sed -n 's/^upstream\.entry\.bytes=//p' "$props" | head -1)"
    bytes_actual="$(wc -c < "$body_tmp" | tr -d ' ')"
    rules_declared="$(sed -n 's/^upstream\.entry\.rules=//p' "$props" | head -1)"
    rules_actual="$(rules_of_file "$body_tmp")"
    rm -f "$body_tmp"

    local problem=""
    [ "$declared" = "$actual" ] || problem="$problem file.sha256=$declared 实际=$actual"
    [ "$entry_declared" = "$body_actual" ] || problem="$problem 正文 sha=$body_actual upstream.entry.sha256=$entry_declared"
    [ "$bytes_declared" = "$bytes_actual" ] || problem="$problem 正文字节=$bytes_declared 实际=$bytes_actual"
    [ "$rules_declared" = "$rules_actual" ] || problem="$problem 正文规则=$rules_declared 实际=$rules_actual"
    if [ -n "$problem" ]; then
        printf 'MISMATCH %s:%s\n' "$file" "$problem"
        return 1
    fi
    printf 'OK %s sha256=%s header.lines=%s 正文 sha256=%s bytes=%s rules=%s\n' \
        "$file" "$actual" "$header" "$body_actual" "$bytes_actual" "$rules_actual"
}

case "${1:-}" in
    extract) shift; extract "$@" ;;
    verify)  shift; verify "$@" ;;
    *) die "usage: $PROG {extract <universal.jar> <mc> <loader> <out-dir> | verify <properties>}" 2 ;;
esac
