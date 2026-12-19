import json
from pathlib import Path

def decl(name, rel):
    path = "src/main/java/" + rel
    for i, line in enumerate(Path(path).read_text(encoding="utf-8").splitlines(), 1):
        if ("class " + name) in line or ("record " + name) in line or ("interface " + name) in line or ("enum " + name) in line:
            return path + ":" + str(i)
    return None

E = []

def add(eid, layer, partitions, kind, name, rel, producer, consumer, selfproof):
    if name is None:
        ev = rel
    elif rel.startswith('../'):
        ev = rel.replace('../', 'src/main/java/')
    else:
        ev = decl(name, rel)
    E.append({
        "id": eid, "layer": layer, "partitions": partitions, "kind": kind,
        "evidence": ev if ev else "未取到", "producer": producer,
        "consumer": consumer, "selfProof": selfproof,
    })

ALL = ["lt-1.20.1", "1.20.1", "1.21.1", "1.26.1"]

add("boot-entry", "boot", ["1.20.1"], "start", "UnimuteEntry", "dev/unimute/boot/UnimuteEntry.java", "启动器", "JVM mainClass", "退出码 + 失败页")
add("boot-bootmain", "boot", ["1.20.1"], "rect", "BootMain", "dev/unimute/boot/BootMain.java", "启动器", "java 子进程", "BuildStamp + 命令行")
add("boot-launchreq", "boot", ["1.20.1", "1.21.1"], "rect", "LaunchRequest", "dev/unimute/boot/LaunchRequest.java", "启动器", "host/**", "hostJar/mappings/libraries/modJars")
add("host-launcher", "host", ALL, "rect", "HostLauncher", "dev/unimute/host/HostLauncher.java", "boot/**", "游戏主类", "LoadTrace + unimute-report.json")
add("host-pipeline", "host", ALL, "diamond", "LoaderPipeline", "dev/unimute/host/LoaderPipeline.java", "host/**", "preflight/**", "verdict + 拒绝行")
add("host-classloader", "host", ALL, "rect", "HostClassLoader", "dev/unimute/host/HostClassLoader.java", "host/**", "原版字节", "TCCL 生命周期")
add("host-injection", "host", ALL, "rect", "InjectionWiring", "dev/unimute/host/InjectionWiring.java", "host/**", "inject/**", "injection applied 行")
add("host-runner", "host", ALL, "rect", "HostRunner", "dev/unimute/host/HostRunner.java", "boot/**", "入口点/注册/事件", "入口点探针 token")
add("host-modloader", "host", ALL, "rect", "ModClassLoader", "dev/unimute/host/ModClassLoader.java", "host/**", "模组字节", "每模组一个加载器")
add("inject-at-engine", "inject", ALL, "rect", "AccessTransformerEngine", "dev/unimute/inject/at/AccessTransformerEngine.java", "host/**", "define 前 access 位", "APPLIED 台账")
add("inject-at-parser", "inject", ["1.20.1", "1.21.1"], "rect", "AccessTransformerParser", "dev/unimute/inject/at/AccessTransformerParser.java", "文本 cfg", "inject/**", "rules + defects 计数")
add("convert-target-version", "convert", ["1.20.1"], "diamond", "TargetVersion", "dev/unimute/convert/TargetVersion.java", "制品描述符", "LoaderPipeline", "MOD_DEFECT / TARGET_VERSION_MISMATCH")
add("preflight-mixin", "preflight", ["1.20.1"], "rect", "MixinPreflight", "dev/unimute/preflight/MixinPreflight.java", "LoaderPipeline", "静态计划", "slots + 冲突见证")
add("preflight-index-builder", "preflight", ["1.20.1", "1.21.1"], "rect", "HostIndexJarBuilder", "dev/unimute/preflight/host/HostIndexJarBuilder.java", "客户端 jar + 映射表", "HostClassIndex", "provenance 五项 + 逐包台账")
add("preflight-class-index", "preflight", ALL, "rect", "HostClassIndex", "dev/unimute/preflight/host/HostClassIndex.java", "索引 jar", "inject/**", "kindOf + 成员表")
add("preflight-mapping-profile", "preflight", ALL, "rect", "MappingProfile", "dev/unimute/preflight/host/MappingProfile.java", "profiles/*.json", "host/**", "十键 + MissingProfile")
add("preflight-mapping-library", "preflight", ALL, "rect", "MappingLibrary", "dev/unimute/preflight/host/MappingLibrary.java", "libs/version-tables/<分区>/maps/manifest.json", "preflight/**", "sha256 + namespaces 核对")
add("preflight-projection-tables", "preflight", ALL, "rect", "ModProjectionTables", "dev/unimute/preflight/host/ModProjectionTables.java", "锚表目录", "inject/**", "PROJECTION_SET_INCOMPLETE / AMBIGUOUS")
add("preflight-at-resolver", "preflight", ["1.20.1", "1.21.1"], "rect", "AccessTransformerResolver", "dev/unimute/preflight/host/AccessTransformerResolver.java", "成套表", "inject/**", "MemberTarget(names, present, reason)")
add("preflight-at-surface", "preflight", ["1.20.1", "1.21.1"], "stadium", "AccessTransformerSurfaceMain", "dev/unimute/preflight/host/AccessTransformerSurfaceMain.java", "客户端/补丁客户端/cfg", "验收报表", "AT_TABLES + at-surface count")
add("preflight-mojmap-srg", "preflight", ["1.21.1"], "rect", "MojmapSrgTableMain", "dev/unimute/preflight/host/MojmapSrgTableMain.java", "client.txt + joined.tsrg", "1.21.1/maps", ".properties 自述")
add("preflight-srg-intermediary", "preflight", ["1.21.1"], "rect", "SrgIntermediaryTableMain", "dev/unimute/preflight/host/SrgIntermediaryTableMain.java", "joined.tsrg + intermediary tiny", "1.21.1/maps", ".properties 自述")
add("preflight-profile-specs", "preflight", ALL, "rect", "ProfileSpecs", "dev/unimute/preflight/version/ProfileSpecs.java", "profiles/index.json", "MappingProfile/Versions", "supportedVersions()")
add("preflight-xver", "preflight", ["1.20.1", "1.21.1"], "stadium", "XVersionMain", "dev/unimute/preflight/version/XVersionMain.java", "制品 + 符号表", "xver 报表", "xver-result / xver-judgement")
add("versions-source", "preflight", ALL, "rect", "Versions", "dev/unimute/versions/Versions.java", "contracts/version-identity.json + profiles", "host/** / depend/**", "loaderLines 逐行")
add("failure-refusals", "failure", ALL, "rect", "Refusals", "dev/unimute/failure/Refusals.java", "各层", "报告", "码常量表")
add("failure-load-report", "failure", ALL, "stadium", "LoadReport", "dev/unimute/failure/LoadReport.java", "LoaderPipeline", "报告 / Mods 屏", "四态 verdict")
add("failure-classifier", "failure", ALL, "diamond", "FailureClassifier", "dev/unimute/failure/FailureClassifier.java", "失败形态", "LoadReport", "三分法")


add("maps-1211", "maps", ["1.21.1"], "stadium", None, "libs/version-tables/1.21.1/maps/manifest.json",
    "MojmapSrgTableMain / SrgIntermediaryTableMain / compose-official-intermediary.py",
    "MappingLibrary / AccessTransformerResolver", "file + sha256 + rows + source{properties,generator,upstream}")
add("maps-1201", "maps", ["1.20.1"], "stadium", None, "libs/maps/manifest.json",
    "MojmapSrgTableMain 等离线派生", "MappingTables", "五张表 + sha256 + 命名空间")
add("shim-fabric-api", "shim", ["1.20.1"], "rect", "ClientModInitializer", "../net/fabricmc/api/ClientModInitializer.java",
    "我们自己的实现", "模组字节码", "上游语义 + 未实现成员抛")
add("shim-forge-event", "shim", ["1.20.1"], "rect", "Event", "../net/minecraftforge/eventbus/api/Event.java",
    "我们自己的实现", "模组字节码", "上游语义 + 不可取消时抛")

doc = {
    "formatVersion": 1,
    "note": "架构总图的数据面：每个元素必须带 partitions（没有分区归属即不合格）。"
            "docs/architecture-map.md 的层清单与本文件的层 id 集合、条目数必须一致（scripts/arch-map-check.sh 判）。",
    "partitions": ALL,
    "layers": ["boot", "host", "inject", "convert", "preflight", "maps", "shim", "failure"],
    "elements": E,
}
Path("docs/architecture-map.json").write_text(json.dumps(doc, ensure_ascii=False, indent=2) + "\n",
                                              encoding="utf-8", newline="\n")
print("elements:", len(E))
print("missing evidence:", [e["id"] for e in E if e["evidence"] == "未取到"])
