#!/usr/bin/env python3
"""按版本「发现」语料并写成钉住的清单（URL + 校验和入仓）。

与 mod-matrix-manifest.py 的分工：那个从**已有清单里的项目**换版本取件（1.20.1 → 1.21.1 / 1.19.2 的对照），
这个是从 Modrinth 搜索**发现新项目**（1.20.1 的 1000 件语料就是这么来的）。两者输出同一张表，
所以 mod-matrix-fetch.py 不用改读法。

校验和口径：Modrinth 的版本接口只登记 sha1/sha512，没有 sha256。所以这里**只写 sha512**，
运行期按「清单里有哪一栏就核哪一栏」验字节（sha256 优先、否则 sha512）。
要让清单同时带 sha256 就跑一次 `mod-matrix-manifest.py --fill-sha256`（它会下载实物算出 sha256）；
本脚本不下载，所以 1000 件这种量级才可能在几分钟内生成。

用法：
  python scripts/mod-matrix-corpus.py --mc 1.20.1 --count 1000 --out scripts/corpus-1201-1000.tsv
"""
import argparse
import csv
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

API = "https://api.modrinth.com/v2"
UA = "unimute-mod-matrix/1 (corpus discovery; github actions)"
HEADER = ["group", "filename", "url", "sha512", "sha256", "size_bytes"]
PACE_SECONDS = 0.25


def api(path, retries=3):
    for attempt in range(1, retries + 1):
        request = urllib.request.Request(f"{API}{path}", headers={"User-Agent": UA})
        try:
            with urllib.request.urlopen(request, timeout=60) as response:
                return json.loads(response.read().decode("utf-8"))
        except urllib.error.HTTPError as error:
            if error.code == 429 and attempt < retries:
                time.sleep(5 * attempt)
                continue
            raise
        except (urllib.error.URLError, TimeoutError):
            if attempt < retries:
                time.sleep(3 * attempt)
                continue
            raise
    return None


def discover(mc_version, wanted):
    """按下载量降序发现项目；facets 同时限「模组」与「该版本」，避免拿别的版本充数。"""
    facets = json.dumps([["project_type:mod"],
                         ["categories:fabric", "categories:forge", "categories:neoforge"],
                         [f"versions:{mc_version}"]])
    projects = []
    offset = 0
    while len(projects) < wanted:
        query = urllib.parse.urlencode({"limit": 100, "offset": offset, "facets": facets, "index": "downloads"})
        page = api(f"/search?{query}")
        hits = page.get("hits") or []
        if not hits:
            break
        for hit in hits:
            projects.append(hit["project_id"])
            if len(projects) >= wanted:
                break
        offset += len(hits)
        print(f"CORPUS_DISCOVER offset={offset} projects={len(projects)} total_hits={page.get('total_hits')}")
        time.sleep(PACE_SECONDS)
    return projects


def newest_file(project, mc_version):
    versions = api(f"/project/{project}/version?game_versions=%5B%22{mc_version}%22%5D")
    time.sleep(PACE_SECONDS)
    candidates = []
    for version in versions:
        for entry in version.get("files", []):
            hashes = entry.get("hashes") or {}
            if not entry.get("url") or not hashes.get("sha512"):
                continue
            candidates.append({
                "filename": entry["filename"],
                "url": entry["url"],
                "sha512": hashes["sha512"],
                "sha256": hashes.get("sha256") or "",
                "size_bytes": int(entry.get("size") or 0),
                "published": version.get("date_published") or "",
            })
    if not candidates:
        return None
    candidates.sort(key=lambda item: item["published"], reverse=True)
    return candidates[0]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--mc", required=True)
    parser.add_argument("--count", type=int, default=1000)
    parser.add_argument("--out", required=True)
    parser.add_argument("--keep-existing", default=None,
                        help="已有清单：先原样收进来（保持既有 45 件的引用不变），再把新发现的补到 count")
    args = parser.parse_args()

    rows = {}
    # 可续跑：输入清单与输出文件都先读回来（发现是幂等的，重跑只补缺的那部分）。
    # 本机今天掉线十几次，一次跑满 1000 件不现实；每 25 件落一次盘，掉线后接着跑。
    for source in (args.keep_existing, args.out):
        if not source or not os.path.isfile(source):
            continue
        with open(source, "r", encoding="utf-8") as handle:
            for row in csv.DictReader(handle, delimiter="\t"):
                if row.get("url"):
                    rows[row["url"]] = {key: row.get(key, "") for key in HEADER}
        print(f"CORPUS_KEEP existing={len(rows)} from={source}")

    def flush():
        """把当前 rows 落盘：掉线重跑时这就是进度，不必从零再发现一遍。"""
        os.makedirs(os.path.dirname(os.path.abspath(args.out)) or ".", exist_ok=True)
        with open(args.out, "w", encoding="utf-8", newline="") as handle:
            writer = csv.DictWriter(handle, fieldnames=HEADER, delimiter="\t", lineterminator="\n")
            writer.writeheader()
            for row in sorted(rows.values(), key=lambda item: item["filename"]):
                writer.writerow(row)

    projects = discover(args.mc, args.count)
    added = 0
    skipped = 0
    for project in projects:
        if len(rows) >= args.count:
            break
        if project in {row.get("group") for row in rows.values()}:
            continue
        try:
            entry = newest_file(project, args.mc)
        except (urllib.error.HTTPError, urllib.error.URLError, TimeoutError) as error:
            skipped += 1
            print(f"CORPUS_SKIP project={project} reason={type(error).__name__}")
            continue
        if entry is None or entry["url"] in rows:
            skipped += 1
            continue
        rows[entry["url"]] = {
            "group": project,
            "filename": entry["filename"],
            "url": entry["url"],
            "sha512": entry["sha512"],
            "sha256": entry["sha256"],
            "size_bytes": str(entry["size_bytes"]),
        }
        added += 1
        if added % 25 == 0:
            flush()
            print(f"CORPUS_PROGRESS added={added} rows={len(rows)} skipped={skipped}")

    print(f"CORPUS_DONE mc={args.mc} rows={len(rows)} added={added} skipped={skipped}")
    if len(rows) < args.count:
        print(f"CORPUS_SHORT rows={len(rows)} < {args.count}（发现面不够，如实报，不拿别的版本顶）", file=sys.stderr)
    flush()
    print(f"CORPUS_WRITTEN out={args.out} rows={len(rows)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
