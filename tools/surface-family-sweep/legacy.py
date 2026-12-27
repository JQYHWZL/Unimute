#!/usr/bin/env python3
"""老版本线（1.13.1–1.19）的事件面 / 注册面 / 垫片上游基线。

`sweep.py` 把 1.20.1 与 1.21.1 的输入路径写死在代码里；这份脚本吃同一套口径，但把版本、
上游 jar 与输出目录做成参数，给老版本线补面用。

产出（全在 `--out-dir`）：

* `upstream-events-<ver>-<loader>.tsv`     上游事件类清单（来自 loader universal jar）
* `event-families.tsv` / `event-missing-classes.tsv`
* `upstream-registries-<ver>-<loader>.tsv` 上游注册 API 类清单（`net/minecraftforge/registries/**`）
* `registry-families.tsv` / `registry-missing-classes.tsv`
* `upstream-api-classes.tsv`               垫片上游基线：universal jar 里全部类的清单（带 sha 与来源）

事件类的判据（与 1.20.1 表同形）：`net/minecraftforge/**` 且（路径含 `/event/` 或 `/events/`
或最内层类名以 `Event` 结尾）。注册面的判据：`net/minecraftforge/registries/**`。
「我们的类」= `src/main/java` 下相同包路径的 .java 文件。

用法：
    python tools/surface-family-sweep/legacy.py --version 1.19.2 --loader forge \\
        --universal-jar <forge-1.19.2-...-universal.jar> --out-dir libs/version-tables/1.19.2/shim
"""

from __future__ import annotations

import argparse
import hashlib
import os
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def jar_classes(jar: Path) -> list[str]:
    with zipfile.ZipFile(jar) as archive:
        return sorted(n[:-6] for n in archive.namelist() if n.endswith(".class") and not n.startswith("META-INF/"))


def nested_simple_name(cls: str) -> str:
    return cls.rsplit("$", 1)[-1] if "$" in cls else cls.rsplit("/", 1)[-1]


def is_event_class(cls: str) -> bool:
    if not cls.startswith("net/minecraftforge/"):
        return False
    if "/event/" in cls or "/events/" in cls:
        return True
    simple = cls.rsplit("/", 1)[-1]
    if "$" in simple:
        simple = simple.split("$", 1)[0]
    return simple.endswith("Event")


def family_of(cls: str) -> str:
    parts = cls.split("/")
    return "/".join(parts[:4]) if len(parts) > 4 else "/".join(parts[:-1])


def registry_family(cls: str) -> str:
    parts = cls.split("/")
    return "/".join(parts[:4]) if len(parts) > 4 else "net/minecraftforge/registries"


def our_classes(repo: Path) -> set[str]:
    base = repo / "src" / "main" / "java"
    out = set()
    for path in base.rglob("*.java"):
        rel = path.relative_to(base).as_posix()
        out.add(rel[:-5])
    return out


def write_rows(path: Path, header: list[str], rows: list[dict]) -> None:
    with path.open("w", encoding="utf-8", newline="\n") as handle:
        handle.write("\t".join(header) + "\n")
        for row in rows:
            handle.write("\t".join(str(row.get(key, "")) for key in header) + "\n")


def write_list(path: Path, comment: str, items: list[str]) -> None:
    with path.open("w", encoding="utf-8", newline="\n") as handle:
        handle.write("# " + comment + "\n")
        for item in items:
            handle.write(item + "\n")


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--version", required=True)
    parser.add_argument("--loader", default="forge")
    parser.add_argument("--universal-jar", required=True, type=Path)
    parser.add_argument("--out-dir", required=True, type=Path)
    parser.add_argument("--repo", default=str(ROOT), type=Path)
    args = parser.parse_args(argv)

    classes = jar_classes(args.universal_jar)
    ours = our_classes(args.repo)
    args.out_dir.mkdir(parents=True, exist_ok=True)

    events = [c for c in classes if is_event_class(c)]
    registries = [c for c in classes if c.startswith("net/minecraftforge/registries/")]

    write_list(args.out_dir / f"upstream-events-{args.version}-{args.loader}.tsv",
               f"event class list extracted from {args.universal_jar.name} "
               f"(sha256 {sha256_file(args.universal_jar)}, {len(events)} classes)", events)
    write_list(args.out_dir / f"upstream-registries-{args.version}-{args.loader}.tsv",
               f"registry API classes extracted from {args.universal_jar.name} "
               f"(sha256 {sha256_file(args.universal_jar)}, {len(registries)} classes)", registries)
    write_list(args.out_dir / "upstream-api-classes.tsv",
               f"shim upstream baseline: all classes of {args.universal_jar.name} "
               f"(sha256 {sha256_file(args.universal_jar)}, {len(classes)} classes)", classes)

    def families(upstream: list[str], family_fn) -> tuple[list[dict], list[dict]]:
        stats: dict[str, dict[str, int]] = {}
        missing = []
        for cls in upstream:
            fam = family_fn(cls)
            row = stats.setdefault(fam, {"upstream": 0, "shim": 0, "missing": 0})
            row["upstream"] += 1
            if cls in ours:
                row["shim"] += 1
            else:
                row["missing"] += 1
                missing.append({"family": fam, "class": cls})
        rows = [{
            "mc_version": args.version, "loader": args.loader, "family": fam,
            "upstream_classes": stats[fam]["upstream"],
            "shim_classes": stats[fam]["shim"],
            "missing_classes": stats[fam]["missing"],
        } for fam in sorted(stats)]
        return rows, missing

    ev_families, ev_missing = families(events, family_of)
    write_rows(args.out_dir / "event-families.tsv",
               ["mc_version", "loader", "family", "upstream_classes", "shim_classes", "missing_classes"],
               ev_families)
    write_rows(args.out_dir / "event-missing-classes.tsv",
               ["mc_version", "loader", "family", "class"],
               [{"mc_version": args.version, "loader": args.loader, **row} for row in ev_missing])

    reg_families, reg_missing = families(registries, registry_family)
    write_rows(args.out_dir / "registry-families.tsv",
               ["mc_version", "loader", "family", "upstream_classes", "shim_classes", "missing_classes"],
               reg_families)
    write_rows(args.out_dir / "registry-missing-classes.tsv",
               ["mc_version", "loader", "family", "class"],
               [{"mc_version": args.version, "loader": args.loader, **row} for row in reg_missing])

    print("events", len(events), "registries", len(registries), "api", len(classes),
          "ours", len(ours))
    print("event missing", len(ev_missing), "registry missing", len(reg_missing))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
