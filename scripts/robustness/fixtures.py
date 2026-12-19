#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""造畸形制品：只写临时目录，只读真实制品当素材，不碰产品代码。

用法: python fixtures.py <输出目录> <基线制品.jar>

两类夹具，用途不同：
  * **派生件**（`derived-*`）：拿真实制品的全部条目，只改一处（加一条穿越声明、复制一条类条目、
    毁掉一条类字节）。这样「制品其余部分都是真的」，崩了就是那一条的问题，不会把「我们自己造的
    假字节让 ASM 崩」误记成模组形态——假缺口比真缺口更贵。
  * **合成件**（`synth-*`）：0 字节、半截、非模组 zip 这类「本来就不是制品」的形态，手工造。

字节全部由本脚本写死，同一个人跑两次得到同一份输入；不下载、不联网。
"""
import io
import os
import sys
import zipfile

MANIFEST = "Manifest-Version: 1.0\r\n\r\n"
FORGE_TOML = (
    'modLoader="javafml"\n'
    'loaderVersion="[47,)"\n'
    'license="MIT"\n'
    "[[mods]]\n"
    'modId="robprobe"\n'
    'version="1.0"\n'
    'displayName="Robustness Probe"\n'
)


def read_entries(path):
    with zipfile.ZipFile(path) as jar:
        return [(info.filename, jar.read(info.filename)) for info in jar.infolist()]


def write_entries(path, entries, compression=zipfile.ZIP_DEFLATED):
    with zipfile.ZipFile(path, "w", compression) as jar:
        for name, data in entries:
            jar.writestr(name, data)


def first_class(entries):
    for name, data in entries:
        if name.endswith(".class"):
            return name
    raise SystemExit("基线制品里没有 .class 条目")


def derived(base_entries, out, name, mutate):
    entries = list(base_entries)
    mutate(entries)
    write_entries(os.path.join(out, name), entries)


def main():
    if len(sys.argv) != 3:
        raise SystemExit(__doc__)
    out, baseline = sys.argv[1], sys.argv[2]
    os.makedirs(out, exist_ok=True)
    base = read_entries(baseline)
    cls_name = first_class(base)

    # ---------- 合成件：本来就不是一个可装载制品
    open(os.path.join(out, "synth-zero.jar"), "wb").close()

    with open(baseline, "rb") as handle:
        blob = handle.read()
    with open(os.path.join(out, "synth-truncated.jar"), "wb") as handle:
        handle.write(blob[: int(len(blob) * 0.9)])

    write_entries(os.path.join(out, "synth-nodesc.jar"), [(cls_name, dict(base)[cls_name])])
    write_entries(
        os.path.join(out, "synth-no-meta-inf.jar"),
        [("com/example/OnlyClasses.class", dict(base)[cls_name]), ("readme.txt", b"no META-INF here\n")],
    )
    write_entries(
        os.path.join(out, "synth-bad-toml.jar"),
        [("META-INF/mods.toml", b'modLoader="javafml"\n[[mods]\nmodId="x"\n')],
    )
    write_entries(os.path.join(out, "synth-empty-toml.jar"), [("META-INF/mods.toml", b"")])
    write_entries(
        os.path.join(out, "synth-renamed-zip.jar"),
        [("notes.txt", b"this is just a zip\n"), ("data/one.bin", b"\x00" * 32)],
    )
    # 压缩炸弹：200 MiB 全零条目压成 ~200 KiB（1000:1）。读的人若整条解压就会吃满内存。
    with zipfile.ZipFile(os.path.join(out, "synth-bomb.jar"), "w", zipfile.ZIP_DEFLATED) as jar:
        jar.writestr("META-INF/mods.toml", FORGE_TOML)
        jar.writestr(zipfile.ZipInfo("assets/zeros.bin", (2020, 1, 1, 0, 0, 0)), b"\0" * (200 * 1024 * 1024))

    # ---------- 派生件：只改真实制品的一处
    def add_traverse_mixins(entries):
        for i, (name, data) in enumerate(entries):
            if name == "META-INF/mods.toml":
                entries[i] = (name, data + b'\n[[mixins]]\nconfig="../../../../evil.mixins.json"\n')
                return
        raise SystemExit("基线制品里没有 META-INF/mods.toml，traverse-toml 这条拼不出来")

    def add_traverse_manifest(entries):
        for i, (name, data) in enumerate(entries):
            if name.upper() == "META-INF/MANIFEST.MF":
                entries[i] = (name, data + b"Class-Path: ../../../../evil.jar\r\n")
                return
        raise SystemExit("基线制品里没有 MANIFEST，traverse-manifest 这条拼不出来")

    def duplicate_class(entries):
        for i, (name, data) in enumerate(entries):
            if name == cls_name:
                entries.append((name, data))
                return
        raise SystemExit("复制类条目的落点找不到")

    def corrupt_class(entries):
        # 只留魔数与版本号（前 8 字节），常量池整段丢掉：这是「文件被截断」的形态。
        # 不选「改几个字节」——那种改动 ASM 往往照旧能解析，验不出东西（实测改中间 8 字节后照常 PASS）。
        for i, (name, data) in enumerate(entries):
            if name == cls_name:
                entries[i] = (name, data[:8])
                return
        raise SystemExit("毁类字节的落点找不到")

    derived(base, out, "derived-traverse-toml.jar", add_traverse_mixins)
    derived(base, out, "derived-traverse-manifest.jar", add_traverse_manifest)
    derived(base, out, "derived-dup-class.jar", duplicate_class)
    derived(base, out, "derived-corrupt-class.jar", corrupt_class)

    print("fixtures written to", out)


if __name__ == "__main__":
    main()
