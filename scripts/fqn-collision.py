#!/usr/bin/env python
"""同一个 FQN 只能有一个来源：以「会不会进运行期」为准，算我们的产物与上游制品的类交集。

## 为什么要有这一条

2026-12-19 的实测：我们的 dist 里 `net/fabricmc/fabric/**` 有 137 个类、其中 136 个与 fabric-api 同名；
`org/spongepowered/**` 71 个与 mixin-0.8.5 同名。仓里当时**没有任何闸门**算这个交集——
名单式门禁（只钉 36 个事件类）、单目录门禁、只登记不判红的表、方向相反的 classgate，
五件工具各答一半，合起来仍然看不见「同一个 FQN 两份定义」。

两条发行渠道对同一个 FQN 还可能给出**不同的胜者**：`loader-dist` 的 `classpath.txt` 第一行是
`unimute-loader.jar`（我们赢），而入口 jar 先 `cp -r build/classes` 再 `unzip -o` 逐库解包（上游赢）。
于是「我们验过的垫片语义」在玩家路径上根本不生效，而两边的用例都是绿的。

## 判据（四条一起，缺一条就会得出假结论）

1. **会不会进运行期**：只算 `runtime-libs.sh` 解析出的打包集合（这正是入口 jar 会解包的那些 jar）。
   磁盘上别的 jar 与自己产出的目录都不算——它们不进运行期，撞名不构成「两份定义」。
2. **展开 `META-INF/jars/*.jar`**：fabric-api 的 1293 个类一个都不在顶层，全在 52 个嵌套 jar 里；
   只看顶层会得到「零交集」。
3. **以 `build/classes` 为准**：源码删了但产物里还留着旧 class 是最典型的假绿。
4. **胜者由打包顺序与最终字节决定，不由我们的意图决定**：`--stage` 给打包暂存目录时逐字节核对
   「最终产物里这个 FQN 是我们的那份」；不给就记 `UNPROVEN`，并在有交集时失败（不确定时默认拒绝）。

## 用法

    python scripts/fqn-collision.py --classes build/classes/java/main --libs <runtime-libs 输出> \
        [--stage <入口 jar 的暂存目录>] [--classpath <loader-dist 的 classpath.txt>]

    --forbid-prefix net/fabricmc/fabric/     # 这一族我们一个都不许发（用户 2026-12-13 裁决）

退出码：0 无未解决交集；1 有；2 输入不可用（不许当成 0）。
"""

import argparse
import hashlib
import os
import sys
import zipfile

NESTED_PREFIX = "META-INF/jars/"
MAX_NESTING = 4


def class_entries_from_stream(stream, label, depth=0):
    """一个 jar（或其嵌套 jar）里的全部 `.class` 条目名，递归展开 JiJ。"""
    found = {}
    with zipfile.ZipFile(stream) as archive:
        for info in archive.infolist():
            name = info.filename
            if name.endswith(".class"):
                found[name] = hashlib.sha256(archive.read(name)).hexdigest()
            elif name.startswith(NESTED_PREFIX) and name.endswith(".jar") and depth < MAX_NESTING:
                with archive.open(name) as nested:
                    inner = class_entries_from_stream(nested, label + "!/" + name, depth + 1)
                for key, digest in inner.items():
                    found.setdefault(key, digest)
    return found


def classes_of_jar(path, label=None):
    with open(path, "rb") as handle:
        return class_entries_from_stream(handle, label or os.path.basename(path))


def classes_of_dir(root):
    found = {}
    for directory, _, files in os.walk(root):
        for name in files:
            if not name.endswith(".class"):
                continue
            full = os.path.join(directory, name)
            relative = os.path.relpath(full, root).replace("\\", "/")
            with open(full, "rb") as handle:
                found[relative] = hashlib.sha256(handle.read()).hexdigest()
    return found


def read_libs(path):
    """`runtime-libs.sh` 的输出：`group:artifact:version<TAB>jar 绝对路径`。"""
    libs = []
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            line = line.rstrip("\n")
            if not line.strip():
                continue
            coordinate, _, jar = line.partition("\t")
            if not jar:
                raise SystemExit("libs 清单里这一行没有 jar 路径（不是 runtime-libs.sh 的输出？）: " + line)
            libs.append((coordinate.strip(), jar.strip()))
    return libs


def family_of(class_name):
    """撞车按「上游族」分组报告：一个数说不清是哪一族在漏。"""
    parts = class_name.split("/")
    if len(parts) >= 2:
        return "/".join(parts[:2]) + "/"
    return class_name


def read_classpath(path):
    """`loader-dist` 的 classpath.txt：先出现的条目赢（JVM 的类路径语义）。"""
    with open(path, encoding="utf-8") as handle:
        return [line.strip() for line in handle if line.strip()]


def main(argv):
    parser = argparse.ArgumentParser(add_help=True)
    parser.add_argument("--classes", required=True, help="我们的类产物目录（build/classes/java/main）")
    parser.add_argument("--libs", required=True, help="runtime-libs.sh 的输出文件（会进运行期的那批 jar）")
    parser.add_argument("--stage", help="入口 jar 的暂存目录：给了就逐字节核对胜者")
    parser.add_argument("--classpath", help="loader-dist 的 classpath.txt：给了就按类路径顺序核对胜者")
    parser.add_argument("--forbid-prefix", action="append", default=[],
                        help="这一族我们一个都不许发（可重复）")
    parser.add_argument("--own-jar", help="classpath 模式下我们自己的 jar（默认取 classpath.txt 第一行）")
    options = parser.parse_args(argv)

    if not os.path.isdir(options.classes):
        print("FQN_COLLISION error=no-classes-dir path=" + options.classes, file=sys.stderr)
        return 2
    ours = classes_of_dir(options.classes)
    if not ours:
        print("FQN_COLLISION error=empty-classes（编译产物是空的：先 compileJava，空的交集没有意义）",
              file=sys.stderr)
        return 2

    libs = read_libs(options.libs)
    if not libs:
        print("FQN_COLLISION error=empty-libs（运行期打包集合解析出 0 个 jar：这不是「没有依赖」）",
              file=sys.stderr)
        return 2

    collisions = {}
    for coordinate, jar in libs:
        if not os.path.isfile(jar):
            print("FQN_COLLISION error=missing-jar coordinate=%s path=%s" % (coordinate, jar), file=sys.stderr)
            return 2
        theirs = classes_of_jar(jar)
        shared = sorted(set(ours) & set(theirs))
        if shared:
            collisions[coordinate] = shared

    forbidden = sorted(name for name in ours
                       if any(name.startswith(prefix) for prefix in options.forbid_prefix))
    if forbidden:
        for name in forbidden:
            print("FQN_COLLISION forbidden=" + name)

    by_family = {}
    for coordinate, shared in sorted(collisions.items()):
        for name in shared:
            key = (family_of(name), coordinate)
            by_family[key] = by_family.get(key, 0) + 1

    total = sum(len(shared) for shared in collisions.values())
    print("FQN_COLLISION ours=%d libs=%d colliding-fqns=%d colliding-jars=%d"
          % (len(ours), len(libs), total, len(collisions)))
    for (family, coordinate), count in sorted(by_family.items()):
        print("  FQN_COLLISION family=%s jar=%s count=%d" % (family, coordinate, count))

    unresolved = 0
    if total and options.stage:
        staged = classes_of_dir(options.stage)
        lost = []
        for coordinate, shared in sorted(collisions.items()):
            for name in shared:
                winner = staged.get(name)
                if winner != ours[name]:
                    lost.append((coordinate, name, "missing" if winner is None else winner[:12]))
        unresolved += len(lost)
        print("FQN_COLLISION channel=entry-jar winner=ours lost=%d" % len(lost))
        for coordinate, name, state in lost[:40]:
            print("  FQN_COLLISION lost name=%s jar=%s staged=%s" % (name, coordinate, state))
    elif total and options.classpath:
        entries = read_classpath(options.classpath)
        own = options.own_jar or entries[0]
        own_classes = classes_of_jar(own) if os.path.isfile(own) else {}
        lost = []
        for coordinate, shared in sorted(collisions.items()):
            jar_name = os.path.basename(coordinate)  # 只用于可读性
            for name in shared:
                if name not in own_classes:
                    lost.append((jar_name, name))
        unresolved += len(lost)
        print("FQN_COLLISION channel=loader-dist own=%s first=%s lost=%d"
              % (own, entries[0] if entries else "<empty>", len(lost)))
        for coordinate, name in lost[:40]:
            print("  FQN_COLLISION lost name=%s jar=%s own-jar=%s" % (name, coordinate, own))
    elif total:
        # 没有打包证据时不许假设「反正我们后写」：那条假设正是 A3 那个缺陷。
        unresolved += total
        print("FQN_COLLISION winner=UNPROVEN reason=no-packaging-evidence"
              "（没有 --stage / --classpath：胜者未知，按「不确定时默认拒绝」记红）")

    if forbidden or unresolved:
        print("FQN_COLLISION verdict=FAIL forbidden=%d unresolved=%d" % (len(forbidden), unresolved))
        return 1
    print("FQN_COLLISION verdict=OK")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
