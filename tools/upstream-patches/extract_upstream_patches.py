#!/usr/bin/env python3
"""extract_upstream_patches — 把上游 Forge 的 `patches/**` 逐条抽成一张可查的补丁目录。

## 要回答的问题

**上游对原版类到底改了哪一项？** 每个条目一个答案：目标类、目标成员、类型
（`access` 改访问位 / `member` 加成员 / `behavior` 改既有成员的行为）、以及它在
上游 `.patch` 文件里的行号。

## 为什么按 hunk 抽而不是按文件抽

一个 `.patch` 文件常常同时做三件不同的事（`Ingredient.java.patch` 里既有「构造器
private→protected」，也有「新增 invalidateAll()」，还有「getItems 里加一次失效检查」）。
按文件抽会把三种结局压成一行，于是「哪一条补丁被哪个模组需要」这个问题在下游无法回答——
而按需应用的前提正是「一条补丁一个身份」。

## 判据（都在本文件里，改判据要写理由）

* 类声明行（`public final class X` / `+public class X`）→ `access`；
* 新增字段/方法声明 → `member`（方法走 `name(descriptor)`，字段走 `name:descriptor`）；
* 落在既有成员体内的增删行 → `behavior`，成员取该 hunk 内最近的上下文签名；
* 「改一行既有签名的访问位」（`-private void f()` / `+protected void f()`）→ `access`，
  成员取新增那一侧的签名。

判不出来的一律 `behavior` 并注明 `member=-`：宁可多一条「改了行为」，
也不许把「读不懂」写成「没改」。

## 证据

`evidence` 列是 `<patches 相对路径>:<该条目第一条新增行的行号>`，行号取自被读的那一份
`.patch` 文件本身（含文件头），因此可以 `sed -n '<line>p'` 直接复核。上游仓库与提交 sha
写进表头注释与 `docs/upstream-patches.md`，消费方据此判断「这张表是哪一版」。

## 用法

    python tools/upstream-patches/extract_upstream_patches.py \\
        --patches ~/.capy/work/src-read/MinecraftForge-1.20.x/patches \\
        --rev $(git -C ~/.capy/work/src-read/MinecraftForge-1.20.x rev-parse HEAD) \\
        --tsv rules/upstream-patches.tsv --doc docs/upstream-patches.md

`--check` 只比对、不写：产物与仓库里的那份不一致时退出码 1（供 CI 用，避免表悄悄过期）。
"""

from __future__ import annotations

import argparse
import hashlib
import io
import os
import re
import subprocess
import sys

NL = "\n"
TAB = "\t"

# 上游仓库与分支：产物要能自证「哪一版」。工作副本是可打的，但表里的 sha 只认构建它的那一次。
UPSTREAM_REPO = "MinecraftForge/MinecraftForge"
UPSTREAM_BRANCH = "1.20.x"

# 语料普查表：`member` 一栏回答「哪个真实制品引用过它」。没有这一栏时「被谁需要」写 `-`。
CENSUS = os.path.join("libs", "patch-donors", "forge-vanilla-member-patches.tsv")

COLUMNS = [
    "id",
    "target_class",
    "target_member",
    "type",
    "evidence",
    "demanded_by",
    "upstream_rev",
    "patch_file",
]

MODIFIERS = (
    "public|protected|private|abstract|static|final|sealed|non-sealed|"
    "strictfp|synchronized|native|default|transient|volatile"
)

CLASS_DECL = re.compile(r"^(?:%s\s+)*(?:class|interface|enum|record)\s+(\w+)" % MODIFIERS)
METHOD_DECL = re.compile(
    r"^(?:%s\s+)*(?:<[^>]+>\s*)?[\w.$<>\[\], ?]+\s+(\w+)\s*\(([^)]*)\)\s*(?:throws [\w., ]+)?\s*\{?\s*$"
    % MODIFIERS
)
CTOR_DECL = re.compile(r"^(?:%s\s+)*(\w+)\s*\(([^)]*)\)\s*(?:throws [\w., ]+)?\s*\{?\s*$" % MODIFIERS)
FIELD_DECL = re.compile(r"^(?:%s\s+)*[\w.$<>\[\], ?]+\s+(\w+)\s*(?:=|;)\s*" % MODIFIERS)


def descriptor_of(params: str) -> str:
    """把 Java 参数表折成 JVM 描述符的**人读近似**（不解析泛型，只保留类型名）。

    目录表不是字节码表：`target_member` 只用来让人一眼认出是哪一条成员，精确签名在
    应用层按上游那一份补丁后字节重算。所以这里不做类型擦除，只做归一化空白。
    """
    params = params.strip()
    if not params:
        return "()"
    parts = []
    depth = 0
    current = ""
    for ch in params:
        if ch == "<":
            depth += 1
        elif ch == ">":
            depth -= 1
        if ch == "," and depth == 0:
            parts.append(current)
            current = ""
        else:
            current += ch
    parts.append(current)
    return "(" + ",".join(re.sub(r"\s+", " ", p).strip() for p in parts) + ")"


# 语句关键字：它们开头的行长得像方法声明（`if (x) {`），但那是语句不是声明。
STATEMENTS = (
    "if", "for", "while", "switch", "catch", "do", "else", "return", "throw", "new",
    "case", "default", "try", "finally", "synchronized", "assert", "break", "continue",
    "super", "this", "yield", "var", "record",
)


def declaration_of(text: str, simple_class: str) -> tuple[str, str] | None:
    """把一行读成「哪一类声明、成员是谁」；读不出返回 None（调用方按 `behavior` 处理）。"""
    text = text.strip()
    if not text or text.startswith(("//", "/*", "*", "@", "}")):
        return None
    match = CLASS_DECL.match(text)
    if match:
        return "access", match.group(1)
    first = text.split(None, 1)[0].rstrip("(")
    if first in STATEMENTS:
        return None
    if not text.endswith(("{", ";")):
        return None
    match = METHOD_DECL.match(text)
    if match:
        return "member", "%s%s" % (match.group(1), descriptor_of(match.group(2)))
    match = CTOR_DECL.match(text)
    if match and match.group(1) == simple_class:
        return "member", "%s%s" % (match.group(1), descriptor_of(match.group(2)))
    match = FIELD_DECL.match(text)
    if match:
        return "member", match.group(1)
    return None


def signature_of(text: str, simple_class: str) -> str | None:
    """上下文行里读出一条成员签名（用于给 `behavior` 归位），读不出返回 None。"""
    declared = declaration_of(text, simple_class)
    return None if declared is None else declared[1]


AT_FILE = "src/main/resources/META-INF/accesstransformer.cfg"


def at_id(relative: str, owner: str, member: str, ordinal: int) -> str:
    """AT 条目的身份：与 `patch_id` 同一套算法，前缀 `UPA-` 让读的人一眼分开两个来源。

    Java 侧（`host/patch/UpstreamPatchTable`）用同一个格式重算，两边对不上就是「表里那一行
    在代码里没有身份」——那是这一层最贵的坏法，所以两边都不许各自发挥。
    """
    seed = "%s\0%s\0%s\0access\0%d" % (relative, owner, member, ordinal)
    return "UPA-" + hashlib.sha256(seed.encode("utf-8")).hexdigest()[:8]


def parse_access_transformer(path: str) -> list[dict]:
    """上游 AT 清单：一行一条放宽。**这也是「上游给原版类改了什么访问位」的权威来源之一**。

    Forge 把一部分放宽放在 `patches/**` 之外的 `accesstransformer.cfg` 里
    （`Ingredient` 的 `public-f` 与 private→protected 构造器就在这里），只扫补丁文件会漏掉它们。
    """
    if not os.path.isfile(path):
        return []
    relative = AT_FILE
    rows: list[dict] = []
    ordinal = 0
    with io.open(path, encoding="utf-8", errors="replace") as handle:
        for number, line in enumerate(handle, start=1):
            text = line.split("#")[0].strip()
            if not text:
                continue
            cells = text.split()
            if len(cells) < 2:
                continue
            access, owner = cells[0], cells[1]
            member = "-"
            if len(cells) >= 3:
                member = cells[2]
                if len(cells) >= 4:
                    member = member + cells[3]
            ordinal += 1
            rows.append(
                {
                    "id": at_id(relative, owner, "-" if len(cells) < 3 else cells[2], ordinal),
                    "target_class": owner,
                    "target_member": member,
                    "type": "access",
                    "evidence": "META-INF/accesstransformer.cfg:%d" % number,
                    "demanded_by": "-",
                    "patch_file": relative,
                    "access": access,
                }
            )
    return rows


def patch_id(relative: str, member: str, kind: str, ordinal: int) -> str:
    """条目身份 = 目标文件 + 成员 + 类型 + 该 hunk 内的序号。

    用内容哈希而不是行号：行号会随上游改动整体平移，哈希不会——同一件事在两次抽取里
    得到同一个 id，日志里的 `id=` 才能跨版本对得上。
    """
    seed = "%s\0%s\0%s\0%d" % (relative, member, kind, ordinal)
    return "UP-" + hashlib.sha256(seed.encode("utf-8")).hexdigest()[:8]


def parse_patch(path: str) -> list[dict]:
    with io.open(path, encoding="utf-8", errors="replace") as handle:
        lines = handle.read().split(NL)
    relative = None
    for line in lines[:8]:
        if line.startswith("+++ b/"):
            relative = line[len("+++ b/"):].strip()
            break
    if relative is None:
        return []
    target = relative[: -len(".java")].replace("/", ".") if relative.endswith(".java") else relative
    simple_class = target.rsplit(".", 1)[-1]
    rows: list[dict] = []
    ordinal = 0
    context = "-"
    current_hunk_added = False
    behavior_member = None
    for number, line in enumerate(lines, start=1):
        if line.startswith("@@"):
            current_hunk_added = False
            # hunk 头里没有成员名；上下文由后续第一行 `-`/空格 行给出。
            context = "-"
            behavior_member = None
            continue
        if line.startswith("--- ") or line.startswith("+++ "):
            continue
        if line.startswith("-") and not line.startswith("---"):
            signature = signature_of(line[1:], simple_class)
            if signature:
                context = signature
            if not current_hunk_added:
                # 只删不加（`-` 行）：改的是这个成员的行为（或被删掉的成员本身）。
                member = signature or context
                if behavior_member != member:
                    ordinal += 1
                    behavior_member = member
                    rows.append(
                        {
                            "id": patch_id(relative, member, "behavior", ordinal),
                            "target_class": target,
                            "target_member": member,
                            "type": "behavior",
                            "evidence": "%s:%d" % (relative, number),
                            "patch_file": relative,
                        }
                    )
            continue
        if not line.startswith("+"):
            # 上下文行：只有「本 hunk 还没落过条目」时才用它定成员，
            # 落过之后再用它会把这个 hunk 里第二条成员的行为改动记到第一条头上。
            if not current_hunk_added:
                signature = signature_of(line, simple_class)
                if signature:
                    context = signature
            continue
        added = line[1:]
        declared = declaration_of(added, simple_class)
        if declared is None:
            kind, member = "behavior", context
        else:
            kind, member = declared
        if kind == "behavior":
            # 一个 hunk 里一成员一条：逐行铺开会让「改了 N 行」与「N 个补丁」混成同一个数。
            if behavior_member == member:
                continue
            member = member
            behavior_member = member
        ordinal += 1
        current_hunk_added = True
        rows.append(
            {
                "id": patch_id(relative, member, kind, ordinal),
                "target_class": target,
                "target_member": member,
                "type": kind,
                "evidence": "%s:%d" % (relative, number),
                "patch_file": relative,
            }
        )
    return rows


def read_census(repo: str) -> dict[tuple[str, str], str]:
    path = os.path.join(repo, CENSUS)
    if not os.path.isfile(path):
        return {}
    out: dict[tuple[str, str], str] = {}
    with io.open(path, encoding="utf-8") as handle:
        header = handle.readline().rstrip(NL).split(TAB)
        try:
            owner_at = header.index("owner.forge")
            member_at = header.index("member")
            count_at = header.index("artifacts.referencing")
        except ValueError:
            return {}
        for line in handle:
            cells = line.rstrip(NL).split(TAB)
            if len(cells) <= max(owner_at, member_at, count_at):
                continue
            key = (cells[owner_at], cells[member_at])
            if key not in out or out[key] == "0":
                out[key] = cells[count_at]
    return out


def collect(patches_root: str, rev: str, repo: str = ".", at_file: str | None = None) -> list[dict]:
    census = read_census(repo)
    rows: list[dict] = []
    for directory, _, files in os.walk(patches_root):
        for name in sorted(files):
            if not name.endswith(".patch"):
                continue
            rows.extend(parse_patch(os.path.join(directory, name)))
    if at_file:
        rows.extend(parse_access_transformer(at_file))
    for row in rows:
        name = row["target_member"].split("(")[0]
        count = census.get((row["target_class"], name))
        row["demanded_by"] = "corpus:%s-artifacts" % count if count and count != "0" else "-"
        row["upstream_rev"] = rev
    rows.sort(key=lambda r: (r["patch_file"], r["evidence"]))
    return rows


def render_tsv(rows: list[dict], rev: str) -> str:
    out = [
        "# 上游补丁目录（机器可读）。由 tools/upstream-patches/extract_upstream_patches.py 生成，勿手改。",
        "# upstream=%s branch=%s rev=%s entries=%d"
        % (UPSTREAM_REPO, UPSTREAM_BRANCH, rev, len(rows)),
        "# type: access=改访问位/member=新增成员/behavior=改既有成员的行为；"
        "evidence=<patches 相对路径>:<行号>；demanded_by=- 表示本次语料里没观测到引用（不是「没有模组需要」）",
        TAB.join(COLUMNS),
    ]
    for row in rows:
        out.append(TAB.join(str(row[column]) for column in COLUMNS))
    return NL.join(out) + NL


def render_doc(rows: list[dict], rev: str, patches_root: str) -> str:
    by_file: dict[str, list[dict]] = {}
    for row in rows:
        by_file.setdefault(row["patch_file"], []).append(row)
    access = [r for r in rows if r["type"] == "access"]
    members = [r for r in rows if r["type"] == "member"]
    behavior = [r for r in rows if r["type"] == "behavior"]
    demanded = [r for r in rows if r["demanded_by"] != "-"]

    out = [
        "# 上游补丁目录（Forge %s @ `%s`）" % (UPSTREAM_BRANCH, rev[:12]),
        "",
        "这份表回答一个问题：**上游对原版类改了哪一项**。每一条一个身份（`id`），"
        "因为按需应用要先能点名一条补丁，才谈得上「应用它」或「拒绝它」。",
        "",
        "| 项 | 数 |",
        "| --- | --- |",
        "| 补丁文件 | %d |" % len(by_file),
        "| 条目 | %d |" % len(rows),
        "| `access`（改访问位 / 类声明） | %d |" % len(access),
        "| `member`（新增成员） | %d |" % len(members),
        "| `behavior`（改既有成员行为） | %d |" % len(behavior),
        "| 语料里观测到引用的条目 | %d |" % len(demanded),
        "",
        "机器可读的那一份是 `rules/upstream-patches.tsv`（同一次生成、同一份 id）。"
        "`demanded_by` 一栏只写**本次语料**的观测，`-` 的含义是「没观测到引用」，"
        "不是「没有模组需要」——两者混成一个数会让缺口凭空消失。",
        "",
        "## 怎么复核某一条",
        "",
        "`evidence` 是 `.patch` 文件里的行号，直接取那一行：",
        "",
        "```bash",
        "sed -n '<行号>p' <上游仓库>/patches/<路径>",
        "```",
        "",
        "## 生成",
        "",
        "```bash",
        "python tools/upstream-patches/extract_upstream_patches.py \\",
        "    --patches <上游仓库>/patches --rev " + rev[:12] + " \\",
        "    --tsv rules/upstream-patches.tsv --doc docs/upstream-patches.md",
        "```",
        "",
        "`--check` 只比对不写：产物与仓库里那份不一致时退出码 1。",
        "",
        "## 改访问位的条目（`access`）",
        "",
        "这一栏最贵：它改的是原版语义，所以逐条列全，不做折叠。",
        "",
        "| id | 目标类 | 成员 | 依据 |",
        "| --- | --- | --- | --- |",
    ]
    for row in access:
        out.append(
            "| `%s` | `%s` | `%s` | `%s` |"
            % (row["id"], row["target_class"], row["target_member"], row["evidence"])
        )
    out += [
        "",
        "## 新增成员的条目（`member`）",
        "",
        "按目标类分组。语料里观测到引用的，`被谁需要` 一栏写清引用件数。",
        "",
        "| id | 目标类 | 成员 | 类型 | 被谁需要 | 依据 |",
        "| --- | --- | --- | --- | --- | --- |",
    ]
    for row in members:
        out.append(
            "| `%s` | `%s` | `%s` | member | %s | `%s` |"
            % (
                row["id"],
                row["target_class"],
                row["target_member"],
                row["demanded_by"],
                row["evidence"],
            )
        )
    out += [
        "",
        "## 改既有成员行为的条目（`behavior`）",
        "",
        "这一栏不进「补丁层」：它改的是上游自己的调用链，我们的宿主按原版行为跑。"
        "列出来是为了让「上游改过这里」这件事可查——下一个人看到差异时不必再猜。",
        "",
        "| 目标类 | 条目数 | 文件 |",
        "| --- | --- | --- |",
    ]
    for path in sorted(by_file):
        rows_here = [r for r in by_file[path] if r["type"] == "behavior"]
        if rows_here:
            out.append(
                "| `%s` | %d | `%s` |" % (rows_here[0]["target_class"], len(rows_here), path)
            )
    out.append("")
    return NL.join(out) + NL


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--patches", required=True)
    parser.add_argument("--at", help="上游 accesstransformer.cfg（放宽那一半，不在 patches/** 里）")
    parser.add_argument("--rev", required=True)
    parser.add_argument("--tsv", default=os.path.join("rules", "upstream-patches.tsv"))
    parser.add_argument("--doc", default=os.path.join("docs", "upstream-patches.md"))
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--repo", default=".")
    options = parser.parse_args(argv)

    rows = collect(
        os.path.expanduser(options.patches),
        options.rev,
        options.repo,
        os.path.expanduser(options.at) if options.at else None,
    )
    if not rows:
        print("REFUSED NO_ENTRIES: %s 下没抽到任何条目（路径写错？）" % options.patches)
        return 2
    tsv = render_tsv(rows, options.rev)
    doc = render_doc(rows, options.rev, options.patches)
    if options.check:
        stale = []
        for path, expected in ((options.tsv, tsv), (options.doc, doc)):
            if not os.path.isfile(path):
                stale.append("%s: absent" % path)
                continue
            with io.open(path, encoding="utf-8", newline="") as handle:
                if handle.read().replace("\r\n", "\n") != expected:
                    stale.append("%s: differs" % path)
        if stale:
            print("STALE " + ", ".join(stale))
            return 1
        print("OK entries=%d" % len(rows))
        return 0
    for path, text in ((options.tsv, tsv), (options.doc, doc)):
        directory = os.path.dirname(path)
        if directory:
            os.makedirs(directory, exist_ok=True)
        with io.open(path, "w", encoding="utf-8", newline="") as handle:
            handle.write(text)
    print(
        "WROTE entries=%d files=%d access=%d member=%d behavior=%d"
        % (
            len(rows),
            len({r["patch_file"] for r in rows}),
            sum(1 for r in rows if r["type"] == "access"),
            sum(1 for r in rows if r["type"] == "member"),
            sum(1 for r in rows if r["type"] == "behavior"),
        )
    )
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
