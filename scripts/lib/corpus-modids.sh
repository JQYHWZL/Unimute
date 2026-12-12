#!/usr/bin/env bash
# 语料 modId 归属（**证据**，不是判据）：列出「哪个 id 由哪件制品提供」，含三种来源：
#   self     —— 制品自己的 `fabric.mod.json` 的 `"id"`，或 `mods.toml` / `neoforge.mods.toml` 的 `modId`
#   provides —— `fabric.mod.json` 的 `"provides"` 别名（Fabric 允许一件同时提供多个 id）
#   nested   —— 制品内嵌 jar（`META-INF/jars/*.jar`，JiJ）自己声明的 id；`artifact` 列写成 `外层!/内层`
#
# 为什么验收侧需要它：依赖族里有两档长得一模一样、处置完全不同——
#   「本批有其它制品提供这个 id，但没匹配上」 = 我们的债（解析没认出同一批里的件）；
#   「本批确实没有任何制品提供这个 id」        = 语料结构（不是我们的债，也不是模组写错）。
# 区分两者的唯一依据就是这张映射。**只读描述符，不按文件名猜。**
#
# 输出：每行 `<id>\t<artifact>\t<kind>`，按 id 排序。重复声明各自一行（调用方自行去重）。
# 用法：bash scripts/lib/corpus-modids.sh <corpus-dir> [more-dirs…]
set -uo pipefail

if [ $# -lt 1 ]; then
    echo "CORPUS_MODIDS_FAILED kind=usage detail=no-corpus-dir" >&2
    exit 2
fi

PY=${PYTHON:-}
if [ -z "$PY" ]; then
    # 逐个试：Windows 上 `python3` 可能是商店的假 stub（存在但退出 49、无输出），
    # `command -v` 判不出真假，所以实际执行一次 `-c pass` 才算数。
    for candidate in python python3; do
        if "$candidate" -c "pass" >/dev/null 2>&1; then PY=$candidate; break; fi
    done
fi
[ -n "$PY" ] || { echo "CORPUS_MODIDS_FAILED kind=python-missing" >&2; exit 2; }

"$PY" - "$@" <<'PY'
import io
import json
import os
import re
import sys
import zipfile

TAB = "\t"

def modids_of(blob_reader, names):
    """从一个可读条目集合里取 (id, kind)。blob_reader(name) -> bytes 或 None。"""
    found = []
    for name in names:
        low = name.lower()
        if low.endswith("fabric.mod.json"):
            try:
                doc = json.loads(blob_reader(name).decode("utf-8", "replace"))
            except Exception:
                continue
            if isinstance(doc, dict):
                if doc.get("id"):
                    found.append((str(doc["id"]), "self"))
                for provided in doc.get("provides") or []:
                    found.append((str(provided), "provides"))
        elif low.endswith("mods.toml"):
            text = blob_reader(name).decode("utf-8", "replace")
            # 只取 `[[mods]]` 段里的 modId：`[[dependencies.<x>]]` 段里也有 modId（那是依赖声明，
            # 把它当成本制品提供的 id 会让去重把正常件当重复剔掉——实测出现过 `id=forge` 这种）。
            for section in re.split(r'^\[\[', text, flags=re.M):
                if not section.startswith("mods]]"):
                    continue
                for m in re.finditer(r'^[ \t]*modId[ \t]*=[ \t]*"([^"]+)"', section, re.M):
                    found.append((m.group(1), "self"))
    return found

rows = []
for root in sys.argv[1:]:
    for dirpath, _dirnames, filenames in os.walk(root):
        for filename in sorted(filenames):
            if not filename.endswith(".jar"):
                continue
            jar = os.path.join(dirpath, filename)
            try:
                z = zipfile.ZipFile(jar)
            except Exception:
                continue
            names = z.namelist()
            for mod_id, kind in modids_of(z.read, names):
                rows.append((mod_id, filename, kind))
            # 一个层级的内嵌 jar（JiJ）。更深层的嵌套在真实语料里少见，且每层都要重开 zip，
            # 这里只取一层并在 artifact 列写明 `外层!/内层`——读者能追到具体是哪一层声明的。
            for name in names:
                if not (name.startswith("META-INF/jars/") and name.endswith(".jar")):
                    continue
                try:
                    inner_bytes = z.read(name)
                    inner_name = name.rsplit("/", 1)[-1]
                    import io as _io
                    inner = zipfile.ZipFile(_io.BytesIO(inner_bytes))
                    for mod_id, kind in modids_of(inner.read, inner.namelist()):
                        rows.append((mod_id, filename + "!/" + inner_name, "nested"))
                except Exception:
                    continue
for mod_id, artifact, kind in sorted(set(rows)):
    print(mod_id + TAB + artifact + TAB + kind)
PY
