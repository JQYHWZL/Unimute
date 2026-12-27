"""按清单把上游 jar 抓到一个目录里，并逐个核对 sha256。

CI 里没有本机那批 jar；清单（`tools/shim-surface/upstream-src.manifest`）给了坐标、sha256 与下载来源。
抓不到就**记 `unfetched` 并让调用方失败**，不静默跳过——「这个族做不了」必须是一个显式结论。
"""

from __future__ import annotations

import hashlib
import os
import sys
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.abspath(os.path.join(HERE, "..", ".."))
MANIFEST = os.path.join(REPO, "tools", "shim-surface", "upstream-src.manifest")
EXTRAS = os.path.join(HERE, "upstream-extras.manifest")

MAVEN_MIRRORS = (
    "https://maven.minecraftforge.net/",
    "https://repo1.maven.org/maven2/",
    "https://maven.aliyun.com/repository/public/",
)


def read_manifest(path: str) -> list[dict]:
    rows = []
    with open(path, encoding="utf-8") as handle:
        header = None
        for line in handle:
            if not line.strip() or line.startswith("#"):
                continue
            parts = line.rstrip("\n").split("\t")
            if header is None and parts[0] in ("coordinate", "coordinate"):
                header = parts
                continue
            if header is None:
                # 补充清单没有表头：coordinate<TAB>path<TAB>sha256<TAB>source[<TAB>url]
                if len(parts) >= 3:
                    rows.append({"coordinate": parts[0], "path": parts[1], "sha256": parts[2],
                                 "source": parts[3] if len(parts) > 3 else "maven",
                                 "url": parts[4] if len(parts) > 4 and parts[3] == "cdn" else ""})
                continue
            record = dict(zip(header, parts))
            rows.append({"coordinate": record.get("coordinate", ""), "path": record.get("path", ""),
                         "sha256": record.get("sha256", ""), "source": record.get("source", "maven"),
                         "url": record.get("url", "")})
    return rows


def maven_url(coordinate: str) -> list[str]:
    parts = coordinate.split(":")
    group, artifact = parts[0], parts[1]
    version = parts[2] if len(parts) > 2 else ""
    base = group.replace(".", "/") + "/" + artifact + "/" + version + "/" + artifact + "-" + version + ".jar"
    return [mirror + base for mirror in MAVEN_MIRRORS]


def fetch(row: dict, root: str) -> str:
    target = os.path.join(root, row["path"])
    if os.path.exists(target) and hashlib.sha256(open(target, "rb").read()).hexdigest() == row["sha256"]:
        return "cached"
    os.makedirs(os.path.dirname(target), exist_ok=True)
    urls = [row["url"]] if row.get("source") == "cdn" and row.get("url") else maven_url(row["coordinate"])
    for url in urls:
        try:
            with urllib.request.urlopen(url, timeout=60) as response:
                data = response.read()
        except Exception:
            continue
        if hashlib.sha256(data).hexdigest() != row["sha256"]:
            continue
        with open(target, "wb") as handle:
            handle.write(data)
        return "fetched"
    return "unfetched"


def main(argv: list[str]) -> int:
    root = argv[0] if argv else os.path.expanduser("~/.capy/work/shim-libs")
    rows = read_manifest(MANIFEST) + read_manifest(EXTRAS)
    counts = {"cached": 0, "fetched": 0, "unfetched": 0}
    for row in rows:
        outcome = fetch(row, root)
        counts[outcome] += 1
        if outcome == "unfetched":
            print("UNFETCHED %s（sha256=%s）" % (row["coordinate"], row["sha256"][:16]), flush=True)
    print("upstreams %s" % " ".join("%s=%d" % item for item in sorted(counts.items())))
    return 1 if counts["unfetched"] else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
