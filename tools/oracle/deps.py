#!/usr/bin/env python3
"""依赖池：把制品在 `fabric.mod.json` 里声明的依赖，解析成清单里真实存在的 jar。

为什么必须有这一步：上游 loader 会在依赖解析阶段就拒绝装载（`Mod resolution failed` /
`Incompatible mods found!`），而这类拒绝**不能**记成「模组缺陷」——它是我们的 harness 没把环境搭全。
2026-12-20 本机 sweep 里，create-fabric / Botania / createaddition / sodium-extra / iris 这些件
正是靠补装 fabric-api、patchouli、trinkets、create 才从 `ENV_INCOMPLETE` 变成 `RUNS` 的；
CI 侧不补这一步，同一件制品会得出与本机不一致的结论，而那种不一致会被误读成「CI 环境有问题」。

解析口径（与 2026-12-20 本机 `deps.py` 同源，只是池子换成了**仓内清单**）：
  1. 只从清单（`scripts/corpus-*.tsv`）里取，不联网瞎找：清单里每件都带 sha256，是本仓库自己的语料；
  2. 候选按文件名 token 匹配（`fabric-api` 这种带连字符的也认），**再打开 jar 核对它声明的 mod id**——
     文件名像不等于它就是那件东西；核对不过就换下一个候选，而不是将就；
  3. 一档别名：`fabric` / `fabric_api` → `fabric-api`（Fabric API 是一只 jar 声明很多 mod id）；
  4. `minecraft` / `fabricloader` / `java` 是 loader 级依赖，不装；其余解析不到就**原样记进 unresolved**，
     绝不拿别的东西顶替。
"""
import hashlib
import json
import os
import urllib.request
import zipfile

USER_AGENT = "unimute-oracle-ci/1 (github actions)"

ALIASES = {"fabric": "fabric-api", "fabric_api": "fabric-api"}
LOADER_LEVEL = {"minecraft", "fabricloader", "java"}
OTHER_LOADER_TOKENS = ("forge", "neoforge")


def sha256_of(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def normalise(token):
    return (token or "").strip().lower().replace("_", "-").replace(" ", "-")


def read_manifest(path):
    rows = []
    with open(path, encoding="utf-8") as handle:
        header = handle.readline().rstrip("\n").split("\t")
        for line in handle:
            line = line.rstrip("\n")
            if not line.strip():
                continue
            cells = line.split("\t")
            if len(cells) != len(header):
                continue
            row = dict(zip(header, cells))
            if row.get("filename") and row.get("url"):
                rows.append(row)
    return rows


def fetch(row, cache_dir):
    target = os.path.join(cache_dir, row["filename"])
    os.makedirs(cache_dir, exist_ok=True)
    expected = (row.get("sha256") or "").lower()
    if os.path.isfile(target) and expected and sha256_of(target) == expected:
        return target
    request = urllib.request.Request(row["url"], headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(request, timeout=120) as response:
        payload = response.read()
    actual = hashlib.sha256(payload).hexdigest()
    if expected and actual != expected:
        raise RuntimeError("sha256 mismatch file=%s expected=%s actual=%s"
                           % (row["filename"], expected, actual))
    temporary = target + ".part"
    with open(temporary, "wb") as handle:
        handle.write(payload)
    os.replace(temporary, target)
    return target


def jar_identity(path):
    """(modId, version, provides)。不是 Fabric 制品返回 (None, None, [])。"""
    try:
        with zipfile.ZipFile(path) as jar:
            if "fabric.mod.json" not in jar.namelist():
                return None, None, []
            data = json.loads(jar.read("fabric.mod.json").decode("utf-8", "replace"))
            provides = [str(item) for item in (data.get("provides") or [])]
            return str(data.get("id") or ""), str(data.get("version") or ""), provides
    except (zipfile.BadZipFile, OSError, ValueError):
        return None, None, []


def load_index(path):
    try:
        with open(path, encoding="utf-8") as handle:
            return json.load(handle)
    except (OSError, ValueError):
        return {"schema": "unimute-oracle-deps/1", "resolved": {}, "unresolved": {}}


def save_index(path, index):
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    with open(path, "w", encoding="utf-8") as handle:
        json.dump(index, handle, ensure_ascii=False, indent=1)


def resolve_dependencies(manifest_path, declared, cache_dir, index_path):
    """返回 (resolved, unresolved)；两个列表都带原因，调用方负责原样写进记录。"""
    declared = declared or {}
    index = load_index(index_path)
    rows = read_manifest(manifest_path) if manifest_path and os.path.isfile(manifest_path) else []
    resolved, unresolved = [], []
    provided = {}
    wanted = sorted(declared, key=str.lower)
    for raw in wanted:
        mod_id = ALIASES.get(normalise(raw), normalise(raw))
        if mod_id in LOADER_LEVEL:
            continue
        if mod_id in provided:
            # 有些依赖 id 是别的 jar **声明提供**的（fabric-api 一只 jar 提供几十个 fabric-* 模块），
            # 它们的名字不会出现在任何文件名里。记「由谁提供」，而不是记成解析不到。
            entry = dict(provided[mod_id])
            entry["modId"] = raw
            entry["providedBy"] = entry.get("file")
            entry["declaredRange"] = str(declared.get(raw) or "")
            resolved.append(entry)
            continue
        cached = index["resolved"].get(mod_id)
        if cached and os.path.isfile(os.path.join(cache_dir, cached["file"])):
            entry = dict(cached)
            entry["declaredRange"] = str(declared.get(raw) or "")
            resolved.append(entry)
            # 缓存命中也要记 provides：否则同一分片里第二件制品的 fabric-* 子模块依赖
            # 会因为「没走过候选循环」而被记成解析不到（噪声进了记录，读的人会以为环境缺东西）。
            _, _, cached_provides = jar_identity(os.path.join(cache_dir, cached["file"]))
            for provided_id in [str(item) for item in (cached_provides or [])]:
                provided.setdefault(provided_id, entry)
            continue
        candidates = [row for row in rows
                      if not any(token in row["filename"].lower() for token in OTHER_LOADER_TOKENS)
                      and normalise(mod_id) in normalise(row["filename"])]
        # 文件名一点都不像的候选（例如 `create` 与 `create-fabric-…`）也要能命中：
        # 上面那条已经覆盖；这里再补一条「文件名 = modid + 版本」的短名形态。
        if not candidates:
            candidates = [row for row in rows
                          if not any(token in row["filename"].lower() for token in OTHER_LOADER_TOKENS)
                          and normalise(row["filename"]).startswith(normalise(mod_id) + "-")]
        chosen = None
        for row in candidates:
            try:
                path = fetch(row, cache_dir)
            except Exception as problem:  # noqa: BLE001 取不到就试下一个候选，最后如实记 unresolved
                last_error = repr(problem)
                continue
            found_id, version, found_provides = jar_identity(path)
            if found_id == mod_id or mod_id in found_provides:
                chosen = {
                    "modId": mod_id,
                    "file": row["filename"],
                    "version": version or "",
                    "sha256": row.get("sha256") or sha256_of(path),
                    "source": "corpus:" + row["filename"],
                    "url": row["url"],
                    "declaredRange": str(declared.get(raw) or ""),
                }
                break
        if chosen is None:
            reason = "no matching jar in manifest" if not candidates else "candidates did not declare this mod id"
            index.setdefault("unresolved", {})[mod_id] = reason
            # 记**原文的** id（`mezz_config` 不要写成 `mezz-config`）：报告要能对着制品自己的声明逐字核。
            unresolved.append({"modId": raw, "resolvedId": mod_id,
                               "declaredRange": str(declared.get(raw) or ""), "reason": reason})
            continue
        index["resolved"][mod_id] = chosen
        for provided_id in [str(item) for item in (found_provides or [])]:
            provided.setdefault(provided_id, chosen)
        resolved.append(chosen)
    save_index(index_path, index)
    return resolved, unresolved
