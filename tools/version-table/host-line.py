#!/usr/bin/env python3
"""每条版本线的「host jar 输入」能不能取到：客户端 jar / 官方映射 / Fabric intermediary。

为什么这一栏必须先量：判「模组引用的东西在新版本里不存在」需要**那一版的宿主视野**。仓库现在只有
1.20.1 的（`libs/minecraft-1.20.1-intermediary.jar`）。缺视野时答案不是「缺席 0」，是 `UNJUDGED`——
已实测过：`upstream_surface.py` 对非同版本的 surface 一律回 `OTHER_VERSION`，于是「1.21.1 缺席 0」
其实是「根本没判」。

一条版本线要建 host jar，需要三样输入：

1. **客户端 jar** —— `sources.json` 的官方 url + sha1（可复算）；
2. **官方映射** —— 同一份 version json 的 `client_mappings`；26.x 起没有这一项（jar 自带官方名）；
3. **Fabric intermediary** —— `maven.fabricmc.net` 的 `intermediary-<v>-v2.jar`；
   **这一样不是每一版都有**（1.13 与 26.x 都是 404），没有它就没有「mojmap→intermediary」可做。

用法：

    python tools/version-table/host-line.py --artifacts ~/.capy/work/vt/artifacts \
        --intermediary-dir ~/.capy/work/vt/intermediary --out build/host-line-inputs.tsv
    python tools/version-table/host-line.py --versions 1.20.1,1.21.1 --download
"""

from __future__ import annotations

import argparse
import hashlib
import json
import sys
import urllib.error
import urllib.request
from pathlib import Path

LINES = [
    ("1.13", ["1.13", "1.13.1", "1.13.2"]),
    ("1.14", ["1.14", "1.14.1", "1.14.2", "1.14.3", "1.14.4"]),
    ("1.15", ["1.15", "1.15.1", "1.15.2"]),
    ("1.16", ["1.16", "1.16.1", "1.16.2", "1.16.3", "1.16.4", "1.16.5"]),
    ("1.17", ["1.17", "1.17.1"]),
    ("1.18", ["1.18", "1.18.1", "1.18.2"]),
    ("1.19", ["1.19", "1.19.1", "1.19.2", "1.19.3", "1.19.4"]),
    ("1.20", ["1.20", "1.20.1", "1.20.2", "1.20.3", "1.20.4", "1.20.5", "1.20.6"]),
    ("1.21", ["1.21", "1.21.1", "1.21.2", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7",
              "1.21.8", "1.21.9", "1.21.10", "1.21.11"]),
    ("26.1", ["26.1", "26.1.1", "26.1.2"]),
    ("26.2", ["26.2"]),
    ("26.3", ["26.3", "26.3-snapshot-2"]),
    ("26.4", ["26.4"]),
]

MAVEN = "https://maven.fabricmc.net/net/fabricmc/intermediary/{v}/intermediary-{v}-v2.jar"
MAVEN_SHA1 = MAVEN + ".sha1"


def head_or_get(url: str, timeout: int = 60):
    """返回 `(status, body, 传输错误 or None)`。

    `status == -1` 表示**没拿到响应**（DNS / 连接 / TLS / 超时），与「服务器说没有」（404 之类）是两件事。
    此前两者都是 `-1`，于是「本次没连上」被写成「maven.fabricmc.net 没有这一版的 intermediary」——
    那是一句关于对端的事实，而我们根本没问出答案。
    """
    request = urllib.request.Request(url, headers={"User-Agent": "unimute-version-table/1"})
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            return response.status, response.read(), None
    except urllib.error.HTTPError as error:
        return error.code, b"", None
    except Exception as error:
        return -1, b"", "%s: %s" % (type(error).__name__, error)


def intermediary(version: str, out_dir: Path, download: bool) -> dict:
    url = MAVEN.format(v=version)
    status, body, transport_error = head_or_get(url)
    if status != 200:
        if transport_error is not None:
            # 没连上：这一版有没有中介映射**未验证**。不许写成「没有」——那句话会把我们的网络问题
            # 记成对端的事实，而下游（verdict）会据此把它当「缺席」处理。
            return {"state": "unreachable", "url": url, "http": status,
                    "reason": "没连上 maven.fabricmc.net（%s）：这一版有没有 intermediary 未验证，不代表没有"
                              % transport_error}
        return {"state": "absent", "url": url, "http": status,
                "reason": "maven.fabricmc.net 没有这一版的 intermediary（HTTP %d）" % status}
    digest = hashlib.sha256(body).hexdigest()
    sha1_declared = "-"
    sha1_transport = None
    code, declared, sha1_transport = head_or_get(MAVEN_SHA1.format(v=version))
    if code == 200:
        sha1_declared = declared.decode("ascii", "replace").strip().split()[0]
    sha1_actual = hashlib.sha1(body).hexdigest()
    record = {"state": "present", "url": url, "size": len(body), "sha256": digest,
              "sha1": sha1_actual, "sha1.declared": sha1_declared,
              "sha1.matches": (sha1_declared == "-" or sha1_declared == sha1_actual)}
    if sha1_transport is not None:
        # 校验和那一半没取到：这一件的 sha1 比对**未做**，不是「比对通过」。
        record["sha1.matches"] = False
        record["sha1.unverified"] = ("没取到 .sha1（%s）：本次没有做校验和比对" % sha1_transport)
    if download:
        out_dir.mkdir(parents=True, exist_ok=True)
        target = out_dir / ("intermediary-%s-v2.jar" % version)
        target.write_bytes(body)
        record["file"] = str(target)
    return record


def official_mappings(sources: dict, version: str) -> dict:
    info = sources["versions"].get(version)
    if not info:
        return {"state": "absent", "reason": "sources.json 里没有这一版的下载记录"}
    if info.get("mappings.url"):
        return {"state": "present", "url": info["mappings.url"], "sha1": info.get("mappings.sha1")}
    return {"state": "identity",
            "reason": "该版本 version json 无 client_mappings（jar 自带官方名），不需要映射表"}


def client_jar(sources: dict, version: str, artifacts: Path) -> dict:
    info = sources["versions"].get(version)
    if not info:
        return {"state": "absent", "reason": "sources.json 里没有这一版的下载记录"}
    have = None
    for candidate in artifacts.glob("%s/client.jar" % version):
        have = candidate
    if have is None:
        return {"state": "missing-local", "url": info.get("client.url"),
                "reason": "本机没取到该版本的客户端 jar（可按下载 url + sha1 取回）"}
    digest = hashlib.sha256(have.read_bytes()).hexdigest()
    return {"state": "present", "path": str(have), "sha256": digest,
            "sha1": info.get("client.sha1"), "size": have.stat().st_size}


def verdict(client: dict, mappings: dict, inter: dict) -> tuple:
    if client["state"] != "present":
        return "UNJUDGED", "客户端 jar 没取到：" + client.get("reason", "")
    if inter["state"] != "present":
        return "UNJUDGED", inter.get("reason", "")
    if mappings["state"] == "present":
        return "buildable", "client.jar + client-mappings + intermediary 三样齐"
    if mappings["state"] == "identity":
        return "UNJUDGED", "该版本无官方映射（jar 自带官方名）：mojmap→intermediary 的输入不是 proguard 文本，本工具不猜这一档"
    return "UNJUDGED", mappings.get("reason", "")


def record_built(version, jar_path, manifest_path, mapping_table=None, namespace=None):
    """把一只已建好的 host 索引 jar 记进清单：**版本由人显式给**，不从文件名猜。

    内容寻址的文件名里没有版本（`client-intermediary-<sha8>.jar`），从名字猜版本一定会猜错；
    这里记的 `source.jar.sha256` 取自 jar 自己的 provenance，是「这只索引是从哪份客户端字节投影出来的」。
    """
    import zipfile

    jar_path = Path(jar_path)
    with zipfile.ZipFile(jar_path) as archive:
        info = archive.read("META-INF/unimute-host-index.properties").decode("utf-8", "replace")
    values = {}
    for line in info.splitlines():
        key, _, value = line.partition("=")
        if key and not key.startswith("#"):
            values[key.strip()] = value.strip()
    record = {
        "version": version,
        "jar": jar_path.name,
        "sha256": hashlib.sha256(jar_path.read_bytes()).hexdigest(),
        "bytes": jar_path.stat().st_size,
        "source.jar.sha256": values.get("source.jar.sha256", "-"),
        "source.classes": values.get("source.classes", "-"),
        "index.kind": values.get("index.kind", "-"),
        "generator": values.get("format", "-"),
    }
    # 这三项是「这份产物能自证」的必要条件：没有它们，消费方分不清
    # 「接口本来就没有实例字段」和「我们把字段写漏了」——这一栏仓里已为它付过代价。
    for key in ("source.jar", "generator.class.sha256", "source.interfaces", "source.classes.with.fields"):
        value = values.get(key)
        if value not in (None, ""):
            record[key] = value
    if namespace is not None:
        record["namespace"] = namespace
    if mapping_table is not None:
        table = Path(mapping_table)
        record["mapping.table"] = table.name
        record["mapping.table.sha256"] = hashlib.sha256(table.read_bytes()).hexdigest()
    document = {"formatVersion": 1, "hostJars": []}
    if manifest_path.is_file():
        document = json.loads(manifest_path.read_text(encoding="utf-8"))
    document["hostJars"] = [entry for entry in document.get("hostJars", [])
                            if entry.get("version") != version or entry.get("jar") != record["jar"]]
    document["hostJars"].append(record)
    document["hostJars"].sort(key=lambda entry: (entry["version"], entry["jar"]))
    manifest_path.parent.mkdir(parents=True, exist_ok=True)
    manifest_path.write_text(json.dumps(document, ensure_ascii=False, indent=2) + "\n",
                             encoding="utf-8", newline="\n")
    print(json.dumps(record, ensure_ascii=False))
    return record


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("."))
    parser.add_argument("--artifacts", type=Path, default=Path.home() / ".capy/work/vt/artifacts")
    parser.add_argument("--intermediary-dir", type=Path, default=Path.home() / ".capy/work/vt/intermediary")
    parser.add_argument("--versions", default=None, help="只探这几版（逗号分隔）；默认每条线最新那版")
    parser.add_argument("--download", action="store_true", help="真把 intermediary jar 取到本地")
    parser.add_argument("--out", type=Path, default=None)
    parser.add_argument("--record-built", default=None,
                        help="版本=已建好的 host 索引 jar 路径（多组用逗号分隔），把版本显式记进清单")
    parser.add_argument("--mapping-table", default=None, help="建这只索引用的映射表")
    parser.add_argument("--namespace", default=None,
                        help="这只索引的命名空间（intermediary / mojmap）：jar 名里既没有版本也没有命名空间，都不许靠猜")
    parser.add_argument("--host-manifest", type=Path,
                        default=Path("libs/version-tables/host-jars.json"))
    args = parser.parse_args(argv)

    if args.record_built:
        for pair in args.record_built.split(","):
            version, _, jar = pair.partition("=")
            record_built(version.strip(), jar.strip(), args.host_manifest, args.mapping_table, args.namespace)
        return 0

    sources = json.loads((args.root / "tools/version-table/sources.json").read_text(encoding="utf-8"))
    wanted = set(args.versions.split(",")) if args.versions else None
    rows = [("line", "version", "client.jar", "官方映射", "intermediary", "host jar 输入", "原因")]
    for line, versions in LINES:
        # 每条线取「最新且我们真有下载记录」的那一版做代表：判缺席要的是这一代的视野。
        candidates = [v for v in reversed(versions) if v in sources["versions"]]
        if not candidates:
            rows.append((line, versions[-1], "UNJUDGED", "UNJUDGED", "UNJUDGED", "UNJUDGED",
                         "该线没有下载记录"))
            continue
        version = candidates[0]
        if wanted is not None and version not in wanted:
            continue
        client = client_jar(sources, version, args.artifacts)
        mappings = official_mappings(sources, version)
        inter = intermediary(version, args.intermediary_dir, args.download)
        state, reason = verdict(client, mappings, inter)
        rows.append((
            line, version,
            ("有 sha256=" + client["sha256"][:8]) if client["state"] == "present"
            else "UNJUDGED（" + client.get("reason", "") + "）",
            ("有 sha1=" + (mappings.get("sha1") or "-")[:8]) if mappings["state"] == "present"
            else ("identity（不需要）" if mappings["state"] == "identity" else "UNJUDGED"),
            ("有 sha256=" + inter["sha256"][:8] + " sha1.match=" + str(inter["sha1.matches"]))
            if inter["state"] == "present" else "UNJUDGED（" + inter.get("reason", "") + "）",
            state, reason))

    text = "\n".join("\t".join(row) for row in rows) + "\n"
    if args.out is not None:
        args.out.write_text(text, encoding="utf-8", newline="\n")
        print("wrote " + str(args.out))
    else:
        sys.stdout.write(text)
    return 0


if __name__ == "__main__":
    sys.exit(main())
