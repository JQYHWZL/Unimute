#!/usr/bin/env python3
"""审计源码里被写成 `= null` 的 `static final` 常量字段，对照上游 jar 的真实初始化方式。

为什么 `static final X = null` 危险：
- 接口或类的 `public static final Codec FOO = null;` 在 `staticCheck` 里不触发方法体 `return null` 规则；
- 模组通过 `getstatic` 读取该字段不会立即报错，拿到 `null` 后才在调用 `FOO.parse(...)` 等处炸 NPE，
  或者更糟——把 `null` 当成合法返回值传进自己的逻辑里静默走错分支（典型「编译/加载不报错」问题）；
- 上游字段分两种：
  1. **编译期字面常量**（class 文件字段属性里有 `ConstantValue`）：上游值是确定的字面量（如 `"..."`），
     我方写 `null` 是**可直接用常量值精确核对的不符**（若为非 null 常量）。
  2. **运行期 `<clinit>` 初始化**（无 `ConstantValue`）：上游通过类初始化代码构造真实对象（如 Codec、Supplier），
     我方写 `null` 属于「假值字段」——注意处理它需要真实桥接实现，**不建议用静态块抛异常代替**（那会让整个类/接口
     `<clinit>` 抛 `ExceptionInInitializerError`，连不读该字段的模组也加载不了）。所以本工具只做审计列出清单，
     不改源码、不写假实现。

## 用法
    python3 tools/check/static_final_null_check.py --repo . \
        --upstream-jar a.jar --upstream-jar b.jar ... \
        --out build/static-final-null-audit.tsv

支持 `--self-test`。
"""

from __future__ import annotations

import argparse
import collections
import re
import struct
import sys
import zipfile
from pathlib import Path

ACC_PUBLIC = 0x0001
ACC_STATIC = 0x0008
ACC_FINAL = 0x0010


def parse_constant_value_fields(data: bytes) -> dict[str, object]:
    """返回 {field_name: ConstantValue 值（None 表示无该属性）}，只处理静态引用字段所需信息。"""
    if data[:4] != b"\xca\xfe\xba\xbe":
        raise ValueError("not a class file")
    pos = 8
    cp_count = struct.unpack_from(">H", data, pos)[0]
    pos += 2
    cp: list = [None] * cp_count
    i = 1
    while i < cp_count:
        tag = data[pos]
        pos += 1
        if tag == 1:
            ln = struct.unpack_from(">H", data, pos)[0]
            pos += 2
            cp[i] = ("Utf8", data[pos:pos + ln].decode("utf-8", errors="replace"))
            pos += ln
        elif tag == 8:
            idx = struct.unpack_from(">H", data, pos)[0]
            pos += 2
            cp[i] = ("String", idx)
        elif tag == 7:
            cp[i] = ("Class", struct.unpack_from(">H", data, pos)[0])
            pos += 2
        elif tag in (3, 4):
            cp[i] = ("Num", struct.unpack_from(">i", data, pos)[0])
            pos += 4
        elif tag in (5, 6):
            cp[i] = ("Long", struct.unpack_from(">q", data, pos)[0])
            pos += 8
            i += 1
        elif tag == 15:
            pos += 3
        elif tag in (16, 19, 20):
            pos += 2
        elif tag in (9, 10, 11, 12, 17, 18):
            pos += 4
        else:
            raise ValueError(f"bad constant pool tag {tag} at {pos - 1}")
        i += 1

    def utf8(idx: int) -> str:
        item = cp[idx]
        return item[1] if item and item[0] == "Utf8" else ""

    _acc, _this, _sup = struct.unpack_from(">HHH", data, pos)
    pos += 6
    ifc = struct.unpack_from(">H", data, pos)[0]
    pos += 2 + 2 * ifc
    out: dict[str, object] = {}
    fc = struct.unpack_from(">H", data, pos)[0]
    pos += 2
    for _ in range(fc):
        flags, ni, _di = struct.unpack_from(">HHH", data, pos)
        pos += 6
        ac = struct.unpack_from(">H", data, pos)[0]
        pos += 2
        cv: object = None
        for _ in range(ac):
            ai, alen = struct.unpack_from(">HI", data, pos)
            pos += 6
            if utf8(ai) == "ConstantValue" and alen == 2:
                ci = struct.unpack_from(">H", data, pos)[0]
                c = cp[ci]
                if c and c[0] == "String":
                    cv = utf8(c[1])
                elif c and c[0] in ("Num", "Long"):
                    cv = c[1]
            pos += alen
        if flags & ACC_STATIC:
            out[utf8(ni)] = cv
    return out


def java_literal(value: object) -> str:
    if value is None:
        return "(no ConstantValue attr)"
    if isinstance(value, str):
        esc = value.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n").replace("\r", "\\r")
        return f'"{esc}"'
    return str(value)


FIELD_RE = re.compile(
    r"\b(?:public\s+|protected\s+|private\s+)?static\s+final\s+([\w.$]+(?:\s*<[^;=]+>)?(?:\[\])?)\s+([A-Za-z_$][\w$]*)\s*=\s*null\s*;"
)


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--repo", default=".")
    ap.add_argument("--upstream-jar", action="append", default=[])
    ap.add_argument("--out", default="")
    ap.add_argument("--self-test", action="store_true")
    args = ap.parse_args(argv)
    if args.self_test:
        s = 'public interface T { int A = 1; public static final String X = null; static final java.util.List<String> L = null; }'
        hits = [(m.group(1), m.group(2)) for m in FIELD_RE.finditer(s)]
        assert hits == [("String", "X"), ("java.util.List<String>", "L")], hits
        assert java_literal("a\"b") == '"a\\"b"'
        print("SELF_TEST_OK: field regex and literal escaping passed")
        return 0

    repo = Path(args.repo).resolve()
    # 上游字段索引：internal -> {field_name: ConstantValue}
    up_fields: dict[str, dict[str, object]] = {}
    for jp in args.upstream_jar:
        jp_path = Path(jp)
        if not jp_path.is_file():
            continue
        with zipfile.ZipFile(jp_path) as zf:
            for entry in zf.namelist():
                if entry.endswith(".class") and not entry.startswith("META-INF/versions/"):
                    internal = entry[:-6]
                    try:
                        fs = parse_constant_value_fields(zf.read(entry))
                    except Exception:
                        continue
                    for k, v in fs.items():
                        up_fields.setdefault(internal, {}).setdefault(k, v)

    rows: list[dict[str, str]] = []
    for src in sorted((repo / "src/main/java").rglob("*.java")):
        rel = src.relative_to(repo).as_posix()
        internal_cls = rel[len("src/main/java/"):-len(".java")]
        text = src.read_text(encoding="utf-8", errors="replace")
        is_gen = "generated by tools/shim-gen" in text
        # 去掉块注释和行注释防止注释里的示例代码命中
        clean = re.sub(r"/\*.*?\*/", lambda m: "\n" * m.group(0).count("\n"), text, flags=re.S)
        clean = re.sub(r"//[^\n]*", "", clean)
        # 标记每行是否落在 shim-gen region 区间内（支持手写文件内嵌生成块）
        raw_lines = text.splitlines()
        in_region_flags: list[bool] = []
        cur_in = False
        for rl in raw_lines:
            if "region generated by tools/shim-gen" in rl:
                cur_in = True
            in_region_flags.append(cur_in)
            if "endregion generated by tools/shim-gen" in rl:
                cur_in = False
        for m in FIELD_RE.finditer(clean):
            line_no = clean[:m.start()].count("\n") + 1
            typ, fname = m.group(1).strip(), m.group(2)
            pkg = internal_cls.rsplit("/", 1)[0] if "/" in internal_cls else ""
            # 外层类字段
            candidates = [internal_cls]
            u_cv = None
            found_up = False
            for c in candidates:
                if c in up_fields and fname in up_fields[c]:
                    u_cv = up_fields[c][fname]
                    found_up = True
                    break
            if found_up and u_cv is not None:
                verdict = "upstream-constant-nonnull"
            elif found_up:
                verdict = "upstream-runtime-init-or-null"
            else:
                verdict = "field-not-found-in-scanned-upstream-jars"
            rows.append({
                "file": rel,
                "line": str(line_no),
                "class": internal_cls,
                "field": fname,
                "type": typ.replace(" ", ""),
                "ours_value": "null",
                "upstream_constant_value": java_literal(u_cv) if found_up else "-",
                "verdict": verdict,
                "is_shim_gen_file": "true" if (is_gen or (0 < line_no <= len(in_region_flags) and in_region_flags[line_no - 1])) else "false",
            })

    out = Path(args.out) if args.out else repo / "build/static-final-null-audit.tsv"
    out.parent.mkdir(parents=True, exist_ok=True)
    header = ["file", "line", "class", "field", "type", "ours_value", "upstream_constant_value", "verdict", "is_shim_gen_file"]
    out.write_text("\n".join(["\t".join(header)] + ["\t".join(r[k] for k in header) for r in rows]) + "\n", encoding="utf-8")

    by_verdict = collections.Counter(r["verdict"] for r in rows)
    by_gen = collections.Counter(r["is_shim_gen_file"] for r in rows)
    print(f"STATIC_FINAL_NULL_AUDIT total={len(rows)} by_verdict={dict(by_verdict)} by_shim_gen_file={dict(by_gen)} out={out}")
    for r in rows:
        if r["verdict"] == "upstream-constant-nonnull":
            print(f"  CONSTANT_NONNULL {r['file']}:{r['line']} {r['field']} upstream={r['upstream_constant_value']}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
