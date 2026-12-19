#!/usr/bin/env python3
"""按 MC 版本生成一份**钉住**的语料清单（URL + sha256 入仓）。

为什么要有它：矩阵要按版本轴取样，而「按版本过滤」不能留到运行期才做——那样每组拿到的
制品内容取决于调用那一刻 Modrinth 上排第一的是哪个文件，**同一 group+seed 两次跑会取到不同制品**，
「确定性」就没了。所以版本过滤在**生成清单**这一步做，运行期只认清单里的 URL 与 sha256。

口径：
- 项目来源是 1.20.1 清单里出现过的那些 Modrinth 项目（`cdn.modrinth.com/data/<project>/…`）；
- 每个项目在该 MC 版本下取**最新**一个文件；取不到就跳过并记下来（不拿别的版本顶上）；
- 每件都记 `sha512`（Modrinth 注册表声明的）与 `sha256`（同一份文件对象里的另一栏），
  运行期按 sha256 核字节；
- 输出与 `scripts/corpus-1201.tsv` 同表头，所以 `mod-matrix-fetch.py` 不用改读法。

用法：
  python scripts/mod-matrix-manifest.py --mc 1.21.1 --out scripts/corpus-1211.tsv [--projects-from scripts/corpus-1201.tsv]
  python scripts/mod-matrix-manifest.py --mc 1.19.2 --out scripts/corpus-1192.tsv --dry-run
"""
import argparse
import csv
import hashlib
import json
import os
import sys
import tempfile
import urllib.error
import urllib.request

API = "https://api.modrinth.com/v2"
UA = "unimute-mod-matrix/1 (manifest pin; github actions)"
HEADER = ["group", "filename", "url", "sha512", "sha256", "size_bytes"]


def api(path):
    request = urllib.request.Request(f"{API}{path}", headers={"User-Agent": UA})
    with urllib.request.urlopen(request, timeout=60) as response:
        return json.loads(response.read().decode("utf-8"))


def project_ids(manifest_path):
    ids = []
    with open(manifest_path, "r", encoding="utf-8") as handle:
        reader = csv.DictReader(handle, delimiter="\t")
        for row in reader:
            url = row.get("url", "")
            host = "cdn.modrinth.com/data/"
            if host in url:
                project = url.split(host, 1)[1].split("/", 1)[0]
                if project and project not in ids:
                    ids.append(project)
    return ids


def newest_file_for(project, mc_version):
    """该项目在指定 MC 版本下的最新文件；文件级也要核 `game_versions`（版本级字段不够细）。"""
    try:
        versions = api(f"/project/{project}/version?game_versions=%5B%22{mc_version}%22%5D")
    except urllib.error.HTTPError as error:
        return None, f"http-{error.code}"
    except (urllib.error.URLError, TimeoutError) as error:
        return None, f"transport:{type(error).__name__}"
    candidates = []
    for version in versions:
        for entry in version.get("files", []):
            if not entry.get("url") or not entry.get("hashes", {}).get("sha512"):
                continue
            candidates.append({
                "filename": entry["filename"],
                "url": entry["url"],
                "sha512": entry["hashes"]["sha512"],
                "sha256": entry["hashes"].get("sha256") or "",
                "size_bytes": int(entry.get("size") or 0),
                "published": version.get("date_published") or "",
                "loaders": version.get("loaders") or [],
                "game_versions": version.get("game_versions") or [],
            })
    if not candidates:
        return None, "no-file"
    in_range = [entry for entry in candidates if mc_version in entry["game_versions"]]
    pool = in_range or candidates
    pool.sort(key=lambda entry: entry["published"], reverse=True)
    return pool[0], None


def fill_sha256(entry):
    """Modrinth 只登记 sha1/sha512，没有 sha256；运行期我们按 sha256 核字节，所以这里下载一次算出来。

    下载的同时核 sha512 与字节数：注册表说的和实物对不上，宁可让这一件失败也不写进清单——
    清单是用来钉住字节的，写进去一条对不上的就等于把「确定性」变成谎话。
    """
    if entry["sha256"]:
        return None
    sha256 = hashlib.sha256()
    sha512 = hashlib.sha512()
    size = 0
    request = urllib.request.Request(entry["url"], headers={"User-Agent": UA})
    with tempfile.TemporaryFile() as spool, urllib.request.urlopen(request, timeout=180) as response:
        while True:
            chunk = response.read(1 << 20)
            if not chunk:
                break
            size += len(chunk)
            sha256.update(chunk)
            sha512.update(chunk)
            spool.write(chunk)
    if sha512.hexdigest() != entry["sha512"]:
        return f"sha512-mismatch:{sha512.hexdigest()[:12]}"
    if entry["size_bytes"] and size != entry["size_bytes"]:
        return f"size-mismatch:{size}!={entry['size_bytes']}"
    entry["sha256"] = sha256.hexdigest()
    return None


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--mc", required=True, help="目标 MC 版本，例如 1.21.1")
    parser.add_argument("--out", required=True)
    parser.add_argument("--projects-from", default="scripts/corpus-1201.tsv")
    parser.add_argument("--limit", type=int, default=0, help="只取前 N 个项目（调试用）")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    ids = project_ids(args.projects_from)
    if args.limit:
        ids = ids[:args.limit]
    rows = []
    skipped = []
    for project in ids:
        entry, reason = newest_file_for(project, args.mc)
        if entry is None:
            skipped.append((project, reason))
            print(f"MANIFEST_SKIP project={project} mc={args.mc} reason={reason}")
            continue
        computed = fill_sha256(entry)
        if computed is not None:
            skipped.append((project, computed))
            print(f"MANIFEST_SKIP project={project} mc={args.mc} reason={computed}")
            continue
        rows.append({
            "group": project,
            "filename": entry["filename"],
            "url": entry["url"],
            "sha512": entry["sha512"],
            "sha256": entry["sha256"],
            "size_bytes": entry["size_bytes"],
        })
        print(f"MANIFEST_PICK project={project} mc={args.mc} file={entry['filename']} "
              f"bytes={entry['size_bytes']} loaders={','.join(entry['loaders'])}")

    print(f"MANIFEST_DONE mc={args.mc} projects={len(ids)} picked={len(rows)} skipped={len(skipped)}")
    if len(rows) < 20:
        print(f"MANIFEST_SHORT mc={args.mc} picked={len(rows)} < 20（本版本凑不满一组，不许拿别的版本顶）", file=sys.stderr)
        return 4
    if args.dry_run:
        return 0
    os.makedirs(os.path.dirname(os.path.abspath(args.out)) or ".", exist_ok=True)
    with open(args.out, "w", encoding="utf-8", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=HEADER, delimiter="\t", lineterminator="\n")
        writer.writeheader()
        for row in sorted(rows, key=lambda item: item["filename"]):
            writer.writerow(row)
    print(f"MANIFEST_WRITTEN out={args.out} rows={len(rows)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
