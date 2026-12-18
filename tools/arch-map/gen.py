#!/usr/bin/env python3
"""生成 docs/architecture-map.{json,md}：一张数据面 + 一张人读的图，两者由同一份数据产出。

为什么用生成器而不是手写两份：MD 的层清单与 JSON 的层 id/条目数必须一致（scripts/arch-map-check.sh 判 ②），
手写两份迟早漂；这里让它们从同一份 `ELEMENTS` 出。改图先改这份数据，再重跑。

用法：python tools/arch-map/gen.py   （在仓库根）
"""

from __future__ import annotations

import json
from pathlib import Path

ALL = ["lt-1.20.1", "1.20.1", "1.21.1", "1.26.1"]
LAYERS = ["boot", "host", "inject", "convert", "preflight", "maps", "shim", "failure"]


def decl(name: str, rel: str) -> str:
    path = Path("src/main/java") / (rel[3:] if rel.startswith("../") else rel)
    for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        if any((" " + kind + " " + name) in line for kind in ("class", "record", "interface", "enum")):
            return str(path).replace("\\", "/") + ":" + str(number)
    raise SystemExit("找不到类声明：" + name + " in " + rel)


ELEMENTS = []


def add(eid, layer, partitions, kind, evidence, producer, consumer, selfproof):
    ELEMENTS.append({
        "id": eid, "layer": layer, "partitions": partitions, "kind": kind,
        "evidence": evidence, "producer": producer, "consumer": consumer, "selfProof": selfproof,
    })


add("boot-entry", "boot", ["1.20.1"], "start", decl("UnimuteEntry", "dev/unimute/boot/UnimuteEntry.java"), "启动器", "JVM mainClass", "退出码 + 失败页")
add("boot-bootmain", "boot", ["1.20.1"], "rect", decl("BootMain", "dev/unimute/boot/BootMain.java"), "启动器", "java 子进程", "BuildStamp + 命令行")
add("boot-launchreq", "boot", ["1.20.1", "1.21.1"], "rect", decl("LaunchRequest", "dev/unimute/boot/LaunchRequest.java"), "启动器", "host/**", "hostJar/mappings/libraries/modJars")
add("host-launcher", "host", ALL, "rect", decl("HostLauncher", "dev/unimute/host/HostLauncher.java"), "boot/**", "游戏主类", "LoadTrace + unimute-report.json")
add("host-pipeline", "host", ALL, "diamond", decl("LoaderPipeline", "dev/unimute/host/LoaderPipeline.java"), "host/**", "preflight/**", "verdict + 拒绝行")
add("host-classloader", "host", ALL, "rect", decl("HostClassLoader", "dev/unimute/host/HostClassLoader.java"), "host/**", "原版字节", "TCCL 生命周期")
add("host-injection", "host", ALL, "rect", decl("InjectionWiring", "dev/unimute/host/InjectionWiring.java"), "host/**", "inject/**", "injection applied 行")
add("host-runner", "host", ALL, "rect", decl("HostRunner", "dev/unimute/host/HostRunner.java"), "boot/**", "入口点/注册/事件", "入口点探针 token")
add("host-modloader", "host", ALL, "rect", decl("ModClassLoader", "dev/unimute/host/ModClassLoader.java"), "host/**", "模组字节", "每模组一个加载器")
add("inject-at-engine", "inject", ALL, "rect", decl("AccessTransformerEngine", "dev/unimute/inject/at/AccessTransformerEngine.java"), "host/**", "define 前 access 位", "APPLIED 台账")
add("inject-at-parser", "inject", ["1.20.1", "1.21.1"], "rect", decl("AccessTransformerParser", "dev/unimute/inject/at/AccessTransformerParser.java"), "文本 cfg", "inject/**", "rules + defects 计数")
add("convert-target-version", "convert", ["1.20.1"], "diamond", decl("TargetVersion", "dev/unimute/convert/TargetVersion.java"), "制品描述符", "LoaderPipeline", "MOD_DEFECT / TARGET_VERSION_MISMATCH")
add("preflight-mixin", "preflight", ["1.20.1"], "rect", decl("MixinPreflight", "dev/unimute/preflight/MixinPreflight.java"), "LoaderPipeline", "静态计划", "slots + 冲突见证")
add("preflight-index-builder", "preflight", ["1.20.1", "1.21.1"], "rect", decl("HostIndexJarBuilder", "dev/unimute/preflight/host/HostIndexJarBuilder.java"), "客户端 jar + 映射表", "HostClassIndex", "provenance 五项 + 逐包台账")
add("preflight-class-index", "preflight", ALL, "rect", decl("HostClassIndex", "dev/unimute/preflight/host/HostClassIndex.java"), "索引 jar", "inject/**", "kindOf + 成员表")
add("preflight-mapping-profile", "preflight", ALL, "rect", decl("MappingProfile", "dev/unimute/preflight/host/MappingProfile.java"), "profiles/*.json", "host/**", "十键 + MissingProfile")
add("preflight-mapping-library", "preflight", ALL, "rect", decl("MappingLibrary", "dev/unimute/preflight/host/MappingLibrary.java"), "libs/version-tables/<分区>/maps/manifest.json", "preflight/**", "sha256 + namespaces 核对")
add("preflight-projection-tables", "preflight", ALL, "rect", decl("ModProjectionTables", "dev/unimute/preflight/host/ModProjectionTables.java"), "锚表目录", "inject/**", "PROJECTION_SET_INCOMPLETE / AMBIGUOUS")
add("preflight-at-resolver", "preflight", ["1.20.1", "1.21.1"], "rect", decl("AccessTransformerResolver", "dev/unimute/preflight/host/AccessTransformerResolver.java"), "成套表", "inject/**", "MemberTarget(names, present, reason)")
add("preflight-at-surface", "preflight", ["1.20.1", "1.21.1"], "stadium", decl("AccessTransformerSurfaceMain", "dev/unimute/preflight/host/AccessTransformerSurfaceMain.java"), "客户端/补丁客户端/cfg", "验收报表", "AT_TABLES + at-surface count")
add("preflight-mojmap-srg", "preflight", ["1.21.1"], "rect", decl("MojmapSrgTableMain", "dev/unimute/preflight/host/MojmapSrgTableMain.java"), "client.txt + joined.tsrg", "1.21.1/maps", ".properties 自述")
add("preflight-srg-intermediary", "preflight", ["1.21.1"], "rect", decl("SrgIntermediaryTableMain", "dev/unimute/preflight/host/SrgIntermediaryTableMain.java"), "joined.tsrg + intermediary tiny", "1.21.1/maps", ".properties 自述")
add("preflight-profile-specs", "preflight", ALL, "rect", decl("ProfileSpecs", "dev/unimute/preflight/version/ProfileSpecs.java"), "profiles/index.json", "MappingProfile/Versions", "supportedVersions()")
add("preflight-xver", "preflight", ["1.20.1", "1.21.1"], "stadium", decl("XVersionMain", "dev/unimute/preflight/version/XVersionMain.java"), "制品 + 符号表", "xver 报表", "xver-result / xver-judgement")
add("versions-source", "preflight", ALL, "rect", decl("Versions", "dev/unimute/versions/Versions.java"), "contracts/version-identity.json + profiles", "host/** / depend/**", "loaderLines 逐行")
add("maps-1211", "maps", ["1.21.1"], "stadium", "libs/version-tables/1.21.1/maps/manifest.json", "MojmapSrgTableMain / SrgIntermediaryTableMain / compose-official-intermediary.py", "MappingLibrary / AccessTransformerResolver", "file + sha256 + rows + source")
add("maps-1201", "maps", ["1.20.1"], "stadium", "libs/maps/manifest.json", "离线派生（MojmapSrgTableMain 等）", "MappingTables", "五张表 + sha256 + 命名空间")
add("shim-fabric", "shim", ["1.20.1"], "rect", decl("ClientModInitializer", "../net/fabricmc/api/ClientModInitializer.java"), "我们自己的实现", "模组字节码", "上游语义 + 未实现成员抛")
add("shim-forge-event", "shim", ["1.20.1"], "rect", decl("Event", "../net/minecraftforge/eventbus/api/Event.java"), "我们自己的实现", "模组字节码", "上游语义 + 不可取消时抛")
add("failure-refusals", "failure", ALL, "rect", decl("Refusals", "dev/unimute/failure/Refusals.java"), "各层", "报告", "码常量表")
add("failure-load-report", "failure", ALL, "stadium", decl("LoadReport", "dev/unimute/failure/LoadReport.java"), "LoaderPipeline", "报告 / Mods 屏", "四态 verdict")
add("failure-classifier", "failure", ALL, "diamond", decl("FailureClassifier", "dev/unimute/failure/FailureClassifier.java"), "失败形态", "LoadReport", "三分法")

MATRIX = [
    ("boot", "未做", "已支持：`boot/UnimuteEntry.java`、`boot/BootMain.java`", "部分：只有 `boot/LaunchRequest.java` 这条接缝通道，无引导链", "未做"),
    ("host", "未做", "已支持：`host/HostLauncher.java`、`host/LoaderPipeline.java`", "部分：`HostClassLoader` 可跑，端到端未验（`docs/service-readiness-1.21.1.md`）", "未做"),
    ("inject", "未做", "已支持：`inject/at/AccessTransformerEngine.java`", "部分：AT 承载面 395/395（`libs/version-tables/patched-member/patched-ledger-1.21.1.tsv`）", "未做"),
    ("convert", "未做", "已支持：`convert/TargetVersion.java`", "未做：无 1.21.1 的转换判据", "未做"),
    ("preflight", "未做", "已支持：`HostIndexJarBuilder`、`MappingProfile`、`MappingLibrary`", "部分：索引与成套表已接（`host-jars.json` 两条声明）", "部分：符号表在库（`26.3-snapshot-2-mojmap-43673019.tsv.gz`），无宿主索引"),
    ("maps", "部分：只有编号线数据（`libs/version-tables/loader-versions.json`）", "已支持：`libs/maps/manifest.json` 五张表（冻结）", "已支持：`libs/version-tables/1.21.1/maps/manifest.json` 三张表", "部分：只有符号表，无映射表"),
    ("shim", "未做", "已支持：`net/fabricmc/api/**`、`net/minecraftforge/eventbus/api/**`", "未做：组件化 / registry 改版未承载", "未做"),
]


def render_markdown() -> str:
    counts = {layer: 0 for layer in LAYERS}
    for element in ELEMENTS:
        counts[element["layer"]] += 1
    rows = "\n".join("| %s | %d |" % (layer, counts[layer]) for layer in LAYERS)
    matrix = "\n".join("| %s | %s | %s | %s | %s |" % row for row in MATRIX)
    return f"""# 架构总图（按版本线展开）

**主轴是版本线**：四个分区固定 `lt-1.20.1` / `1.20.1`（基础基站）/ `1.21.1` / `1.26.1`。任何模块先回答「服务哪几个分区」，
再谈它做什么。数据面在 `docs/architecture-map.json`（每个元素带 `partitions`，没有分区归属即不合格）。

形状只有四种，含义固定：**开始/结束 = 圆 `(( ))`、执行 = 矩形 `[ ]`、判断 = 菱形 `{{ }}`、带输出 = 圆角矩形 `( )`**。

## 1. 启动时序（判断点写清拒绝路径与码）

```mermaid
flowchart TB
    S((启动)) --> A[UnimuteEntry 解析 --headless/--strict]
    A --> D1{{版本键有桶吗}}
    D1 -- 无桶 --> R1(MAPPING_TABLE_ABSENT 或 VERSION_IDENTITY_BUCKET_ABSENT，列出「现有桶=[…]」)
    D1 -- 有桶 --> B[BootMain 组 java 命令行]
    B --> C[LaunchRequest 四项：hostJar / mappings / libraries / modJars]
    C --> D2{{mainClass 是我们的吗}}
    D2 -- 否 --> R2(BOOT_LOADER_PROFILE_REFUSED)
    D2 -- 是 --> E[HostLauncher：建索引 → 装配 → 注入]
    E --> D3{{投影表成套吗}}
    D3 -- 否 --> R3(PROJECTION_SET_INCOMPLETE 或 PROJECTION_SET_AMBIGUOUS，不装配)
    D3 -- 是 --> F[HostClassLoader 打开客户端 jar 并设 TCCL]
    F --> G[HostRunner：入口点 → 注册 → 事件]
    G --> D4{{有未承载声明吗}}
    D4 -- 有 --> R4(PARTIALLY_EFFECTIVE，启动摘要列「放弃了什么」)
    D4 -- 无 --> H((进入世界))
```

## 2. 模块/分层（重复处用 `…` 省略并注明省略几处）

```mermaid
flowchart LR
    subgraph L6["L6 boot/**"]
        B1[UnimuteEntry]
        B2[BootMain]
        B3[LaunchRequest]
        B4[… 其余 boot 模块省略 40 处]
    end
    subgraph L5["L5 host/**"]
        H1[HostLauncher]
        H2[LoaderPipeline]
        H3[HostClassLoader]
        H4[HostRunner]
        H5[… 其余 host 模块省略 60 处]
    end
    subgraph L4["L4 inject/**"]
        I1[AccessTransformerEngine]
        I2[AccessTransformerParser]
        I3[… 其余 inject 模块省略 28 处]
    end
    subgraph L3["L3 preflight/**"]
        P1[HostIndexJarBuilder]
        P2[MappingLibrary]
        P3[ModProjectionTables]
        P4[AccessTransformerResolver]
        P5[… 其余 preflight 模块省略 36 处]
    end
    B1 --> B2 --> B3 --> H1
    H1 --> H2 --> H3
    H2 --> P3 --> P4 --> I1
    H1 --> P1
    I2 --> I1
```

## 3. 数据与产物架构（相当于数据库设计）

每项四件事：**产出方 / 消费方 / 自证字段 / 是否冻结**。

```mermaid
flowchart TB
    C1(contracts/**：条款、码表、版本身份、冻结清单 — 产出方=主｜消费方=全层｜自证=sha256+链条目｜冻结=是)
    C2(profiles/index.json：能服务的版本 — 产出方=主｜消费方=ProfileSpecs｜自证=索引键↔档案 minecraftVersion｜冻结=否)
    V1(libs/version-tables/分区/maps：映射表 — 产出方=MojmapSrgTableMain 等｜消费方=MappingLibrary、AT 解析器｜自证=sha256+rows+source｜冻结=否)
    V2(libs/version-tables/patched-member：补丁后目标台账 — 产出方=scripts/at-patched-ledger.sh｜消费方=L4 装配通道对账｜自证=patched.client.jar.sha256+rows.total｜冻结=否)
    V3(libs/maps：1.20.1 的表 — 产出方=主｜消费方=MappingTables｜自证=sha256+命名空间｜冻结=是)
    R1(records/**：决策记录 — 产出方=各层｜消费方=decision 校验器｜自证=schema 指针｜冻结=是)
    R2(运行期产物：host 索引 jar、unimute-report.json、at-surface 报表 — 产出方=HostIndexJarBuilder、HostLauncher｜消费方=验收｜自证=generator.class.sha256+sha8 文件名｜冻结=否)
    C1 --> C2
    C2 --> V1
    V1 --> R2
    V2 --> R2
    V3 --> R2
    R1 --> R2
```

## 4. 状态机（`LoadReport` 四态 + 冲突三档）

```mermaid
stateDiagram-v2
    state "LoadReport 四态" as LR {{
        [*] --> 装配
        装配 --> FULLY_EFFECTIVE: 零缺口
        装配 --> PARTIALLY_EFFECTIVE: 进了运行期但有缺口（债，不算通过）
        装配 --> REFUSED: 没进运行期（按码归因）
        装配 --> UNKNOWN: 算不清（不进分子也不当通过）
    }}
    state "冲突三档" as CF {{
        [*] --> APPLIED
        APPLIED --> REFUSED_MINIMAL_WITNESS: 互斥且无法叠加（给最小见证）
        APPLIED --> UNKNOWN_AT_RUNTIME: 试跑崩溃（首帧栈归因）
    }}
    LR --> CF: 装配完成后
    CF --> 报告(报告三段视图：原因 / 定位 / 动作)
```

## 5. 版本线专章：分区 × 层

**每格给证据（`文件:行` 或码）；没有实现的一律写「未做」，不用形容词。**

| 层 | `lt-1.20.1` | `1.20.1`（基础基站） | `1.21.1` | `1.26.1` |
| --- | --- | --- | --- | --- |
{matrix}

### 分区与表的落点

- `<分区>/{{maps,at,patch,identity,shim}}/`，共用放 `shared/`，分区只放差异；读取顺序固定 `shared → 分区`；
- `<1.20.1` 那一档在文件系统里写作 **`lt-1.20.1`**（Windows 上 `<` 是非法目录名）；
- 1.20.1 的表仍在 `libs/maps`（冻结不变量：顶层只允许一张 `official-mojmap-intermediary-*.tiny`），
  读取时作为**旧层**垫在最底下，自证行 `TABLE_LAYERS … used=…,libs/maps` 会写出来。

## 6. 层清单（与 `docs/architecture-map.json` 逐项一致）

| 层 id | 条目数 |
| --- | --- |
{rows}
"""


def main() -> int:
    doc = {
        "formatVersion": 1,
        "note": "架构总图的数据面：每个元素必须带 partitions。docs/architecture-map.md 的层清单与本文件的"
                "层 id 集合、条目数必须一致（scripts/arch-map-check.sh 判 ②）。",
        "partitions": ALL,
        "layers": LAYERS,
        "elements": ELEMENTS,
    }
    Path("docs/architecture-map.json").write_text(
        json.dumps(doc, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")
    Path("docs/architecture-map.md").write_text(render_markdown(), encoding="utf-8", newline="\n")
    print("elements:", len(ELEMENTS))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
