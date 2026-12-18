#!/usr/bin/env bash
# 字符字面量闸的两向自测：坏形态要红并点名 文件:行，合法转义一个都不许误报。
#
# 这一条是**误报面的唯一防线**：只做「坏的要红」那一向，闸门随时可以把 `'\n'`、`'\t'`、双写反斜杠
# 也判成非法，而那种红会让人直接关掉闸门——那等于没有闸。
set -uo pipefail

GUARD="scripts/guards/check-char-literal.sh"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
fails=0

report() {
    if [ "$1" -eq 0 ]; then
        echo "PASS $2"
    else
        echo "FAIL $2"
        fails=$((fails + 1))
    fi
}

BACKSLASH=$(printf '\\')
BAD_NEEDLE="'${BACKSLASH}'"

# 一、坏的：命中并点名文件与行号
mkdir -p "$WORK/bad/src/main/java"
{
    printf 'class Bad {\n'
    printf '    static final char BROKEN = %s;\n' "$BAD_NEEDLE"
    printf '}\n'
} > "$WORK/bad/src/main/java/Bad.java"
out=$(cd "$WORK/bad" && bash "$OLDPWD/$GUARD" src/main/java 2>&1)
rc=$?
[ "$rc" -eq 1 ]; report $? "坏形态退出码为 1（实际 $rc）"
printf '%s\n' "$out" | grep -F "Bad.java:2" >/dev/null; report $? "输出点名文件与行号 Bad.java:2"
printf '%s\n' "$out" | grep -F "CHAR_LITERAL illegal" >/dev/null; report $? "输出带稳定前缀 CHAR_LITERAL illegal"

# 二、撤掉那一行就绿
{
    printf 'class Bad {\n'
    printf '    static final char OK = %s%s%s;\n' "'" "$BACKSLASH" "$BACKSLASH" "'"
    printf '}\n'
} > "$WORK/bad/src/main/java/Bad.java"
out=$(cd "$WORK/bad" && bash "$OLDPWD/$GUARD" src/main/java 2>&1)
rc=$?
[ "$rc" -eq 0 ]; report $? "撤掉坏行后退出码为 0（实际 $rc）"
printf '%s\n' "$out" | grep -F "CHAR_LITERAL ok" >/dev/null; report $? "绿的时候也有一行稳定结论"

# 三、合法转义一个都不许误报
mkdir -p "$WORK/good/src/test/java"
cat > "$WORK/good/src/test/java/Good.java" <<'JAVA'
class Good {
    static final char SLASH = '\\';
    static final char NEWLINE = '\n';
    static final char TAB = '\t';
    static final char QUOTE = '\'';
    static final char UNICODE = '\u0041';
    static final String WINDOWS_PATH = "C:\\Users\\someone\\mods";
    static final String REGEX = "\\d+\\s*";
}
JAVA
out=$(cd "$WORK/good" && bash "$OLDPWD/$GUARD" src/test/java 2>&1)
rc=$?
[ "$rc" -eq 0 ]; report $? "合法转义零误报（实际 rc=$rc）"
if [ "$rc" -ne 0 ]; then
    printf '%s\n' "$out" | head -5
fi

# 四、默认范围就是那两棵源码树（在真仓库根上跑一次，不看结果只看它扫到了文件）
repo_root=$(cd "$(dirname "$0")/../.." && pwd)
out=$(cd "$repo_root" && bash scripts/guards/check-char-literal.sh 2>&1)
printf '%s\n' "$out" | grep -E "CHAR_LITERAL (ok|FAILED) hits=" >/dev/null; report $? "真仓库默认范围内给出结论行"

if [ "$fails" -gt 0 ]; then
    echo "char-literal-guard: $fails 条不通过"
    exit 1
fi
exit 0
