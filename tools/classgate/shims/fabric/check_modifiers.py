#!/usr/bin/env python3
"""垫片成员修饰符闸：`abstract` / `default` / `static` 必须与上游一致。

为什么单独一道闸：缺类会让 `compileJava` 直接红，**修饰符不对编译得过去**，只在运行期炸——
我们树里 `QuadEmitter.sprite(int,int,class_241)` 写成 `abstract` 而上游是 `default`，
模组调它就是 `AbstractMethodError`，而这道错在静态检查、契约测试、surface 比对里全都是绿的。

输入：
  --baseline  libs/shim-upstream-surface-<sha8>.tsv.gz（上游面基准，带 access 列）
  --classes   我们的编译产物目录（默认 build/classes/java/main）

判据只比三件事，且只比**两边都存在的成员**：
  1. 上游 `default`（接口里非 abstract 的实例方法）↔ 我们不得是 abstract；
  2. 上游 abstract ↔ 我们必须是 abstract；
  3. 上游 static ↔ 我们必须是 static。
接口里 `ACC_PUBLIC` 且没有 body 的方法在上游是 abstract；有 body 的是 default——基准表的 access 位已带这个区分。

退出码：0 = 全对，1 = 有不合，2 = 输入取不到（**取不到记「未取到」，不许当「通过」**）。
"""

from __future__ import annotations

import argparse
import collections
import gzip
import os
import sys

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..")))
import classfile  # noqa: E402

ACC_STATIC = 0x0008
ACC_ABSTRACT = 0x0400


def read_baseline(path: str) -> dict[str, dict[tuple[str, str], int]]:
    """class -> {(kind, name+descriptor): access}"""
    table: dict[str, dict[tuple[str, str], int]] = collections.defaultdict(dict)
    with gzip.open(path, "rt", encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#") or not line.strip():
                continue
            fields = line.rstrip("\n").split("\t")
            if len(fields) < 6:
                continue
            kind, owner, member_kind, member, descriptor, access = fields[:6]
            if kind != "MEMBER":
                continue
            # 基准表的 member_kind 是 M/F，access 是十进制 int
            kind_code = "method" if member_kind in ("M", "method") else "field"
            table[owner][(kind_code, member + descriptor)] = int(access)
    return table


def read_ours(directory: str) -> dict[str, dict[tuple[str, str], int]]:
    table: dict[str, dict[tuple[str, str], int]] = {}
    for root, _dirs, files in os.walk(directory):
        for name in files:
            if not name.endswith(".class"):
                continue
            full = os.path.join(root, name)
            with open(full, "rb") as handle:
                info = classfile.parse(handle.read())
            members: dict[tuple[str, str], int] = {}
            for member in info.methods:
                members[("method", member.name + member.descriptor)] = member.access
            for member in info.fields:
                members[("field", member.name + member.descriptor)] = member.access
            table[info.name] = members
    return table


def classify(access: int) -> str:
    if access & ACC_STATIC:
        return "static" if not (access & ACC_ABSTRACT) else "static-abstract"
    return "abstract" if access & ACC_ABSTRACT else "default"


def read_exceptions(path: str) -> dict[tuple[str, str, str, str], dict[str, str]]:
    """登记在案的差异：`class\tmember+desc\t上游\t我们\t码\towner\t回改条件`。"""
    rows: dict[tuple[str, str, str, str], dict[str, str]] = {}
    with open(path, "r", encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#") or not line.strip():
                continue
            fields = line.rstrip("\n").split("\t")
            if len(fields) < 7:
                raise SystemExit("登记行字段不足 7 列: " + line.rstrip())
            owner, member, want, got, code, who, criterion = fields[:7]
            rows[(owner, member, want, got)] = {
                "code": code, "owner": who, "criterion": criterion}
    return rows


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--baseline", required=True)
    parser.add_argument("--classes", default="build/classes/java/main")
    parser.add_argument("--exceptions", default=None,
                        help="登记在案的差异表；不给则该表为空（任何差异都算红）")
    args = parser.parse_args()

    if not os.path.exists(args.baseline):
        print(f"未取到 baseline: {args.baseline}", file=sys.stderr)
        return 2
    if not os.path.isdir(args.classes):
        print(f"未取到编译产物目录: {args.classes}（先跑 compileJava）", file=sys.stderr)
        return 2

    upstream = read_baseline(args.baseline)
    ours = read_ours(args.classes)

    exceptions = read_exceptions(args.exceptions) if args.exceptions else {}
    used: set[tuple[str, str, str, str]] = set()
    findings: list[str] = []
    compared = 0
    for owner, members in sorted(upstream.items()):
        mine = ours.get(owner)
        if mine is None:
            continue
        for key, upstream_access in sorted(members.items()):
            our_access = mine.get(key)
            if our_access is None:
                continue
            compared += 1
            want, got = classify(upstream_access), classify(our_access)
            if want == got:
                continue
            entry = exceptions.get((owner, key[1], want, got))
            if entry is not None:
                used.add((owner, key[1], want, got))
                print(f"EXCEPTED {owner}#{key[1]} 上游={want} 我们={got} "
                      f"码={entry['code']} owner={entry['owner']}")
                continue
            findings.append(f"{owner}#{key[1]} 上游={want} 我们={got}")

    for line in findings:
        print("MISMATCH " + line)

    # 登记表也不能长毛：差异已经不存在（或改了形）的行必须删掉，否则它会把一次新回归掩盖在旧理由下。
    stale = [key for key in exceptions if key not in used]
    for owner, member, want, got in stale:
        print(f"STALE-EXCEPTION {owner}#{member} 上游={want} 我们={got}")

    print(f"OK: compared={compared} mismatches={len(findings)} excepted={len(used)} "
          f"stale-exceptions={len(stale)}")
    if compared == 0:
        print("compared=0：闸没生效（基准与产物没有共同成员），判失败，不许当通过", file=sys.stderr)
        return 2
    return 0 if not findings and not stale else 1


if __name__ == "__main__":
    raise SystemExit(main())
