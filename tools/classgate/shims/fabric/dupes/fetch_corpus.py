#!/usr/bin/env python3
"""把 `scripts/corpus-1201.tsv` 的 45 件制品下到本地缓存（可重入，失败的会重试）。"""

import hashlib
import io
import os
import sys
import time
import urllib.request

TSV = sys.argv[1] if len(sys.argv) > 1 else "scripts/corpus-1201.tsv"
DEST = sys.argv[2] if len(sys.argv) > 2 else os.path.join(os.path.expanduser("~"), ".capy", "work",
                                                          "corpus1201")


def fetch(url: str, attempts: int = 3) -> bytes:
    last = None
    for attempt in range(attempts):
        try:
            request = urllib.request.Request(url, headers={"User-Agent": "unimute-corpus-fetch"})
            with urllib.request.urlopen(request, timeout=120) as response:
                return response.read()
        except Exception as error:  # 下载失败要留痕，但**重试是允许的**（网络抖动不是结论）
            last = error
            time.sleep(2 + attempt * 3)
    raise RuntimeError(str(last))


def main() -> int:
    os.makedirs(DEST, exist_ok=True)
    rows = []
    with io.open(TSV, encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#") or not line.strip():
                continue
            parts = line.rstrip("\n").split("\t")
            if len(parts) < 3 or parts[0] == "group":
                continue
            rows.append(parts)

    ok = failures = skipped = 0
    for row in rows:
        group, name, url = row[0], row[1], row[2]
        path = os.path.join(DEST, name)
        if os.path.exists(path) and os.path.getsize(path) > 0:
            skipped += 1
            continue
        try:
            data = fetch(url)
        except RuntimeError as error:
            failures += 1
            print("FAIL\t%s\t%s\t%s" % (name, url, error))
            continue
        with open(path, "wb") as handle:
            handle.write(data)
        ok += 1
        print("ok\t%s\t%d\t%s\t%s" % (name, len(data), hashlib.sha256(data).hexdigest(), group))
    print("DONE total=%d ok=%d skipped=%d failures=%d dir=%s" % (len(rows), ok, skipped, failures, DEST))
    return 0 if failures == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
