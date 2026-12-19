#!/usr/bin/env python
"""同一个 FQN 只能有一个来源：以「会不会进运行期」为准，算我们的产物与上游制品的类交集，
再按 `scripts/fqn-winners.tsv`（显式登记表）判谁该赢，最后拿**真实产物字节**核对登记是否兑现。

## 为什么要有一条

2026-12-19 的实测：我们的 dist 里 `net/fabricmc/fabric/**` 有 137 个类、其中 136 个与 fabric-api 同名；
`org/spongepowered/**` 71 个与 mixin-0.8.5 同名。仓里当时**没有任何闸门**算这个交集——
名单式门禁（只钉 36 个事件类）、单目录门禁、只登记不判红的表、方向相反的 classgate，
五件工具各答一半，合起来仍然看不见「同一个 FQN 两份定义」。

两条发行渠道对同一个 FQN 还可能给出**不同的胜者**：`loader-dist` 的 `classpath.txt` 第一行是
`unimute-loader.jar`（我们赢），而入口 jar 先 `cp -r build/classes` 再 `unzip -o` 逐库解包（上游赢）。
于是「我们验过的垫片语义」在玩家路径上根本不生效，而两边的用例都是绿的。

## 判据（五条一起，缺一条就会得出假结论）

1. **会不会进运行期**：只算 `runtime-libs.sh` 解析出的打包集合（这正是入口 jar 会解包的那些 jar）。
   磁盘上别的 jar 与自己产出的目录都不算——它们不进运行期，撞名不构成「两份定义」。
2. **展开 `META-INF/jars/*.jar`**：fabric-api 的 1293 个类一个都不在顶层，全在 52 个嵌套 jar 里；
   只看顶层会得到「零交集」。
3. **以 `build/classes` 为准**：源码删了但产物里还留着旧 class 是最典型的假绿。
4. **胜者由登记表决定，不由打包顺序决定**：`fqn-winners.tsv` 逐条声明 `ours` / `upstream` 与依据。
   **没有登记即红**（`unregistered`）；登记了但产物里不是那一份，也红（`winner=MISMATCH`）。
   顺序不再是判据：闸门读的是产物的**字节**（暂存树的 sha），而不是「谁写得晚」。
5. **登记表必须描述现实**：表里有、但既不在我们的产物里也不在运行期库里的行是 `stale`，
   与未登记同为红——一张对不上现实的表比没有表更糟，它看起来像证据。

## 用法

    # 只看交集与禁用族（无产物证据：交集非空即红，胜者未知不许假设）
    python scripts/fqn-collision.py --classes build/classes/java/main --libs <runtime-libs 输出>

    # 入口 jar 打包之后：暂存树里每个撞名 FQN 必须逐字节等于登记表声明的那一方
    python scripts/fqn-collision.py --classes … --libs … --stage <入口 jar 暂存目录>

    # loader-dist：按 classpath.txt 的次序核对「声明的那一方真的会先被看见」
    python scripts/fqn-collision.py --classes … --libs … --classpath <classpath.txt> [--own-jar <我们那份>]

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

REGISTRY_COLUMNS = ("fqn", "winner", "family", "basis", "evidence")
WINNERS = ("ours", "upstream")
BASES = ("generated-abi", "prod-import", "prod-descriptor", "shim-island")


def class_entries_from_stream(stream, label, depth=0):
    """一个 jar（或其嵌套 jar）里的全部 `.class` 条目名，递归展开 JiJ。"""
    found = {}
    with zipfile.ZipFile(stream) as archive:
        for info in archive.infolist():
            name = info.filename
            if name.endswith(".class"):
                # 键是 FQN（不带 .class）：登记表按 FQN 写，内部类与外层类一样各自占一行。
                found[name[:-len(".class")]] = hashlib.sha256(archive.read(name)).hexdigest()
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
                found[relative[:-len(".class")]] = hashlib.sha256(handle.read()).hexdigest()
    return found


def die_input(message):
    """输入不可用一律退出 2，与「有未解决交集」（1）分开。

    `SystemExit("字符串")` 的退出码是 1——那是「红」的数，与「输入凑不齐」撞在一起时，
    读者会以为闸门判了红，实际只是表写错了。
    """
    print(message, file=sys.stderr)
    raise SystemExit(2)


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
                die_input("FQN_COLLISION error=libs-line（这一行没有 jar 路径，不是 runtime-libs.sh 的输出？）: " + line)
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


def read_registry(path):
    """登记表：`fqn<TAB>winner<TAB>family<TAB>basis<TAB>evidence`，`#` 开头是注释。

    表本身也受判据：列数不对、胜者不是 `ours|upstream`、依据码不在白名单里——一律当**输入不可用**（退出 2），
    不当成「空表」。空表会让每一次撞车都变成 `unregistered`，而格式错被当成空表时，
    症状与「表还没建」一模一样，没人会去查那个逗号。
    """
    if not os.path.isfile(path):
        die_input("FQN_COLLISION error=no-registry（登记表不存在：%s；胜者没有来源就不许判）" % path)
    entries = {}
    with open(path, encoding="utf-8") as handle:
        for number, line in enumerate(handle, 1):
            line = line.rstrip("\n").rstrip("\r")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            cells = line.split("\t")
            if len(cells) != len(REGISTRY_COLUMNS):
                die_input("FQN_COLLISION error=registry-columns line=%d fields=%d（要 %d 列：%s）"
                                 % (number, len(cells), len(REGISTRY_COLUMNS), "/".join(REGISTRY_COLUMNS)))
            cells = [cell.strip() for cell in cells]
            if any(not cell for cell in cells):
                die_input("FQN_COLLISION error=registry-empty-cell line=%d（空列会让判据退化成猜测）" % number)
            entry = dict(zip(REGISTRY_COLUMNS, cells))
            if entry["winner"] not in WINNERS:
                die_input("FQN_COLLISION error=registry-winner line=%d value=%s（只认 %s）"
                                 % (number, entry["winner"], "|".join(WINNERS)))
            if entry["basis"] not in BASES:
                die_input("FQN_COLLISION error=registry-basis line=%d value=%s（只认 %s）"
                                 % (number, entry["basis"], "|".join(BASES)))
            if entry["fqn"] in entries:
                die_input("FQN_COLLISION error=registry-duplicate line=%d fqn=%s"
                                 % (number, entry["fqn"]))
            entries[entry["fqn"]] = entry
    if not entries:
        die_input("FQN_COLLISION error=empty-registry（表里一条登记都没有：空表不是判据）")
    return entries


def native_path(path):
    """Git Bash 的 `/c/…` 形态与本机 python 认的 `C:/…` 形态互相找不到对方。

    两个打包脚本在 shell 侧已经用 cygpath 折过一次，但手工调用与 `fqn-collision.sh` 不走那条路：
    在 Windows 上报出来的是 `error=no-classes-dir`，看着像「还没编译」，真因只是路径形态。
    """
    if not path or os.name != "nt":
        return path
    if len(path) > 3 and path[0] == "/" and path[2] == "/" and path[1].isalpha():
        return path[1].upper() + ":" + path[2:]
    return path


def default_registry():
    return os.path.join(os.path.dirname(os.path.abspath(__file__)), "fqn-winners.tsv")


def main(argv):
    parser = argparse.ArgumentParser(add_help=True)
    parser.add_argument("--classes", required=True, help="我们的类产物目录（build/classes/java/main）")
    parser.add_argument("--libs", required=True, help="runtime-libs.sh 的输出文件（会进运行期的那批 jar）")
    parser.add_argument("--winners", default=default_registry(), help="胜者登记表（默认 scripts/fqn-winners.tsv）")
    parser.add_argument("--stage", help="入口 jar 的暂存目录：给了就逐字节核对登记表声明的胜者")
    parser.add_argument("--classpath", help="loader-dist 的 classpath.txt：给了就按次序核对登记表声明的胜者")
    parser.add_argument("--forbid-prefix", action="append", default=[],
                        help="这一族我们一个都不许发（可重复）")
    parser.add_argument("--own-jar", help="classpath 模式下我们自己的 jar（默认取 classpath.txt 第一行）")
    options = parser.parse_args(argv)
    options.classes = native_path(options.classes)
    options.libs = native_path(options.libs)
    options.winners = native_path(options.winners)
    options.stage = native_path(options.stage) if options.stage else None
    options.classpath = native_path(options.classpath) if options.classpath else None
    options.own_jar = native_path(options.own_jar) if options.own_jar else None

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

    registry = read_registry(options.winners)

    collisions = {}
    theirs_by_coordinate = {}
    for coordinate, jar in libs:
        if not os.path.isfile(jar):
            print("FQN_COLLISION error=missing-jar coordinate=%s path=%s" % (coordinate, jar), file=sys.stderr)
            return 2
        theirs = classes_of_jar(jar)
        theirs_by_coordinate[coordinate] = theirs
        shared = sorted(set(ours) & set(theirs))
        if shared:
            collisions[coordinate] = shared

    forbidden = sorted(name for name in ours
                       if any(name.startswith(prefix) for prefix in options.forbid_prefix))
    for name in forbidden:
        print("FQN_COLLISION forbidden=" + name)

    by_family = {}
    for coordinate, shared in sorted(collisions.items()):
        for name in shared:
            key = (family_of(name), coordinate)
            by_family[key] = by_family.get(key, 0) + 1

    total = sum(len(shared) for shared in collisions.values())
    print("FQN_COLLISION ours=%d libs=%d colliding-fqns=%d colliding-jars=%d registry=%d"
          % (len(ours), len(libs), total, len(collisions), len(registry)))
    for (family, coordinate), count in sorted(by_family.items()):
        print("  FQN_COLLISION family=%s jar=%s count=%d" % (family, coordinate, count))

    registered_ours = sum(1 for entry in registry.values() if entry["winner"] == "ours")
    registered_upstream = len(registry) - registered_ours

    # 未登记即红：表的存在意义是让「谁赢」有来源，没来源的交集按「不确定时默认拒绝」处理。
    unregistered = []
    for coordinate, shared in sorted(collisions.items()):
        for name in shared:
            if name not in registry:
                unregistered.append((name, coordinate))
    for name, coordinate in unregistered:
        print("  FQN_COLLISION unregistered name=%s jar=%s（登记表里没有这一行：胜者没有来源）"
              % (name, coordinate))

    # 登记表必须描述现实：既不在我们产物、也不在任何运行期库里的行是 stale。
    all_theirs = set()
    for _, shared in collisions.items():
        all_theirs.update(shared)
    colliding_names = set(all_theirs)
    stale = sorted(name for name in registry if name not in colliding_names and name not in ours)
    for name in stale:
        print("  FQN_COLLISION stale name=%s（登记表有这一行，但产物与运行期库里都没有它：表在描述一个不存在的世界）"
              % name)

    unresolved = len(unregistered) + len(stale)

    resolving = [(coordinate, name) for coordinate, shared in sorted(collisions.items())
                 for name in shared if name in registry]

    if resolving and options.stage:
        staged = classes_of_dir(options.stage)
        mismatches = []
        for coordinate, name in resolving:
            declared = registry[name]["winner"]
            found = staged.get(name)
            if declared == "ours":
                if found != ours[name]:
                    mismatches.append((name, coordinate, declared,
                                       "missing" if found is None else found[:12]))
            else:
                # 声明上游赢时，我们那份必须**不在**暂存树里，且上游那份要在。
                their_digest = theirs_by_coordinate[coordinate].get(name)
                if found is None:
                    mismatches.append((name, coordinate, declared, "missing"))
                elif found != their_digest:
                    mismatches.append((name, coordinate, declared, "not-upstream:" + found[:12]))
        print("FQN_COLLISION channel=entry-jar evidence=stage mismatches=%d" % len(mismatches))
        for name, coordinate, declared, state in mismatches[:40]:
            print("  FQN_COLLISION winner=MISMATCH name=%s jar=%s declared=%s staged=%s"
                  % (name, coordinate, declared, state))
        unresolved += len(mismatches)
    elif resolving and options.classpath:
        entries = read_classpath(options.classpath)
        own = options.own_jar or entries[0]
        if not os.path.isfile(own):
            print("FQN_COLLISION error=no-own-jar own=%s（没有我们那份产物：胜者无从核对）" % own, file=sys.stderr)
            return 2
        own_classes = classes_of_jar(own)
        own_index = entries.index(os.path.basename(own)) if os.path.basename(own) in entries else 0
        mismatches = []
        for coordinate, name in resolving:
            declared = registry[name]["winner"]
            jar_path = dict(libs)[coordinate]
            jar_index = None
            for position, entry in enumerate(entries):
                if os.path.basename(entry) == os.path.basename(jar_path):
                    jar_index = position
                    break
            if jar_index is None:
                mismatches.append((name, coordinate, declared, "not-on-classpath:" + os.path.basename(jar_path)))
                continue
            if declared == "ours":
                if own_classes.get(name) != ours[name] or own_index >= jar_index:
                    mismatches.append((name, coordinate, declared,
                                       "ours-at-%d upstream-at-%d" % (own_index, jar_index)))
            else:
                if jar_index >= own_index:
                    mismatches.append((name, coordinate, declared,
                                       "upstream-at-%d ours-at-%d（声明上游赢，但类路径上我们先被看见）"
                                       % (jar_index, own_index)))
        print("FQN_COLLISION channel=loader-dist own=%s first=%s mismatches=%d"
              % (own, entries[0] if entries else "<empty>", len(mismatches)))
        for name, coordinate, declared, state in mismatches[:40]:
            print("  FQN_COLLISION winner=MISMATCH name=%s jar=%s declared=%s observed=%s"
                  % (name, coordinate, declared, state))
        unresolved += len(mismatches)
    elif resolving:
        # 没有产物证据时不许假设「反正我们后写」：那条假设正是 A3 那个缺陷。
        unresolved += len(resolving)
        print("FQN_COLLISION winner=UNPROVEN reason=no-packaging-evidence"
              "（没有 --stage / --classpath：登记表说了谁该赢，但没有产物能证明它兑现了）")

    print("FQN_COLLISION summary registered=%d declared-ours=%d declared-upstream=%d unregistered=%d stale=%d"
          % (len(registry), registered_ours, registered_upstream, len(unregistered), len(stale)))
    if forbidden or unresolved:
        print("FQN_COLLISION verdict=FAIL forbidden=%d unresolved=%d" % (len(forbidden), unresolved))
        return 1
    print("FQN_COLLISION verdict=OK")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
