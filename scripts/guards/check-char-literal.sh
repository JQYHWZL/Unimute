#!/usr/bin/env bash
# 字符字面量闸：Java 源码里出现「引号 + 单个反斜杠 + 引号」就是非法写法，直接红。
#
# 为什么要有它（第三次同类红之后）：那种形态是**编译期才炸**的错误，而 javac 报的位置与我们真正改的
# 那一行常常不是同一行（改写脚本把转义吃掉时尤其如此）。等一整轮 CI 才发现要十几分钟，这条闸把它
# 提前到推之前。
#
# 判据：在给定根下（默认 src/main/java 与 src/test/java）的 .java 文件里找那个三字符形态，命中即逐条
# 打印 <文件>:<行>: <原文> 并退出 1。**合法写法一律不报**：
#   - `'\\'`（反斜杠写两次）：三个连续字符是「引号 反斜杠 反斜杠」与「反斜杠 反斜杠 引号」，都不等于待查串；
#   - `'\''`（转义单引号）：待查串**后面紧跟一个引号**，那是合法转义，必须放行——这一条靠 awk 前看一个字符，
#     不能用「固定串命中即洪」的写法（那会把 `'\''` 判红，而误报会让人直接关掉闸门）。
#
# 扫描用 awk + index() 而不是正则：待查串本身是转义字符，写成正则要在 shell、sed、grep 三层里各转义一次，
# 每层都可能把反斜杠吃掉——那正是这道闸要防的事故形态，不能让它自己踩。
#
# 用法：
#   scripts/guards/check-char-literal.sh                 # 默认两棵源码树
#   scripts/guards/check-char-literal.sh <根> [<根>…]    # 自测用它指向临时目录
#
# 退出码：0 干净；1 命中；2 环境错（构造不出待查串 / 根不存在）。
set -uo pipefail

# 待查形态不在本文件里写成字面量：用 printf 造，免得本脚本自己成为「转义被吃掉」的下一个受害者。
BACKSLASH=$(printf '\\')
NEEDLE="'${BACKSLASH}'"

if [ "${#NEEDLE}" -ne 3 ]; then
    echo "CHAR_LITERAL usage-error 构造出的待查串长度不是 3（实际 ${#NEEDLE}），闸门没建成" >&2
    exit 2
fi

if [ "$#" -gt 0 ]; then
    ROOTS=("$@")
else
    ROOTS=(src/main/java src/test/java)
fi

present=()
for root in "${ROOTS[@]}"; do
    [ -d "$root" ] && present+=("$root")
done

if [ "${#present[@]}" -eq 0 ]; then
    echo "CHAR_LITERAL usage-error 给定的根一个都不存在：${ROOTS[*]}" >&2
    exit 2
fi

# 一次 find 把所有 .java 交给 awk：Windows 上「每个文件起一个 grep」会把 2000 个文件变成 2000 次进程创建，
# 闸门自己成了负担，最后没人愿意跑它。
find "${present[@]}" -name '*.java' -type f 2>/dev/null \
    | NEEDLE="$NEEDLE" awk '
        BEGIN {
            needle = ENVIRON["NEEDLE"]
            hits = 0
        }
        {
            file = $0
            lineNumber = 0
            while ((getline text < file) > 0) {
                lineNumber++
                start = 1
                while ((offset = index(substr(text, start), needle)) > 0) {
                    at = start + offset - 1
                    following = substr(text, at + 3, 1)
                    if (following != sprintf("%c", 39)) {
                        printf "CHAR_LITERAL illegal file=%s:%d: %s\n", file, lineNumber, text
                        hits++
                        break
                    }
                    start = at + 1
                }
            }
            close(file)
        }
        END {
            if (hits > 0) {
                printf "CHAR_LITERAL FAILED hits=%d 把反斜杠写成两次即可（合法转义），不要写成单个\n", hits
                exit 1
            }
            printf "CHAR_LITERAL ok hits=0\n"
        }
    '
