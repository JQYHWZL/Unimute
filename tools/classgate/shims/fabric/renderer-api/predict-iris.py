#!/usr/bin/env python3
"""装 Iris / Oculus 时**我们会看到什么**：按真实制品逐条预测失败点（不是事后现场查）。

判据全部来自可复算的输入：
* 两个真实制品 `iris-1.7.6+mc1.20.1.jar`、`oculus-mc1.20.1-1.8.0.jar`（modrinth CDN，清单见 `scripts/corpus-1201.tsv`）；
* 我们的垫片树 `src/main/java`（「现在能不能解析」）；
* Indigo 闭包两栏 `tools/classgate/shims/fabric/renderer-api/capability-split.tsv`
  （`host-lacks-capability` 的那批 = 我们决定不建的 impl 面）；
* 失败形态与码取自仓内产出点原文：
  - 类常量缺类 → `dev/unimute/host/HostClassLoader.java:826` 的
    `HostCodes.HOST_CLASS_ABSENT + ": " + missing + " 解析 " + name + " 的过程中缺这一环，取不到字节；请求方 " + requester`
  - `@Mixin(targets=)` 指向不存在的类 → `MIXIN_TARGET_CLASS_UNRESOLVED`（`host/RuntimeKernel`、`failure/Refusals` 侧）
  - 垫片成员没实现 → `HostFailure.SHIM_MEMBER_UNIMPLEMENTED`（`host/RegistryBridge#shimMemberUnimplemented`）

用法：
    python tools/classgate/shims/fabric/renderer-api/predict-iris.py \
        --artifact <iris.jar> --artifact <oculus.jar>

输出：`iris-prediction.tsv`（一行一条引用）+ 终端摘要计数。
"""

from __future__ import annotations

import argparse
import io
import os
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
CLASSGATE = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
REPO = os.path.abspath(os.path.join(HERE, "..", "..", "..", "..", ".."))
sys.path.insert(0, CLASSGATE)

import classfile  # noqa: E402

FABRIC = "net/fabricmc/"


def iter_classes(path: str):
    """逐类产出；**嵌套 jar 也要下潜**——iris 把 renderer 兼容层放在 `META-INF/jars/*.jar` 里，
    只读顶层会把 27 个 fabric 引用读成个位数（第一版就漏了这一层）。"""
    with zipfile.ZipFile(path) as outer:
        sources = [outer]
        sources += [zipfile.ZipFile(io.BytesIO(outer.read(name)))
                    for name in outer.namelist()
                    if name.startswith("META-INF/jars/") and name.endswith(".jar")]
        for archive in sources:
            for entry in sorted(archive.namelist()):
                if entry.endswith(".class"):
                    yield classfile.parse(archive.read(entry))


def load_split(path: str) -> dict[str, str]:
    verdicts: dict[str, str] = {}
    with io.open(path, encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#") or line.startswith("class\t") or not line.strip():
                continue
            parts = line.rstrip("\n").split("\t")
            verdicts[parts[0]] = parts[4]
    return verdicts


def in_tree(name: str) -> bool:
    return os.path.isfile(os.path.join(REPO, "src", "main", "java", name.split("$")[0] + ".java"))


def classification(name: str, split: dict[str, str]) -> tuple[str, str, str]:
    """返回 (结局, 码, 玩家会看到的那一行)。"""
    if not name.startswith(FABRIC):
        return ("not-ours", "-", "不属于 net/fabricmc/**，本表不判（原版/第三方由别的判据管）")
    if in_tree(name):
        return ("resolvable-now", "-", "垫片树里有这个类，链接期可解析")
    if split.get(name) == "only-not-written":
        return ("resolvable-next-batch", "HOST_CLASS_ABSENT",
                "API 面类，属「只是没写」那一栏（capability-split.tsv: only-not-written）")
    if split.get(name) == "host-lacks-capability":
        return ("fails-at-link", "HOST_CLASS_ABSENT",
                'HOST_CLASS_ABSENT: ' + name + ' 解析 <模组类> 的过程中缺这一环，取不到字节；请求方 <宿主加载器>')
    if name.startswith("net/fabricmc/fabric/"):
        return ("resolved-by-artifact-own-copy", "-",
                "iris/oculus 自己打进了这份 fabric-api 模块（event / keybinding / toposort 等），"
                "运行期由制品自己的副本或同批 sibling 解析——不是我们的缺口；但要留意它与别的 fabric-api 副本重名")
    return ("unknown-not-in-closure", "-", "既不在垫片树、也不在 Indigo 闭包里：需要单独判")


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="预测 Iris/Oculus 装载时看到什么")
    parser.add_argument("--artifact", action="append", default=[])
    parser.add_argument("--split", default=os.path.join(HERE, "capability-split.tsv"))
    parser.add_argument("--out", default=os.path.join(HERE, "iris-prediction.tsv"))
    args = parser.parse_args(argv)

    split = load_split(args.split)
    rows = []
    counts: dict[str, int] = {}

    for path in args.artifact:
        artifact = os.path.basename(path)
        constants: dict[str, int] = {}
        targets: dict[str, int] = {}
        for info in iter_classes(path):
            for ref, detail in info.refs.items():
                if ref.startswith(FABRIC):
                    constants[ref] = constants.get(ref, 0) + int(detail.get("count", 1))
            for internal, _where in info.declared_targets:
                if internal.startswith(FABRIC):
                    targets[internal] = targets.get(internal, 0) + 1

        for name, count in sorted(constants.items()):
            verdict, code, line = classification(name, split)
            counts[verdict] = counts.get(verdict, 0) + 1
            rows.append((artifact, name, "class-constant", count, verdict, code, line))
        for name, count in sorted(targets.items()):
            if name in constants:
                continue  # 已经按类常量记过了，类常量更严格
            verdict, code, line = classification(name, split)
            if verdict == "fails-at-link":
                verdict, code = "fails-at-injection", "MIXIN_TARGET_CLASS_UNRESOLVED"
                line = ("MIXIN_TARGET_CLASS_UNRESOLVED: @Mixin(targets=\"" + name
                        + "\") 的目标类不存在（我们没有 impl 面），注入前置检查即拒绝")
            counts[verdict] = counts.get(verdict, 0) + 1
            rows.append((artifact, name, "mixin-target", count, verdict, code, line))

    # 零输入不写盘：`--artifact` 没给（或路径给错）时 rows 为空，旧版会静默把整张表覆盖成空表。
    # 「生成器把仓库当缺省输出目录」这条坑的第二次形态——空输入 + 就地覆盖 = 数据丢失。
    if not rows:
        print("REFUSED artifacts=0 rows=0：不覆盖 " + args.out + "（没读到任何制品，先查 --artifact）", file=sys.stderr)
        return 2

    with io.open(args.out, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("# 装 Iris/Oculus 时我们会看到什么（生成方 predict-iris.py）\n")
        handle.write("# 结局: resolvable-now | resolvable-next-batch | fails-at-link | fails-at-injection | unknown-not-in-closure\n")
        handle.write("artifact\tclass\treference\trefs\tverdict\tcode\tplayer_sees\n")
        for row in rows:
            handle.write("\t".join(str(x) for x in row) + "\n")

    print("PREDICTION artifacts=%d rows=%d" % (len(args.artifact), len(rows)))
    for verdict in sorted(counts):
        print("  %-24s %d" % (verdict, counts[verdict]))
    fails = [r for r in rows if r[4].startswith("fails-")]
    print("  fails-at-link:", sum(1 for r in fails if r[4] == "fails-at-link"),
          " fails-at-injection:", sum(1 for r in fails if r[4] == "fails-at-injection"))
    for row in fails[:6]:
        print("   e.g.", row[0], row[1], "→", row[5])
    print("WROTE %s" % args.out)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
