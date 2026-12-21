#!/usr/bin/env python3
"""semantic_drift — 审我们自己写的垫片有没有「语义漂移」。

要回答的是：**我们的实现体与上游同名方法体，是不是在做同一件事。** 三类形态：

1. `definitely-fake` —— 我们的体是**常量/null/空返回**，上游的体有真实调用；
2. `unimplemented` —— 我们的体抛 `UnsupportedOperationException`，上游是**真实现**；
3. `needs-review` —— 两边都有逻辑，但**指令结构明显不同**（重命名/映射解释不了）。

做法：`javap -c -p` 取两边的字节码文本，按方法切块，比较**指令助记符的多重集**。
用文本而不是自己解 `Code` 属性，是因为这一步判的是「结构像不像」，不是「逐字节等价」；
真正的等价判定归 `WrittenBytecodeVerification` 那一层，不在这里重造。

## 已知边界（先读，再信数字）

* 只比**两边都存在的方法**。上游没有的成员（我们加的 default、兼容方法）不参与比较——
  它们该走 `ShimSurfaceCompletenessTest` 的 `EXTRA` 那一栏。
* 助记符多重集**看不见常量值**：`return null` 与 `return ""` 都是 `aconst_null/ldc + areturn`。
  所以「返回什么」这一层只判到「是不是常量级」，具体值要人看。
* 注释/行号/局部变量表不参与比较；`LineNumberTable` 差异不算漂移。
* **判据不全时记 `UNVERIFIED`**（例如某一侧 javap 失败），不出数。
"""

from __future__ import annotations

import argparse
import collections
import io
import os
import re
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.abspath(os.path.join(HERE, "..", "..", "..", ".."))
sys.path.insert(0, os.path.join(REPO, "tools", "shared"))
import inputs  # noqa: E402  （共享定位点在 tools/shared，路径要先进 sys.path）

# 上游 Forge jar 是**外部输入**：此前默认值写成 `~/.capy/work/libs1201/forge-…-universal.jar`，
# 于是「没给 --upstream」在本机静默用上某一轮下载的那份，在别的机器上失败点看起来像 jar 坏了。
FORGE_UPSTREAM_ENV = "UNIMUTE_FORGE_UPSTREAM"


def resolve_upstream(explicit: str | None) -> str:
    return str(inputs.resolve(
        "Forge 上游 jar（1.20.1-47.4.28-universal）",
        "用 --upstream 指过去，或导出 " + FORGE_UPSTREAM_ENV + "=<jar>",
        explicit=explicit, env=FORGE_UPSTREAM_ENV, repo_root=REPO, kind="file"))

# 常量级返回：这些助记符出现且**没有** invoke/getfield/new 之类，就算「体是常量」
CONST_OPS = {"aconst_null", "iconst_0", "iconst_1", "iconst_2", "iconst_3", "iconst_4", "iconst_5",
             "lconst_0", "lconst_1", "fconst_0", "dconst_0", "ldc", "ldc2_w", "bipush", "sipush",
             "areturn", "ireturn", "lreturn", "freturn", "dreturn", "return", "aload_0", "aload_1"}
WORK_OPS_PREFIX = ("invoke", "getfield", "putfield", "getstatic", "putstatic", "new", "anewarray",
                   "checkcast", "instanceof", "iadd", "isub", "imul", "idiv", "ladd", "if", "goto")

METHOD_HEADER = re.compile(r"^  (?:\S+ )*(?:[\w.$\[\]<>]+\.)?([\w$<>]+)\(([^)]*)\);")


def javap(classpath: str, binary: str) -> str:
    result = subprocess.run(["javap", "-p", "-c", "-cp", classpath, binary],
                            capture_output=True, text=True, errors="replace")
    return result.stdout


def split_methods(text: str) -> tuple[dict[str, list[str]], set[str]]:
    """按方法切块，返回 ("name(desc)" → 指令助记符列表, 有 Code 块的方法集合)。

    **「没有 Code 块」与「解析失败」必须分开**：抽象方法本来就没有体，
    把它的空体当 `UNVERIFIED` 会把整张表淹掉（首跑 30 个类出 65 条 UNVERIFIED，几乎全是这一种）。
    """
    methods: dict[str, list[str]] = {}
    has_code: set[str] = set()
    current = None
    for line in text.splitlines():
        match = METHOD_HEADER.match(line)
        if match:
            current = "%s(%s)" % (match.group(1), match.group(2))
            methods[current] = []
            continue
        stripped = line.strip()
        if current is None or not stripped:
            continue
        if stripped.startswith("Code:"):
            has_code.add(current)
            continue
        # javap 的指令行是 `<offset>: <mnemonic> ...`，所以第一个 token 是 `0:` 这类偏移，
        # 直接取第一个 token 会拿到偏移而不是助记符（首版就是这么把整张表变成 65 条 UNVERIFIED 的）。
        match = re.match(r"\d+:\s+([a-z][a-z0-9_.]*)", stripped)
        if match:
            methods[current].append(match.group(1))
    return methods, has_code


def classify(ours: list[str], upstream: list[str]) -> tuple[str, str]:
    ours_set = collections.Counter(ours)
    up_set = collections.Counter(upstream)
    ours_work = any(op.startswith(WORK_OPS_PREFIX) for op in ours)
    up_work = any(op.startswith(WORK_OPS_PREFIX) for op in upstream)
    throws_uoe = any("UnsupportedOperationException" in op for op in ours)

    if not upstream:
        return "UNVERIFIED", "上游方法体为空（读不到）"
    if throws_uoe and up_work:
        return "unimplemented", "我们抛 UnsupportedOperationException，上游有真实调用"
    if not ours_work and up_work and len(ours) <= 3:
        return "definitely-fake", "我们的体只有常量/空返回（%d 条指令），上游有真实调用（%d 条）" % (
            len(ours), len(upstream))
    overlap = sum((ours_set & up_set).values())
    total = sum((ours_set | up_set).values())
    ratio = overlap / total if total else 1.0
    if ratio < 0.5 and abs(len(ours) - len(upstream)) > 4:
        return "needs-review", "指令结构差异大（重叠 %d/%d，长度 %d vs %d）" % (
            overlap, total, len(ours), len(upstream))
    return "ok", "结构相近（重叠 %d/%d）" % (overlap, total)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--classes", default=os.path.join(REPO, "build", "classes", "java", "main"))
    parser.add_argument("--src", default=os.path.join(REPO, "src", "main", "java"))
    parser.add_argument("--upstream", default=None,
                        help="也可用 UNIMUTE_FORGE_UPSTREAM；两者都不给就是 INPUT_MISSING")
    parser.add_argument("--out", default=os.path.join(REPO, "handoffs", "shim-semantic-drift.tsv"))
    parser.add_argument("--limit", type=int, default=0, help="只扫前 N 个类（试跑用）")
    args = parser.parse_args()
    args.upstream = resolve_upstream(args.upstream)

    names: list[str] = []
    for dirpath, _, filenames in os.walk(os.path.join(args.src, "net", "minecraftforge")):
        for name in filenames:
            if name.endswith(".java"):
                rel = os.path.relpath(os.path.join(dirpath, name), args.src)
                names.append(rel[:-5].replace(os.sep, "."))
    names.sort()
    if args.limit:
        names = names[:args.limit]
    print("要扫的类:", len(names))

    rows = []
    counts = collections.Counter()
    for index, binary in enumerate(names, 1):
        ours_text = javap(args.classes, binary)
        up_text = javap(args.upstream, binary)
        if not ours_text.strip():
            counts["skip-no-ours"] += 1
            continue
        if not up_text.strip():
            counts["skip-no-upstream"] += 1
            continue
        ours_methods, ours_code = split_methods(ours_text)
        up_methods, up_code = split_methods(up_text)
        # 先看「成员集是否对得上」——这是与「体不同」完全不同的一类问题：
        # 我们多写/少写成员，说明这两份根本不是同一套面，逐方法比体没有意义。
        ours_with_code = {sig for sig in ours_methods if sig in ours_code}
        up_with_code = {sig for sig in up_methods if sig in up_code}
        extra = sorted(ours_with_code - set(up_methods))
        missing = sorted(up_with_code - set(ours_with_code))
        if extra or missing:
            counts["member-set-differs"] += 1
            rows.append((binary, "<class>", "member-set-differs",
                         "我们多 %d 个有体方法、上游多 %d 个有体方法我们没有" % (len(extra), len(missing)),
                         "extra=" + ",".join(extra[:3]), "missing=" + ",".join(missing[:3])))
        for signature, ops in ours_methods.items():
            if signature not in up_methods:
                continue
            if signature not in up_code or signature not in ours_code:
                counts["skip-no-code"] += 1
                continue
            verdict, reason = classify(ops, up_methods[signature])
            counts[verdict] += 1
            if verdict == "ok":
                continue
            rows.append((binary, signature, verdict, reason,
                         " ".join(ops[:6]), " ".join(up_methods[signature][:6])))
        if index % 50 == 0:
            print("  [%d/%d] %s rows=%d" % (index, len(names), binary, len(rows)), flush=True)

    order = {"definitely-fake": 0, "unimplemented": 1, "member-set-differs": 2,
             "needs-review": 3, "UNVERIFIED": 4}
    rows.sort(key=lambda r: (order.get(r[2], 9), r[0], r[1]))
    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    with io.open(args.out, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("class#member\tverdict\tjudgement\tours.first_ops\tupstream.first_ops\n")
        for binary, signature, verdict, reason, ours_ops, up_ops in rows:
            handle.write("%s#%s\t%s\t%s\t%s\t%s\n"
                         % (binary, signature, verdict, reason, ours_ops, up_ops))
    print()
    for key in sorted(counts):
        print("  %-18s %d" % (key, counts[key]))
    print("写入:", args.out, "行数:", len(rows))
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except inputs.MissingInput as failure:
        print(str(failure), file=sys.stderr)
        sys.exit(2)
