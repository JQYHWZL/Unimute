#!/usr/bin/env python3
"""把上游 jar 按清单下载到本地根目录，逐件核 sha256。

清单来源（两处，都读）：
  tools/shim-surface/upstream-src.manifest   （共享清单，格式见其注释）
  tools/shim-gen/upstream-extras.manifest    （生成器补充清单）

逐行格式：coordinate<TAB>path<TAB>sha256<TAB>source
coordinate = group:artifact:version

用法：
  python tools/shim-gen/fetch-upstream.py --root ~/upstream [--only net.minecraftforge]
退出码：0 全部就位；2 有 unfetched（逐条打印原因，不静默）
"""
import argparse, hashlib, os, sys, urllib.request

BASES = [
    "https://repo1.maven.org/maven2/",
    "https://maven.fabricmc.net/",
    "https://maven.minecraftforge.net/",
    "https://maven.neoforged.net/releases/",
]

def coord_path(coord):
    g, a, v = coord.split(":")
    return g.replace(".", "/") + "/" + a + "/" + v + "/" + a + "-" + v + ".jar"

def sha256_of(p):
    h = hashlib.sha256()
    with open(p, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()

def read_manifest(path):
    rows = []
    if not os.path.exists(path):
        return rows
    for line in open(path, encoding="utf-8"):
        line = line.rstrip("\n")
        if not line or line.startswith("#"):
            continue
        parts = line.split("\t")
        if len(parts) < 3:
            continue
        # 可选直链 URL：第 4 列为 cdn 时第 5 列为直链（与共享清单 source/url 约定一致）；
        # maven 行不带 URL 时 urls 为空，仍走下方 BASES 按坐标拉取，行为不变。
        direct = parts[4].strip() if len(parts) > 4 and parts[3].strip() == "cdn" else ""
        rows.append({"coord": parts[0], "path": parts[1], "sha256": parts[2].strip().lower(), "direct_url": direct})
    return rows

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=os.path.expanduser("~/upstream"))
    ap.add_argument("--only", default=None, help="只下这个坐标前缀（按 group）")
    a = ap.parse_args()
    here = os.path.dirname(os.path.abspath(__file__))
    repo = os.path.abspath(os.path.join(here, "..", ".."))
    rows = read_manifest(os.path.join(repo, "tools", "shim-surface", "upstream-src.manifest"))
    rows += read_manifest(os.path.join(here, "upstream-extras.manifest"))
    os.makedirs(a.root, exist_ok=True)
    ok = unfetched = 0
    for r in rows:
        if a.only and not r["coord"].startswith(a.only):
            continue
        dest = os.path.join(a.root, r["path"])
        if os.path.exists(dest) and (not r["sha256"] or sha256_of(dest) == r["sha256"]):
            ok += 1
            continue
        os.makedirs(os.path.dirname(dest), exist_ok=True)
        url_path = coord_path(r["coord"])
        err = None
        urls = ([r["direct_url"]] if r.get("direct_url") else []) + [base + url_path for base in BASES]
        for url in urls:
            try:
                urllib.request.urlretrieve(url, dest)
                got = sha256_of(dest)
                if r["sha256"] and got != r["sha256"]:
                    err = "sha256 mismatch %s != %s" % (got[:16], r["sha256"][:16])
                    os.remove(dest)
                    continue
                ok += 1
                print("FETCHED %s <- %s" % (r["coord"], url), flush=True)
                err = None
                break
            except Exception as e:
                err = "%s: %s" % (url, e)
        if err:
            unfetched += 1
            print("UNFETCHED %s reason=%s" % (r["coord"], err), flush=True)
    print("SUMMARY fetched_ok=%d unfetched=%d root=%s" % (ok, unfetched, a.root))
    return 0 if unfetched == 0 else 2

if __name__ == "__main__":
    sys.exit(main())
