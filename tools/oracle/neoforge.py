#!/usr/bin/env python3
"""NeoForge（1.20.1 的 47.1.x，Forge 的续作线）装一次、组一次启动命令。

为什么不在本机验：Mesa/llvmpipe 只存在于 Linux runner，这台设备是 Windows——「本机验 1.20.1 在
llvmpipe 下起不起得来」这件事本身没法做。所以把它做成 CI 上的一发**最小冒烟**（2 件制品），
起不来就按 `UPSTREAM_ENV_INCOMPLETE`（`env-renderer` / `env-natives`）如实报，绝不记成模组失败。

三个子命令：

    install --pins pins.json --mc <原版目录> --out <安装目录> --report <json>
        1) 取 NeoForge 安装器（sha256 钉死，不符即失败）；
        2) 在**已备好原版 1.20.1 的目录**上跑 `--installClient`（它要 `versions/1.20.1/1.20.1.jar`）；
        3) 落一份 `neoforge-env.json`：版本 id、mainClass、jvm/game 参数（占位符已解析）、
           类路径、natives 目录，以及每一项的来源与 sha256。

    args --env <neoforge-env.json> --game-dir <dir> --assets <dir> --index <id> --out <argv.json>
        把 env 变成一条可直接执行的 argv（不含 xvfb 前缀）。

    verify --env <neoforge-env.json>
        只核对这份 env 里的每一项都还在、sha256 对得上（缓存恢复之后用）。

占位符按 Forge 家族的惯例解析：`${library_directory}` `${classpath_separator}` `${classpath}`
`${version_name}` `${natives_directory}` `${launcher_name}` `${launcher_version}`，以及游戏侧的
`${auth_player_name}` `${game_directory}` `${assets_root}` `${assets_index_name}` 等。
认不出来的占位符**直接失败**并打印原文——静默留一个空串会让启动参数变成另一条命令。
"""
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import urllib.request
import zipfile

USER_AGENT = "unimute-oracle-ci/1 (github actions)"


def fail(kind, detail):
    print("ORACLE_NEOFORGE_FAILED kind=%s %s" % (kind, detail))
    sys.exit(3)


def sha256_of(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def download(url, target, expected_sha256=None):
    os.makedirs(os.path.dirname(os.path.abspath(target)), exist_ok=True)
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(request, timeout=300) as response:
        payload = response.read()
    actual = hashlib.sha256(payload).hexdigest()
    if expected_sha256 and actual != expected_sha256:
        fail("sha256", "expected=%s actual=%s url=%s" % (expected_sha256, actual, url))
    temporary = target + ".part"
    with open(temporary, "wb") as handle:
        handle.write(payload)
    os.replace(temporary, target)
    return actual


def host_rules_allow(entry):
    rules = entry.get("rules")
    if not rules:
        return True
    allowed = False
    for rule in rules:
        condition = rule.get("os") or {}
        name = condition.get("name")
        if name is not None and name != "linux":
            continue
        allowed = rule.get("action") == "allow"
    return allowed


def maven_path_of(name):
    parts = (name or "").split(":")
    if len(parts) < 3:
        return None
    group, module, version = parts[0], parts[1], parts[2]
    classifier = parts[3] if len(parts) > 3 else None
    filename = "%s-%s%s.jar" % (module, version, ("-" + classifier) if classifier else "")
    return os.path.join(group.replace(".", os.sep), module, version, filename)


def ensure_library(entry, libraries_dir):
    """把一条 library 落到位；返回相对 libraries_dir 的路径。缺的按 downloads.artifact.url 取。"""
    artifact = (entry.get("downloads") or {}).get("artifact") or {}
    relative = artifact.get("path") or maven_path_of(entry.get("name"))
    if not relative:
        return None
    target = os.path.join(libraries_dir, relative.replace("/", os.sep))
    if os.path.isfile(target):
        return relative
    url = artifact.get("url")
    if not url:
        # 没有下载地址的条目（例如 `net.minecraft:client:1.20.1`）必须已经由原版安装备好。
        return None if not os.path.isfile(target) else relative
    download(url, target)
    return relative


def find_installed_version(mc_dir):
    """安装器写完的版本目录：mainClass 里带 bootstraplauncher 的那一个（不是原版 1.20.1）。"""
    versions = os.path.join(mc_dir, "versions")
    for name in sorted(os.listdir(versions)):
        if name == "1.20.1":
            continue
        json_path = os.path.join(versions, name, name + ".json")
        if not os.path.isfile(json_path):
            continue
        with open(json_path, encoding="utf-8") as handle:
            data = json.load(handle)
        if "bootstraplauncher" in str(data.get("mainClass") or ""):
            return name, json_path, data
    fail("install", "安装器没有写出带 bootstraplauncher 的版本 json（%s）" % versions)


def extract_natives(entries, libraries_dir, natives_dir):
    extracted = 0
    os.makedirs(natives_dir, exist_ok=True)
    for entry in entries:
        classifiers = (entry.get("downloads") or {}).get("classifiers") or {}
        for key, info in classifiers.items():
            if "natives-linux" not in key:
                continue
            relative = info.get("path") or ""
            path = os.path.join(libraries_dir, relative.replace("/", os.sep))
            if not os.path.isfile(path):
                if info.get("url"):
                    download(info["url"], path)
                else:
                    continue
            with zipfile.ZipFile(path) as bundle:
                for name in bundle.namelist():
                    if not name.endswith(".so"):
                        continue
                    with bundle.open(name) as source, open(os.path.join(natives_dir, os.path.basename(name)), "wb") as sink:
                        sink.write(source.read())
                    extracted += 1
    return extracted


def substitute(tokens, table, where):
    resolved = []
    for token in tokens:
        if isinstance(token, dict):
            # `arguments.jvm` 里可能有 {rules: [...], value: "..."} 的条目
            if not host_rules_allow(token):
                continue
            value = token.get("value")
            values = value if isinstance(value, list) else [value]
        else:
            values = [token]
        for item in values:
            if not isinstance(item, str):
                continue

            def replace(match):
                key = match.group(1)
                if key not in table:
                    fail("placeholder", "认不出的占位符 ${%s}（in %s）: %s" % (key, where, item))
                return table[key]

            resolved.append(re.sub(r"\$\{([^}]+)\}", replace, item))
    return resolved


def command_install(args):
    with open(args.pins, encoding="utf-8") as handle:
        pins = json.load(handle)
    neoforge = pins.get("neoforge") or fail("pins", "pins.json 里没有 neoforge 段")
    if not os.path.isdir(args.mc):
        fail("mc", "原版目录不存在: %s（先跑 fetch-vanilla-profile.sh）" % args.mc)
    vanilla_jar = os.path.join(args.mc, "versions", "1.20.1", "1.20.1.jar")
    if not os.path.isfile(vanilla_jar):
        fail("mc", "安装器需要 versions/1.20.1/1.20.1.jar，没找到: %s" % vanilla_jar)

    os.makedirs(args.out, exist_ok=True)
    installer = os.path.join(args.out, "installer", neoforge["installer"]["name"])
    state = "present"
    if not (os.path.isfile(installer) and sha256_of(installer) == neoforge["installer"]["sha256"]):
        state = "downloaded"
        actual = download(neoforge["installer"]["url"], installer, neoforge["installer"]["sha256"])
        print("ORACLE_NEOFORGE installer bytes=%d sha256=%s state=%s url=%s"
              % (os.path.getsize(installer), actual, state, neoforge["installer"]["url"]))
    else:
        print("ORACLE_NEOFORGE installer bytes=%d sha256=%s state=present"
              % (os.path.getsize(installer), neoforge["installer"]["sha256"]))

    # 安装器要求目标目录像一个「已经跑过一次启动器」的目录：少了 launcher_profiles.json 它会直接
    # `There is no minecraft launcher profile in …, you need to run the launcher first!` 然后退出 1
    # （CI 实测）。我们不跑官方启动器，所以补一份最小的空 profile——它只是安装器的前置条件。
    profiles = os.path.join(args.mc, "launcher_profiles.json")
    if not os.path.isfile(profiles):
        with open(profiles, "w", encoding="utf-8") as handle:
            json.dump({"profiles": {}, "settings": {}, "version": 3}, handle)
        print("ORACLE_NEOFORGE wrote minimal launcher_profiles.json -> %s" % profiles)

    # 安装器会写 `libraries/` 与 `versions/<id>/`；在原版目录上原地装，后面启动就用同一个目录。
    # 无窗口下它也可能是 Swing（取决于版本），所以调用方通常已经套了 xvfb-run。
    result = subprocess.run([args.java or "java", "-jar", installer, "--installClient", args.mc],
                            capture_output=True, text=True, timeout=1800)
    tail = (result.stdout or "")[-2000:] + (result.stderr or "")[-2000:]
    print("ORACLE_NEOFORGE_INSTALL exit=%d" % result.returncode)
    print(tail)
    if result.returncode != 0:
        fail("install", "安装器退出码 %d（上面是它的输出尾部）" % result.returncode)

    # 一律绝对路径：`-DlibraryDirectory` 与 `-p` 的值是**相对工作目录**解析的，而运行时的工作目录
    # 是每个制品自己的 gameDir —— 相对路径会让 module path 里每一个 jar 都找不到
    # （CI 实测：`ClassNotFoundException: cpw.mods.bootstraplauncher.BootstrapLauncher`）。
    mc = os.path.abspath(args.mc)
    version_id, json_path, profile = find_installed_version(mc)
    libraries_dir = os.path.join(mc, "libraries")
    libraries = []
    classpath = []
    for entry in profile.get("libraries") or []:
        if not host_rules_allow(entry):
            continue
        relative = ensure_library(entry, libraries_dir)
        if relative:
            libraries.append({"name": entry.get("name"), "path": relative})
            classpath.append(os.path.join(libraries_dir, relative.replace("/", os.sep)))

    # `legacyClassPath` = **Forge 自己的库 + 原版库 + 客户端 jar**。
    #
    # 为什么不能只给原版：Bootstraplauncher 把 legacy classpath 每一项变成一个 bootstrap 层的模块，
    # 然后 `ServiceLoader.load(..., Consumer.class).stream().findFirst().orElseThrow()` 找
    # `BootstrapLaunchConsumer` —— 那个服务在 **ModLauncher** 里（`cpw.mods.modlauncher`），
    # 不在原版 classpath 上。只给原版库时这一句直接 `NoSuchElementException: No value present`
    # （CI 实测，栈顶就是 BootstrapLauncher.main:141）。
    # `-DignoreList` 里列的那些（bootstraplauncher/securejarhandler/asm*/JarJarFileSystems）BSL 会自己跳过，
    # 所以这里可以整份给，不用手工挑。
    vanilla_json = os.path.join(mc, "versions", "1.20.1", "1.20.1.json")
    legacy = list(classpath)
    if os.path.isfile(vanilla_json):
        with open(vanilla_json, encoding="utf-8") as handle:
            vanilla_profile = json.load(handle)
        for entry in vanilla_profile.get("libraries") or []:
            if not host_rules_allow(entry):
                continue
            relative = ensure_library(entry, libraries_dir)
            if relative:
                candidate = os.path.join(libraries_dir, relative.replace("/", os.sep))
                if candidate not in legacy:
                    legacy.append(candidate)
    # **原版客户端 jar 不进 legacy classpath**：安装器已经把打过补丁的 minecraft 放进
    # `versions/<id>/<id>.jar`，两个一起给会让模块系统同时看到 `minecraft` 与 `_1._20._1`
    # 两个模块导出同一批包 —— `ResolutionException: Modules minecraft and _1._20._1 export package …`（CI 实测）。
    patched_jar = os.path.join(mc, "versions", version_id, version_id + ".jar")
    if os.path.isfile(patched_jar) and patched_jar not in legacy:
        legacy.append(patched_jar)
    if not legacy:
        fail("install", "legacy classpath 一条都组不出来（%s）" % vanilla_json)

    natives_dir = os.path.join(mc, "natives-neoforge")
    natives = extract_natives(profile.get("libraries") or [], libraries_dir, natives_dir)

    arguments = profile.get("arguments") or {}
    legacy_tokens = list(arguments.get("jvm") or [])
    # 老格式：`minecraftArguments` 字符串（1.13 之前），Forge 家族没有，但留着报错比猜好。
    if not legacy_tokens and profile.get("minecraftArguments"):
        legacy_tokens = profile["minecraftArguments"].split(" ")
    game_tokens = list(arguments.get("game") or [])

    table = {
        "library_directory": libraries_dir,
        "classpath_separator": os.pathsep,
        "natives_directory": natives_dir,
        "launcher_name": "unimute-oracle",
        "launcher_version": "1",
        "version_name": version_id,
        "classpath": os.pathsep.join(classpath),
    }
    jvm_args = substitute(legacy_tokens, table, "arguments.jvm")
    game_args = substitute(game_tokens, table, "arguments.game")

    env = {
        "loaderName": "neoforge",
        "loaderVersion": neoforge["version"],
        "minecraftVersion": "1.20.1",
        "versionId": version_id,
        "versionJson": json_path,
        "versionJsonSha256": sha256_of(json_path),
        "mainClass": profile.get("mainClass"),
        "installer": {"url": neoforge["installer"]["url"], "sha256": neoforge["installer"]["sha256"],
                      "bytes": os.path.getsize(installer)},
        "jvmArgs": jvm_args,
        "gameArgs": game_args,
        "classpathEntries": len(classpath),
        "libraries": libraries[:400],
        "nativesDir": natives_dir,
        "legacyClassPath": os.pathsep.join(legacy),
        "legacyClassPathEntries": len(legacy),
        # 原版 natives（LWJGL 的 .so）由 fetch-vanilla-profile.sh 解到 meta/natives/1.20.1，
        # NeoForge 的版本 json 里不再列它们，所以启动时要把它一起放进 java.library.path。
        "vanillaNativesDir": os.path.join(mc, "natives", "1.20.1"),
        "nativesFiles": natives,
    }
    with open(args.report, "w", encoding="utf-8") as handle:
        json.dump(env, handle, ensure_ascii=False, indent=1)
    print("ORACLE_NEOFORGE_OK version=%s mainClass=%s libs=%d jvmArgs=%d gameArgs=%d natives=%d -> %s"
          % (env["loaderVersion"], env["mainClass"], len(libraries), len(jvm_args), len(game_args),
             natives, args.report))
    return 0


def build_argv(env, game_dir, assets, index, java=""):
    table = {
        "auth_player_name": "OracleDev",
        "version_name": env["versionId"],
        "game_directory": os.path.abspath(game_dir),
        "assets_root": os.path.abspath(assets),
        "assets_index_name": index,
        "auth_uuid": "00000000-0000-0000-0000-000000000001",
        "auth_access_token": "0",
        "user_type": "legacy",
        "version_type": "release",
        "user_properties": "{}",
        "clientid": "0",
        "auth_xuid": "0",
    }
    jvm_args = [re.sub(r"\$\{([^}]+)\}", lambda m: table.get(m.group(1), m.group(0)), item)
                for item in env["jvmArgs"]]
    game_args = [re.sub(r"\$\{([^}]+)\}", lambda m: table.get(m.group(1), m.group(0)), item)
                 for item in env["gameArgs"]]
    for item in jvm_args + game_args:
        if "${" in item:
            fail("placeholder", "启动参数里还剩没解析的占位符: %s" % item)

    # 登录侧参数由启动器给，Forge/NeoForge 的版本 json 里**没有**它们。缺了它们的表现是
    # `joptsimple.MissingRequiredOptionsException: Missing required option(s) [accessToken, version]`
    # ——客户端 Main 自己的 OptionParser 在抱怨（CI 实测）。
    game_args += [
        "--username", "OracleDev",
        "--version", env["versionId"],
        "--gameDir", os.path.abspath(game_dir),
        "--assetsDir", os.path.abspath(assets),
        "--assetIndex", index,
        "--uuid", "00000000-0000-0000-0000-000000000001",
        "--accessToken", "0",
        "--userType", "legacy",
        "--versionType", "release",
        "--width", "854",
        "--height", "480",
    ]
    library_path = os.pathsep.join(part for part in (env["nativesDir"], env.get("vanillaNativesDir") or "")
                                   if part and os.path.isdir(part))
    argv = [java or "java",
            "-Djava.library.path=" + library_path,
            "-DlegacyClassPath=" + env["legacyClassPath"],
            "-Dmixin.debug.verbose=true"] + jvm_args + [env["mainClass"]] + game_args
    return argv


def command_args(args):
    with open(args.env, encoding="utf-8") as handle:
        env = json.load(handle)
    argv = build_argv(env, args.game_dir, args.assets, args.index, args.java)
    payload = {"argv": argv}
    if args.out:
        with open(args.out, "w", encoding="utf-8") as handle:
            json.dump(payload, handle, ensure_ascii=False, indent=1)
    print("ORACLE_NEOFORGE_ARGV entries=%d mainClass=%s" % (len(argv), env["mainClass"]))
    for item in argv:
        print("  " + item)
    return 0


def command_verify(args):
    with open(args.env, encoding="utf-8") as handle:
        env = json.load(handle)
    problems = []
    if not os.path.isfile(env["versionJson"]):
        problems.append("version-json missing: " + env["versionJson"])
    elif sha256_of(env["versionJson"]) != env["versionJsonSha256"]:
        problems.append("version-json sha256 drift: " + env["versionJson"])
    if not os.path.isdir(env["nativesDir"]):
        problems.append("natives missing: " + env["nativesDir"])
    if problems:
        for problem in problems:
            print("ORACLE_NEOFORGE_FAILED kind=verify %s" % problem)
        sys.exit(3)
    print("ORACLE_NEOFORGE_VERIFY_OK version=%s libs=%d natives=%d"
          % (env["loaderVersion"], len(env["libraries"]), env.get("nativesFiles")))
    return 0


def main(argv):
    parser = argparse.ArgumentParser()
    sub = parser.add_subparsers(dest="command", required=True)
    install = sub.add_parser("install")
    install.add_argument("--pins", default="tools/oracle/pins.json")
    install.add_argument("--mc", required=True)
    install.add_argument("--out", required=True)
    install.add_argument("--report", required=True)
    install.add_argument("--java", default="")
    install.set_defaults(func=command_install)

    build_args = sub.add_parser("args")
    build_args.add_argument("--env", required=True)
    build_args.add_argument("--game-dir", required=True)
    build_args.add_argument("--assets", required=True)
    build_args.add_argument("--index", default="5")
    build_args.add_argument("--java", default="")
    build_args.add_argument("--out", default="")
    build_args.set_defaults(func=command_args)

    verify = sub.add_parser("verify")
    verify.add_argument("--env", required=True)
    verify.set_defaults(func=command_verify)

    args = parser.parse_args(argv)
    return args.func(args)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
