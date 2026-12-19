#!/usr/bin/env python3
"""`check_modifiers.py` 判据自检：**只判分类逻辑**，不起构建、不读 jar。

为什么要有它：这道闸第一次接进 CI 时，四条真缺陷（`ConfiguredModel#builder(MultiPartBlockStateBuilder)`、
`defineEnum` 四个 varargs 重载带 `final`、五个 provider 构造器 `protected`）**全都是别人手工发现的**——
判据本身从来没在「该红」的形态上响过。所以把「给定上游 access 与我们 access，应当落到哪一档」钉成用例：
反向改回去（把 public 改回 protected、把 final 加回去）必须红。

上游 access 的取值来自真实字节码（`javap -p` 于 `forge-1.20.1-47.4.28-universal.jar`）：
  * `ConfiguredModel.builder()`                         `public static`（1|8）
  * `ConfiguredModel.builder(MultiPartBlockStateBuilder)` 无修饰符 = 包私有（0）
  * `BlockStateProvider(...)` / `ItemModelProvider(...)` `public`（1）
  * `Builder#defineEnum(String, V, V...)`                `public`（1），**无** `final`

用法：`python tools/classgate/shims/fabric/check_modifiers_selftest.py`；退出码 0 = 全过，1 = 有不合。
"""

from __future__ import annotations

import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import check_modifiers as gate  # noqa: E402

PUBLIC = 0x0001
PROTECTED = 0x0004
STATIC = 0x0008
FINAL = 0x0010
ABSTRACT = 0x0400

CASES: list[tuple[str, int, int, list[tuple[str, str, str]]]] = [
    # (用例名, 上游 access, 我们 access, 期望 [(方向, 上游词, 我们词)])

    # —— 可见性：上游 public、我们 protected → 我们更窄 → missing ——
    ("provider 构造器：上游 public / 我们 protected",
     PUBLIC, PROTECTED, [("missing", "public", "protected")]),
    # 反向改回去（protected → public）必须不再红
    ("provider 构造器：两边都 public",
     PUBLIC, PUBLIC, []),

    # —— 可见性：上游包私有、我们 public → 我们更宽 → excess ——
    # 上游那条重载本来就是 `static`（javap: `static Builder<..> builder(MultiPartBlockStateBuilder)`），
    # 所以上游 access 是 STATIC 而不是 0；写成 0 会让「形态」也报一条，把这条用例变成两件事。
    ("ConfiguredModel#builder 重载：上游包私有 static / 我们 public static",
     STATIC, PUBLIC | STATIC, [("excess", "package", "public")]),
    # 反向改回去（public → 包私有）必须不再红
    ("ConfiguredModel#builder 重载：两边都包私有 static",
     STATIC, STATIC, []),

    # —— final：上游非 final、我们带 final → 我们禁止了上游允许的覆写 → missing ——
    ("defineEnum varargs：上游非 final / 我们 final",
     PUBLIC, PUBLIC | FINAL, [("missing", "non-final", "final")]),
    # 反向改回去（去掉 final）必须不再红
    ("defineEnum varargs：两边都非 final",
     PUBLIC, PUBLIC, []),

    # —— final：上游 final、我们少 final → 我们放宽 → excess ——
    ("上游 final / 我们非 final", PUBLIC | FINAL, PUBLIC, [("excess", "final", "non-final")]),

    # —— 形态：上游 default、我们 abstract → 我们更严 → missing（QuadEmitter.sprite 那类）——
    ("上游 default / 我们 abstract", 0, ABSTRACT, [("missing", "default", "abstract")]),
    ("上游 abstract / 我们 default", ABSTRACT, 0, [("excess", "abstract", "default")]),

    # —— static：上游 static、我们没有 → 我们缺了入口 → missing ——
    ("上游 static / 我们实例方法", STATIC, 0, [("missing", "static", "default")]),

    # —— 全一致 → 一条都不许有（误杀那一向）——
    ("完全一致（public static 非 final）", PUBLIC | STATIC, PUBLIC | STATIC, []),
    ("完全一致（protected 实例方法）", PROTECTED, PROTECTED, []),
]


def main() -> int:
    failures = 0
    for name, upstream_access, our_access, expected in CASES:
        got = gate.compare(upstream_access, our_access)
        if got != expected:
            failures += 1
            print(f"FAIL  {name}\n      期望 {expected}\n      实际 {got}")
        else:
            print(f"PASS  {name} -> {got}")

    # 词表本身也要自证：可见性只有四档、层级单调，否则上面的用例可能因为词表写错而「凑巧」过
    words = [gate.visibility(0), gate.visibility(PROTECTED), gate.visibility(PUBLIC),
             gate.visibility(0x0002)]
    if words != ["package", "protected", "public", "private"]:
        failures += 1
        print(f"FAIL  可见性词表: {words}")
    else:
        print(f"PASS  可见性词表 -> {words}")

    # —— excess 具名通道：登记过的不判红，**没登记的仍然红**（这两条是这个通道不被削弱的判据） ——
    sample = [{"bucket": "excess", "owner": "example/Shim", "member": "widen()V",
               "want": "private", "got": "public", "refs": 0, "basis": "baseline"}]
    allow = {("example/Shim", "widen()V", "private", "public"): {"code": "SHIM-SURFACE", "reason": "对模组作答"}}
    findings, _used, used_allow, registered = gate.partition(sample, {}, allow)
    if findings or len(used_allow) != 1 or registered[0][1]["kind"] != "EXCESS-REGISTERED":
        failures += 1
        print(f"FAIL  excess 具名通道：登记过的应当放行并打 EXCESS-REGISTERED，实际 findings={findings}")
    else:
        print("PASS  excess 具名通道：登记过的放行")

    findings, _used, _used_allow, _registered = gate.partition(sample, {}, {})
    if len(findings) != 1:
        failures += 1
        print(f"FAIL  excess 具名通道：**没登记的必须仍然红**，实际 findings={findings}")
    else:
        print("PASS  excess 具名通道：没登记的仍然红")

    # 同理：missing 不受具名通道影响 —— 表里就算登记了也不许放行
    missing_sample = [{"bucket": "missing", "owner": "example/Shim", "member": "narrow()V",
                       "want": "public", "got": "private", "refs": 0, "basis": "baseline"}]
    findings, _used, _used_allow, _registered = gate.partition(
        missing_sample, {}, {("example/Shim", "narrow()V", "public", "private"): {"code": "SHIM-SURFACE", "reason": "x"}})
    if len(findings) != 1:
        failures += 1
        print(f"FAIL  missing 不许走 excess 具名通道，实际 findings={findings}")
    else:
        print("PASS  missing 不走 excess 具名通道")

    # 登记的条目对不上任何差异 → stale（提示，不进 findings）
    stale_findings, _u, used_allow, _r = gate.partition([], {}, allow)
    if stale_findings or used_allow:
        failures += 1
        print("FAIL  excess 登记表为空输入时不应有 used_allow")
    else:
        print("PASS  excess 登记表在没有差异时保持未使用（→ STALE-ENTRY）")

    total = len(CASES) + 4
    if failures:
        print(f"CHECK_MODIFIERS_SELFTEST FAILED failures={failures} cases={total}")
        return 1
    print(f"CHECK_MODIFIERS_SELFTEST OK cases={total}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
