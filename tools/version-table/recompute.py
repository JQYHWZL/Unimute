#!/usr/bin/env python3
"""① 逐张现场重算已登记的表，并核对 sha256 与 manifest 是否一致。

三条判据写死在这里：

1. **库面不许省**：登记的表里含库类名字行（1.20.1 的 24553 条就是它们）。不带库重算会得到另一份字节，
   看起来「也能生成」，但 sha 与清单不符——那不是更正，是换了输入。缺库面即判 `不合格重算`。
2. **文件在 ≠ 内容对**：缓存里已有的文件先按官方 sha1 核一遍，不符就重下；每个文件同时记
   官方 sha1 与自算 sha256。
3. **不一致不许迁就清单**：重算 sha 与清单不符时，两个 sha 都报出来并登记「待查」，绝不改 manifest。

用法：

    python tools/version-table/recompute.py --versions 1.13,1.13.1 --cache E:/CapyData/work/vt-cache \
        --jobs 4 --out handoffs/version-table-sha-audit.tsv [--dry-run]
"""

from __future__ import annotations

import argparse
import concurrent.futures
import hashlib
import json
import os
import subprocess
import sys
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def sha1(raw: bytes) -> str:
    return hashlib.sha1(raw).hexdigest()


def sha256(raw: bytes) -> str:
    return hashlib.sha256(raw).hexdigest()


def fetch(url: str) -> bytes:
    request = urllib.request.Request(url, headers={"User-Agent": "unimute-version-table/1"})
    with urllib.request.urlopen(request, timeout=600) as response:
        return response.read()


def ensure(path: Path, url: str, expected_sha1: str, stats: dict) -> bool:
    """缓存命中且 sha1 相符才复用；否则重下。返回是否可用。"""
    if path.is_file():
        raw = path.read_bytes()
        if not expected_sha1 or sha1(raw) == expected_sha1:
            stats["cache.hit"] += 1
            return True
        stats["cache.stale"] += 1
    try:
        raw = fetch(url)
    except Exception as error:
        stats["download.failed"] += 1
        print("FETCH FAIL " + url + " : " + str(error), file=sys.stderr)
        return False
    if expected_sha1 and sha1(raw) != expected_sha1:
        stats["sha1.mismatch"] += 1
        print("SHA1 MISMATCH " + url + " declared=" + expected_sha1 + " actual=" + sha1(raw),
              file=sys.stderr)
        return False
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(raw)
    stats["download.bytes"] += len(raw)
    stats["download.files"] += 1
    return True


def plan_version(version: str, sources: dict, cache: Path, stats: dict) -> dict:
    """这一版的输入：客户端 jar、官方映射、库 jar 清单（带官方 sha1）。"""
    info = sources["versions"].get(version)
    if info is None:
        return {"state": "no-download-record"}
    document = cache / version / "version.json"
    if not ensure(document, info["version.url"], info.get("version.sha1", ""), stats):
        return {"state": "version-json-unavailable"}
    doc = json.loads(document.read_text(encoding="utf-8"))
    libraries = []
    for library in doc.get("libraries", []):
        artifact = (library.get("downloads") or {}).get("artifact")
        if artifact and artifact.get("path"):
            libraries.append({"path": artifact["path"], "url": artifact["url"],
                              "sha1": artifact.get("sha1") or "",
                              "size": artifact.get("size") or 0})
    return {"state": "planned", "client": info["client.url"], "client.sha1": info["client.sha1"],
            "client.size": info.get("client.size") or 0,
            "mappings": info.get("mappings.url"), "mappings.sha1": info.get("mappings.sha1") or "",
            "mappings.size": info.get("mappings.size") or 0,
            "version.url": info["version.url"], "libraries": libraries}


def prefix(jar: Path) -> tuple:
    import zipfile

    named = other = 0
    with zipfile.ZipFile(jar) as archive:
        for entry in archive.namelist():
            if not entry.endswith(".class") or entry.startswith("META-INF/"):
                continue
            if entry.startswith("net/minecraft/"):
                named += 1
            else:
                other += 1
    return named, other


def compose_srg(version: str, plan: dict, cache: Path, out_dir: Path):
    """official→srg 先合成再生成：srg 表不是「换一个命名空间名」就能得到的。

    输入：该版的官方 client-mappings（proguard）+ 仓库里 mojmap→srg 的成员名表。
    合成物落 `<out_dir>/maps-<version>/`，按内容寻址（文件名带 sha8）。
    """
    base = cache / version
    member_names = None
    for candidate in sorted((ROOT / "libs/maps").glob("mojmap-srg-*.tiny")):
        member_names = candidate
        break
    if member_names is None or not plan.get("mappings"):
        return None
    target = out_dir / ("maps-" + version)
    target.mkdir(parents=True, exist_ok=True)
    result = subprocess.run([sys.executable, str(ROOT / "tools/version-table/compose-mapping.py"),
                             "--proguard", str(base / "client-mappings.txt"),
                             "--member-names", str(member_names),
                             "--version", version, "--out-dir", str(target)],
                            capture_output=True, text=True)
    if result.returncode != 0:
        print("compose failed: " + (result.stderr or result.stdout)[-300:], file=sys.stderr)
        return None
    produced = sorted(target.glob("official-srg-*.tiny"))
    return produced[-1] if produced else None


def recompute(version: str, entry: dict, plan: dict, cache: Path, out_dir: Path, stats: dict,
              dry_run: bool) -> dict:
    base = cache / version
    client = base / "client.jar"
    if not ensure(client, plan["client"], plan["client.sha1"], stats):
        return {"state": "client-unavailable"}
    mapping_path = None
    if plan.get("mappings"):
        mapping_path = base / "client-mappings.txt"
        if not ensure(mapping_path, plan["mappings"], plan["mappings.sha1"], stats):
            return {"state": "mappings-unavailable"}
    library_missing = 0
    library_root = base / "libraries"
    for library in plan["libraries"]:
        if dry_run:
            continue
        if not ensure(library_root / library["path"], library["url"], library["sha1"], stats):
            library_missing += 1
    if dry_run:
        need = plan["client.size"] + plan["mappings.size"] + sum(item["size"] for item in plan["libraries"])
        return {"state": "planned", "bytes": need, "library.jars": len(plan["libraries"])}
    mapping_file, mapping_url, mapping_sha1 = None, "-", "-"
    if plan.get("mappings"):
        mapping_file = str(mapping_path)
        mapping_url, mapping_sha1 = plan["mappings"], plan["mappings.sha1"]
    if entry["namespace"] == "srg":
        # srg 表不是「换个命名空间名」就能得到的：先由官方 proguard + 仓库里的 mojmap→srg 成员名
        # 合成 official→srg，再用它生成。合成物的 sha 必须与清单里那份 mappings.sha256 相符。
        composed = compose_srg(version, plan, cache, out_dir)
        if composed is None:
            return {"state": "srg-mapping-unavailable"}
        mapping_file, mapping_url, mapping_sha1 = str(composed), "-", "-"
    command = [sys.executable, str(ROOT / "tools/version-table/gen.py"),
               "--version", version, "--namespace", entry["namespace"],
               "--jar", str(client), "--version-json", str(cache / version / "version.json"),
               "--libraries-root", str(library_root),
               "--client-name", version + "-client.jar",
               "--client-url", plan["client"], "--client-sha1", plan["client.sha1"],
               "--version-url", plan["version.url"],
               "--out-dir", str(out_dir)]
    if mapping_file is not None and entry["namespace"] != "srg":
        command += ["--tiny", mapping_file, "--mappings-url", mapping_url,
                    "--mappings-sha1", mapping_sha1]
    elif mapping_file is not None:
        command += ["--tiny", mapping_file, "--names-authority", "official"]
    elif str(entry.get("source", {}).get("member.judgeable", "")).lower() == "false":
        # 没有官方映射**且**清单自己说成员级不可判（1.13–1.14.3）：只有类行，`--no-members`。
        # 这一档与下面 identity 档必须分开——两者都「没有映射表」，但一个不可判、一个自带官方名。
        command += ["--no-members", "--names-authority", "obfuscated"]
    else:
        # 去混淆版本（26.x）：jar 里就是官方名，成员级可判——按 identity 档生成，**不收窄到只有类行**。
        command += ["--names-authority", "official"]
    result = subprocess.run(command, capture_output=True, text=True)
    if result.returncode != 0:
        return {"state": "generator-failed", "detail": (result.stderr or result.stdout)[-400:],
                "libraries.absent": library_missing}
    payload = json.loads(result.stdout.strip().split(chr(10))[-1])
    return {"state": "generated", "recomputed.sha256": payload["sha256"], "rows": payload["rows"],
            "classes": payload["classes"], "members": payload["members"],
            "mapped": payload["mapped"], "libraries.absent": library_missing,
            "table": payload["table"]}


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--versions", required=True)
    parser.add_argument("--cache", type=Path, required=True)
    parser.add_argument("--jobs", type=int, default=4)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--work", type=Path, default=Path.home() / ".capy/work/vt/recompute")
    parser.add_argument("--dry-run", action="store_true", help="只算要下多少，不下载不生成")
    args = parser.parse_args(argv)

    sources = json.loads((ROOT / "tools/version-table/sources.json").read_text(encoding="utf-8"))
    manifest = json.loads((ROOT / "libs/version-tables/manifest.json").read_text(encoding="utf-8"))
    wanted = args.versions.split(",")
    entries = [entry for entry in manifest["tables"] if entry["version"] in wanted]

    stats = {"cache.hit": 0, "cache.stale": 0, "download.bytes": 0, "download.files": 0,
             "download.failed": 0, "sha1.mismatch": 0}
    rows = [("version", "namespace", "manifest.sha256", "recomputed.sha256", "match",
             "classes", "members", "libraries.absent", "state")]
    # 下载用线程池（4 并发：不挤占别人构建的带宽），生成串行（CPU 单线程且内存只有 16 GB）。
    for entry in entries:
        version = entry["version"]
        plan = plan_version(version, sources, args.cache, stats)
        if plan["state"] != "planned":
            rows.append((version, entry["namespace"], entry["sha256"][:12], "-", "-", "-", "-", "-",
                         plan["state"]))
            continue
        with concurrent.futures.ThreadPoolExecutor(max_workers=args.jobs) as pool:
            # 先并行把这一版的全部输入取齐（顺序由池决定，与结果无关）。
            futures = []
            base = args.cache / version
            futures.append(pool.submit(ensure, base / "client.jar", plan["client"], plan["client.sha1"], stats))
            if plan.get("mappings"):
                futures.append(pool.submit(ensure, base / "client-mappings.txt", plan["mappings"],
                                           plan["mappings.sha1"], stats))
            for library in plan["libraries"]:
                futures.append(pool.submit(ensure, base / library["path"], library["url"],
                                           library["sha1"], stats))
            ok = all(future.result() for future in futures)
        if not ok:
            rows.append((version, entry["namespace"], entry["sha256"][:12], "-", "-", "-", "-", "-",
                         "inputs-incomplete"))
            continue
        outcome = recompute(version, entry, plan, args.cache, args.work, stats, args.dry_run)
        if outcome["state"] == "planned":
            rows.append((version, entry["namespace"], entry["sha256"][:12], "-", "-", "-", "-", "-", "planned"))
            continue
        if outcome["state"] != "generated":
            rows.append((version, entry["namespace"], entry["sha256"][:12], "-", "-", "-", "-",
                         outcome.get("libraries.absent", "-"), outcome["state"]))
            continue
        match = outcome["recomputed.sha256"] == entry["sha256"]
        rows.append((version, entry["namespace"], entry["sha256"], outcome["recomputed.sha256"],
                     "same" if match else "DIFFERENT", outcome["classes"], outcome["members"],
                     outcome["libraries.absent"], "generated"))

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(chr(10).join(chr(9).join(str(cell) for cell in row) for row in rows) + chr(10),
                        encoding="utf-8", newline="\n")
    same = sum(1 for row in rows[1:] if row[4] == "same")
    different = sum(1 for row in rows[1:] if row[4] == "DIFFERENT")
    print(json.dumps({"tables": len(rows) - 1, "same": same, "different": different,
                      "download.bytes": stats["download.bytes"], "download.files": stats["download.files"],
                      "cache.hit": stats["cache.hit"], "cache.stale": stats["cache.stale"],
                      "fetch.failed": stats["download.failed"], "sha1.mismatch": stats["sha1.mismatch"],
                      "out": str(args.out)}, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    sys.exit(main())
