#!/usr/bin/env python3
"""Batch load without launching the game: conversion + preflight + patch/shim plan only.

Runs the real entry point (`dev.unimute.host.LoaderMain`) without `--run`, so nothing is class-loaded,
no entrypoint fires, no world is created. One invocation per group; the loader prints one line per
artifact (`PASS` / `REFUSED <file> code=…` / `artifact … gaps=… refused=…`), which is what this tool
turns into `build/batchload/batchload-<group>.txt`.

The corpus on this device is stored as extracted trees (its original jars were unpacked), so each
artifact is repacked byte-for-byte per entry into a cache jar before the run. That is disclosed in the
output header: the repacked jar's sha256 is not the manifest sha256 of the published artifact.

Usage:
  python tools/batchload/batchload.py --group A
  python tools/batchload/batchload.py --group B
"""
import argparse
import hashlib
import os
import subprocess
import sys
import zipfile
from collections import Counter
from pathlib import Path

sys.path.insert(0, os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "shared"))
import inputs  # noqa: E402  （共享定位点在 tools/shared，路径要先进 sys.path）

GROUPS = {
    "A": ["maid"],
    "B": ["create", "maid", "overall", "render"],
}


def repack(src, dst):
    """Repack an extracted tree into a jar, entry bytes unchanged.

    Fixed entry timestamps: some corpus files carry an epoch mtime that zipfile refuses (pre-1980),
    and a fixed stamp also keeps the repacked jar byte-identical across runs.
    """
    dst.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(dst, "w", zipfile.ZIP_DEFLATED) as zf:
        for dirpath, _dirs, files in os.walk(src):
            for name in sorted(files):
                p = Path(dirpath, name)
                info = zipfile.ZipInfo(os.path.relpath(p, src).replace(os.sep, "/"), (1980, 1, 1, 0, 0, 0))
                info.compress_type = zipfile.ZIP_DEFLATED
                info.external_attr = 0o644 << 16
                zf.writestr(info, p.read_bytes())
    return dst


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def collect(corpus, groups):
    out = []
    for g in groups:
        gd = corpus / g
        if not gd.is_dir():
            print("WARN missing corpus group %s" % g, file=sys.stderr)
            continue
        for d in sorted(p for p in gd.iterdir() if p.is_dir()):
            out.append((g, d.name, d))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--group", choices=sorted(GROUPS) + ["Bprime"],
                    help="A = maid (3), B = all 45, Bprime = the deduplicated release combination")
    ap.add_argument("--list", default=str(Path("libs") / "corpus" / "batch-Bprime.list"),
                    help="artifact list for --group Bprime, one 'group/name' per line")
    ap.add_argument("--repo", default=".")
    # 这些全是**外部输入**：命令行 / 环境变量 / 仓库内生成物，三档之外就是 INPUT_MISSING 退出 2。
    # 此前它们各自默认到某一台机器上的目录（D:/Minecraft/meta/...、~/.capy/work/...），
    # 于是「缺输入」不痛：批量装载会拿旧件继续跑，报表上看起来和「跑过了」一样。
    ap.add_argument("--corpus", default=None,
                    help="解包后的语料根（<group>/<artifact>/）；也可用 UNIMUTE_BATCH_CORPUS")
    ap.add_argument("--jars", default=None,
                    help="重打包后的 jar 落点（每件一个子目录，可重建）；也可用 UNIMUTE_REFM_JARS")
    ap.add_argument("--dist", default=None,
                    help="loader-dist 目录（含 classpath.txt 与映射表）；也可用 UNIMUTE_LOADER_DIST，"
                         "缺省取 <repo>/build/loader-dist")
    ap.add_argument("--host-jar", default=None,
                    help="1.20.1 客户端 jar（宿主字节）；也可用 UNIMUTE_MC_CLIENT_JAR，"
                         "缺省取 <repo>/build/mojang-inputs/artifacts/1.20.1/client.jar")
    ap.add_argument("--library-root", default=None,
                    help="1.20.1 库树根；也可用 UNIMUTE_MC_LIBRARIES，缺省取 <repo>/build/mojang-inputs/libraries")
    ap.add_argument("--version-json", default=None)
    ap.add_argument("--java", default=None,
                    help="跑装载用的 java；也可用 UNIMUTE_JAVA（两者都不给就是 INPUT_MISSING）")
    ap.add_argument("--out", default=None)
    ap.add_argument("--timeout", type=int, default=1800)
    args = ap.parse_args()

    repo = Path(args.repo).resolve()
    outdir = Path(args.out) if args.out else repo / "build" / "batchload"
    outdir.mkdir(parents=True, exist_ok=True)
    corpus = inputs.resolve(
        "语料根（解包后的 <group>/<artifact>/）",
        "用 --corpus 指过去，或导出 UNIMUTE_BATCH_CORPUS=<语料根>",
        explicit=args.corpus, env="UNIMUTE_BATCH_CORPUS", repo_root=repo)
    dist = inputs.resolve(
        "loader-dist 目录（classpath.txt 与映射表在这一格里）",
        "用 --dist 指过去，或导出 UNIMUTE_LOADER_DIST；打包由 scripts/loader-dist.sh 做",
        explicit=args.dist, env="UNIMUTE_LOADER_DIST",
        repo_local="build/loader-dist", repo_root=repo)
    jars_root = Path(args.jars).expanduser().resolve() if args.jars else inputs.resolve(
        "重打包 jar 的落点",
        "用 --jars 指一个可写的目录，或导出 UNIMUTE_REFM_JARS=<目录>",
        env="UNIMUTE_REFM_JARS", repo_root=repo)
    jars_root.mkdir(parents=True, exist_ok=True)
    host_jar = inputs.resolve(
        "1.20.1 客户端 jar（宿主字节）",
        "用 --host-jar 指过去，或导出 UNIMUTE_MC_CLIENT_JAR；"
        "或用 scripts/fetch-mojang-inputs.sh 生成 build/mojang-inputs/artifacts/1.20.1/client.jar",
        explicit=args.host_jar, env="UNIMUTE_MC_CLIENT_JAR",
        repo_local="build/mojang-inputs/artifacts/1.20.1/client.jar", repo_root=repo, kind="file")
    library_root = inputs.resolve(
        "1.20.1 库树根",
        "用 --library-root 指过去，或导出 UNIMUTE_MC_LIBRARIES；"
        "或用 scripts/fetch-mojang-inputs.sh 生成 build/mojang-inputs/libraries",
        explicit=args.library_root, env="UNIMUTE_MC_LIBRARIES",
        repo_local="build/mojang-inputs/libraries", repo_root=repo)
    java = inputs.require_tool("java（跑装载）",
                               "用 --java 指过去，或导出 UNIMUTE_JAVA=<java 可执行文件>",
                               explicit=args.java, env="UNIMUTE_JAVA")

    if args.group is None:
        ap.error("one of --group is required")
    if args.group == "Bprime":
        listed = [l.strip() for l in Path(args.list).read_text(encoding="utf-8").splitlines() if l.strip()]
        artifacts = []
        for entry in listed:
            g, name = entry.split("/", 1)
            path = corpus / g / name
            if not path.is_dir():
                print("WARN listed artifact missing: %s" % entry, file=sys.stderr)
                continue
            artifacts.append((g, name, path))
    else:
        artifacts = collect(corpus, GROUPS[args.group])
    if not artifacts:
        print("no artifacts for group %s" % args.group, file=sys.stderr)
        return 2

    jars = []
    for g, name, src in artifacts:
        dst = jars_root / name / (name + ".jar")
        if not dst.is_file() or dst.stat().st_size < 1024:
            repack(src, dst)
        jars.append(dst)

    classpath = [dist / line.strip() for line in (dist / "classpath.txt").read_text(encoding="utf-8").splitlines()
                 if line.strip()]
    mappings = dist / "official-mojmap-intermediary-d725f882.tiny"
    version_json = Path(args.version_json) if args.version_json else repo / "libs" / "version-json" / "1.20.1-47.4.28.json"
    dump = Path.home() / ".capy" / "work" / ("batchload-%s-unmapped.tsv" % args.group)

    cmd = [str(java), "-Xmx1200m", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8",
           "-Dstderr.encoding=UTF-8", "-cp", ";".join(str(p) for p in classpath),
           "dev.unimute.host.LoaderMain",
           "--version-json", str(version_json),
           "--libraries", str(library_root),
           "--mappings", str(mappings),
           "--dump-unmapped", str(dump),
           str(host_jar)] + [str(j) for j in jars]

    proc = subprocess.run(cmd, capture_output=True, timeout=args.timeout)
    stdout = proc.stdout.decode("utf-8", "replace")
    stderr = proc.stderr.decode("utf-8", "replace")

    refused_code = {}
    refused_detail = {}
    outcome = {}
    gaps = {}
    attrib = {}
    for line in stdout.splitlines():
        if line.startswith("REFUSED ") and " code=" in line:
            parts = line.split()
            file = parts[1]
            code = next((p[5:] for p in parts if p.startswith("code=")), "?")
            refused_code.setdefault(file, code)
            detail = line.split("detail=", 1)[1] if "detail=" in line else ""
            refused_detail.setdefault(file, detail)
        elif line.startswith("PASS "):
            file = line.split()[1]
            outcome[file] = "PASS"
        elif line.startswith("artifact mod="):
            fields = dict(p.split("=", 1) for p in line.split() if "=" in p)
            file = fields.get("file", "?")
            gaps[file] = int(fields.get("gaps", "0"))
            # 归因由产品算好（DashboardBucket）：这里只搬字段，不按拒绝码重判——
            # 产物里再推一遍就会出现「这一行说模组缺陷、报表说加载器债」。
            attrib[file] = fields.get("attrib", "MISSING")
            if int(fields.get("refused", "0")) > 0:
                outcome[file] = "REFUSED"

    unmapped = Counter()
    if dump.is_file():
        for line in dump.read_text(encoding="utf-8", errors="replace").splitlines():
            cols = line.split("\t")
            if len(cols) >= 2:
                unmapped[cols[1]] += 1

    rows = []
    for g, name, _src in artifacts:
        file = name + ".jar"
        verdict = outcome.get(file, "NO-VERDICT")
        if verdict == "PASS" and gaps.get(file, 0) > 0:
            verdict = "PARTIAL"
        code = refused_code.get(file, "-")
        rows.append((name, verdict, code, gaps.get(file, 0), unmapped.get(name, unmapped.get(file, 0)),
                     attrib.get(file, "MISSING")))

    counts = Counter(r[1] for r in rows)
    codes = Counter(r[2] for r in rows if r[2] != "-")
    coverage = [l for l in stdout.splitlines() if l.startswith("host-index coverage=")]

    lines = []
    lines.append("# batchload group=%s (LoaderMain, no --run: no game, no world, no entrypoint)" % args.group)
    lines.append("# artifacts=%d loader.jar=%s build.sha=%s" % (len(rows), sha256(dist / "unimute-loader.jar")[:16],
                                                               _build_sha(dist)))
    lines.append("# host.jar=%s" % host_jar.name)
    lines.append("# mappings=%s sha256=%s" % (mappings.name, sha256(mappings)[:16]))
    lines.append("# corpus=%s (extracted trees, repacked per entry; jar sha256 != published artifact sha256)"
                 % corpus.name)
    for line in coverage:
        lines.append("# " + line)
    if stderr.strip():
        first = stderr.strip().splitlines()[0]
        lines.append("# stderr.first=%s" % first[:300])
    lines.append("# exit=%d" % proc.returncode)
    for name, verdict, code, gap, unm, bucket in rows:
        lines.append("artifact=%s verdict=%s refusal=%s unmapped=%d gaps=%d attrib=%s"
                     % (name, verdict, code, unm, gap, bucket))
        detail = refused_detail.get(name + ".jar", "")
        if detail:
            lines.append("#   detail: " + " ".join(detail.split())[:400])
    top = " ".join("%s:%d" % (c, n) for c, n in codes.most_common(10)) or "-"
    lines.append("batch group=%s artifacts=%d pass=%d refused=%d partial=%d topcodes=%s"
                 % (args.group, len(rows), counts.get("PASS", 0), counts.get("REFUSED", 0),
                    counts.get("PARTIAL", 0), top))
    lines.append(_attrib_line(rows))
    text = "\n".join(lines) + "\n"
    target = outdir / ("batchload-%s.txt" % args.group)
    target.write_text(text, encoding="utf-8", newline="\n")
    print(text.strip().splitlines()[-1])
    return 0


def _attrib_line(rows):
    """三桶件数与占比。缺 attrib 的件单列 `missing`——记 0 会把「没量」说成「没有债」。"""
    buckets = {"none": 0}
    for bucket in ("加载器债", "模组缺陷", "冲突"):
        buckets[bucket] = 0
    missing = 0
    unjudged = 0
    for _name, verdict, _code, _gap, _unm, bucket in rows:
        if verdict == "NO-VERDICT":
            unjudged += 1
        elif bucket not in buckets:
            missing += 1
        else:
            buckets[bucket] += 1
    judged = sum(buckets.values()) + missing
    ratio = "未取到" if judged == 0 or missing else "%.4f" % (buckets["加载器债"] / judged)
    return ("batch-attrib artifacts=%d clean=%d our_debt=%d mod_defect=%d conflict=%d missing=%d unjudged=%d"
            " our_debt_ratio=%s"
            % (judged, buckets["none"], buckets["加载器债"], buckets["模组缺陷"], buckets["冲突"], missing, unjudged,
               ratio))


def _build_sha(dist):
    try:
        with zipfile.ZipFile(dist / "unimute-loader.jar") as zf:
            props = zf.read("unimute-build.properties").decode("utf-8", "replace")
        for line in props.splitlines():
            if line.startswith("sha="):
                return line[4:].strip()
    except Exception:  # noqa: BLE001
        pass
    return "?"


if __name__ == "__main__":
    try:
        sys.exit(main())
    except inputs.MissingInput as failure:
        print(str(failure), file=sys.stderr)
        sys.exit(2)
