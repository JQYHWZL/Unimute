#!/usr/bin/env python3
"""从语料树生成身份字面量清单 `rules/mod-identity.tsv`（SC011 的判据词表）。

清单回答的是「哪些字面量算模组身份」：模组 id 与显示名，两项都带来源（制品名 + 发布制品的 sha256 +
描述符路径）。判据词表之所以要落成文件，是因为它必须能被复核：一个 id 从哪里来、对应哪一份字节，
写不清的清单就是一份猜出来的黑名单。

用法（本机语料是解包树，sha256 取 `scripts/corpus-1201.tsv` 里发布制品的值）：
  python tools/modidentity/scan.py --corpus ~/.capy/work/corpus-scan \
      --manifest scripts/corpus-1201.tsv --out rules/mod-identity.tsv

规矩：
  * 只收**真实制品里读出来的** id/显示名，读不到就写进 stderr 并退出非 0（不许静默少一行：
    少一行意味着那个模组的身份字面量不被拦，而清单看起来是完整的）；
  * 同一个 id 在多件制品里出现时逐件列出（`provides` 冒充与跨加载器重复都是真实形态）；
  * sha256 必须是**发布制品**的，不是重打包 jar 的——重打包的字节是我们自己造的。
"""
import argparse
import json
import os
import re
import sys
import tomllib

FABRIC_DESCRIPTOR = "fabric.mod.json"
FORGE_DESCRIPTOR = os.path.join("META-INF", "mods.toml")
COLUMNS = ["mod_id", "display_name", "descriptor", "artifact", "artifact_sha256", "group"]


def manifest_hashes(path):
    """`scripts/corpus-1201.tsv`：group / filename / url / sha512 / sha256 / size_bytes。"""
    hashes = {}
    with open(path, encoding="utf-8") as handle:
        header = handle.readline().rstrip("\n").split("\t")
        index = {name: position for position, name in enumerate(header)}
        for line in handle:
            cols = line.rstrip("\n").split("\t")
            if len(cols) <= index["sha256"]:
                continue
            hashes[cols[index["filename"]]] = cols[index["sha256"]]
    return hashes


def fabric_identities(tree):
    path = os.path.join(tree, FABRIC_DESCRIPTOR)
    if not os.path.isfile(path):
        return []
    with open(path, encoding="utf-8") as handle:
        descriptor = json.load(handle)
    found = []
    if descriptor.get("id"):
        found.append((descriptor["id"], descriptor.get("name") or "", FABRIC_DESCRIPTOR))
    for provided in descriptor.get("provides") or []:
        found.append((provided, "", FABRIC_DESCRIPTOR + "#provides"))
    return found


def forge_identities(tree):
    path = os.path.join(tree, FORGE_DESCRIPTOR)
    if not os.path.isfile(path):
        return []
    with open(path, "rb") as handle:
        descriptor = tomllib.load(handle)
    found = []
    for mod in descriptor.get("mods") or []:
        if mod.get("modId"):
            found.append((mod["modId"], mod.get("displayName") or "", FORGE_DESCRIPTOR))
        for provided in mod.get("provides") or []:
            found.append((provided, "", FORGE_DESCRIPTOR + "#provides"))
    return found


def scan(corpus, manifest, groups):
    hashes = manifest_hashes(manifest)
    rows = []
    missing = []
    for group in groups:
        group_dir = os.path.join(corpus, group)
        if not os.path.isdir(group_dir):
            continue
        for artifact in sorted(os.listdir(group_dir)):
            tree = os.path.join(group_dir, artifact)
            if not os.path.isdir(tree):
                continue
            found = fabric_identities(tree) + forge_identities(tree)
            if not found:
                missing.append(os.path.join(group, artifact))
                continue
            jar = artifact + ".jar"
            sha = hashes.get(jar)
            if not sha:
                missing.append(os.path.join(group, artifact) + "（清单里没有这一件的 sha256）")
                continue
            for mod_id, name, descriptor in found:
                rows.append([mod_id, name, descriptor, jar, sha, group])
    return rows, missing


def main(argv=None):
    parser = argparse.ArgumentParser(description="生成身份字面量清单")
    parser.add_argument("--corpus", default=os.path.join(os.path.expanduser("~"), ".capy", "work", "corpus-scan"))
    parser.add_argument("--manifest", default="scripts/corpus-1201.tsv")
    parser.add_argument("--out", default="rules/mod-identity.tsv")
    parser.add_argument("--groups", default="create,maid,overall,render",
                        help="只扫这些语料组；语料根下还有我们自己的解包树（loader/），它不是制品")
    args = parser.parse_args(argv)

    groups = [g.strip() for g in args.groups.split(",") if g.strip()]
    rows, missing = scan(args.corpus, args.manifest, groups)
    if missing:
        print("FAIL 这些制品读不出身份或读不出发布 sha256（不许静默少行）：", file=sys.stderr)
        for entry in missing:
            print("  " + entry, file=sys.stderr)
        return 1
    if not rows:
        print("FAIL 一件制品都没读到：空清单会让 SC011 永远不命中", file=sys.stderr)
        return 1
    seen = set()
    unique = []
    for row in rows:
        key = (row[0], row[3])
        if key in seen:
            continue
        seen.add(key)
        unique.append(row)
    with open(args.out, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("\t".join(COLUMNS) + "\n")
        for row in unique:
            handle.write("\t".join(row) + "\n")
    print("wrote %s rows=%d artifacts=%d" % (args.out, len(unique), len({row[3] for row in unique})))
    return 0


def describe_id_shape(identities):
    """给规则文档用：id 的形态统计（不含任何具体 id）。"""
    shapes = {}
    for identity in identities:
        shape = re.sub(r"[a-z]+", "a", re.sub(r"[0-9]+", "0", identity))
        shapes[shape] = shapes.get(shape, 0) + 1
    return shapes


if __name__ == "__main__":
    sys.exit(main())
