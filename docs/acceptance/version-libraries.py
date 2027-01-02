#!/usr/bin/env python3
"""按 version.json 的 libraries 清单解析出**单一版本**的运行库 classpath 条目。

用法: python version-libraries.py <version.json> <libraries-dir>

规则（与官方启动器一致）：
  - `rules` 按当前 OS/架构判定，命中的最后一条决定 allow/deny；无 rules 视为 allow；
  - 同一个 group:artifact 只取一条（先出现者胜；重复时向 stderr 报 DUPLICATE_LIB）；
  - 带 classifier 的条目（natives-*）按其自身 group:artifact:classifier 键去重后保留
    （与官方启动器一致：natives jar 也在 classpath 上）；
  - 磁盘上找不到的条目向 stderr 报 LIB_MISSING 并跳过，不让整份 classpath 崩。
stdout 每行一条解析后的绝对路径（原样交给调用方做形态转换）。
"""
import json
import os
import platform
import sys


def host_os():
    s = platform.system().lower()
    if s.startswith("win"):
        return "windows"
    if s == "darwin":
        return "osx"
    return "linux"


def host_arch():
    m = platform.machine().lower()
    if m in ("amd64", "x86_64"):
        return "x64"
    if m in ("aarch64", "arm64"):
        return "arm64"
    if m in ("x86", "i386", "i686"):
        return "x86"
    return m


def rule_matches(rule, os_name, arch):
    if "features" in rule:
        return False
    cond = rule.get("os")
    if not cond:
        return True
    if "name" in cond and cond["name"] != os_name:
        return False
    if "arch" in cond:
        want = cond["arch"]
        if want == "x86":
            if arch not in ("x86", "i386", "i686"):
                return False
        elif want != arch:
            return False
    return True


def allowed(lib, os_name, arch):
    rules = lib.get("rules")
    if not rules:
        return True
    decision = False
    for rule in rules:
        if rule_matches(rule, os_name, arch):
            decision = rule.get("action") == "allow"
    return decision


def artifact_path(lib):
    art = lib.get("downloads", {}).get("artifact")
    if art and art.get("path"):
        return art["path"]
    parts = lib["name"].split(":")
    if len(parts) < 3:
        return None
    group, name, version = parts[0], parts[1], parts[2]
    classifier = ":".join(parts[3:]) if len(parts) > 3 else ""
    suffix = f"-{classifier}" if classifier else ""
    return f"{group.replace('.', '/')}/{name}/{version}/{name}-{version}{suffix}.jar"


def main():
    if len(sys.argv) != 3:
        print("usage: version-libraries.py <version.json> <libraries-dir>", file=sys.stderr)
        return 2
    version_json, lib_root = sys.argv[1], sys.argv[2]
    with open(version_json, encoding="utf-8") as fh:
        data = json.load(fh)
    os_name, arch = host_os(), host_arch()

    chosen = {}
    for lib in data.get("libraries", []):
        if not allowed(lib, os_name, arch):
            continue
        rel = artifact_path(lib)
        if not rel:
            print(f"LIB_UNRESOLVED name={lib.get('name')}", file=sys.stderr)
            continue
        parts = lib["name"].split(":")
        key = ":".join(parts[:2] + parts[3:]) if len(parts) >= 2 else lib["name"]
        if key in chosen:
            if chosen[key] != rel:
                print(
                    f"DUPLICATE_LIB {key} kept={chosen[key]} dropped={rel}",
                    file=sys.stderr,
                )
            continue
        chosen[key] = rel

    out = sys.stdout
    try:
        out.reconfigure(newline="\n")
    except AttributeError:
        pass
    for rel in chosen.values():
        full = os.path.join(lib_root, rel)
        if not os.path.exists(full):
            print(f"LIB_MISSING path={full}", file=sys.stderr)
            continue
        out.write(full + "\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
