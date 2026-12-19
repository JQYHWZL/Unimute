#!/usr/bin/env bash
# 来源式 FQN 撞车闸门（`scripts/fqn-collision.py` 的入口）。
#
# 判据五条（详见 py 文件头）：会不会进运行期 / 展开 META-INF/jars/* / 以 build/classes 为准 /
# 胜者由 `scripts/fqn-winners.tsv` 决定而不是打包顺序 / 登记表必须描述现实。
# 这里只负责把输入凑齐，并把「凑不齐」当成失败而不是空过。
#
# 用法：
#   bash scripts/fqn-collision.sh                     # 只看交集与登记表；表里有缺口即红（胜者未证）
#   bash scripts/fqn-collision.sh --stage <暂存目录>   # 入口 jar 打包之后：逐字节核对登记表声明的胜者
#   bash scripts/fqn-collision.sh --classpath <classpath.txt>  # loader-dist：按类路径次序核对声明的胜者
#
# 离线跑法：`UNIMUTE_RUNTIME_CLASSPATH` 可以喂一条现成的 classpath 串（runtime-libs.sh 认这个变量），
# 于是本机不跑 gradle 也能复现同一批判据。
set -uo pipefail

REPO=$(cd "$(dirname "$0")/.." && pwd)
CLASSES=${UNIMUTE_CLASSES:-$REPO/build/classes/java/main}
WINNERS=${UNIMUTE_FQN_WINNERS:-$REPO/scripts/fqn-winners.tsv}
HERE=$(dirname "$0")

pick_python() {
    local candidate
    for candidate in python python3; do
        if command -v "$candidate" >/dev/null 2>&1 && "$candidate" -c 'pass' >/dev/null 2>&1; then
            printf '%s' "$candidate"
            return 0
        fi
    done
    return 1
}
PYTHON=${PYTHON:-$(pick_python || true)}
[ -n "${PYTHON:-}" ] || { echo "找不到能跑的 python（python 与 python3 都各探了一次 -c pass）" >&2; exit 2; }

# 本机 python 是原生进程，读不了 Git Bash 的 /c/… 与 mktemp 的 /tmp/…；路径形态不对时
# 报出来的是 `error=no-classes-dir`，看着像「还没编译」，真因只是形态。这一处折一次，别让读者去猜。
to_native() {
    if command -v cygpath >/dev/null 2>&1; then cygpath -w "$1"; else printf '%s' "$1"; fi
}

[ -d "$CLASSES" ] || { echo "没有编译产物目录：$CLASSES（先 compileJava；空的交集不构成证据）" >&2; exit 2; }
[ -f "$WINNERS" ] || { echo "没有胜者登记表：$WINNERS（没有声明就没有胜者，见 py 文件头判据 4）" >&2; exit 2; }

LIBS_FILE=$(mktemp)
trap 'rm -rf "$LIBS_FILE"' EXIT
bash "$HERE/runtime-libs.sh" "$REPO" > "$LIBS_FILE" || {
    echo "运行期打包集合解析失败：撞车闸门的输入不能靠猜" >&2
    exit 2
}

exec "$PYTHON" "$HERE/fqn-collision.py" \
    --classes "$(to_native "$CLASSES")" \
    --libs "$(to_native "$LIBS_FILE")" \
    --winners "$(to_native "$WINNERS")" \
    --forbid-prefix "net/fabricmc/fabric/" "$@"
