#!/usr/bin/env python3
"""给随加载器发布的 AT 数据资产逐条补方法描述符（P16）。

判据只认两个来源，两个都要对上才算一条成立：

1. **上游映射表**（`libs/maps/mojmap-srg-*.tiny`）：SRG 成员名 → 描述符。
   AT 原文里类名是官方拼写、成员名是 SRG，这两份命名空间只有这张表能对上。
2. **真实字节码**（`libs/minecraft-1.20.1-intermediary.jar`，由真实 client jar 建出的索引 jar）：
   按 intermediary 名与描述符逐个确认成员真的存在。只凭表不凭字节，等于把「表里有」当成「字节里有」，
   而这两件事在上一轮各错过一次。

三种结局，一条规则只能落在其中一个里：

- `FILLED` / `ALREADY`：唯一候选且字节确认 → 写上（或原样保留）描述符。
- `AMBIGUOUS`：同名候选多于一条（重载），原文又没写描述符 → **不猜**，记进缺口清单。
- `UNRESOLVED`：表里查不到，或表里有但字节里没有 → 记进缺口清单，原文不动。

字段规则不补描述符：AT 语法里字段段就是裸名字（`AccessTransformerParser` 只把带 `(` 的成员段认成方法），
硬塞一个描述符会让运行期解析器判 `MOD_DEFECT`。字段的 SRG 名本身全工程唯一，不存在重载歧义。

用法：
    python tools/at-descriptors/fill_at_descriptors.py                 # 干跑：只出报告
    python tools/at-descriptors/fill_at_descriptors.py --apply         # 写回 cfg
"""

from __future__ import annotations

import argparse
import glob
import sys
import zipfile
from dataclasses import dataclass, field
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
INDEX = REPO / "src/main/resources/dev/unimute/host/at/index.txt"
DEFAULT_CFGS = sorted(
    str(REPO / "src/main/resources/dev/unimute/host/at" / name)
    for name in ("forge-47.4.28.cfg", "forge-52.1.20-ca17680a.cfg", "upstream-only-47.4.28.cfg")
)


# --------------------------------------------------------------------------- tiny v2


@dataclass
class TinyClass:
    names: list[str]
    members: list[tuple[str, str, list[str]]] = field(default_factory=list)  # (kind, desc, names)


def read_tiny(path: Path) -> tuple[list[str], dict[str, TinyClass]]:
    """读 tiny v2：返回命名空间表与「首列类名 → 类」。"""
    namespaces: list[str] = []
    classes: dict[str, TinyClass] = {}
    current: TinyClass | None = None
    with path.open(encoding="utf-8") as handle:
        for raw in handle:
            line = raw.rstrip("\n")
            if not line:
                continue
            parts = line.split("\t")
            if parts[0] == "":
                parts = parts[1:]  # 成员行以制表符开头（tiny v2 的分层写法）
            head = parts[0]
            if head == "tiny":
                namespaces = parts[3:]
                continue
            if head == "c":
                current = TinyClass(names=parts[1:])
                classes[parts[1]] = current
                continue
            if head in ("m", "f"):
                kind, desc, names = parts[0], parts[1], parts[2:]
                if current is not None:
                    current.members.append((kind, desc, names))
    return namespaces, classes


# --------------------------------------------------------------------------- class bytes


def cfg_versions(index: Path) -> dict[str, str]:
    """index.txt：一行 `1.20.1-forge-47.4.28 forge-47.4.28.cfg` → 文件名到 MC 版本。"""
    versions: dict[str, str] = {}
    if not index.is_file():
        return versions
    for raw in index.read_text(encoding="utf-8").splitlines():
        line = raw.split("#", 1)[0].strip()
        if not line:
            continue
        parts = line.split()
        if len(parts) < 2 or "-" not in parts[0]:
            continue
        versions[parts[1]] = parts[0].split("-", 1)[0]
    return versions


def jar_version(jar: Path) -> str:
    """`minecraft-1.20.1-intermediary.jar` → `1.20.1`；认不出来给空串（那就一律不核对版本）。"""
    stem = jar.name
    marker = stem.find("minecraft-")
    if marker < 0:
        return ""
    rest = stem[marker + len("minecraft-"):]
    return rest.split("-", 1)[0] if "-" in rest else ""


def class_members(data: bytes) -> tuple[list[tuple[str, str]], list[tuple[str, str]]]:
    """从 class 文件里读出 (字段表, 方法表)：每项是 (名字, 描述符)。

    只读到成员表为止——描述符与名字都在常量池里，这就是 `javap -s` 给出的同一份事实。
    """
    import struct

    count = struct.unpack(">H", data[8:10])[0]
    pool: list[object] = [None] * count
    index = 10
    slot = 1
    while slot < count:
        tag = data[index]
        index += 1
        if tag == 1:
            length = struct.unpack(">H", data[index:index + 2])[0]
            index += 2
            pool[slot] = data[index:index + length].decode("utf-8", "replace")
            index += length
        elif tag in (7, 8, 16, 19, 20):
            index += 2
        elif tag == 15:
            index += 3
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
            index += 4
        elif tag in (5, 6):
            index += 8
            slot += 1
        else:
            raise ValueError("常量池标签不认识：%d" % tag)
        slot += 1
    index += 6  # access / this / super
    interfaces = struct.unpack(">H", data[index:index + 2])[0]
    index += 2 + 2 * interfaces

    def table(at: int) -> tuple[list[tuple[str, str]], int]:
        total = struct.unpack(">H", data[at:at + 2])[0]
        at += 2
        out: list[tuple[str, str]] = []
        for _ in range(total):
            _, name, desc, attributes = struct.unpack(">HHHH", data[at:at + 8])
            at += 8
            for _ in range(attributes):
                length = struct.unpack(">I", data[at + 2:at + 6])[0]
                at += 6 + length
            out.append((str(pool[name]), str(pool[desc])))
        return out, at

    fields, index = table(index)
    methods, _ = table(index)
    return fields, methods


class Bytecode:
    """索引 jar 的成员表：内部名 → (字段, 方法)。按需读，不把 24 MB 摊在内存里。"""

    def __init__(self, jar: Path):
        self.jar = zipfile.ZipFile(jar)
        self.entries = set(self.jar.namelist())
        self.cache: dict[str, tuple[list[tuple[str, str]], list[tuple[str, str]]]] = {}

    def members(self, internal: str) -> tuple[list[tuple[str, str]], list[tuple[str, str]]] | None:
        if internal in self.cache:
            return self.cache[internal]
        entry = internal + ".class"
        if entry not in self.entries:
            return None
        parsed = class_members(self.jar.read(entry))
        self.cache[internal] = parsed
        return parsed


# --------------------------------------------------------------------------- cfg lines


@dataclass
class Line:
    number: int
    text: str
    access: str
    owner: str
    member: str
    descriptor: str
    trailing: str  # 成员段之后到行尾的原文（含注释与空格），写回时原样接上


def parse_line(number: int, text: str) -> Line | None:
    """把一行 cfg 拆成「修饰符 / 类名 / 成员 / 已有描述符 / 尾巴」；注释行与空行给 None。"""
    body = text.split("#", 1)[0]
    stripped = body.strip()
    if not stripped:
        return None
    parts = stripped.split()
    if len(parts) < 2:
        return None
    access, owner = parts[0], parts[1].replace(".", "/")
    if len(parts) == 2:
        return Line(number, text, access, owner, "", "", "")
    token = parts[2]
    paren = token.find("(")
    member = token if paren < 0 else token[:paren]
    descriptor = "" if paren < 0 else token[paren:]
    # 尾巴 = 原文里成员段结束处之后的一切（保留原有空格与注释）
    start = text.find(parts[1])
    token_at = text.find(token, start + len(parts[1]))
    trailing = text[token_at + len(token):]
    return Line(number, text, access, owner, member, descriptor, trailing)


# --------------------------------------------------------------------------- resolution


@dataclass
class Verdict:
    cfg: str
    line: Line
    state: str
    detail: str
    descriptor: str = ""


class Resolver:
    def __init__(self, map_dir: Path, jar: Path, versions: dict[str, str] | None = None):
        self.versions = versions or {}
        self.jar_version = jar_version(jar)
        _, mojmap_srg = read_tiny(next(iter(sorted(map_dir.glob("mojmap-srg-*.tiny")))))
        _, mojmap_int = read_tiny(next(iter(sorted(map_dir.glob("mojmap-intermediary-*.tiny")))))
        self.bytecode = Bytecode(jar)
        # (类, SRG 名) → [(描述符, mojmap 名)]
        self.by_srg: dict[tuple[str, str], list[tuple[str, str]]] = {}
        # (类, mojmap 名, 描述符) → (intermediary 类, intermediary 名, intermediary 描述符)
        self.to_intermediary: dict[tuple[str, str, str], tuple[str, str, str]] = {}
        self.class_owner: dict[str, str] = {}
        for official, entry in mojmap_srg.items():
            for kind, desc, names in entry.members:
                if kind != "m":
                    continue
                self.by_srg.setdefault((official, names[1]), []).append((desc, names[0]))
        class_map: dict[str, str] = {}
        for official, entry in mojmap_int.items():
            class_map[official] = entry.names[1]
        # 描述符里的类型名也要跟着投影：表里的描述符是 mojmap 拼写，字节里是 intermediary 拼写。
        # 只查名字不投影描述符，会让每一条都判成「字节里没有这个方法」——那是最容易被误读成缺口的假红。
        self.class_map = class_map
        for official, entry in mojmap_int.items():
            intermediate = entry.names[1]
            self.class_owner[official] = intermediate
            for kind, desc, names in entry.members:
                if kind != "m":
                    continue
                projected = self.project(desc)
                self.to_intermediary[(official, names[0], desc)] = (intermediate, names[1], projected)

    def project(self, descriptor: str) -> str:
        """把描述符里的 `L…;` 逐段换成 intermediary 名；查不到的那一段原样保留。"""
        out: list[str] = []
        index = 0
        while index < len(descriptor):
            char = descriptor[index]
            if char != "L":
                out.append(char)
                index += 1
                continue
            semi = descriptor.find(";", index + 1)
            if semi < 0:
                out.append(descriptor[index:])
                break
            name = descriptor[index + 1:semi]
            out.append("L" + self.class_map.get(name, name) + ";")
            index = semi + 1
        return "".join(out)

    def version_matches(self, cfg: str) -> bool:
        """这份 cfg 的 MC 版本与索引 jar 的版本一致吗；任一侧认不出来就不拦（不做「猜版本」）。"""
        wanted = self.versions.get(cfg, "")
        return not wanted or not self.jar_version or wanted == self.jar_version

    def resolve(self, cfg: str, line: Line) -> Verdict:
        if not self.version_matches(cfg):
            return Verdict(cfg, line, "VERSION_UNVERIFIED",
                           "这份 cfg 属 %s，而核对用的字节是 %s——跨版本比对会造出整片假缺口，不比对"
                           % (self.versions.get(cfg, "?"), self.jar_version))
        if not line.member or line.member == "*":
            return Verdict(cfg, line, "SKIP", "类级/通配规则，没有描述符可补")
        if line.descriptor:
            state, detail = self.verify(line.owner, line.member, line.descriptor)
            return Verdict(cfg, line, state, detail)
        if not self.method_like(line):
            return Verdict(cfg, line, "FIELD", "字段规则保持裸名字（AT 语法没有字段描述符段）")
        candidates = self.by_srg.get((line.owner, line.member), [])
        unique = sorted({desc for desc, _ in candidates})
        if not candidates:
            return Verdict(cfg, line, "UNRESOLVED", "映射表里没有这个 SRG 方法名")
        if len(unique) > 1:
            return Verdict(cfg, line, "AMBIGUOUS",
                           "同名方法有 %d 条（%s），原文没写描述符，按判据不猜"
                           % (len(unique), ", ".join(unique)))
        descriptor = unique[0]
        state, detail = self.verify(line.owner, line.member, descriptor)
        if state != "ALREADY":
            return Verdict(cfg, line, state, detail, descriptor)
        return Verdict(cfg, line, "FILLED", detail + "（唯一候选，字节确认）", descriptor)

    def method_like(self, line: Line) -> bool:
        return line.member == "<init>" or line.member.startswith("m_")

    def verify(self, owner: str, member: str, descriptor: str) -> tuple[str, str]:
        """映射表 + 真实字节码两侧都要对上：一侧对不上就是 UNRESOLVED，不许把它当成立。"""
        if owner not in self.class_map:
            return "UNRESOLVED", "1.20.1 的映射表里没有这个类（派生出这条规则的上游分支不是这个版本？）"
        rows = self.by_srg.get((owner, member), [])
        if not rows:
            return "UNRESOLVED", "映射表里没有这个 SRG 成员名（类在、成员名不在）"
        mojmap_names = [name for desc, name in rows if desc == descriptor]
        if not mojmap_names:
            return "UNRESOLVED", "成员名在，但描述符对不上：原文 %s，表里是 %s" % (
                descriptor, " / ".join(sorted({desc for desc, _ in rows})))
        mojmap_name = mojmap_names[0]
        if mojmap_name in ("<init>", "<clinit>"):
            # 构造器与静态初始化块在 intermediary 里不改名，映射表因此不收这两行。
            # 直接按同名去字节里核对：类名走投影，描述符走投影，名字照抄。
            target = (self.class_map.get(owner), mojmap_name, self.project(descriptor))
        else:
            target = self.to_intermediary.get((owner, mojmap_name, descriptor))
        if target is None or target[0] is None:
            return "UNRESOLVED", "mojmap→intermediary 表里没有对应成员"
        intermediate_class, intermediate_name, intermediate_desc = target
        members = self.bytecode.members(intermediate_class)
        if members is None:
            return "UNRESOLVED", "索引 jar 里没有这个类：" + intermediate_class
        _, methods = members
        if (intermediate_name, intermediate_desc) not in methods:
            return "UNRESOLVED", "索引 jar 的字节里没有这个方法：%s.%s%s" % (
                intermediate_class, intermediate_name, intermediate_desc)
        return "ALREADY", "字节确认：%s.%s%s" % (intermediate_class, intermediate_name, intermediate_desc)


def tally(cfg_paths: list[str]) -> int:
    """结构计数：方法规则（`<init>` 或 `m_…_`）带不带描述符、字段规则、类级规则。

    这一栏**不需要任何映射表或字节**：它回答的是「数据里有没有写描述符」，
    而核对那一栏回答的是「写的描述符对不对」。两件事混起来时，会得出「数据缺描述符」这种反向结论。
    """
    total = {"方法:带描述符": 0, "方法:无描述符": 0, "字段/其它成员": 0, "类级": 0}
    for cfg_path in cfg_paths:
        lines = Path(cfg_path).read_text(encoding="utf-8").split("\n")
        counts = {"方法:带描述符": 0, "方法:无描述符": 0, "字段/其它成员": 0, "类级": 0}
        for number, text in enumerate(lines, start=1):
            parsed = parse_line(number, text)
            if parsed is None:
                continue
            method = parsed.member == "<init>" or parsed.member.startswith("m_")
            if not parsed.member or parsed.member == "*":
                key = "类级"
            elif parsed.descriptor:
                key = "方法:带描述符"
            elif method:
                key = "方法:无描述符"
            else:
                key = "字段/其它成员"
            counts[key] += 1
            total[key] += 1
        print("%-32s %s" % (Path(cfg_path).name, counts))
    print("%-32s %s" % ("合计", total))
    return 0


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--cfg", nargs="*", default=DEFAULT_CFGS)
    parser.add_argument("--map-dir", default=str(REPO / "libs/maps"))
    parser.add_argument("--jar", default=str(REPO / "libs/minecraft-1.20.1-intermediary.jar"))
    parser.add_argument("--apply", action="store_true", help="写回 cfg（默认只出报告）")
    parser.add_argument("--tally", action="store_true",
                        help="只数结构（方法是否带描述符），不核对字节——与版本无关，"
                             "用来回答「数据里到底有没有描述符」这个问题")
    parser.add_argument("--report", default=str(REPO / "build/at-descriptors-report.txt"))
    args = parser.parse_args()

    if args.tally:
        return tally(args.cfg)
    resolver = Resolver(Path(args.map_dir), Path(args.jar), cfg_versions(INDEX))
    verdicts: list[Verdict] = []
    rewritten: dict[str, list[str]] = {}
    for cfg_path in args.cfg:
        path = Path(cfg_path)
        lines = path.read_text(encoding="utf-8").split("\n")
        out: list[str] = []
        for number, text in enumerate(lines, start=1):
            parsed = parse_line(number, text)
            if parsed is None:
                out.append(text)
                continue
            verdict = resolver.resolve(path.name, parsed)
            verdicts.append(verdict)
            if args.apply and verdict.state == "FILLED":
                out.append(text[:text.find(parsed.member, text.find(parsed.owner) + len(parsed.owner))]
                           + parsed.member + verdict.descriptor + parsed.trailing)
            else:
                out.append(text)
        rewritten[str(path)] = out
        if args.apply:
            path.write_text("\n".join(out), encoding="utf-8")

    counts: dict[str, int] = {}
    for verdict in verdicts:
        counts[verdict.state] = counts.get(verdict.state, 0) + 1

    report: list[str] = []
    for cfg_path in args.cfg:
        name = Path(cfg_path).name
        mine = [v for v in verdicts if v.cfg == name]
        report.append("== %s  行数=%d  %s" % (name, len(mine), {k: sum(1 for v in mine if v.state == k)
                                                            for k in sorted({v.state for v in mine})}))
        for state in ("AMBIGUOUS", "UNRESOLVED"):
            for verdict in mine:
                if verdict.state == state:
                    report.append("  %-11s %s:%d  %s" % (state, name, verdict.line.number, verdict.detail))
                    report.append("              %s" % verdict.line.text.strip())
    report.append("")
    report.append("合计 " + str(counts))
    text = "\n".join(report)
    report_path = Path(args.report)
    report_path.parent.mkdir(parents=True, exist_ok=True)
    report_path.write_text(text + "\n", encoding="utf-8")
    print(text)
    return 0


if __name__ == "__main__":
    sys.exit(main())
