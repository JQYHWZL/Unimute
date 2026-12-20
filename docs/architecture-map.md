# 架构总图（按版本线展开）

**主轴是版本线**：四个分区固定 `lt-1.20.1` / `1.20.1`（基础基站）/ `1.21.1` / `1.26.1`。任何模块、任何一张表，
先回答「它服务哪几个分区」，再谈它做什么。数据在 `docs/architecture-map.json`（每个元素带 `partitions`），
本文件的层清单与它必须一致——`scripts/arch-map-check.sh` 判。

图里形状只有四种，含义固定：**开始/结束 = 圆 `(( ))`、执行 = 矩形 `[ ]`、判断 = 菱形 `{ }`、带输出 = 圆角矩形 `( )`**。

---

## 1. 启动时序（判断点写清拒绝路径与码）

```mermaid
flowchart TB
    S((启动)) --> A[UnimuteEntry 解析 --headless/--strict]
    A --> D1{版本键有桶吗}
    D1 -- 无桶 --> R1(MAPPING_TABLE_ABSENT / VERSION_IDENTITY_BUCKET_ABSENT，列出「现有桶=[…]」)
    D1 -- 有桶 --> B[BootMain 组 java 命令行]
    B --> C[LaunchRequest 四项：hostJar / mappings / libraries / modJars]
    C --> D2{mainClass 是我们的吗}
    D2 -- 否 --> R2(BOOT_LOADER_PROFILE_REFUSED)
    D2 -- 是 --> E[HostLauncher：建索引 → 装配 → 注入]
    E --> D3{投影表成套吗}
    D3 -- 否 --> R3(PROJECTION_SET_INCOMPLETE / AMBIGUOUS，不装配)
    D3 -- 是 --> F[HostClassLoader 打开客户端 jar，设 TCCL]
    F --> G[HostRunner：入口点 → 注册 → 事件]
    G --> D4{有未承载声明吗}
    D4 -- 有 --> R4(REFUSED / PARTIALLY_EFFECTIVE，启动摘要列「放弃了什么」)
    D4 -- 无 --> H((进入世界))
```

## 2. 模块/分层（重复处用 `…` 省略）

```mermaid
flowchart LR
    subgraph L6["L6 boot/**"]
        B1[UnimuteEntry]:::rect
        B2[BootMain]
        B3[LaunchRequest]
        B4[… 其余 boot 模块省略 42 处]
    end
    subgraph L5["L5 host/**"]
        H1[HostLauncher]
        H2[LoaderPipeline]
        H3[HostClassLoader]
        H4[InjectionWiring]
        H5[HostRunner]
        H6[… 其余 host 模块省略 61 处]
    end
    subgraph L4["L4 inject/**"]
        I1[AccessTransformerEngine]
        I2[AccessTransformerParser]
        I3[… 其余 inject 模块省略 29 处]
    end
    subgraph L3["L3 preflight/**"]
        P1[HostIndexJarBuilder]
        P2[MappingLibrary]
        P3[ModProjectionTables]
        P4[AccessTransformerResolver]
        P5[… 其余 preflight 模块省略 37 处]
    end
    B1 --> B2 --> B3 --> H1
    H1 --> H2 --> I1
    H1 --> H3 --> P1
    H2 --> P3 --> P4 --> I1
```

## 3. 数据与产物架构（相当于数据库设计）

每一项都写四件事：**产出方 / 消费方 / 自证字段 / 是否冻结**。

```mermaid
flowchart TB
    C1(contracts/**：条款、码表、版本身份、冻结清单 — 产出方=主 / 消费方=全层 / 自证=sha256+链条目 / 冻结=是)
    C2(profiles/index.json：能服务的版本 — 产出方=主 / 消费方=ProfileSpecs / 自证=索引键↔档案 minecraftVersion / 冻结=否)
    V1(libs/version-tables/<分区>/maps/：映射表 — 产出方=MojmapSrgTableMain 等 / 消费方=MappingLibrary、AccessTransformerResolver / 自证=sha256+rows+source / 冻结=否)
    V2(libs/version-tables/patched-member/：补丁后目标清单 — 产出方=scripts/at-patched-ledger.sh / 消费方=L4 装配通道核对 / 自证=patched.client.jar.sha256+rows.total / 冻结=否)
    V3(libs/maps/：1.20.1 的表 — 产出方=主 / 消费方=MappingTables / 自证=sha256+命名空间 / 冻结=是)
    R1(records/**：决策记录 — 产出方=各层 / 消费方=decision 校验器 / 自证=schema 指针 / 冻结=是)
    R2(运行期产物：host 索引 jar、unimute-report.json、at-surface 报表 — 产出方=HostIndexJarBuilder、HostLauncher / 消费方=验收 / 自证=generator.class.sha256+sha8 文件名 / 冻结=否)
    C1 --> C2 --> V1
    V1 --> R2
    V2 --> R2
    V3 --> R2
    R1 --> R2
```

## 4. 状态机（`LoadReport` 四态 + 冲突三档）

```mermaid
stateDiagram-v2
    [*] --> 装配
    装配 --> FULLY_EFFECTIVE: 零缺口
    装配 --> PARTIALLY_EFFECTIVE: 进了运行期、有缺口（未实现项，不算通过）
    装配 --> REFUSED: 没进运行期（按码归因）
    装配 --> UNKNOWN: 算不清（既不进分子，也不当通过）
    FULLY_EFFECTIVE --> 冲突三档
    冲突三档 --> APPLIED: 顺序叠加成功
    冲突三档 --> REFUSED_MINIMAL_WITNESS: 互斥且无法叠加（给最小见证）
    冲突三档 --> UNKNOWN_AT_RUNTIME: 试跑崩溃（首帧栈归因）
```

---

## 5. 版本线专章：分区 × 层

**每格给证据（`文件:行` 或码）；没有实现的一律写「未做」，不用形容词。**

| 层 | `lt-1.20.1` | `1.20.1`（基础基站） | `1.21.1` | `1.26.1` |
| --- | --- | --- | --- | --- |
| boot | 未做 | 已支持：`src/main/java/dev/unimute/boot/UnimuteEntry.java:42`、`BootMain.java:59` | 部分：只有 `boot/LaunchRequest.java:30` 这条接缝通道，无引导链 | 未做 |
| host | 未做 | 已支持：`host/HostLauncher.java:70`、`host/LoaderPipeline.java:54` | 部分：`HostClassLoader.java:96` 可跑，端到端未验（`docs/service-readiness-1.21.1.md` 记「身份表能答之前不选组」） | 未做 |
| inject | 未做 | 已支持：`inject/at/AccessTransformerEngine.java:40` | 部分：`inject/at/AccessTransformerParser.java:34` + 承载情况 395/395（`libs/version-tables/patched-member/patched-ledger-1.21.1.tsv`） | 未做 |
| convert | 未做 | 已支持：`convert/TargetVersion.java:33` | 未做：无 1.21.1 的转换判据 | 未做 |
| preflight | 未做 | 已支持：`preflight/host/HostIndexJarBuilder.java:64`、`MappingProfile.java:73` | 部分：`HostIndexJarBuilder` 已产出 1.21.1 索引（`host-jars.json` 两条声明）、`AccessTransformerResolver.java:36` 成套表已接 | 部分：符号表 26.3/26.4 在 `libs/version-tables/26.3-snapshot-2-mojmap-43673019.tsv.gz`，无宿主索引 |
| maps | 部分：只有编号线数据 `libs/version-tables/loader-versions.json`，无映射表 | 已支持：`libs/maps/manifest.json` 五张表（冻结） | 已支持：`libs/version-tables/1.21.1/maps/manifest.json` 三张表（sha `33d365d0`/`4273cfaa`/`a4bc5988`） | 部分：只有符号表，无映射表 |
| shim | 未做 | 已支持：`src/main/java/net/fabricmc/api/ClientModInitializer.java`、`net/minecraftforge/eventbus/api/Event.java` | 未做：1.21.1 的组件化/registry 改版未承载 | 未做 |

### 分区与表的落点

- `<分区>/{maps,at,patch,identity,shim}/`，共用放 `shared/`，分区只放差异；
- `<1.20.1` 那一档在文件系统里写作 **`lt-1.20.1`**（Windows 上 `<` 是非法目录名）；
- 1.20.1 的表仍在 `libs/maps`（冻结不变量：顶层只允许一张 `official-mojmap-intermediary-*.tiny`），
  读取时 `libs/maps` 作为**旧层**垫在叠层最底下，自证行会显示 `used=…,libs/maps`。

---

## 6. 层清单（与 `docs/architecture-map.json` 逐项一致）

| 层 id | 条目数 |
| --- | --- |
| boot | 3 |
| host | 6 |
| inject | 2 |
| convert | 1 |
| preflight | 13 |
| maps | 2 |
| shim | 2 |
| failure | 3 |
