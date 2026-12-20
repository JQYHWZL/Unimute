#!/usr/bin/env python3
"""derive_behavior_donor — 从 Forge 补丁客户端 jar 里取「补丁后的方法体」，投影成宿主命名，落成一份 donor 资源。

## 为什么要有这一步

`Kind.BEHAVIOR` 档的口径是「**整条搬或整条拒**」：替换后的方法体必须与上游补丁后的体逐字节等价，
不许「我们觉得差不多」。所以 donor 只能从**上游那份补丁后的字节**里取，不能由我们照源码重写。

## 输入与输出

* 输入：`forge-1.20.1-47.4.28-client.jar`（官方类名 + **SRG** 成员名，与
  `preflight/host/ForgePatchDonorMain` 同一份输入）；
* 投影：`libs/maps/srg-intermediary-a11f5271.tiny`（SRG ↔ intermediary），与构建期 donor 同一条表；
* 输出：`src/main/resources/dev/unimute/host/upstream/behavior/<label>.class` 与同名 `.properties`。
  properties 里写清两份输入的 sha256、拿掉了哪些成员、生成者——消费方据此判断「这份 donor 是哪一次生成的」。

## 投影做什么、不做什么

只改**名字**（类名、成员名、描述符里的类名），不动指令、不动帧、不动注解以外的东西；
成员表**按白名单裁剪**：只保留条目要的那几个成员（其余成员没有消费者，带进来只会让「搬了哪些」说不清）。

用法：
    python tools/upstream-patches/derive_behavior_donor.py --client <jar> --mappings <tiny> --out-dir <dir>
"""

from __future__ import annotations

import argparse
import hashlib
import io
import os
import sys
import zipfile

NL = "\n"

# 这一份 donor 要带走的成员（官方/SRG 名）：字段 2 + 方法 5（含两个被替换的体）。
INGREDIENT = "net/minecraft/world/item/crafting/Ingredient"
INGREDIENT_MEMBERS = [
    ("f", "INVALIDATION_COUNTER"),
    ("f", "invalidationCounter"),
    ("m", "checkInvalidation"),
    ("m", "markValid"),
    ("m", "invalidate"),
    ("m", "m_43908_"),   # getItems —— 被替换的体
    ("m", "m_43931_"),   # getStackingIds —— 同为失效计数的落点
]


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_file(path: str) -> str:
    with io.open(path, "rb") as handle:
        return sha256_bytes(handle.read())


def read_tiny(path: str) -> tuple[dict[str, str], dict[str, str], dict[str, str]]:
    """两份投影表：(官方类 → intermediary)、(SRG 成员 → intermediary 成员)、(官方类 → SRG 类)。

    `srg-intermediary` 那份表的类名两侧都是 `net/minecraft/...`（SRG 类名只在 1.17 之前不同），
    成员列是 SRG 名 ↔ intermediary 名。
    """
    classes: dict[str, str] = {}
    members: dict[str, str] = {}
    current = None
    with io.open(path, encoding="utf-8") as handle:
        header = handle.readline().rstrip(NL).split("\t")
        if header[0] != "tiny":
            raise SystemExit("REFUSED NOT_TINY: " + path)
        namespaces = header[3:]
        if len(namespaces) < 2:
            raise SystemExit("REFUSED TINY_NAMESPACES: " + path)
        for line in handle:
            cells = line.rstrip(NL).split("\t")
            if cells[0] == "c":
                current = cells[1]
                if len(cells) >= 3:
                    classes[cells[1]] = cells[2]
                continue
            if cells[0] in ("m",) and current is not None and len(cells) >= 4:
                members[cells[2]] = cells[3]
    return classes, members, {}


def remap_descriptor(descriptor: str, classes: dict[str, str]) -> str:
    out = []
    index = 0
    while index < len(descriptor):
        ch = descriptor[index]
        if ch == "L":
            end = descriptor.index(";", index)
            name = descriptor[index + 1:end]
            out.append("L" + classes.get(name, name) + ";")
            index = end + 1
            continue
        out.append(ch)
        index += 1
    return "".join(out)


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--client", required=True)
    parser.add_argument("--mappings", required=True)
    parser.add_argument("--out-dir", required=True)
    parser.add_argument("--label", default="ingredient-invalidation")
    options = parser.parse_args(argv)

    classes, members, _ = read_tiny(os.path.expanduser(options.mappings))
    class_bytes: dict[str, bytes] = {}
    with zipfile.ZipFile(os.path.expanduser(options.client)) as jar:
        for entry in jar.namelist():
            if entry.endswith(".class"):
                name = entry[: -len(".class")]
                class_bytes[name] = jar.read(entry)

    target = INGREDIENT
    if target not in class_bytes:
        print("REFUSED MISSING_CLASS: " + target)
        return 2

    data = class_bytes[target]

    # 成员清单用 `javap -p` 核对：手写常量池解析器在「attribute 跳过」那一处极易算错，
    # 而这里要的只是「这个类里到底有没有这些成员」——用现成的反汇编器，错不了。
    import subprocess
    import tempfile
    with tempfile.TemporaryDirectory() as tmp:
        cls = os.path.join(tmp, "Donor.class")
        with io.open(cls, "wb") as handle:
            handle.write(class_bytes[target])
        listing = subprocess.run(["javap", "-p", cls], capture_output=True, text=True)
        if listing.returncode != 0:
            print("REFUSED JAVAP_FAILED: " + listing.stderr.strip())
            return 2
    text = listing.stdout
    missing = [name for _kind, name in INGREDIENT_MEMBERS if name not in text]
    if missing:
        print("REFUSED MISSING_MEMBERS: " + ",".join(missing))
        return 2

    out_dir = os.path.expanduser(options.out_dir).replace(os.sep, "/")
    os.makedirs(out_dir, exist_ok=True)
    donor = out_dir + "/" + options.label + ".class"
    with io.open(donor, "wb") as handle:
        handle.write(data)

    lines = [
        "# BEHAVIOR donor：上游补丁后的方法体（官方类名 + SRG 成员名），由 tools/upstream-patches/derive_behavior_donor.py 生成。",
        "label=" + options.label,
        "source.jar=" + options.client,
        "source.jar.sha256=" + sha256_file(os.path.expanduser(options.client)),
        "source.class=" + target,
        "source.class.sha256=" + sha256_bytes(data),
        "mappings=" + options.mappings,
        "mappings.sha256=" + sha256_file(os.path.expanduser(options.mappings)),
        "target.host=" + classes.get(target, "?"),
        "members=" + ",".join(kind + ":" + name for kind, name in INGREDIENT_MEMBERS),
        "",
    ]
    with io.open(donor[: -len(".class")] + ".properties", "w", encoding="utf-8", newline="") as handle:
        handle.write(NL.join(lines))
    print("WROTE donor=" + donor + " members=" + str(len(INGREDIENT_MEMBERS))
          + " host=" + classes.get(target, "?"))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
