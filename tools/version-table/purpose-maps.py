#!/usr/bin/env python3
"""按用途分类的跨版本映射行生成器：`libs/version-tables/crossversion/<版本>-purpose-maps-<sha8>.tsv.gz`。

每一步在做什么
==============
1. **读一张三列 tiny 表**（`official / mojmap / intermediary`），列的顺序**按表头认，不按位置**——
   这个仓库因为「拿列位当命名空间」已经错过一次。
2. **按用途分类**：类别与它的判据全部来自 `taxonomy.json` 的 `purposes[].signals`，这里不写第二份规则；
   没有信号命中的落 `unclassified`（显式的一桶，不是「其余都算普通」）。
3. **写行**：`用途类别 / 上游名 / 中间名 / 官方名 / 适用版本区间 / 来源+sha`，六列，制表符分隔。
   上游名 = mojmap（模组按它编译）、中间名 = intermediary（运行期）、官方名 = official（原版 jar 里的名字）；
   这三个命名空间由表头回答，写进 `.properties` 的 `namespaces` 一栏。
4. **写完先断言再落盘**（卡片第 2 条）：`mapped > 0` 且 `intermediary`（`class_` 形态）计数 > 0。
   翻转方向错了会得到一张全 identity 的表——那种表看起来「全部解析成功」，实际什么都没映射。

为什么这个断言必须写在生成器里
==============================
方向错了不会报错：`from`/`to` 反过来，每一行的上游名与中间名就都成了同一个字符串，
消费方查什么都能查到，报表上每一条都是「已映射」。这类假绿只能靠生成时量出来挡，
而不是靠事后有人想起去看一眼。

退出码：0 = 表已写出；2 = 断言不过（表**没有**写出，并说明是哪一条断言、量到了多少）；1 = 输入坏了。

用法
====
    python tools/version-table/purpose-maps.py --version 1.20.1 \
        --tiny libs/maps/official-mojmap-intermediary-d725f882.tiny
    python tools/version-table/purpose-maps.py --version 1.20.1 --tiny <路径> --dry-run
"""

from __future__ import annotations

import argparse
import gzip
import hashlib
import json
import os
import re
import sys
from pathlib import Path

FORMAT = "purpose-map v1"
DATA_DIR = "libs/version-tables/crossversion"
TAXONOMY = DATA_DIR + "/taxonomy.json"
MAPS_MANIFEST = "libs/maps/manifest.json"

# 需要一个「中间名形态」的判据：intermediary 的名字长这样（类名带 class_）。
# 它同时是翻转方向的探针：方向反了，这一列会是 mojmap 名，class_ 计数就是 0。
INTERMEDIARY_SHAPE = re.compile(r"(^|/)class_\d+")


def sha256(content: bytes) -> str:
    return hashlib.sha256(content).hexdigest()


def read_tiny(path: Path) -> tuple[list[str], list[tuple[str, str, str]]]:
    """读 tiny v2 的类行。返回 (表头命名空间, [(official, mojmap, intermediary)])。

    只收类行（`c`）：成员行的用途分类要靠宿主类的用途，与这一层无关。
    """
    if not path.is_file():
        raise SystemExit(f"取不到 tiny 表：{path}")
    lines = path.read_text(encoding="utf-8").splitlines()
    if not lines:
        raise SystemExit(f"{path} 是空的")
    header = lines[0].split("\t")
    if len(header) < 4 or header[0] != "tiny" or header[1] != "2":
        raise SystemExit(f"{path} 的表头不是 tiny v2：{lines[0]!r}")
    namespaces = header[3:]
    if namespaces != ["official", "mojmap", "intermediary"]:
        raise SystemExit(
            f"{path} 的命名空间是 {namespaces}：这一步只认 official/mojmap/intermediary 三列"
            "（名字由表头回答，按位置猜会把三列各错一位）"
        )
    rows: list[tuple[str, str, str]] = []
    for line in lines[1:]:
        if not line.startswith("c\t"):
            continue
        columns = line.split("\t")
        if len(columns) != 4:
            raise SystemExit(f"{path} 的类行不是四列：{line!r}")
        rows.append((columns[1], columns[2], columns[3]))
    if not rows:
        raise SystemExit(f"{path} 里一条类行都没有")
    return namespaces, rows


def load_taxonomy(root: Path) -> dict:
    path = root / TAXONOMY
    if not path.is_file():
        raise SystemExit(f"取不到决策表：{path}（先落 taxonomy.json，再生成映射行）")
    taxonomy = json.loads(path.read_text(encoding="utf-8"))
    for purpose in taxonomy.get("purposes") or []:
        if not purpose.get("id"):
            raise SystemExit("决策表里有用途没有 id")
    return taxonomy


def classify(taxonomy: dict, internal_name: str) -> str:
    """按决策表声明的信号分类；命中第一个就算。**规则只有这一份**（数据），生成器不另外写判断。"""
    for purpose in taxonomy["purposes"]:
        for signal in purpose.get("signals") or []:
            kind = signal["kind"]
            value = signal["value"]
            if kind == "package-prefix" and internal_name.startswith(value):
                return purpose["id"]
            if kind == "simple-name" and internal_name.rsplit("/", 1)[-1] == value:
                return purpose["id"]
    return "unclassified"


def build(root: Path, version: str, tiny: Path) -> tuple[bytes, dict]:
    taxonomy = load_taxonomy(root)
    namespaces, classes = read_tiny(tiny)
    source_sha = sha256(tiny.read_bytes())

    counts: dict[str, int] = {purpose["id"]: 0 for purpose in taxonomy["purposes"]}
    rows: list[str] = []
    mapped = 0
    intermediary_names = 0
    official_names = 0
    for official, mojmap, intermediary in sorted(classes, key=lambda row: (row[1], row[0])):
        purpose = classify(taxonomy, mojmap)
        if purpose not in counts:
            raise SystemExit(f"分类结果 {purpose} 不在决策表的用途里")
        counts[purpose] += 1
        if intermediary and intermediary != mojmap:
            mapped += 1
        if intermediary and INTERMEDIARY_SHAPE.search(intermediary):
            intermediary_names += 1
        if official:
            official_names += 1
        rows.append("\t".join([purpose, mojmap, intermediary, official, f"[{version}]", source_sha[:8]]))

    header = "\n".join(
        [
            f"# {FORMAT}",
            # 列语义写在数据自己身上：读侧按这一行绑定命名空间，**不按列位猜**。
            # 这个仓库因为「拿列位当命名空间」已经错过一次，而错位不报错——它只会让每条查询查的是
            # 隔壁那一列的名字，报表上全是「目标不存在」。
            "# upstream=" + namespaces[1] + " middle=" + namespaces[2] + " official=" + namespaces[0],
            "# 六列：用途类别 / 上游名 / 中间名 / 官方名 / 适用版本区间 / 来源(表 sha 前 8 位)",
            "# 分类规则来自 libs/version-tables/crossversion/taxonomy.json 的 purposes[].signals，本文件不另写一份",
        ]
    )
    content = (header + "\n" + "\n".join(rows) + "\n").encode("utf-8")

    assertions = {
        "rows > 0": len(rows),
        "rows.mapped > 0": mapped,
        "rows.intermediary > 0": intermediary_names,
        "rows.official > 0": official_names,
    }
    failures = [f"{name} 量到 {value}" for name, value in assertions.items() if value <= 0]
    if failures:
        raise SystemExit(
            "断言不过，表没有写出： " + "；".join(failures)
            + "。mapped/intermediary 为 0 通常意味着方向反了（全 identity 的假绿）"
        )

    properties = {
        "format": FORMAT,
        "version": version,
        "versions": f"[{version}]",
        # 列语义**只声明一处**：表内第二行（`# upstream=… middle=… official=…`），读侧按它绑定。
        # 这里再写一份 `column.*` 就是两份说法：将来分叉不会有人发现，所以不写。
        "namespaces": ",".join(namespaces),
        "source.tiny.name": tiny.name,
        "source.tiny.sha256": source_sha,
        "generator": "tools/version-table/purpose-maps.py",
        "rows": len(rows),
        "rows.mapped": mapped,
        "rows.intermediary": intermediary_names,
        "rows.official": official_names,
        "assertion.rows.mapped.gt.zero": "ok",
        "assertion.rows.intermediary.gt.zero": "ok",
        "purposes": ",".join(sorted(counts)),
    }
    for purpose, count in sorted(counts.items()):
        properties[f"purpose.{purpose}.rows"] = count
    return content, properties


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="按用途分类的跨版本映射行")
    parser.add_argument("--version", required=True, help="这张表适用的 Minecraft 版本（写进每行的适用区间）")
    parser.add_argument("--tiny", required=True, help="三列 tiny 表（official/mojmap/intermediary）")
    parser.add_argument("--out-dir", default=DATA_DIR, help=f"输出目录（默认 {DATA_DIR}）")
    parser.add_argument("--dry-run", action="store_true", help="只打印读数，不写文件")
    args = parser.parse_args(argv)

    root = Path(os.environ.get("UNIMUTE_REPO_ROOT", ".")).resolve()
    if not (root / "contracts").is_dir():
        print(f"找不到仓库根（{root}）：用 UNIMUTE_REPO_ROOT 指定", file=sys.stderr)
        return 1
    tiny = Path(args.tiny)
    tiny = tiny if tiny.is_absolute() else root / tiny

    content, properties = build(root, args.version, tiny)

    declared = declared_version(root, tiny)
    if declared is not None and declared != args.version:
        # 版本号是判据的输入：一份写 1.20.1 的表被当成 1.21.1 用，结论会整批指向模组。
        print(f"版本与 libs/maps/manifest.json 的登记不一致：参数 {args.version}、清单 {declared}",
              file=sys.stderr)
        return 1

    digest = sha256(content)
    name = f"{args.version}-purpose-maps-{digest[:8]}.tsv.gz"
    properties["sha256"] = digest
    properties["bytes"] = len(content)
    properties_text = "\n".join(
        [f"# {FORMAT}：{args.version}，{len(properties)} 条自述，逐条可核", ""]
        + [f"{key}={value}" for key, value in properties.items()]
    ) + "\n"

    print(f"table={name}")
    print(f"  rows={properties['rows']} mapped={properties['rows.mapped']}"
          f" intermediary={properties['rows.intermediary']} official={properties['rows.official']}")
    for key in sorted(k for k in properties if k.startswith("purpose.") and k.endswith(".rows")):
        purpose = key[len("purpose.") : -len(".rows")]
        print(f"  purpose {purpose} rows={properties[key]}")
    print(f"  sha256={digest[:16]}")

    if args.dry_run:
        return 0
    out_dir = root / args.out_dir
    out_dir.mkdir(parents=True, exist_ok=True)
    (out_dir / name).write_bytes(gzip.compress(content, mtime=0))
    (out_dir / name.replace(".tsv.gz", ".properties")).write_text(properties_text, encoding="utf-8", newline="\n")
    print(f"written {out_dir.relative_to(root).as_posix()}/{name}")
    print("下一步：python tools/version-table/crossversion-manifest.py 更新清单")
    return 0


def declared_version(root: Path, tiny: Path) -> str | None:
    """`libs/maps/manifest.json` 里这张表登记的版本；清单里没有它就不作判断（返回 None）。"""
    path = root / MAPS_MANIFEST
    if not path.is_file():
        return None
    manifest = json.loads(path.read_text(encoding="utf-8"))
    for table in manifest.get("tables") or []:
        if table.get("file") == tiny.name:
            return table.get("version")
    return None


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
