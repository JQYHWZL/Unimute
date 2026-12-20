#!/usr/bin/env python3
"""上游对照的一件制品：取件 → 核 sha → 读描述符定装载格式 → 起 KnotClient → 盯日志 → 写一条记录。

为什么一件一个进程：这个工具回答的是「上游能不能跑**这一件**」。把多件塞进一次启动回答的是
「这个组合能不能跑」，而组合里任何一处的依赖失误都会被记到主角制品头上（UNIM-266 已写死这条）。

判据（五项证据逐条可查，同 REPRODUCE.md §5；缺一项就不许记 RUNS）：
  1. loader 认下制品      `Loading N mods:` 块里出现 `\\t- <modid> <version>`
  2. 模组入口点真跑       日志里有模组自己打的行（或它自己的 mixin 真被应用）
  3. 字节码真被改写       `Mixing <mixin> from <配置> into <目标>` 行数
  4. 进到主菜单           atlas 行 ≥ 12（单轮最大，按 `Reloading ResourceManager` 切轮）
  5. 没有崩              无 `Exception in thread "main"`、`crash-reports/` 无新增

三档归因（**决定一件失败是否可以说「上游也失败」**）：
  RUNS                    1..5 全中。
  UPSTREAM_ALSO_FAILS     崩在**制品自己的**代码/mixin 配置里（有帧或消息落在它的包/modid 上）。
  UPSTREAM_ENV_INCOMPLETE 崩在环境或依赖上：没起来、没装到、渲染/原生库/素材、或指不到制品天上。
                          **这一档永远不许出现在 `records/oracle-records.json` 里**——产品的
                          `UpstreamGate` 会把 `FAILS` 当成「模组缺陷」的证据，环境不完整的失败若混进去，
                          等于用我们自己的 harness 缺陷去给模组定罪。所以它单独落在 `excluded/`。

用法：
  python tools/oracle/run.py --plan oracle/plan.json --name <制品文件名> --out <分片输出目录> \\
      --meta .oracle/meta --libs .oracle/libs --pins tools/oracle/pins.json \\
      --timeout 240 --shard 0/4 --run-id 12345 [--no-launch]
  python tools/oracle/run.py --analyze-log <log> --name <label>      # 只跑分类器（离线自检用）

退出码：0 写出了记录（无论结论是 RUNS 还是失败——结局是数据）/ 2 用法错 / 3 环境或取件问题（仍会写记录）。
"""
import argparse
import hashlib
import json
import os
import platform
import re
import shutil
import subprocess
import sys
import time
import traceback
import urllib.request
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import deps as dep_pool  # noqa: E402 同目录模块：依赖池
import neoforge as neoforge_env  # noqa: E402 同目录模块：NeoForge 安装与启动参数
from datetime import datetime, timezone

USER_AGENT = "unimute-oracle-ci/1 (github actions)"

# 判定用的固定正则。改这里就是改判定口径，须在报告里写明。
RE_LOADER_BANNER = re.compile(r"Loading Minecraft (\S+) with (?:Fabric Loader|NeoForge|Forge) (\S+)")
# NeoForge（FML 1.20.1）不打上面那句；它的身份证据是 ModLauncher 自己那两行。
RE_NEOFORGE_BANNER = re.compile(r"ModLauncher running: args|ModLauncher \S+ starting:")
# NeoForge（FML 1.20.1）不打 `Loading N mods:` 这一块，它的制品证据是扫描行：
#   Found mod file <文件名> of type MOD with provider {mods folder locator at …}
RE_NEOFORGE_MOD_FILE = re.compile(r'Found mod file "?([^"\s]+\.jar)"? of type (\w+)')
RE_MODS_HEADER = re.compile(r"Loading (\d+) mods:")
RE_DECLARED_MOD = re.compile(r"^\t- (\S+) (\S+)$")
RE_ATLAS = re.compile(r"Created: \d+x\d+x\d+ minecraft:textures/atlas/")
# Fabric: `[12:00:00] [main/INFO]: Mixing …`；NeoForge/Forge 的日志中间还多一段 logger 名
# `[06:47:50] [Render thread/INFO] [mixin/]: Mixing …`，所以成分段是可选的。
RE_MIXIN_APPLIED = re.compile(r"^\[[^\]]*\] \[[^\]]*\](?: \[[^\]]*\])?: Mixing ")
RE_MIXIN_FAILED = re.compile(r"Mixin apply failed|MixinApplyError|MixinTransformerError")
RE_UNCAUGHT = re.compile(r'Exception in thread "main"')
RE_SOUND = re.compile(r"Sound engine started")
RE_CRASH_REPORT = re.compile(r"---- Minecraft Crash Report ----")

# 环境侧失败：这些形态说明**我们的 harness** 没搭好，或者这条路子在无窗口 runner 上根本起不来。
ENV_PATTERNS = (
    ("unmet-dependency", re.compile(
        r"requires .* which is missing|Missing or unsupported mandatory dependencies|"
        r"Mod resolution failed|Incompatible mod set|"
        r"Incompatible mods found|Some of your mods are incompatible|HARD_DEP|"
        r"Mod resolution encountered|requires any version|requires version")),
    ("renderer", re.compile(
        r"GLFW error|Failed to create window|org\.lwjgl\.glfw|Failed to create display|"
        r"Pixel format not accelerated|OpenGL")),
    ("natives", re.compile(
        r"UnsatisfiedLinkError|no lwjgl in java\.library\.path|Failed to load a library|"
        r"Could not initialize class org\.lwjgl")),
    ("assets", re.compile(r"Unable to load asset|Couldn't load .*textures|assets/objects")),
    ("jvm", re.compile(
        r"Could not find or load main class|UnsupportedClassVersionError|"
        r"NoClassDefFoundError: net/fabricmc/loader|Error occurred during initialization of VM")),
)

# 制品自带的「装载器守卫」：它自己发现自己装错了 loader 就主动抛。这一类既不是「上游跑通」，
# 也不是「上游也失败」——是这件制品根本不适用 Fabric 这条路（本机 sweep 里 journeymap 就是这样）。
# FML 的「缺强制依赖」形态：客户端可能照样进主菜单（它把模组标成 broken 但不中止），
# 所以这条判定必须排在「进主菜单 ⇒ RUNS」**之前**，否则会把一个被装载器拒装的件记成上游跑通。
RE_FML_MISSING_DEP = re.compile(r"Missing or unsupported mandatory dependencies")
# mixin 配置的选择行：`Selecting config mixins.oculus.json`。判定「这次崩在谁的 mixin 上」用它。
RE_MIXIN_CONFIG_SELECTED = re.compile(r"Selecting config (\S+)")
RE_FML_DEP_ENTRY = re.compile(r"Mod ID: '([^']+)', Requested by: '([^']+)'")

WRONG_LOADER = re.compile(
    r"USER ERROR|User Attempting to load|wrong loader|wrongloader|not a fabric mod|"
    r"Please Download the (?:Fabric|Forge) version", re.I)

# 上游包前缀：这些包里的类不是模组的（JDK、MC、加载器、常见第三方）。归因时不算在制品头上。
NOT_MOD_PREFIXES = (
    "java/", "javax/", "jdk/", "sun/", "com/sun/", "net/minecraft/", "com/mojang/",
    "net/fabricmc/", "net/minecraftforge/", "cpw/mods/", "org/spongepowered/",
    "org/apache/", "org/slf4j/", "com/google/", "org/objectweb/", "it/unimi/", "io/netty/",
    "com/electronwill/", "org/lwjgl/", "org/jetbrains/", "kotlin/", "org/intellij/",
)

TIER_ORDER = ("E0-no-jvm", "E1-loader-banner", "E2-artifact-declared", "E3-bytecode-rewritten", "E4-main-menu")


def now_utc():
    return datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


def sha256_of(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def label_for(name):
    return re.sub(r"[^A-Za-z0-9._-]+", "_", os.path.splitext(name)[0]) or "artifact"


def write_json(path, payload):
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    with open(path, "w", encoding="utf-8") as handle:
        json.dump(payload, handle, ensure_ascii=False, indent=1)


# --------------------------------------------------------------------------- 取件


def plan_item(plan_path, name, index):
    """按 (名字, 序号) 定位清单行：同一件制品可能在 plan 里出现两次（重复跑一致性用），
    只按名字取会让两行塌成一行，而「两次结论一致」这件事正是靠两行都在才说得清。"""
    with open(plan_path, encoding="utf-8") as handle:
        plan = json.load(handle)
    for item in plan["items"]:
        if item["name"] == name and (index is None or item["index"] == index):
            return plan, item
    raise SystemExit("ORACLE_RUN_USAGE kind=not-in-plan name=%s index=%s plan=%s" % (name, index, plan_path))


def fetch_artifact(item, cache_dir):
    """下载并核对 sha256 与字节数。**不符即失败**：拿一份「大概对」的 jar 跑出来的结论不属于任何环境。"""
    target = os.path.join(cache_dir, item["name"])
    os.makedirs(cache_dir, exist_ok=True)
    state = "present"
    if not (os.path.isfile(target) and sha256_of(target) == item["sha256"]):
        state = "downloaded"
        if os.path.isfile(target):
            state = "replaced"
        request = urllib.request.Request(item["url"], headers={"User-Agent": USER_AGENT})
        with urllib.request.urlopen(request, timeout=120) as response:
            payload = response.read()
        temporary = target + ".part"
        with open(temporary, "wb") as handle:
            handle.write(payload)
        os.replace(temporary, target)
    actual = sha256_of(target)
    size = os.path.getsize(target)
    if actual != item["sha256"]:
        raise RuntimeError("sha256 mismatch file=%s expected=%s actual=%s url=%s"
                           % (item["name"], item["sha256"], actual, item["url"]))
    if item.get("bytes") is not None and size != item["bytes"]:
        raise RuntimeError("size mismatch file=%s expected=%d actual=%d url=%s"
                           % (item["name"], item["bytes"], size, item["url"]))
    return target, {"url": item["url"], "sha256": actual, "bytes": size, "state": state,
                    "declaredSha512": item.get("sha512") or "", "manifest": item.get("group") or ""}


# --------------------------------------------------------------------------- 描述符


def describe_jar(path):
    """读描述符定装载格式，并取 modid / 包前缀 / 依赖原文。装载格式优先级：fabric > neoforge > forge。"""
    info = {
        "loaderFormat": "unknown",
        "modId": "",
        "modVersion": "",
        "declaredDependencies": {},
        "packages": [],
        "entries": 0,
    }
    try:
        with zipfile.ZipFile(path) as jar:
            names = jar.namelist()
            info["entries"] = len(names)
            if "fabric.mod.json" in names:
                info["loaderFormat"] = "fabric"
                try:
                    descriptor = json.loads(jar.read("fabric.mod.json").decode("utf-8", "replace"))
                    info["modId"] = str(descriptor.get("id") or "")
                    info["modVersion"] = str(descriptor.get("version") or "")
                    depends = descriptor.get("depends") or {}
                    if isinstance(depends, dict):
                        info["declaredDependencies"] = {str(key): str(value) for key, value in depends.items()}
                except ValueError:
                    info["modId"] = ""
            elif "META-INF/neoforge.mods.toml" in names or "META-INF/mods.toml" in names:
                info["loaderFormat"] = ("neoforge" if "META-INF/neoforge.mods.toml" in names else "forge")
                # Forge 家族把依赖写在 mods.toml 的 `[[dependencies.<owner>]]` 里，和 Fabric 的
                # `fabric.mod.json:depends` 是两套写法；不读这一套的话，依赖就在清单里也会被判缺。
                mod_id, version, wanted = dep_pool.toml_identity(path)
                info["modId"] = mod_id or ""
                info["modVersion"] = version or ""
                info["declaredDependencies"] = wanted
            counts = {}
            for name in names:
                if not name.endswith(".class") or "$" in name:
                    continue
                if any(name.startswith(prefix) for prefix in NOT_MOD_PREFIXES):
                    continue
                package = "/".join(name.split("/")[:-1])
                if not package:
                    continue
                head = "/".join(package.split("/")[:2])
                counts[head] = counts.get(head, 0) + 1
            info["packages"] = [head for head, _ in sorted(counts.items(), key=lambda pair: -pair[1])[:6]]
    except (zipfile.BadZipFile, OSError) as problem:
        info["broken"] = repr(problem)
    return info


# --------------------------------------------------------------------------- 环境


def host_rules_allow(library):
    """Mojang rules：无 rules 即通用；有 rules 时按 linux 判定（runner 只有这一种）。"""
    rules = library.get("rules")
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


def library_path(meta, library):
    artifact = (library.get("downloads") or {}).get("artifact")
    if artifact and artifact.get("path"):
        return os.path.join(meta, "libraries", artifact["path"].replace("/", os.sep))
    name = library.get("name") or ""
    parts = name.split(":")
    if len(parts) < 3:
        return None
    group, module, version = parts[0], parts[1], parts[2]
    return os.path.join(meta, "libraries", group.replace(".", os.sep), module, version,
                        "%s-%s.jar" % (module, version))


def build_classpath(meta, libs_dir, version):
    """原版 classpath = profile 里 linux 允许的库 + 客户端 jar + Fabric 一侧 11 件。缺任何一件即失败。"""
    json_path = os.path.join(meta, "versions", version, version + ".json")
    with open(json_path, encoding="utf-8") as handle:
        profile = json.load(handle)
    entries = []
    missing = []
    for library in profile.get("libraries") or []:
        if not host_rules_allow(library):
            continue
        path = library_path(meta, library)
        if path is None:
            continue
        if os.path.isfile(path):
            entries.append(os.path.abspath(path))
        else:
            missing.append(path)
    client_jar = os.path.join(meta, "versions", version, version + ".jar")
    if os.path.isfile(client_jar):
        entries.append(os.path.abspath(client_jar))
    else:
        missing.append(client_jar)
    for name in sorted(os.listdir(libs_dir)) if os.path.isdir(libs_dir) else []:
        if name.endswith(".jar"):
            entries.append(os.path.abspath(os.path.join(libs_dir, name)))
    if missing:
        raise RuntimeError("classpath incomplete: missing=%d first=%s" % (len(missing), missing[0]))
    return entries


def load_environment(env_json, libs_report):
    """把这次用的原版/Fabric 环境也写进每一条记录：一条记录要能自证「我是拿哪一版加载器、
    哪个客户端、哪些 sha256 的库跑出来的」。取不到就明确记 None，不许省略——省略之后
    读的人分不清「没记」与「记了但是空的」。"""
    environment = {"envJson": None, "libraries": None}
    for key, path, holder in (("envJson", env_json, "envJson"), ("libraries", libs_report, "libraries")):
        if path and os.path.isfile(path):
            try:
                with open(path, encoding="utf-8") as handle:
                    environment[holder] = json.load(handle)
            except (OSError, ValueError):
                environment[holder] = None
    return environment


def java_binary():
    return os.environ.get("ORACLE_JAVA") or shutil.which("java") or "java"


def jdk_version():
    try:
        out = subprocess.run([java_binary(), "-version"], capture_output=True, text=True, timeout=60)
    except (OSError, subprocess.SubprocessError) as problem:
        return "unknown (%r)" % (problem,)
    text = (out.stderr or out.stdout or "").strip().splitlines()
    return text[0] if text else "unknown"


# --------------------------------------------------------------------------- 启动与观察


def launch(cmd, log_path, timeout, game_dir, headless):
    crash_dir = os.path.join(game_dir, "crash-reports")
    before = set(os.listdir(crash_dir)) if os.path.isdir(crash_dir) else set()
    prefix = []
    if headless:
        prefix = ["xvfb-run", "-a", "-s", "-screen 0 854x480x24"]
    started = time.time()
    with open(log_path, "w", encoding="utf-8", errors="replace") as log:
        process = subprocess.Popen(prefix + cmd, stdin=subprocess.DEVNULL, stdout=log,
                                   stderr=subprocess.STDOUT, cwd=game_dir, start_new_session=True)
        stop_reason = "timeout"
        while time.time() - started < timeout:
            if process.poll() is not None:
                stop_reason = "exited"
                break
            try:
                with open(log_path, encoding="utf-8", errors="replace") as snapshot:
                    text = snapshot.read()
            except OSError:
                text = ""
            if RE_UNCAUGHT.search(text):
                stop_reason = "uncaught-main-exception"
                time.sleep(2)
                break
            if atlas_max(text) >= 12:
                stop_reason = "main-menu"
                time.sleep(6)  # 让剩下的 atlas 行与「进菜单之后才崩」的形态都落进日志
                break
            time.sleep(1)
        self_exited = process.poll() is not None
        if not self_exited:
            try:
                os.killpg(os.getpgid(process.pid), 15)
            except OSError:
                process.terminate()
            try:
                process.wait(timeout=20)
            except subprocess.TimeoutExpired:
                try:
                    os.killpg(os.getpgid(process.pid), 9)
                except OSError:
                    process.kill()
        code = process.poll()
    elapsed = round(time.time() - started, 2)
    with open(log_path, encoding="utf-8", errors="replace") as handle:
        text = handle.read()
    after = set(os.listdir(crash_dir)) if os.path.isdir(crash_dir) else set()
    return {
        "text": text,
        "log": log_path,
        "elapsed": elapsed,
        "exitCode": code,
        "selfExited": self_exited,
        "stopReason": stop_reason,
        "newCrashReports": sorted(after - before),
        "crashReports": sorted(after),
    }


# --------------------------------------------------------------------------- 判读


def atlas_max(text):
    """单轮 atlas 条数的最大值：按 `Reloading ResourceManager` 切轮，取最大的一轮。

    为什么不用总数：进一次菜单会重载多轮（资源包重载、语言切换），总数会把「两轮各 6 条」
    当成「一轮 12 条」。这条判据与 CI 沙箱判定（`mod-matrix-judge.py`）同源。
    """
    best = 0
    for block in re.split(r"Reloading ResourceManager", text):
        best = max(best, len(RE_ATLAS.findall(block)))
    return best


def declared_mods(text, loader="fabric"):
    """loader 认下的制品清单。两种形态：

    * Fabric：`Loading N mods:` 块里的 `\\t- id version` 行；
    * NeoForge（FML 1.20.1）：`Found mod file <jar> of type MOD` 扫描行——它不打 Fabric 那种整块清单，
      所以这里记的是**文件名**。判「制品在不在」时两种形态都按「有没有这件东西」比。
    """
    if loader == "neoforge":
        found = ["%s %s" % (match.group(1), match.group(2)) for match in RE_NEOFORGE_MOD_FILE.finditer(text)]
        header = RE_MODS_HEADER.search(text)
        return (int(header.group(1)) if header else len(found)), found
    header = RE_MODS_HEADER.search(text)
    if not header:
        return 0, []
    declared = []
    for line in text.splitlines():
        found = RE_DECLARED_MOD.match(line)
        if found:
            declared.append("%s %s" % (found.group(1), found.group(2)))
    return int(header.group(1)), declared


def first_exception(text):
    """首个异常：优先 `Exception in thread "main"`，否则第一条 `Caused by:` / `java.lang.*Exception`。"""
    lines = text.splitlines()
    for index, line in enumerate(lines):
        if RE_UNCAUGHT.search(line):
            message = line.strip()
            for follow in lines[index + 1:index + 4]:
                if follow.strip():
                    message = message + " | " + follow.strip()
                    break
            return {"where": "main-thread", "type": _exception_type(message), "line": message[:400]}
    for line in lines:
        if re.search(r"(?:Caused by:|java\.[\w.$]*(?:Exception|Error)|net\.fabricmc\..*(?:Exception|Error))", line):
            return {"where": "log", "type": _exception_type(line), "line": line.strip()[:400]}
    return None


def _exception_type(line):
    found = re.search(r"([A-Za-z_$][\w.$]*(?:Exception|Error))", line)
    return found.group(1) if found else ""


def mod_log_lines(text, mod_id, packages):
    """模组自己打的行（判「入口点真跑」的旁证）。排除 loader 自己的行与 mods 清单块。"""
    hits = []
    needles = []
    if mod_id:
        needles.append(mod_id.lower())
    for package in packages[:2]:
        needles.append(package.split("/")[0].lower())
    for line in text.splitlines():
        if RE_MIXIN_APPLIED.search(line) or RE_UNCAUGHT.search(line):
            continue
        if re.search(r"Loading \d+ mods:|Load \d+ mods", line):
            continue
        lowered = line.lower()
        if any(needle and needle in lowered for needle in needles) and not line.startswith("\t- "):
            hits.append(line.strip()[:300])
            if len(hits) >= 5:
                break
    return hits


def attribution_lines(text):
    """只留「可能算归因证据」的行：异常/原因行、`at` 帧、mixin 报错行。

    为什么不能直接拿整份日志去搜 modid：`Loading N mods:` 那一块里就有 modid，
    于是**任何**被装载的制品都会命中，每条失败都会被记成「上游也失败」——用一句本来证明不了
    任何事的字符串，把我们的债整批转嫁给模组。归因只认「崩溃点落在它的代码里」。
    """
    keep = []
    for line in text.splitlines():
        stripped = line.strip()
        if RE_MIXIN_FAILED.search(stripped) or RE_UNCAUGHT.search(stripped):
            keep.append(stripped)
        elif stripped.startswith("at ") or stripped.startswith("Caused by:") or stripped.startswith("Suppressed:"):
            keep.append(stripped)
        elif re.match(r"^[A-Za-z_$][\w.$]*(?:Exception|Error)", stripped):
            keep.append(stripped)
    return keep


def mentions_artifact(lines, info):
    """制品自己的代码/配置是否出现在崩溃证据里。两种形态都认：包内名（斜杠/点号）与 modid。"""
    needles = []
    if info.get("modId"):
        needles.append(info["modId"].lower())
    for package in info.get("packages") or []:
        needles.append(package.lower())
        needles.append(package.lower().replace("/", "."))
    for line in lines:
        lowered = line.lower()
        for needle in needles:
            if not needle:
                continue
            if needle in lowered:
                return True
    return False


def tier_of(observation, declared):
    if not observation.get("bannerSeen"):
        return TIER_ORDER[0]
    if not declared:
        return TIER_ORDER[1]
    if observation["atlasMax"] >= 12 and not observation["crashed"]:
        return TIER_ORDER[4]
    if observation["mixinLines"] > 0:
        return TIER_ORDER[3]
    return TIER_ORDER[2]


def classify(text, observation, info, artifact_name="", loader="fabric"):
    """(bucket, reason, rule)。bucket ∈ RUNS / UPSTREAM_ALSO_FAILS / UPSTREAM_ENV_INCOMPLETE / NOT_APPLICABLE。"""
    guard = WRONG_LOADER.search(text)
    if guard:
        # 制品自带的装载器守卫先判：它自己说了「这是 Forge 版的」，这句话比「清单里有没有它」更硬。
        # 顺序反了会把这类件记成环境不完整（CI 实测：journeymap 被曾经的自检抢在前面判掉）。
        return "NOT_APPLICABLE", "artifact refuses this loader: %s" % guard.group(0).strip()[:160], "wrong-loader-guard"
    declared_ids = [entry.split(" ")[0] for entry in observation["declared"]]
    seen = (not info.get("modId")) or info["modId"] in declared_ids
    if not seen and artifact_name and artifact_name in declared_ids:
        seen = True
    if observation["declared"] and not seen:
        # loader 打出了 mod 清单，但清单里没有这件制品：这一发测的不是它（装错了目录、
        # jar 被静默忽略……）。这种情况**绝不能**记成 RUNS——空环境下客户端当然进得了主菜单，
        # 那会变成一条「上游跑通」的假证据，比没有记录更糟。
        return ("UPSTREAM_ENV_INCOMPLETE",
                "artifact not in loader's mod list (declared=<%s>)" % ",".join(declared_ids[:6]),
                "artifact-not-installed")
    if RE_FML_MISSING_DEP.search(text):
        missing = [(dep, owner) for dep, owner in RE_FML_DEP_ENTRY.findall(text)]
        ours = [dep for dep, owner in missing if info.get("modId") and owner == info["modId"]]
        if ours:
            return ("UPSTREAM_ENV_INCOMPLETE",
                    "loader refused the artifact for unmet dependencies: " + ",".join(ours),
                    "env-unmet-dependency")
    if observation["atlasMax"] >= 12 and not observation["crashed"]:
        return "RUNS", "", "main-menu-and-no-crash"
    for name, pattern in ENV_PATTERNS:
        found = pattern.search(text)
        if found:
            return "UPSTREAM_ENV_INCOMPLETE", "%s: %s" % (name, found.group(0).strip()[:200]), "env-" + name
    if RE_MIXIN_FAILED.search(text) and info.get("modId"):
        # 崩在 mixin 变换里、而这次只装了**这一件**制品：那么被应用的配置里凡是名字带它 modid 的，
        # 就是它的配置。CI 实测：oculus 崩在 MixinTransformerError（Tesselator 的类初始化里），
        # 栈帧全是 mixin/modlauncher 内部，一个 oculus 包名都没有——只按栈帧归因会把它判成「指不到制品」，
        # 而 `Selecting config mixins.oculus.json` 这句话已经说明改的是谁的字节码。
        mine = [cfg for cfg in RE_MIXIN_CONFIG_SELECTED.findall(text)
                if info["modId"].lower() in cfg.lower()]
        if mine:
            return ("UPSTREAM_ALSO_FAILS",
                    "mixin transform failed while applying the artifact's own config: %s" % mine[0],
                    "artifact-mixin-config")

    evidence_lines = attribution_lines(text)
    if mentions_artifact(evidence_lines, info):
        rule = "artifact-mixin" if RE_MIXIN_FAILED.search(text) else "artifact-frame"
        return "UPSTREAM_ALSO_FAILS", "failure points into the artifact's own code/config", rule
    exception = observation.get("firstException") or {}
    reason = "unattributed: %s" % (exception.get("line") or observation.get("stopReason") or "no evidence")
    return "UPSTREAM_ENV_INCOMPLETE", reason, "unattributed"


def excerpt_lines(text, observation, declared, info, limit=40):
    """汇总表每一行都要能追到这件制品的日志片段；这份摘要是那条线索落盘的样子。"""
    wanted = []
    lines = text.splitlines()
    keep = []
    for line in lines:
        if RE_LOADER_BANNER.search(line) or RE_MODS_HEADER.search(line):
            keep.append(line)
        elif RE_UNCAUGHT.search(line) or RE_CRASH_REPORT.search(line):
            keep.append(line)
        elif RE_MIXIN_APPLIED.search(line):
            keep.append(line)
        elif RE_ATLAS.search(line) or RE_SOUND.search(line):
            keep.append(line)
    # mixin 行可能有上百条：只留前 3 条与计数，摘要给人读，全量在 logs/<label>.log。
    mixin = [line for line in keep if RE_MIXIN_APPLIED.search(line)]
    others = [line for line in keep if not RE_MIXIN_APPLIED.search(line)]
    if mixin:
        others.insert(0, "[mixin] %d lines, first 3:" % len(mixin))
        others.extend(mixin[:3])
    if observation.get("firstException"):
        others.append("[first-exception] " + str(observation["firstException"].get("line")))
    if observation.get("newCrashReports"):
        others.append("[crash-reports] " + ", ".join(observation["newCrashReports"]))
    tail = [line for line in lines[-8:] if line.strip()]
    return (others + ["[tail] " + line for line in tail])[:limit]


def observe(text, launcher, loader="fabric"):
    observation = {
        "text": text,
        "atlasMax": atlas_max(text),
        "mixinLines": len(RE_MIXIN_APPLIED.findall(text)) if RE_MIXIN_APPLIED.flags & re.M
        else len(re.findall(RE_MIXIN_APPLIED.pattern, text, re.M)),
        "bannerSeen": bool(RE_LOADER_BANNER.search(text)) if loader == "fabric" else bool(RE_NEOFORGE_BANNER.search(text)),
        "soundStarted": bool(RE_SOUND.search(text)),
        "firstException": first_exception(text),
        "crashed": bool(RE_UNCAUGHT.search(text)) or bool(launcher.get("newCrashReports")),
        "newCrashReports": launcher.get("newCrashReports") or [],
    }
    declared_count, declared = declared_mods(text, loader)
    observation["declaredCount"] = declared_count
    observation["declared"] = declared
    return observation


# --------------------------------------------------------------------------- 主流程


def run_one(args):
    plan, item = plan_item(args.plan, args.name, args.index)
    label = label_for(args.name)
    stem = "%02d-%s" % (item["index"], label)
    # 一切交给 JVM 与子进程的路径都先归一：`--gameDir` 若是相对路径，而 Popen 的 cwd 又切到同一目录，
    # MC 会在自己的 gameDir 里再拼一遍同样的相对路径，`mods/` 就空了（实测：客户端照样进主菜单）。
    work = os.path.abspath(args.work)
    meta = os.path.abspath(args.meta)
    libs = os.path.abspath(args.libs)
    records_dir = os.path.join(args.out, "records")
    excluded_dir = os.path.join(args.out, "excluded")
    logs_dir = os.path.join(args.out, "logs")
    for path in (records_dir, excluded_dir, logs_dir):
        os.makedirs(path, exist_ok=True)
    log_path = os.path.join(logs_dir, stem + ".log")
    shard_id = "%s/%s" % (args.shard, args.shards or plan["shards"])
    started_at = now_utc()

    def excluded(bucket, reason, rule, extra=None):
        payload = {
            "artifactFileName": args.name,
            "artifactSha256": (extra or {}).get("sha256") or item.get("sha256") or "",
            "bucket": bucket,
            "reason": reason,
            "rule": rule,
            "index": item["index"],
            "shard": shard_id,
            "runId": args.run_id,
            "when": started_at,
            "manifest": plan.get("manifest"),
            "log": "logs/%s.log" % stem,
            "detail": extra or {},
        }
        write_json(os.path.join(excluded_dir, stem + ".json"), payload)
        print("ORACLE_RUN excluded label=%s bucket=%s reason=%s" % (label, bucket, reason))
        return 0

    if not item.get("url"):
        return excluded("NOT_RUN", "plan item has no url", "plan-missing-url")
    try:
        jar, source = fetch_artifact(item, os.path.join(work, "artifacts"))
    except Exception as problem:  # noqa: BLE001 取件失败必须落成一行，不能让分片挂掉就消失
        return excluded("NOT_RUN", "fetch-failed: %s" % (problem,), "fetch-failed")

    info = describe_jar(jar)
    expected_formats = {"fabric": {"fabric"}, "neoforge": {"neoforge", "forge"}}[args.loader]
    if info.get("loaderFormat") not in expected_formats:
        # 装载格式不符 = 这件制品这次没被测到。它不是「上游也失败」，也不是「上游跑通」。
        return excluded("NOT_APPLICABLE",
                        "wrong-loader: jar declares %s, oracle runs %s" % (info.get("loaderFormat"), args.loader),
                        "wrong-loader", extra={"sha256": source["sha256"], "jar": info})

    # 依赖池：loader 在装载阶段就会因缺依赖拒装，而那是 harness 没搭全，不是制品缺陷。
    resolved_deps, unresolved_deps = dep_pool.resolve_dependencies(
        plan.get("manifest"), info.get("declaredDependencies"),
        os.path.join(work, "deps"), os.path.join(work, "deps-index.json"), args.loader)
    if resolved_deps:
        print("ORACLE_DEPS resolved=%s unresolved=%s"
              % (",".join(entry["modId"] for entry in resolved_deps),
                 ",".join(entry["modId"] for entry in unresolved_deps) or "-"))

    game_dir = os.path.join(work, "gamedir", label)
    if os.path.isdir(game_dir):
        shutil.rmtree(game_dir)
    os.makedirs(os.path.join(game_dir, "mods"))
    shutil.copy2(jar, os.path.join(game_dir, "mods", os.path.basename(jar)))
    dep_dir = os.path.join(work, "deps")
    for entry in resolved_deps:
        # 变量名不许叫 `source`：那个名字是制品的取件证据（url/sha256/bytes），
        # 用它接依赖路径会把 provenance 覆盖成一段路径字符串（CI 第一发实测：
        # 每件带依赖的制品都在写记录时 `TypeError: string indices`）。
        dep_source = os.path.join(dep_dir, entry["file"])
        dep_target = os.path.join(game_dir, "mods", entry["file"])
        if os.path.isfile(dep_source) and not os.path.exists(dep_target):
            shutil.copy2(dep_source, dep_target)

    version = args.version
    if args.loader == "neoforge":
        # NeoForge 的启动参数由安装器写出的版本 json 决定（module path / --add-modules / legacyClassPath
        # 都在里面），我们只做占位符解析，不自己拼——自己拼出来的那条命令没在任何文档里出现过。
        if not args.neoforge_env or not os.path.isfile(args.neoforge_env):
            return excluded("UPSTREAM_ENV_INCOMPLETE",
                            "neoforge-env-missing: %s（先跑 tools/oracle/neoforge.py install）" % args.neoforge_env,
                            "neoforge-env", extra={"sha256": source["sha256"]})
        with open(args.neoforge_env, encoding="utf-8") as handle:
            neoforge_environment = json.load(handle)
        classpath = []
    else:
        neoforge_environment = None
        try:
            classpath = build_classpath(meta, libs, version)
        except Exception as problem:  # noqa: BLE001
            return excluded("UPSTREAM_ENV_INCOMPLETE", "classpath-incomplete: %s" % (problem,),
                            "classpath", extra={"sha256": source["sha256"]})

    if args.no_launch:
        return excluded("NOT_RUN", "no-launch (只取件与读描述符)", "no-launch",
                        extra={"sha256": source["sha256"], "jar": info})

    if args.loader == "neoforge":
        cmd = neoforge_env.build_argv(neoforge_environment, game_dir, os.path.join(meta, "assets"),
                                      args.asset_index, java_binary())
    else:
        natives = os.path.join(meta, "natives", version)
        cmd = [
            java_binary(), "-Xmx2G",
            "-XX:+UnlockDiagnosticVMOptions", "-XX:-UseBASE64Intrinsics",
            "-DFabricMcEmu= net.minecraft.client.main.Main ",
            "-Djava.library.path=" + natives,
            "-Dmixin.debug.verbose=true",
            "-cp", os.pathsep.join(classpath),
            "net.fabricmc.loader.impl.launch.knot.KnotClient",
            "--username", "OracleDev",
            "--version", version,
            "--gameDir", game_dir,
            "--assetsDir", os.path.join(meta, "assets"),
            "--assetIndex", args.asset_index,
            "--uuid", "00000000-0000-0000-0000-000000000001",
            "--accessToken", "0",
            "--userType", "legacy",
            "--versionType", "release",
            "--width", "854",
            "--height", "480",
        ]
    launcher = launch(cmd, log_path, args.timeout, game_dir, args.headless)
    observation = observe(launcher["text"], launcher, args.loader)
    observation["stopReason"] = launcher["stopReason"]
    bucket, reason, rule = classify(launcher["text"], observation, info, os.path.basename(jar), args.loader)
    tier = tier_of(observation, observation["declared"])
    if bucket == "NOT_APPLICABLE":
        return excluded("NOT_APPLICABLE", reason, rule,
                        extra={"sha256": source["sha256"], "jar": info,
                               "log": "logs/%s.log" % stem})

    record = {
        "artifactFileName": os.path.basename(jar),
        "artifactSha256": source["sha256"],
        "loaderName": args.loader,
        "loaderVersion": plan_loader_version(args.pins, args.loader),
        "minecraftVersion": version,
        "jdkVersion": jdk_version(),
        "oracleVersion": plan_oracle_version(args.pins),
        "outcome": "RUNS" if bucket == "RUNS" else "FAILS",
        "evidence": evidence_for(bucket, observation, reason),
        "when": started_at,
        "installedWith": [os.path.basename(jar)] + [entry["file"] for entry in resolved_deps],
        "dependencies": {
            "declared": info["declaredDependencies"],
            "resolved": resolved_deps,
            "unresolved": unresolved_deps,
        },
        "log": "logs/%s.log" % stem,
        # ---- 以下为 CI 侧补充字段（产品读的 UpstreamLedger 只取上面那几个键，多出来的键不影响它）
        "bucket": bucket,
        "evidenceTier": tier,
        "rule": rule,
        "reason": reason + ("" if not unresolved_deps else "；未补装的依赖: "
                            + ",".join(entry["modId"] for entry in unresolved_deps)),
        "atlasLines": observation["atlasMax"],
        "mixinLines": observation["mixinLines"],
        "soundStarted": observation["soundStarted"],
        "declaredMods": observation["declared"],
        "declaredDependencies": info["declaredDependencies"],
        "modId": info["modId"],
        "modVersion": info["modVersion"],
        "firstException": observation["firstException"],
        "attributionFrames": attribution_lines(launcher["text"])[:6],
        "newCrashReports": observation["newCrashReports"],
        "exitCode": launcher["exitCode"],
        "stopReason": launcher["stopReason"],
        "selfExited": launcher["selfExited"],
        "durationSeconds": launcher["elapsed"],
        "launchArgs": cmd[:11] + ["<classpath:%d entries>" % len(classpath)] + cmd[12:],
        "index": item["index"],
        "shard": shard_id,
        "runId": args.run_id,
        "manifest": plan.get("manifest"),
        "manifestSha256": plan.get("manifestSha256"),
        "source": source,
        "environment": load_environment(args.env_json, args.libs_report),
        "jar": {key: info.get(key) for key in ("loaderFormat", "modId", "modVersion", "packages", "entries")},
    }
    write_json(os.path.join(records_dir, stem + ".json"), {"schema": "unimute-upstream-oracle/1",
                                                           "records": [record]})
    with open(os.path.join(logs_dir, stem + ".excerpt.txt"), "w", encoding="utf-8") as handle:
        for line in excerpt_lines(launcher["text"], observation, observation["declared"], info):
            handle.write(line + "\n")
    print("ORACLE_RUN label=%s bucket=%s tier=%s elapsed=%.1fs atlas=%d mixin=%d exit=%s stop=%s"
          % (label, bucket, tier, launcher["elapsed"], observation["atlasMax"],
             observation["mixinLines"], launcher["exitCode"], launcher["stopReason"]))
    if reason:
        print("ORACLE_RUN_REASON %s" % reason)
    return 0


def evidence_for(bucket, observation, reason):
    declared = ", ".join(observation["declared"][:6])
    if bucket == "RUNS":
        return ("atlas=%d mixin=%d sound=%s declared=[%s] stop=%s"
                % (observation["atlasMax"], observation["mixinLines"],
                   "yes" if observation["soundStarted"] else "no", declared, observation.get("stopReason")))
    exception = observation.get("firstException") or {}
    pieces = [piece for piece in (
        ("exception=" + str(exception.get("line"))) if exception else "",
        ("crash-reports=" + ",".join(observation["newCrashReports"])) if observation["newCrashReports"] else "",
        "atlas=%d mixin=%d declared=[%s] stop=%s" % (observation["atlasMax"], observation["mixinLines"],
                                                     declared, observation.get("stopReason")),
        "reason=" + reason if reason else "",
    ) if piece]
    return " | ".join(pieces)[:900]


def plan_loader_version(pins_path, loader="fabric"):
    with open(pins_path, encoding="utf-8") as handle:
        pins = json.load(handle)
    return pins[loader]["version"] if loader == "neoforge" else pins["fabric"]["loaderVersion"]


def plan_oracle_version(pins_path):
    with open(pins_path, encoding="utf-8") as handle:
        return json.load(handle)["oracleVersion"]


def analyze_only(args):
    """离线只跑分类器：给合成日志用，用来在没起客户端的地方验判据（CI 之外的自检）。"""
    with open(args.analyze_log, encoding="utf-8", errors="replace") as handle:
        text = handle.read()
    info = {"modId": "", "packages": [], "declaredDependencies": {}}
    if args.jar_for_attribution:
        info = describe_jar(args.jar_for_attribution)
    launcher = {"newCrashReports": [], "text": text}
    observation = observe(text, launcher, args.loader)
    observation["stopReason"] = "analyze-only"
    bucket, reason, rule = classify(text, observation, info, args.name, args.loader)
    print(json.dumps({
        "label": args.name,
        "bucket": bucket,
        "tier": tier_of(observation, observation["declared"]),
        "rule": rule,
        "reason": reason,
        "atlasLines": observation["atlasMax"],
        "mixinLines": observation["mixinLines"],
        "declared": observation["declared"],
        "firstException": observation["firstException"],
        "attributionFrames": attribution_lines(launcher["text"])[:6],
    }, ensure_ascii=False, indent=1))
    return 0


def main(argv):
    parser = argparse.ArgumentParser()
    parser.add_argument("--plan")
    parser.add_argument("--name", required=True)
    parser.add_argument("--index", type=int)
    parser.add_argument("--out", default="oracle/shard")
    parser.add_argument("--work", default=".oracle/work")
    parser.add_argument("--meta", default=".oracle/meta")
    parser.add_argument("--libs", default=".oracle/libs")
    parser.add_argument("--pins", default="tools/oracle/pins.json")
    parser.add_argument("--env-json", default=".oracle/env.json")
    parser.add_argument("--libs-report", default=".oracle/libs/libraries.json")
    parser.add_argument("--loader", default="fabric", choices=["fabric", "neoforge"])
    parser.add_argument("--neoforge-env", default="")
    parser.add_argument("--version", default="1.20.1")
    parser.add_argument("--asset-index", default="5")
    parser.add_argument("--timeout", type=int, default=240)
    parser.add_argument("--shard", default="0")
    parser.add_argument("--shards", default="")
    parser.add_argument("--run-id", default="local")
    parser.add_argument("--headless", dest="headless", action="store_true")
    parser.add_argument("--no-headless", dest="headless", action="store_false")
    parser.add_argument("--no-launch", action="store_true")
    parser.add_argument("--analyze-log")
    parser.add_argument("--jar-for-attribution", help="--analyze-log 时用它取 modid/包前缀，让归因判据可被离线复核")
    parser.set_defaults(headless=platform.system() != "Windows")
    args = parser.parse_args(argv)
    if args.analyze_log:
        return analyze_only(args)
    if not args.plan:
        print("ORACLE_USAGE kind=plan-required（除 --analyze-log 外都要 --plan）")
        return 2
    try:
        return run_one(args)
    except SystemExit:
        raise
    except Exception:  # noqa: BLE001 任何未预料的崩都要落成一行，不能让分片无声地少一件
        traceback.print_exc()
        payload = {
            "artifactFileName": args.name,
            "bucket": "NOT_RUN",
            "reason": "harness-crashed: %s" % (traceback.format_exc().splitlines()[-1][:300]),
            "rule": "harness-crashed",
            "shard": args.shard,
            "runId": args.run_id,
            "when": now_utc(),
        }
        write_json(os.path.join(args.out, "excluded", "harness-%s.json" % label_for(args.name)), payload)
        print("ORACLE_RUN excluded label=%s bucket=NOT_RUN reason=harness-crashed" % label_for(args.name))
        return 3


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
