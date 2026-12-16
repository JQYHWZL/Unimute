#!/usr/bin/env python3
"""surface_matrix — 把 `net/minecraftforge/**` 的垫片面按**版本线**量出来。

要回答的问题（不是「缺多少类」，是「能不能按版本线补」）：

1. 每条 MC 线上，Forge 的 `net/minecraftforge/**` 公开面有多少个类？
2. 我们现在的垫片树（`src/main/java`，是照 1.20.1 写的）在**别的线**上命中多少个？
   命中里有多少个签名**完全一致**（= 一份源码可以同时服务这些线），多少个**不一致**
   （= 合并成一份就会在改一版时打断另一版，必须按版本线分目录）。
3. 哪些类只在某一条线上存在（= 只属于该线的垫片）。

不判「缺席」：判缺席需要该版本的 host jar（`upstream_surface.py:304` 用
`surf["mc"] == args.host_mc` 门控，其它版本整片落 `OTHER_VERSION 不判`）。本脚本只数
**上游面**与**我们树里的同名类**，两样都不需要 host jar，所以能覆盖全部版本线。

签名一致性怎么算：对每个类取 `public`/`protected` 的字段与方法，按
`access name descriptor` 排序后哈希。私有成员不进摘要——链接期看不到它们，
私有成员差异不构成「不能共用一份垫片」。

用法：
    python tools/classgate/shims/forge/surface_matrix.py --fetch --record-sha
    python tools/classgate/shims/forge/surface_matrix.py --offline

产物（都在 tools/classgate/shims/forge/ 下）：
    surface-<line>.tsv   每条线一个：class / kind / members / digest
    cross-version.tsv    类 × 线 的交叉表，带 verdict
    summary.tsv          每条线一行汇总
"""

from __future__ import annotations

import argparse
import hashlib
import io
import os
import sys
import urllib.request
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.abspath(os.path.join(HERE, "..", "..", "..", ".."))
sys.path.insert(0, os.path.join(REPO, "tools", "shimgen"))

import shimgen as sg  # noqa: E402

PREFIX = "net/minecraftforge/"
PUBLIC_BITS = 0x0001 | 0x0004  # ACC_PUBLIC | ACC_PROTECTED


def sha256_of(path: str) -> str:
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def load_versions(path: str) -> list[dict]:
    rows: list[dict] = []
    header = None
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            line = line.rstrip("\n")
            if not line or line.startswith("#"):
                continue
            cells = line.split("\t")
            if header is None:
                header = cells
                continue
            rows.append(dict(zip(header, cells)))
    return rows


def fetch(url: str, dest: str) -> None:
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    # maven.minecraftforge.net 对 urllib 默认 UA 返 403；curl 可以。带上显式 UA。
    request = urllib.request.Request(url, headers={"User-Agent": "unimute-surface-matrix/1.0"})
    with urllib.request.urlopen(request, timeout=120) as response, open(dest, "wb") as handle:
        while True:
            chunk = response.read(1 << 20)
            if not chunk:
                break
            handle.write(chunk)


def surface_of_jar(path: str) -> dict[str, tuple[str, str, int]]:
    """class → (全签名摘要, 成员名摘要, 公开成员数)。

    两个摘要都要，因为一个不够：
    * 全签名含描述符，而**描述符里的 MC 类型名本身会随版本搬包**（1.13/1.16 的
      `net/minecraft/item/Item` 在 1.17+ 变成 `net/minecraft/world/item/Item`）。
      跨世代直接比描述符，会把「同一个 API」判成「变了」——那是判据错，不是发现。
    * 成员名摘要只看名字集合，与命名空间无关，才是「这个类的 API 形状有没有变」的可用信号。
    """
    table: dict[str, tuple[str, str, int]] = {}
    with zipfile.ZipFile(path) as jar:
        for name in jar.namelist():
            if not name.endswith(".class") or not name.startswith(PREFIX):
                continue
            binary = name[:-6]
            if "$" in binary.rsplit("/", 1)[-1] and binary.rsplit("$", 1)[-1].isdigit():
                continue  # 匿名类：模组无法按名引用，不进面
            if binary.endswith("/package-info") or binary == "package-info":
                # package-info 不是类型：它承载包级注解，没有名字可被引用。
                # 把它算进「缺类」会让清单永远清不掉（javasource 也永远不会把它报成已提供）。
                continue
            data = jar.read(name)
            try:
                parsed = sg.ClassFile(data)
            except Exception as error:  # noqa: BLE001  解析器不配当尺子时要说出来，不是跳过
                raise SystemExit("class 解析失败 %s: %s" % (name, error))
            members = []
            for field in parsed.fields:
                if field["access"] & PUBLIC_BITS:
                    members.append("F %d %s %s" % (field["access"], field["name"], field["desc"]))
            for method in parsed.methods:
                if method["access"] & PUBLIC_BITS:
                    members.append("M %d %s %s" % (method["access"], method["name"], method["desc"]))
            members.sort()
            names = sorted({item.split(" ", 3)[2] for item in members})
            digest = hashlib.sha256("\n".join(members).encode()).hexdigest()[:16]
            name_digest = hashlib.sha256("\n".join(names).encode()).hexdigest()[:16]
            table[binary] = (digest, name_digest, len(members))
    return table


def shim_classes(root: str) -> set[str]:
    """垫片树里**声明**了哪些类，含嵌套（`Outer$Inner`）。

    **不能按文件名数**：`ForgeConfigSpec$ValueSpec` 这种嵌套类永远不会有自己的 .java，
    按文件名数会把「已经写在外部类里」的类报成缺席。这个错我在 2026-12-16 犯过一次
    （把 158 条 core 报成「缺 76」，实际只缺 53），所以这里改用 `javasource.scan`——
    它去注释、去字符串后按花括号深度还原 `Outer$Inner`。
    """
    if os.path.join(REPO, "tools", "classgate") not in sys.path:
        sys.path.insert(0, os.path.join(REPO, "tools", "classgate"))
    import javasource  # noqa: PLC0415  同一个包里的解析器，只有它认嵌套

    tree = javasource.scan(root, ("net.minecraftforge",))
    return tree.internal_names()


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--versions", default=os.path.join(HERE, "versions.tsv"))
    parser.add_argument("--cache", default=os.path.join(HERE, "cache"))
    parser.add_argument("--shims", default=os.path.join(REPO, "src", "main", "java"))
    parser.add_argument("--fetch", action="store_true", help="缺失的 jar 去下载")
    parser.add_argument("--record-sha", action="store_true", help="把 sha256 回填 versions.tsv")
    parser.add_argument("--offline", action="store_true", help="只用 cache 里已有的 jar；缺了就报错")
    args = parser.parse_args()

    rows = load_versions(args.versions)
    if not rows:
        raise SystemExit("versions.tsv 里没有数据行")

    shims = shim_classes(args.shims)
    print("shim tree: %d 个 net/minecraftforge 源文件" % len(shims))

    surfaces: dict[str, dict[str, tuple[str, str, int]]] = {}
    filled: dict[str, str] = {}
    for row in rows:
        line = row["line"]
        jar_path = os.path.join(args.cache, row["jar"])
        if not os.path.exists(jar_path):
            if args.offline or not args.fetch:
                raise SystemExit("%s 不在 cache 里（%s）；加 --fetch 或去掉 --offline" % (line, jar_path))
            print("fetching %s …" % line)
            fetch(row["url"], jar_path)
        actual = sha256_of(jar_path)
        declared = row.get("sha256", "")
        if declared and declared != actual:
            raise SystemExit("%s 的 sha256 与 versions.tsv 不符：表里 %s，实际 %s" % (line, declared, actual))
        filled[line] = actual
        surfaces[line] = surface_of_jar(jar_path)
        print("%-14s mc=%-7s classes=%-5d sha256=%s" % (line, row["mc"], len(surfaces[line]), actual[:16]))

    lines = [row["line"] for row in rows]

    for line in lines:
        out = os.path.join(HERE, "surface-%s.tsv" % line)
        with open(out, "w", encoding="utf-8") as handle:
            handle.write("class\tkind\tmembers\tdigest\n")
            for binary in sorted(surfaces[line]):
                digest, name_digest, members = surfaces[line][binary]
                handle.write("%s\t%s\t%d\t%s\t%s\n"
                             % (binary, "TOP" if "$" not in binary else "NESTED", members, digest, name_digest))

    everywhere: set[str] = set()
    for line in lines:
        everywhere |= set(surfaces[line])

    cross = os.path.join(HERE, "cross-version.tsv")
    verdict_count: dict[str, int] = {}
    names_count: dict[str, int] = {}
    with open(cross, "w", encoding="utf-8") as handle:
        handle.write("class\tlines_present\tlines_total\tverdict\tnames_verdict\tshim_present\tmember_counts\n")
        for binary in sorted(everywhere):
            present = [line for line in lines if binary in surfaces[line]]
            digests = {surfaces[line][binary][0] for line in present}
            name_digests = {surfaces[line][binary][1] for line in present}

            def classify(changed: bool, present=present) -> str:
                if len(present) == len(lines):
                    return "ALL_LINES_VARIANT" if changed else "ALL_LINES_SAME"
                if len(present) == 1:
                    return "ONLY_IN_%s" % present[0]
                return "SOME_LINES_VARIANT" if changed else "SOME_LINES_SAME"

            verdict = classify(len(digests) > 1)
            names_verdict = classify(len(name_digests) > 1)
            in_shim = binary in shims
            counts = ",".join("%s:%d" % (line, surfaces[line][binary][2]) for line in present)
            handle.write("%s\t%d\t%d\t%s\t%s\t%s\t%s\n"
                         % (binary, len(present), len(lines), verdict, names_verdict,
                            "yes" if in_shim else "no", counts))
            verdict_count[verdict] = verdict_count.get(verdict, 0) + 1
            names_count[names_verdict] = names_count.get(names_verdict, 0) + 1

    summary = os.path.join(HERE, "summary.tsv")
    with open(summary, "w", encoding="utf-8") as handle:
        handle.write("line\tmc\tclasses\tshim_present\tshim_absent\tsha256\n")
        for row in rows:
            line = row["line"]
            names = set(surfaces[line])
            hit = len(names & shims)
            handle.write("%s\t%s\t%d\t%d\t%d\t%s\n"
                         % (line, row["mc"], len(names), hit, len(names) - hit, filled[line]))

    print()
    print("%-14s %-8s %-8s %-8s" % ("line", "classes", "shim-hit", "shim-miss"))
    for row in rows:
        names = set(surfaces[row["line"]])
        print("%-14s %-8d %-8d %-8d" % (row["line"], len(names), len(names & shims), len(names - shims)))

    print()
    print("cross-version verdicts (全签名，描述符含版本内 MC 包名，跨世代会高估变化):")
    for verdict in sorted(verdict_count):
        print("  %-22s %d" % (verdict, verdict_count[verdict]))
    print("cross-version verdicts (只看成员名，与命名空间无关):")
    for verdict in sorted(names_count):
        print("  %-22s %d" % (verdict, names_count[verdict]))

    if args.record_sha:
        write_back(args.versions, rows, filled)
        print("\nversions.tsv 已回填 sha256")


def write_back(path: str, rows: list[dict], filled: dict[str, str]) -> None:
    header_line = None
    body_after = []
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            if not line.startswith("#") and header_line is None:
                header_line = line.rstrip("\n")
                continue
            if header_line is None:
                body_after.append(line.rstrip("\n"))
    header = header_line.split("\t")
    index = header.index("sha256")
    with open(path, "w", encoding="utf-8") as handle:
        for line in body_after:
            handle.write(line + "\n")
        handle.write(header_line + "\n")
        for row in rows:
            cells = [row[name] for name in header]
            cells[index] = filled[row["line"]]
            handle.write("\t".join(cells) + "\n")


if __name__ == "__main__":
    sys.exit(main())
