#!/usr/bin/env python
# 依赖闭包：对 45 件里每一件，算出「要装在同一集合里的同伴」（按 modId 声明，不按文件名猜）。
# 输出 <artifact>\t<tab 分隔的闭包 jar 名>（第一列含目标件本身；顺序确定）。
import io
import json
import os
import re
import sys
import zipfile

CORPUS, TSV, OUT = sys.argv[1], sys.argv[2], sys.argv[3]
SELF_ANSWERED = {"minecraft", "java", "fabricloader", "forge", "neoforge", "unimute"}
NL = "\n"
MODS_BLOCK = re.compile(r"\[\[mods\]\](.*?)(?=" + NL + r"\[\[|" + r"\Z)", re.S)
DEPS_BLOCK = re.compile(r"\[\[dependencies\.[^\]]+\]\](.*?)(?=" + NL + r"\[\[|" + r"\Z)", re.S)
INNER_JAR = re.compile(r"(?i)META-INF/jars/.*\.jar$")

ID_RE = re.compile(r'^\s*modId\s*=\s*"([^"]+)"', re.M)
MAN_RE = re.compile(r'^\s*mandatory\s*=\s*(true|false)', re.M)
TYPE_RE = re.compile(r'^\s*type\s*=\s*"([^"]+)"', re.M)


def toml_required_deps(text):
    deps = []
    for block in DEPS_BLOCK.findall(text):
        mod = ID_RE.search(block)
        man = MAN_RE.search(block)
        typ = TYPE_RE.search(block)
        if not mod:
            continue
        if man and man.group(1) == "false":
            continue
        if typ and typ.group(1).lower() in ("optional", "incompatible", "discouraged"):
            continue
        deps.append(mod.group(1))
    return deps


def toml_mod_ids(text):
    ids = []
    for block in MODS_BLOCK.findall(text):
        mid = ID_RE.search(block)
        if mid:
            ids.append(mid.group(1))
    return ids


def describe(path):
    ids, provides, deps = set(), set(), set()
    with zipfile.ZipFile(path) as z:
        names = z.namelist()
        for n in names:
            low = n.lower()
            if low.endswith("fabric.mod.json"):
                try:
                    doc = json.loads(z.read(n).decode("utf-8", "replace"))
                except Exception:
                    continue
                if isinstance(doc, dict):
                    if doc.get("id"):
                        ids.add(str(doc["id"]))
                    for p in doc.get("provides") or []:
                        provides.add(str(p))
                    for k in (doc.get("depends") or {}):
                        deps.add(str(k))
            elif low in ("meta-inf/mods.toml", "meta-inf/neoforge.mods.toml"):
                text = z.read(n).decode("utf-8", "replace")
                deps.update(toml_required_deps(text))
                ids.update(toml_mod_ids(text))
        for n in names:
            if not INNER_JAR.match(n):
                continue
            try:
                inner = zipfile.ZipFile(io.BytesIO(z.read(n)))
            except Exception:
                continue
            for m in inner.namelist():
                low = m.lower()
                if low.endswith("fabric.mod.json"):
                    try:
                        doc = json.loads(inner.read(m).decode("utf-8", "replace"))
                    except Exception:
                        continue
                    if isinstance(doc, dict):
                        if doc.get("id"):
                            provides.add(str(doc["id"]))
                        for p in doc.get("provides") or []:
                            provides.add(str(p))
                elif low.endswith("mods.toml"):
                    provides.update(toml_mod_ids(inner.read(m).decode("utf-8", "replace")))
    return ids, provides, {d for d in deps if d not in SELF_ANSWERED}


rows = []
with open(TSV, encoding="utf-8") as f:
    for line in f:
        parts = line.rstrip(NL).split("\t")
        if len(parts) < 2 or parts[0] == "group":
            continue
        rows.append((parts[0], parts[1]))

info = {}
for _group, name in rows:
    path = os.path.join(CORPUS, name)
    if os.path.isfile(path):
        info[name] = describe(path)
    else:
        print("missing", name, file=sys.stderr)

by_id = {}
for name, (ids, provides, _deps) in sorted(info.items()):
    for i in ids | provides:
        by_id.setdefault(i, []).append(name)

lines = []
for _group, name in rows:
    if name not in info:
        continue
    seen = {name}
    queue = list(info[name][2])
    while queue:
        dep = queue.pop(0)
        for provider in by_id.get(dep, []):
            if provider in seen:
                continue
            seen.add(provider)
            queue.extend(info[provider][2])
    lines.append(name + "\t" + "\t".join(sorted(seen)))

with open(OUT, "w", encoding="utf-8", newline=NL) as f:
    for line in lines:
        f.write(line + NL)
print("closures", len(lines))
for line in lines:
    name, rest = line.split("\t", 1)
    print(name, "->", len(rest.split("\t")))
