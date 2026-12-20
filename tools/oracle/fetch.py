#!/usr/bin/env python3
"""上游对照（oracle）在 CI 上的环境取件：**每一件都按 sha256 核对，核对不符就失败，不继续**。

这个脚本只做两件事，都是为了「provenance 不是抄来的，是算出来的」：

    libs       --pins pins.json --out <libs 目录> --report <json>
               把 Fabric 一侧 11 个 jar 取齐（loader / sponge-mixin / intermediary / access-widener /
               sat4j / tiny-mappings-parser / asm×5）。每个文件核对 sha256 与字节数。

    verify-env --pins pins.json --meta <meta 目录> [--out <json>]
               核对 `scripts/fetch-vanilla-profile.sh` 落下来的原版环境：version json 的 sha1、
               client jar 的 sha1/字节数/sha256、asset index 的 id 与 sha1。**这一步是拿 pins 当锚，
               不是拿文件自己当锚**——上一轮（UNIM-266）踩过一次：本机那份 1.20.1 json 是 141 库的
               改写版（sha1 4289…），拿它当锚点时 provenance 那一栏是假的。

    pins-digest --pins pins.json
               打印 pins 的内容摘要。工作流用它做 actions/cache 的 key 的一部分：pins 变了，缓存必须失效，
               否则「缓存里是另一套环境」这件事在报表上完全看不出来。

为什么不做成「下载 + 跑」一条：取件与启动是两件事，取件失败（sha 不符）与「模组失败」必须能分开记。
退出码：0 成功 / 2 用法错 / 3 取件或核对失败（带 kind=…）。
"""
import hashlib
import json
import os
import sys
import urllib.error
import urllib.request

USER_AGENT = "unimute-oracle-ci/1 (github actions)"


def fail(kind, detail, url=""):
    print("ORACLE_ENV_FAILED kind=%s%s %s" % (kind, (" url=" + url) if url else "", detail))
    sys.exit(3)


def parse(argv):
    if not argv:
        print(__doc__)
        sys.exit(2)
    command = argv[0]
    options = {}
    position = 1
    while position < len(argv):
        token = argv[position]
        if token in ("--pins", "--out", "--report", "--meta") and position + 1 < len(argv):
            options[token[2:]] = argv[position + 1]
            position += 2
        else:
            print("ORACLE_USAGE unknown-argument %s" % token)
            sys.exit(2)
    return command, options


def sha1_of(path):
    digest = hashlib.sha1()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def sha256_of(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def download(url, target):
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    try:
        with urllib.request.urlopen(request, timeout=120) as response:
            payload = response.read()
    except Exception as problem:
        fail("download", repr(problem), url)
    os.makedirs(os.path.dirname(os.path.abspath(target)), exist_ok=True)
    temporary = target + ".part"
    with open(temporary, "wb") as handle:
        handle.write(payload)
    os.replace(temporary, target)


def load_pins(path):
    try:
        with open(path, encoding="utf-8") as handle:
            return json.load(handle)
    except (OSError, ValueError) as problem:
        fail("pins", "读不动 %s: %r" % (path, problem))


def command_libs(options):
    pins = load_pins(options.get("pins") or "tools/oracle/pins.json")
    out = options.get("out") or ".oracle/libs"
    os.makedirs(out, exist_ok=True)
    entries = []
    failed = []
    for library in pins["fabric"]["libraries"]:
        target = os.path.join(out, library["name"])
        state = "present"
        if not (os.path.isfile(target) and sha256_of(target) == library["sha256"]):
            state = "downloaded"
            if os.path.isfile(target):
                state = "replaced"
            download(library["url"], target)
        actual = sha256_of(target)
        size = os.path.getsize(target)
        if actual != library["sha256"] or size != library["bytes"]:
            # 校验不符就是失败：拿一份「大概对」的 jar 去跑，得到的结论不属于任何环境。
            failed.append(library["name"])
            print("ORACLE_ENV_FAILED kind=sha256 file=%s expected=%s actual=%s url=%s"
                  % (library["name"], library["sha256"], actual, library["url"]))
            continue
        entries.append({
            "name": library["name"],
            "url": library["url"],
            "sha256": actual,
            "bytes": size,
            "state": state,
        })
    if failed:
        print("ORACLE_ENV_FAILED kind=libraries-failed count=%d names=%s" % (len(failed), ",".join(failed)))
        sys.exit(3)
    report = {
        "loaderName": pins["fabric"]["loaderName"],
        "loaderVersion": pins["fabric"]["loaderVersion"],
        "libraries": entries,
    }
    print("ORACLE_LIBS ok=%d dir=%s" % (len(entries), out))
    for entry in entries:
        print("ORACLE_LIB name=%s sha256=%s bytes=%d state=%s url=%s"
              % (entry["name"], entry["sha256"], entry["bytes"], entry["state"], entry["url"]))
    if options.get("report"):
        os.makedirs(os.path.dirname(os.path.abspath(options["report"])), exist_ok=True)
        with open(options["report"], "w", encoding="utf-8") as handle:
            json.dump(report, handle, ensure_ascii=False, indent=2)
    return 0


def command_verify_env(options):
    pins = load_pins(options.get("pins") or "tools/oracle/pins.json")
    meta = options.get("meta") or ".oracle/meta"
    minecraft = pins["minecraft"]
    version = minecraft["version"]
    json_path = os.path.join(meta, "versions", version, version + ".json")
    jar_path = os.path.join(meta, "versions", version, version + ".jar")
    index_path = os.path.join(meta, "assets", "indexes", minecraft["assetIndexId"] + ".json")
    for path in (json_path, jar_path, index_path):
        if not os.path.isfile(path):
            fail("missing", path)

    json_sha1 = sha1_of(json_path)
    jar_sha1 = sha1_of(jar_path)
    jar_sha256 = sha256_of(jar_path)
    jar_bytes = os.path.getsize(jar_path)
    index_sha1 = sha1_of(index_path)

    problems = []
    if json_sha1 != minecraft["versionJsonSha1"]:
        problems.append("version-json sha1 expected=%s actual=%s" % (minecraft["versionJsonSha1"], json_sha1))
    if jar_sha1 != minecraft["clientJarSha1"]:
        problems.append("client-jar sha1 expected=%s actual=%s" % (minecraft["clientJarSha1"], jar_sha1))
    if jar_bytes != minecraft["clientJarBytes"]:
        problems.append("client-jar bytes expected=%d actual=%d" % (minecraft["clientJarBytes"], jar_bytes))
    if jar_sha256 != minecraft["clientJarSha256"]:
        problems.append("client-jar sha256 expected=%s actual=%s" % (minecraft["clientJarSha256"], jar_sha256))
    if problems:
        for problem in problems:
            print("ORACLE_ENV_FAILED kind=pin-mismatch %s" % problem)
        sys.exit(3)

    with open(json_path, encoding="utf-8") as handle:
        profile = json.load(handle)
    index_id = ((profile.get("assetIndex") or {}).get("id")) or ""
    index_declared_sha1 = ((profile.get("assetIndex") or {}).get("sha1")) or ""
    if index_id != minecraft["assetIndexId"]:
        print("ORACLE_ENV_FAILED kind=asset-index-id expected=%s actual=%s"
              % (minecraft["assetIndexId"], index_id))
        sys.exit(3)
    if index_declared_sha1 and index_declared_sha1 != index_sha1:
        print("ORACLE_ENV_FAILED kind=asset-index-sha1 expected=%s actual=%s"
              % (index_declared_sha1, index_sha1))
        sys.exit(3)

    report = {
        "minecraftVersion": version,
        "versionJson": {"path": json_path, "sha1": json_sha1,
                        "url": "https://piston-meta.mojang.com/v1/packages/%s/%s.json"
                               % (minecraft["versionJsonSha1"], version)},
        "clientJar": {"path": jar_path, "sha1": jar_sha1, "sha256": jar_sha256, "bytes": jar_bytes},
        "assetIndex": {"id": index_id, "path": index_path, "sha1": index_sha1},
        "nativesDir": os.path.join(meta, "natives", version),
    }
    print("ORACLE_ENV_OK version=%s client_sha1=%s client_sha256=%s bytes=%d assetIndex=%s index_sha1=%s"
          % (version, jar_sha1, jar_sha256, jar_bytes, index_id, index_sha1))
    if options.get("out"):
        os.makedirs(os.path.dirname(os.path.abspath(options["out"])), exist_ok=True)
        with open(options["out"], "w", encoding="utf-8") as handle:
            json.dump(report, handle, ensure_ascii=False, indent=2)
    return 0


def command_pins_digest(options):
    pins_path = options.get("pins") or "tools/oracle/pins.json"
    with open(pins_path, "rb") as handle:
        print(hashlib.sha256(handle.read()).hexdigest())
    return 0


def main(argv):
    command, options = parse(argv)
    handlers = {
        "libs": command_libs,
        "verify-env": command_verify_env,
        "pins-digest": command_pins_digest,
    }
    handler = handlers.get(command)
    if handler is None:
        print("ORACLE_USAGE unknown-command %s" % command)
        return 2
    return handler(options)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
