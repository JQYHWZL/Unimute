#!/usr/bin/env python3
"""反证：`inventory.py` 不许把「描述符读不懂」算成「制品没写 mixins」。

样本在临时目录里现造（一个坏 `fabric.mod.json`、一个指向不存在配置的正常描述符、
一个配置齐备的正常制品），跑完删掉。判据是 `scan_jar()` 返回的 notes —— 也就是写进
`notes.txt` 的那几行，不是内部变量。

    python tools/completeness/inventory_selftest.py       # 退出码 0 = 通过
"""
from __future__ import annotations

import json
import os
import shutil
import sys
import tempfile
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.dont_write_bytecode = True
import inventory  # noqa: E402


def make_jar(path: str, descriptor: str, extra: dict[str, str] | None = None) -> None:
    with zipfile.ZipFile(path, "w") as archive:
        archive.writestr("fabric.mod.json", descriptor)
        for name, content in (extra or {}).items():
            archive.writestr(name, content)


def main() -> int:
    root = tempfile.mkdtemp(prefix="inventory-selftest-")
    failures: list[str] = []
    try:
        broken = os.path.join(root, "broken.jar")
        make_jar(broken, "{ 这不是 json")
        _, notes = inventory.scan_jar(broken, "broken.jar")
        # 判据必须是「mixins 清单未取到」这一句：`fabric_entrypoints()` 早就会为同一个 JSON 报一行
        # 「解析失败」，只按那四个字断言的话，这条用例在修前也是绿的（假红/假绿）。
        if not any("mixins 清单未取到" in note for note in notes):
            failures.append("坏描述符没有说清「mixins 清单未取到」（会被读成「没有 mixins」）：notes=%r" % (notes,))

        dangling = os.path.join(root, "dangling.jar")
        make_jar(dangling, json.dumps({"id": "dangling", "mixins": "dangling.mixins.json"}))
        _, notes = inventory.scan_jar(dangling, "dangling.jar")
        if not any("指向的配置不存在" in note for note in notes):
            failures.append("描述符指向的配置不在 jar 里，却没有留下 note：notes=%r" % (notes,))

        healthy = os.path.join(root, "healthy.jar")
        make_jar(healthy, json.dumps({"id": "healthy", "mixins": "healthy.mixins.json"}),
                 {"healthy.mixins.json": "{}"})
        _, notes = inventory.scan_jar(healthy, "healthy.jar")
        if any("mixins" in note for note in notes):
            failures.append("配置齐备的制品不该有 mixin 相关的 note：notes=%r" % (notes,))
    finally:
        shutil.rmtree(root, ignore_errors=True)

    if failures:
        print("反证失败（%d 条）：" % len(failures))
        for failure in failures:
            print("  - " + failure)
        return 1
    print("inventory 反证通过：坏描述符 / 悬空配置 / 齐备制品三种形态分开")
    return 0


if __name__ == "__main__":
    sys.exit(main())
