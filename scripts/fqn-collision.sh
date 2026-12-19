#!/usr/bin/env bash
# 来源式 FQN 撞车闸门（`scripts/fqn-collision.py` 的入口）。
#
# 判据四条（详见 py 文件头）：会不会进运行期 / 展开 META-INF/jars/* / 以 build/classes 为准 /
# 胜者由打包顺序与最终字节决定。这里只负责把三样输入凑齐，并把「凑不齐」当成失败而不是空过。
#
# 用法：
#   bash scripts/fqn-collision.sh                     # 只看交集与禁用族；有交集即红（胜者未证）
#   bash scripts/fqn-collision.sh --stage <暂存目录>   # 入口 jar 打包之后：逐字节核对胜者是我们
#   bash scripts/fqn-collision.sh --classpath <classpath.txt>  # loader-dist：按类路径顺序核对胜者
#
# 离线跑法：`UNIMUTE_RUNTIME_CLASSPATH` 可以喂一条现成的 classpath 串（runtime-libs.sh 认这个变量），
# 于是本机不跑 gradle 也能复现同一批判据。
set -uo pipefail

REPO=$(cd "$(dirname "$0")/.." && pwd)
CLASSES=${UNIMUTE_CLASSES:-$REPO/build/classes/java/main}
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

[ -d "$CLASSES" ] || { echo "没有编译产物目录：$CLASSES（先 compileJava；空的交集不构成证据）" >&2; exit 2; }

LIBS_FILE=$(mktemp)
trap 'rm -rf "$LIBS_FILE"' EXIT
bash "$HERE/runtime-libs.sh" "$REPO" > "$LIBS_FILE" || {
    echo "运行期打包集合解析失败：撞车闸门的输入不能靠猜" >&2
    exit 2
}

exec "$PYTHON" "$HERE/fqn-collision.py" --classes "$CLASSES" --libs "$LIBS_FILE" \
    --forbid-prefix "net/fabricmc/fabric/" "$@"
