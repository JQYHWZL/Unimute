#!/usr/bin/env bash
# 取 1.21.1 **测试族**语料（13 件），按 `scripts/corpus-1211-tests.tsv` 里钉住的 Modrinth 版本 URL 下载，
# 逐件核 sha512 + sha256 + 字节数，平铺落到 --into 目录（默认 `~/.capy/work/corpus1211`）后，
# 把 `UNIMUTE_MC_CORPUS_1_21_1` 指过去即可跑 1.21.1 族用例。
#
# 与 `scripts/corpus-1211.tsv` 的区别（别混）：
#   * `corpus-1211.tsv` 是 `scripts/mod-matrix.sh` 的 1.21.1 随机抽样清单（37 件，按 group 分子目录），
#     里面**没有** `balm-neoforge-1.21.1-21.0.67.jar` 等测试族钉住的件；
#   * 本清单 = `RealArtifactTest#orderedArtifacts` 钉住 sha256 的 8 件 + `ForgeRealArtifactTest`
#     额外按文件名点名的 5 件。
#
# 为什么平铺不分子目录：`RealArtifactTest#realArtifacts` 用 `corpus.resolve(name)` 直接查平铺文件。
#
# 用法：
#   bash scripts/fetch-1211-test-corpus.sh [--into <目录>] [--manifest <tsv>] [--check]
#   --check   只核盘上已有文件（不联网）；缺件与坏件逐件报出，退出 3。
# 输出：每件一行 `MC_CORPUS_1211_ARTIFACT filename=… path=… sha256=… bytes=… state=downloaded|cached check=ok`；
#       末行 `MC_CORPUS_1211 ok count=13 path=… export=UNIMUTE_MC_CORPUS_1_21_1=…`；
#       失败 `MC_CORPUS_1211_FAILED kind=… missing=<逗号分隔的文件名> …`，退出 3（用法错 2）。
set -uo pipefail

PY=${PYTHON:-python}
command -v "$PY" >/dev/null 2>&1 || { PY=python3; }
command -v "$PY" >/dev/null 2>&1 || { echo "找不到 python（用 PYTHON 指一个）" >&2; exit 2; }

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/.." && pwd)
UNIMUTE_REPO_ROOT=${UNIMUTE_REPO_ROOT:-$(cygpath -m "$REPO" 2>/dev/null || printf '%s' "$REPO")}
export UNIMUTE_REPO_ROOT

exec "$PY" - "$@" <<'PYTHON'
import hashlib, os, sys, urllib.request

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

REPO_ROOT = os.environ["UNIMUTE_REPO_ROOT"]
DEFAULT_MANIFEST = os.path.join(REPO_ROOT, "scripts", "corpus-1211-tests.tsv")
DEFAULT_INTO = os.path.join(os.path.expanduser("~"), ".capy", "work", "corpus1211")
HEADER = ("filename", "url", "sha512", "sha256", "size_bytes")
USAGE = ("用法: fetch-1211-test-corpus.sh [--into <目录>] [--manifest <tsv>] [--check]")


def fail(kind, detail, missing=None):
    suffix = " missing=%s" % ",".join(missing) if missing else ""
    print("MC_CORPUS_1211_FAILED kind=%s%s %s" % (kind, suffix, detail))
    sys.exit(3)


def parse(argv):
    options = {"into": DEFAULT_INTO, "manifest": DEFAULT_MANIFEST, "check": False}
    position = 0
    while position < len(argv):
        token = argv[position]
        if token == "--check":
            options["check"] = True; position += 1
        elif token in ("--into", "--manifest"):
            if position + 1 >= len(argv):
                print(USAGE); sys.exit(2)
            options[token.lstrip("-")] = argv[position + 1]; position += 2
        elif token in ("-h", "--help"):
            print(USAGE); sys.exit(0)
        else:
            print("不认识的参数 %s\n%s" % (token, USAGE)); sys.exit(2)
    if not os.path.isabs(options["into"]):
        options["into"] = os.path.join(REPO_ROOT, options["into"])
    return options


def digest(path, name):
    h = hashlib.new(name)
    with open(path, "rb") as handle:
        for block in iter(lambda: handle.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def read_manifest(path):
    try:
        with open(path, encoding="utf-8") as handle:
            lines = [line.rstrip("\n") for line in handle]
    except OSError as error:
        fail("manifest", "读不到 %s error=%s" % (path, error))
    if not lines or tuple(lines[0].split("\t")) != HEADER:
        fail("manifest", "%s 的表头是 %r，期望 %r" % (path, lines[0] if lines else "", HEADER))
    rows = []
    for number, line in enumerate(lines[1:], 2):
        if not line.strip():
            continue
        cells = line.split("\t")
        if len(cells) != len(HEADER):
            fail("manifest", "%s:%d 有 %d 列，期望 %d" % (path, number, len(cells), len(HEADER)))
        rows.append(dict(zip(HEADER, cells)))
    if not rows:
        fail("manifest", "%s 里一件都没有" % path)
    return rows


def matches(path, row):
    return (os.path.isfile(path)
            and os.path.getsize(path) == int(row["size_bytes"])
            and digest(path, "sha512") == row["sha512"]
            and digest(path, "sha256") == row["sha256"])


def download(url, dest):
    request = urllib.request.Request(url, headers={"User-Agent": "unimute-mc-corpus/1"})
    with urllib.request.urlopen(request, timeout=180) as response:
        data = response.read()
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    with open(dest, "wb") as handle:
        handle.write(data)
    return data


def main():
    options = parse(sys.argv[1:])
    rows = read_manifest(options["manifest"])
    into = options["into"]
    os.makedirs(into, exist_ok=True)
    missing = []
    bad = []
    for row in rows:
        dest = os.path.join(into, row["filename"])
        state = "cached"
        if not matches(dest, row):
            if options["check"] or not os.path.isfile(dest):
                if options["check"]:
                    missing.append(row["filename"])
                    continue
            if os.path.isfile(dest):
                try:
                    os.unlink(dest)
                except OSError:
                    pass
            try:
                download(row["url"], dest)
            except Exception as error:
                missing.append(row["filename"])
                print("MC_CORPUS_1211_ARTIFACT filename=%s state=fetch-failed url=%s error=%s"
                      % (row["filename"], row["url"], error), flush=True)
                continue
            if not matches(dest, row):
                try:
                    os.unlink(dest)
                except OSError:
                    pass
                bad.append(row["filename"])
                print("MC_CORPUS_1211_ARTIFACT filename=%s state=hash-mismatch url=%s expected_sha256=%s actual_sha256=%s"
                      % (row["filename"], row["url"], row["sha256"],
                         digest(dest, "sha256") if os.path.isfile(dest) else "file-removed"), flush=True)
                continue
            state = "downloaded"
        print("MC_CORPUS_1211_ARTIFACT filename=%s path=%s sha256=%s bytes=%s state=%s check=ok"
              % (row["filename"], dest, row["sha256"], row["size_bytes"], state), flush=True)

    on_disk = sorted(name for name in os.listdir(into) if name.endswith(".jar"))
    expected = sorted(row["filename"] for row in rows)
    absent = [name for name in expected if name not in on_disk]
    for name in absent:
        if name not in missing:
            missing.append(name)
    if missing:
        fail("missing", "缺件 %d 件（目录 %s）：%s" % (len(missing), into, ", ".join(missing)), missing)
    if bad:
        fail("hash", "哈希不符 %d 件（目录 %s）：%s" % (len(bad), into, ", ".join(bad)))
    extra = [name for name in on_disk if name not in expected]
    if extra:
        print("MC_CORPUS_1211_NOTE extra=%s（清单外文件，不影响测试取件）" % ",".join(extra), flush=True)
    print("MC_CORPUS_1211 ok count=%d path=%s export=UNIMUTE_MC_CORPUS_1_21_1=%s"
          % (len(rows), into, into), flush=True)


main()
PYTHON
