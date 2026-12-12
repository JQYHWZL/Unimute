#!/usr/bin/env bash
# 语料 modId 清单（**证据**，不是判据）：把一批 jar 里声明的 modId 列出来，供「依赖件在不在这一批里」这个问题使用。
#
# 为什么验收侧需要它：依赖族里有一档是「依赖的件根本不在这一批装载集合里」（语料结构），
# 那一档既不是我们的债、也不是模组写错；要把它与「件在批里而我们没解析到」分开，就必须知道
# **这一批里到底有哪些 modId**。名单来自每个 jar 自己的描述符原文：
#   * `fabric.mod.json` 的 `"id"` 与 `"provides"`（后者也是可满足依赖的声明）；
#   * `META-INF/mods.toml` / `META-INF/neoforge.mods.toml` 的 `modId = "…"`。
# 只读描述符、不看文件名——按名字猜依赖是否满足正是「假缺口」最常见的来源。
#
# 输出：每行 `<modid>\t<jar 文件名>`，按 modid 排序；重复声明各自一行（调用方自行去重）。
# 用法：bash scripts/lib/corpus-modids.sh <corpus-dir> [more-dirs…]
set -uo pipefail

if [ $# -lt 1 ]; then
    echo "CORPUS_MODIDS_FAILED kind=usage detail=no-corpus-dir" >&2
    exit 2
fi

read_descriptors() { # $1 = jar 路径；输出该 jar 的 modId（每行一个）
    local jar=$1
    if command -v unzip >/dev/null 2>&1; then
        unzip -p "$jar" 'fabric.mod.json' 2>/dev/null | tr ',' '\n' \
            | sed -n 's/.*"id"[[:space:]]*:[[:space:]]*"\([A-Za-z0-9_.-]*\)".*/\1/p'
        unzip -p "$jar" 'fabric.mod.json' 2>/dev/null | tr '[]' '\n\n' \
            | sed -n 's/.*"provides".*"\([A-Za-z0-9_.-]*\)".*/\1/p'
        unzip -p "$jar" 'META-INF/mods.toml' 2>/dev/null \
            | sed -n 's/^[[:space:]]*modId[[:space:]]*=[[:space:]]*"\([A-Za-z0-9_.-]*\)".*/\1/p'
        unzip -p "$jar" 'META-INF/neoforge.mods.toml' 2>/dev/null \
            | sed -n 's/^[[:space:]]*modId[[:space:]]*=[[:space:]]*"\([A-Za-z0-9_.-]*\)".*/\1/p'
        return 0
    fi
    # 没有 unzip 时退回 python（CI 与 Windows 都有）：只读描述符条目，不做别的判断。
    local py=python3
    command -v "$py" >/dev/null 2>&1 || py=python
    "$py" - "$jar" <<'PY'
import json, re, sys, zipfile
try:
    z = zipfile.ZipFile(sys.argv[1])
except Exception:
    sys.exit(0)
names = z.namelist()
for name in names:
    low = name.lower()
    if low.endswith("fabric.mod.json"):
        try:
            doc = json.loads(z.read(name).decode("utf-8", "replace"))
        except Exception:
            continue
        if isinstance(doc, dict):
            if doc.get("id"):
                print(doc["id"])
            for provided in doc.get("provides") or []:
                print(provided)
    elif low.endswith("mods.toml"):
        text = z.read(name).decode("utf-8", "replace")
        for found in re.finditer(r'^[ \t]*modId[ \t]*=[ \t]*"([^"]+)"', text, re.M):
            print(found.group(1))
PY
}

find "$@" -maxdepth 2 -type f -name '*.jar' | sort | while IFS= read -r jar; do
    name=$(basename "$jar")
    read_descriptors "$jar" | sed '/^$/d' | sort -u | while IFS= read -r id; do
        printf '%s\t%s\n' "$id" "$name"
    done
done | sort -t'	' -k1,1
