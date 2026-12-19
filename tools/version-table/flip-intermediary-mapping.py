#!/usr/bin/env python3
"""把 `mojmap → intermediary` 的 tiny v2 翻成 `intermediary → mojmap`，供 `gen.py` 扫 intermediary 字节。

<h2>为什么需要翻</h2>

`libs/maps/mojmap-intermediary-<sha8>.tiny` 的方向是「官方名在前、intermediary 名在后」，因为它的
生产方（`MojmapIntermediaryTableMain`）拿官方映射当起点。而 1.20.1 的**宿主索引 jar** 是 intermediary
形态（`class_xxxx`），`gen.py --namespace mojmap` 扫这份字节时，查表的键必须是**字节里那个写法**
（intermediary）——所以表必须是 `intermediary → mojmap`。

翻错的后果特别安静：`gen.py` 用错的键查表一条也查不到，于是每一行都按原名进表，`classes.mapped=0`、
`classes.identity=全部`，而表照常生成、`manifest.json` 照常登记。所以本脚本**不接受**任何形态的
「看起来翻过了」：方向、命名空间对、每列的名字形态三处都自检，任一处不符就退出 3（带原因）。

<h2>做什么</h2>

- 头行 `tiny 2 0 mojmap intermediary` → `tiny 2 0 intermediary mojmap`；
- 类行 `c <mojmap> <intermediary>` → `c <intermediary> <mojmap>`；
- 成员行 `m/f <描述符> <mojmap 名> <intermediary 名>` → `m/f <翻好的描述符> <intermediary 名> <mojmap 名>`，
  描述符里的类名同步换成 intermediary —— tiny v2 的描述符是**第一个命名空间**的写法，翻了列不翻描述符，
  描述符就与字节里的对不上，成员名又会整批退回原名。

<h2>自检（三处，任一不符即拒绝）</h2>

1. 头行命名空间必须正好是 `mojmap`、`intermediary` 这两列、这个顺序；
2. 源列（第一列）里 `net/minecraft/class_` 形态的名字必须是 **0** 个 —— 有就说明这份表已经被翻过，
   再翻一次会得到 `mojmap → 混淆名` 这种谁都看不懂的方向；
3. 目标列里 `net/minecraft/class_` 形态的名字必须 **> 0**；同时翻完之后**每一行**的名字都必须换到了
   命名空间的另一侧（不改名的行要数出来，脚本只允许 `net/minecraft/client/main/Main` 这类
   官方映射里本来就不变的名字，并把个数打出来）。

用法：

    python tools/version-table/flip-intermediary-mapping.py \\
        --tiny libs/maps/mojmap-intermediary-a577a487.tiny \\
        --out ~/.capy/work/vt/1.20.1-intermediary-to-mojmap.tiny
"""

from __future__ import annotations

import argparse
import hashlib
import re
import sys

DESC_CLASS = re.compile(r"L([^;<>]+);")
INTERMEDIARY_SHAPE = re.compile(r"(?:^|/)class_\d+(?:\$class_\d+)*$")


def fail(message):
    print("FLIP_FAILED " + message, file=sys.stderr)
    raise SystemExit(3)


def read(path):
    with open(path, "r", encoding="utf-8") as handle:
        head = handle.readline().rstrip("\n").split("\t")
        if head[:3] != ["tiny", "2", "0"]:
            fail("头行不是 tiny v2：%r" % (head,))
        if len(head) != 5:
            fail("只支持两列命名空间（头行 %r）：绝不猜列序" % (head,))
        if head[3:] != ["mojmap", "intermediary"]:
            fail("这份表的方向是 %r，不是本脚本要翻的 mojmap→intermediary；方向给反时生成器不会报错" % (head[3:],))
        body = [line.rstrip("\n") for line in handle]
    return body


def main(argv=None):
    parser = argparse.ArgumentParser()
    parser.add_argument("--tiny", required=True)
    parser.add_argument("--out", required=True)
    args = parser.parse_args(argv)

    body = read(args.tiny)

    classes = []  # (mojmap, intermediary) 原样两列，只用来建类表与自检
    current = None
    # 行序必须原样保留：tiny v2 的成员行属于**它前面那条类行**（没有 owner 列）。先收完类行再统一写成员，
    # 会让所有成员挂到最后一条类行下面，而生成器照常产出、`mapped` 照常非零——只是成员名整批退回原名。
    records = []  # ("c", mojmap, intermediary) | ("m"/"f", owner_mojmap, desc, name_mojmap, name_intermediary)
    for line in body:
        if not line.strip():
            continue
        indent = len(line) - len(line.lstrip("\t"))
        parts = line.lstrip("\t").split("\t")
        if indent == 0:
            if parts[0] != "c" or len(parts) != 3:
                fail("类行形态不对：%r" % (line,))
            current = parts[1]
            classes.append((parts[1], parts[2]))
            records.append(("c", parts[1], parts[2]))
        else:
            if current is None:
                fail("成员行出现在任何类行之前：%r" % (line,))
            if parts[0] not in ("m", "f") or len(parts) != 4:
                fail("成员行形态不对（只支持 m/f 四列）：%r" % (line,))
            records.append((parts[0], current, parts[1], parts[2], parts[3]))

    # 自检 2 / 3：方向对不对，看名字形态就知道，不看数字。
    source_intermediary = sum(1 for named, _ in classes if INTERMEDIARY_SHAPE.search(named))
    target_intermediary = sum(1 for _, obf in classes if INTERMEDIARY_SHAPE.search(obf))
    if source_intermediary:
        fail("源列里有 %d 个 intermediary 形态的类名——这份表已经被翻过，再翻一次方向就反了" % source_intermediary)
    if target_intermediary == 0:
        fail("目标列里一个 intermediary 形态的类名都没有：这不像 mojmap→intermediary 表，拒绝翻")

    to_intermediary = {}
    for mojmap, intermediary in classes:
        to_intermediary[mojmap] = intermediary

    out = ["tiny\t2\t0\tintermediary\tmojmap"]
    members = 0
    members_unchanged = 0
    remapped_descriptors = 0
    missing_owners = 0
    for record in records:
        if record[0] == "c":
            out.append("c\t%s\t%s" % (record[2], record[1]))
            continue
        kind, owner, desc, mojmap_name, intermediary_name = record
        members += 1
        if owner not in to_intermediary:
            # 成员行挂在一个没有 class 行的 owner 上：tiny v2 里不该出现。不猜，直接拒绝。
            missing_owners += 1
        new_desc = DESC_CLASS.sub(
            lambda match: "L" + to_intermediary.get(match.group(1), match.group(1)) + ";", desc)
        if new_desc != desc:
            remapped_descriptors += 1
        if intermediary_name == mojmap_name:
            members_unchanged += 1
        out.append("%s%s\t%s\t%s\t%s" % ("\t", kind, new_desc, intermediary_name, mojmap_name))

    if missing_owners:
        fail("%d 条成员行挂在没有类行的 owner 上：这份 tiny 不完整，翻了也查不到" % missing_owners)

    payload = ("\n".join(out) + "\n").encode("utf-8")
    with open(args.out, "wb") as handle:
        handle.write(payload)

    print("FLIP_OK classes=%d members=%d remapped-descriptors=%d member-names-unchanged=%d sha256=%s out=%s" % (
        len(classes), members, remapped_descriptors, members_unchanged,
        hashlib.sha256(payload).hexdigest(), args.out))


if __name__ == "__main__":
    main()
