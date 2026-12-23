"""跨版本面：把「上游每个成员出现在哪些 mc_version」算成机器可读的三张表。

为什么这件事要机器做：47,033 条「同名同描述符在三版本都在」可以**一次写、全版本共用一份声明**；
32,056 条「只单版本存在」必须逐版本写。人眼分不出这两类，而分错了就是「1.21 的类在 1.20 上缺成员」。

输入契约（两种，按顺序试）：
  1. `--surface <tsv>`：每行 `owner\tname\tdescriptor\tmc_version`（UNIM-390 的 `surface-all.tsv` 归一化结果）；
  2. `--tables <dir>`：`libs/version-tables/<ver>/…tsv[.gz]`，每份带 `mc_version` 由目录名给出。

输出（写到 `--out` 目录，默认 `~/.capy/artifacts/captain-p1knad/handoffs/upstream/`）：
  * `mapping-cross-version.tsv`   `owner / name / descriptor / versions（逗号分隔）`
  * `shim-single-source.tsv`      只收「三版本以上都在」的成员：一次实现、全版本共用
  * `needs-human.tsv`             `prefix / class / member / descriptor / reason / suggestion`，脚本生成

判据：`needs-human.tsv` 的每一行都要能在生成器日志里找到「为什么跳过」的那一行——
本脚本因此把「原因」写成与 `classify.py` 同一套词（record / enum / abstract-method / …），
并在 `evidence` 列给出产出它的那条规则的入口（函数名）。
"""

from __future__ import annotations

import collections
import gzip
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import classify  # noqa: E402
import classfile  # noqa: E402
import upstreams  # noqa: E402

DEFAULT_OUT = os.path.expanduser("~/.capy/artifacts/captain-p1knad/handoffs/upstream")

# 与 `classify.py` 的原因词一一对应：机械解决不了的那几档
MACHINE_REASONS = {
    "record-type": ("record", "按 record 声明生成（字段 + 访问器），或手写"),
    "enum-constant-body": ("enum", "常量各自带实现体：逐常量写实现，或整类手写"),
    "enum-constructor": ("enum", "枚举构造器带状态：按上游构造器还原常量实参"),
    "not-declarable:synthetic": ("generic-bridge", "合成桥：由源码层声明自动生成，不单独写"),
    "not-declarable:anonymous-class": ("private-nested", "匿名/合成内部类：按语义手写"),
    "upstream-hot-path-body": ("abstract-method", "上游热路径实现体：需真语义，手写"),
    "constructor-initialises-state": ("parent-ctor", "构造器要初始化状态：手写或按上游还原"),
    "member-type-unresolved": ("missing-type", "签名里的类型不存在：先补那个类型"),
    "unresolvable-in-written-tree": ("missing-type", "写盘清单里没有这个类型：先补它"),
    "unresolvable-type": ("missing-type", "逐条复核时仍解析不到：先补那个类型"),
    "super-ctor-param": ("parent-ctor", "父类构造器形参不可写：整类不生成，先补父类型"),
    "super-ctor-unknown": ("parent-ctor", "父类是外部库、构造器不可知：先确认运行期供给方"),
    "super-constructor-absent": ("parent-ctor", "父类没有可用构造器：手写"),
    "class-super-unresolved": ("missing-type", "父类型不存在：先补父类型"),
    "annotation-default-missing": ("generic-bridge", "注解元素缺默认值：手写并补默认值"),
    "handwritten-edit-unsafe": ("abstract-method", "手写文件改不进去：人工改文件"),
    "class-incomplete": ("abstract-method", "凑不齐父类型要求的 abstract 面：人工补"),
}


def read_surface_all(path: str) -> dict[tuple[str, str, str], set[str]]:
    out: dict[tuple[str, str, str], set[str]] = collections.defaultdict(set)
    with open(path, encoding="utf-8") as handle:
        header = handle.readline().rstrip("\n").split("\t")
        index = {name: position for position, name in enumerate(header)}
        for line in handle:
            parts = line.rstrip("\n").split("\t")
            if len(parts) < len(header):
                continue
            owner = parts[index["owner"]] if "owner" in index else parts[0]
            name = parts[index["name"]] if "name" in index else parts[1]
            descriptor = parts[index["descriptor"]] if "descriptor" in index else parts[2]
            version = parts[index["mc_version"]] if "mc_version" in index else ""
            out[(owner, name, descriptor)].add(version)
    return out


def read_version_tables(root: str) -> dict[tuple[str, str, str], set[str]]:
    """`libs/version-tables/<ver>/*.tsv[.gz]`：每份的第一列是类、后面是成员/描述符（按表头认列）。"""
    out: dict[tuple[str, str, str], set[str]] = collections.defaultdict(set)
    if not os.path.isdir(root):
        return out
    for version in sorted(os.listdir(root)):
        package = os.path.join(root, version)
        if not os.path.isdir(package):
            continue
        # 版本表目录里还有 `maps/` `shim/` 这类派生目录，它们不是「某版本的类面」——
        # 只认 `\d+\.\d+` 这种版本号目录，免得不存在的簇被读成一堆版本。
        if not re.match(r"^\d+\.\d+", version):
            continue
        for name in sorted(os.listdir(package)):
            path = os.path.join(package, name)
            opener = gzip.open if name.endswith(".gz") else open
            try:
                with opener(path, "rt", encoding="utf-8") as handle:
                    header = handle.readline().rstrip("\n").split("\t")
                    index = {item: position for position, item in enumerate(header)}
                    owner_at = index.get("owner", index.get("class", 0))
                    name_at = index.get("member", index.get("name", 1))
                    desc_at = index.get("descriptor", index.get("desc", 2))
                    for line in handle:
                        parts = line.rstrip("\n").split("\t")
                        if len(parts) <= max(owner_at, name_at, desc_at):
                            continue
                        out[(parts[owner_at], parts[name_at], parts[desc_at])].add(version)
            except (OSError, UnicodeDecodeError):
                continue
    return out


def prefix_of(owner: str) -> str:
    parts = owner.split("/")
    return "/".join(parts[:2]) if len(parts) > 1 else owner


def write_outputs(rows: dict[tuple[str, str, str], set[str]], out_dir: str,
                  context: classify.Context | None = None) -> dict:
    os.makedirs(out_dir, exist_ok=True)
    total = len(rows)
    multi = {key: versions for key, versions in rows.items() if len(versions) > 1}
    with open(os.path.join(out_dir, "mapping-cross-version.tsv"), "w", encoding="utf-8", newline="\n") as handle:
        handle.write("owner\tname\tdescriptor\tversions\n")
        for (owner, name, descriptor), versions in sorted(rows.items()):
            handle.write("%s\t%s\t%s\t%s\n" % (owner, name, descriptor, ",".join(sorted(versions))))
    with open(os.path.join(out_dir, "shim-single-source.tsv"), "w", encoding="utf-8", newline="\n") as handle:
        handle.write("owner\tname\tdescriptor\tversions\n")
        for (owner, name, descriptor), versions in sorted(multi.items()):
            handle.write("%s\t%s\t%s\t%s\n" % (owner, name, descriptor, ",".join(sorted(versions))))

    # needs-human：能机器判的那几档，每条带「为什么跳过」的规则入口
    human_rows = []
    if context is not None:
        for (owner, name, descriptor), versions in sorted(rows.items()):
            model = context.index.models.get(owner)
            if model is None:
                human_rows.append((prefix_of(owner), owner, name, descriptor, "missing-type",
                                   "上游索引里没有这个类：先补它的源 jar（MISSING-INPUT 一行）",
                                   "upstreams.load"))
                continue
            member = next((item for item in list(model.methods) + list(model.fields)
                           if item.name == name and item.descriptor == descriptor), None)
            if member is None:
                continue
            bucket, reason = context._bucket(model, member, "P1")
            if bucket != classify.NEEDS_HUMAN:
                continue
            key = reason.split(":", 1)[0]
            category, suggestion = MACHINE_REASONS.get(reason, MACHINE_REASONS.get(key, ("missing-type", "人工判")))
            human_rows.append((prefix_of(owner), owner, name, descriptor, category, suggestion,
                               "classify.Context._bucket"))
    with open(os.path.join(out_dir, "needs-human.tsv"), "w", encoding="utf-8", newline="\n") as handle:
        handle.write("prefix\tclass\tmember\tdescriptor\treason\tsuggestion\tevidence\n")
        for row in human_rows:
            handle.write("\t".join(row) + "\n")
    return {"rows": total, "multi_version": len(multi), "single_version": total - len(multi),
            "needs_human": len(human_rows)}


def main(argv: list[str]) -> int:
    import argparse

    parser = argparse.ArgumentParser(prog="xversion")
    parser.add_argument("--surface", default=None, help="UNIM-390 的 surface-all.tsv（owner/name/descriptor/mc_version）")
    parser.add_argument("--tables", default=os.path.join(upstreams.REPO, "libs", "version-tables"))
    parser.add_argument("--out", default=DEFAULT_OUT)
    parser.add_argument("--with-context", action="store_true", help="同时算 needs-human（要读上游 jar）")
    args = parser.parse_args(argv)

    rows: dict[tuple[str, str, str], set[str]] = {}
    if args.surface and os.path.exists(args.surface):
        rows = read_surface_all(args.surface)
        source = args.surface
    else:
        if args.surface:
            print("MISSING-INPUT %s（不存在，退回 version-tables）" % args.surface)
        rows = read_version_tables(args.tables)
        source = args.tables
    if not rows:
        print("没有可用的输入：--surface 与 --tables 都没读到数据")
        return 2
    context = None
    if args.with_context:
        import mappings
        context = classify.Context(upstreams.load(), upstreams.own_sources(),
                                   upstreams.minecraft_classes(), mappings.table())
    bad = [key for key in rows if not re.match(r"^[\w$]+(/[\w$]+)+$", key[0])]
    if len(bad) > len(rows) // 10:
        print("输入不像「owner/name/descriptor」面（前 3 条示例：%s）——拒绝写出，"
              "请用 UNIM-390 的 surface-all.tsv（需含 owner/name/descriptor/mc_version 四列）"
              % ([item[0] for item in bad[:3]],))
        return 3
    stats = write_outputs(rows, args.out, context)
    print("xversion source=%s %s" % (source, " ".join("%s=%d" % item for item in sorted(stats.items()))))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
