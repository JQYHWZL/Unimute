#!/usr/bin/env python3
"""生成 contracts/test-ratchet.json：测试面的包级棘轮（包 → 文件数 + 测试方法名集合）。

为什么需要它：src/test 下有九百多个文件，其中判据本体与证据夹具逐字节冻在清单里
（见 TestFreezeSurface#BYTE_FROZEN_PREFIXES），其余按「包 → 文件数 + 测试方法名集合」登记。
没有这一层，收窄冻结面就等于把九百个文件一次性从「看得见改动」变成「没人看」。

棘轮是单调的：登记的数只能涨。文件数少于登记、或登记过的名字在树里消失，都红。

扫描规则（与 `dev.unimute.contract.TestFreezeSurface#testMethodNames` 同一组，改一处必须同步另一处）：

1. 先剥掉块注释、行注释、字符串与字符字面量——**注释里提到的名字不算「还在」**，
   否则一条被删掉的用例只要名字留在 Javadoc 里，棘轮就永远绿；
2. 再找「测试注解之后紧跟的 `void <name>(`」：注解可以是 @Test / @ParameterizedTest /
   @RepeatedTest / @TestFactory，**任何可见性**都算（JUnit 5 允许包可见）；
3. 注解与方法声明可以同行，签名可以跨行，注解的参数块可以跨行（`@CsvSource({…})` 是多行常态）——
   这三种形态都会让「只看下一行有没有 `void name(`」的老写法漏数，而漏数不会报错，
   只会让「只许增不许减」对那一整类用例静默失效。

用法：bash tools/gen-test-ratchet.sh <repo-root> [输出文件]
      python3 tools/gen-test-ratchet.py <repo-root> [输出文件]
"""

import json
import os
import subprocess
import sys

TEST_ANNOTATIONS = ("Test", "ParameterizedTest", "RepeatedTest", "TestFactory")

SEMANTICS = (
    "包 → 文件数 + @Test 方法名集合，单调棘轮：文件数只许涨（实测 < 登记即红），"
    "登记过的 @Test 名字在树里找不到即红。新增用例不必更新本文件；改名/删用例必须在冻结笔里更新本文件，"
    "并在冻结理由里写清「旧名 → 新名」或「删了哪条、为什么」——机判读不到 PR 正文，理由栏读得到。"
)


def code_only(source):
    """只留代码：块注释、行注释、字符串与字符字面量一律剥掉，保留换行。"""
    out = []
    index = 0
    length = len(source)
    while index < length:
        current = source[index]
        following = source[index + 1] if index + 1 < length else ""
        if current == "/" and following == "*":
            end = source.find("*/", index + 2)
            stop = length if end < 0 else end + 2
            out.append("\n" * source.count("\n", index, stop))
            index = stop
            continue
        if current == "/" and following == "/":
            end = source.find("\n", index)
            index = length if end < 0 else end
            continue
        if current in ("\"", "'"):
            scan = index + 1
            while scan < length:
                char = source[scan]
                if char == "\\":
                    scan += 2
                    continue
                if char == current:
                    scan += 1
                    break
                if char == "\n":
                    break
                scan += 1
            segment = source[index:scan]
            out.append("\n" * segment.count("\n"))
            index = scan
            continue
        out.append(current)
        index += 1
    return "".join(out)


def _is_ident_start(char):
    return char.isalpha() or char == "_" or char == "$"


def _is_ident_part(char):
    return char.isalnum() or char == "_" or char == "$"


def _skip_whitespace(code, pos):
    while pos < len(code) and code[pos].isspace():
        pos += 1
    return pos


def _skip_balanced(code, start, open_char, close_char):
    depth = 0
    for pos in range(start, len(code)):
        char = code[pos]
        if char == open_char:
            depth += 1
        elif char == close_char:
            depth -= 1
            if depth == 0:
                return pos + 1
    return len(code)


def _skip_annotation(code, at):
    pos = at + 1
    while pos < len(code) and _is_ident_part(code[pos]):
        pos += 1
    after_name = _skip_whitespace(code, pos)
    if after_name < len(code) and code[after_name] == "(":
        return _skip_balanced(code, after_name, "(", ")")
    return pos


def _next_test_annotation(code, start):
    index = code.find("@", start)
    while index >= 0:
        end = index + 1
        while end < len(code) and _is_ident_part(code[end]):
            end += 1
        standalone = index == 0 or not _is_ident_part(code[index - 1])
        if standalone and code[index + 1:end] in TEST_ANNOTATIONS:
            return index
        index = code.find("@", index + 1)
    return -1


def _method_declared_after(code, annotation_at):
    pos = annotation_at + 1
    while pos < len(code) and _is_ident_part(code[pos]):
        pos += 1
    while pos < len(code):
        current = code[pos]
        if current.isspace():
            pos += 1
            continue
        if current == "@":
            pos = _skip_annotation(code, pos)
            continue
        if current == "(":
            pos = _skip_balanced(code, pos, "(", ")")
            continue
        if current == "<":
            pos = _skip_balanced(code, pos, "<", ">")
            continue
        if current in "[].":
            pos += 1
            continue
        if not _is_ident_start(current):
            return None
        word_end = pos
        while word_end < len(code) and _is_ident_part(code[word_end]):
            word_end += 1
        word = code[pos:word_end]
        pos = word_end
        if word != "void":
            continue
        name_start = _skip_whitespace(code, pos)
        name_end = name_start
        while name_end < len(code) and _is_ident_part(code[name_end]):
            name_end += 1
        if name_end == name_start:
            return None
        after_name = _skip_whitespace(code, name_end)
        if after_name < len(code) and code[after_name] == "(":
            return code[name_start:name_end]
        return None
    return None


def test_method_names(source):
    code = code_only(source)
    names = []
    index = 0
    while index < len(code):
        at = _next_test_annotation(code, index)
        if at < 0:
            break
        name = _method_declared_after(code, at)
        if name is not None:
            names.append(name)
        index = at + 1
    return names


def main(argv):
    if len(argv) < 2:
        print("用法: python3 tools/gen-test-ratchet.py <repo-root> [输出文件]", file=sys.stderr)
        return 2
    root = argv[1]
    out_path = argv[2] if len(argv) > 2 else os.path.join("contracts", "test-ratchet.json")
    if not os.path.isdir(root):
        print("不是目录: %s" % root, file=sys.stderr)
        return 2
    os.chdir(root)

    source_root = os.path.join("src", "test", "java")
    files = []
    for directory, _, names in os.walk(source_root):
        for name in names:
            if name.endswith(".java"):
                relative = os.path.relpath(os.path.join(directory, name), source_root)
                files.append(relative.replace(os.sep, "/"))
    files.sort()

    per_package = {}
    totals = 0
    for relative in files:
        package = os.path.dirname(relative)
        entry = per_package.setdefault(package, {"files": 0, "tests": set()})
        entry["files"] += 1
        with open(os.path.join(source_root, relative), "r", encoding="utf-8", errors="replace") as handle:
            for method in test_method_names(handle.read()):
                entry["tests"].add(method)
                totals += 1

    try:
        commit = subprocess.check_output(["git", "rev-parse", "HEAD"], text=True).strip()
    except (OSError, subprocess.CalledProcessError):
        commit = "unknown"

    lines = ["{", "  \"version\": 1,", "  \"semantics\": %s," % json.dumps(SEMANTICS, ensure_ascii=False)]
    lines.append("  \"generation\": {")
    lines.append("    \"command\": \"bash tools/gen-test-ratchet.sh <repo-root> contracts/test-ratchet.json\",")
    lines.append("    \"treeCommit\": %s," % json.dumps(commit))
    lines.append("    \"files\": %d," % len(files))
    lines.append("    \"packages\": %d," % len(per_package))
    lines.append("    \"testMethods\": %d" % totals)
    lines.append("  },")
    lines.append("  \"packages\": {")
    first = True
    for package in sorted(per_package):
        entry = per_package[package]
        if not first:
            lines.append("  },")
        first = False
        lines.append("    %s: {" % json.dumps(package, ensure_ascii=False))
        lines.append("      \"files\": %d," % entry["files"])
        names = ", ".join(json.dumps(name) for name in sorted(entry["tests"]))
        lines.append("      \"tests\": [%s]" % names)
    lines.append("    }")
    lines.append("  }")
    lines.append("}")
    with open(out_path, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("\n".join(lines) + "\n")
    print("packages=%d files=%d testMethods=%d" % (len(per_package), len(files), totals))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
