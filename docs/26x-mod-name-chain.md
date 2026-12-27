# 26.x：模组名 → 官方名的映射链（没有 intermediary 之后）

> 结论先行：**26.1 起客户端 jar 不再混淆，26.x 没有 `intermediary`，也没有同版本的
> `client_mappings`。** 模组 jar 里残留的旧名字（`intermediary` / `srg` / `official`）要走到
> 26.x 官方名，只能走一条**跨版本**链：旧命名空间 → 旧版本 mojmap（旧版本自己的映射表）→
> 目标去混淆版本 mojmap（两张 mojmap 符号表按证据对上）。这条链已经实现并产出表；
> 缺的是 26.x 的宿主索引与 `ModByteProjection` / `MappingProfile` 侧的接线（见文末「缺什么」）。

## 1. 现状（2026-12-27 查得）

### 1.1 `libs/version-tables/1.26.1/`

**空分区目录**：只有 `at/ identity/ maps/ patch/ shim/` 五个子目录各带一个 `.gitkeep`，
没有任何表。分区名 `1.26.1` 是 `VersionTableLayers.requireKnownPartition`
（`src/main/java/dev/unimute/preflight/host/VersionTableLayers.java:85`）认的四个分区之一
（`shared / lt-1.20.1 / 1.20.1 / 1.21.1 / 1.26.1`），代表 26.x 这一条线。
写入前 `maps/` 里没有 `manifest.json`、没有 `*.tiny`。

### 1.2 `26.3-snapshot-2` 的表形态：只有 mojmap，没有 intermediary

`libs/version-tables/26.3-snapshot-2-mojmap-43673019.properties` 原文：

```
version=26.3-snapshot-2
namespace=mojmap
rows=187696
classes=41999
members=145697
coverage=net/minecraft/
hierarchy=true
source.mappings=-
source.mappings.format=identity
source.client.jar=26.3-snapshot-2.jar
source.classes.mapped=0
source.classes.identity=11028
source.members.mapped=0
source.members.identity=145697
```

- 版本表的命名空间是 `mojmap`，来源是 `identity`（jar 里的名字本来就是官方名），
  **没有 `official`（混淆）列，也没有 `intermediary` 列**。
- `libs/version-tables/manifest.json` 里 26.1 / 26.1.1 / 26.1.2 / 26.2 / 26.3 / 26.4 的条目
  全是 `namespace=mojmap`、`source.mappings.format=identity`；**随仓实际存在的 26.x 表只有
  `26.3-snapshot-2-mojmap-43673019.tsv.gz` 一张**（其余条目 `absent`）。
- `libs/version-tables/build-report.json` 逐版本记 `authority: official, members: true`。
  `docs/symtab` 的 26.3-snapshot-2 spec 也是 `namespace=official`、`remap.kind=identity`。
- 随仓**没有**任何 26.x 的 `*intermediary*` tiny 表（`libs/version-tables/1.21.1/maps/` 里有，
  那是 1.21.1 的；`libs/maps/` 里有的是 1.20.1 的）。
- `libs/version-tables/profiles/26.4.json` 是占位档案：`runtimeRemap: identity`、
  `clientMappings: absent`、`sources: {}`、`formats: {}`、`artifactNamespaces: {}`。
  `MappingProfile.requireAbsentMappings` 还钉着一条不变量：`clientMappings=absent` 时
  **所有声明的制品命名空间都必须等于运行期命名空间**（即只允许 `mojmap`），
  所以这份档案无法声明「旧命名空间的制品也要能被这一版接住」——这是数据模型层面的缺口。

### 1.3 host 映射投影在 26.x 上缺哪一环

现有投影全仓围着 `mojmap ↔ intermediary` 这一对转：

| 位置 | 现状 | 26.x 的问题 |
| --- | --- | --- |
| `preflight/host/HostMemberProjection` | `fromMappings(mojmapMappings, intermediaryMappings)`、`join(mojmapSide, intermediarySide)`；`BUNDLED_TABLE_PREFIX = "official-mojmap-intermediary-"` | 26.x 没有 intermediary 一侧；没有表可 `join` |
| `preflight/host/ModProjectionTables` | 成套找 `mojmap→intermediary`、`srg→intermediary`、`mojmap→srg` | 同上，没有源表 |
| `host/ModByteProjection` | 投影目标写死 `INTERMEDIARY`（`Role.PROJECTION`、`parseTable` 的 `PROJECTION -> INTERMEDIARY`） | 26.x 运行期命名空间是 `mojmap`；它既没有可用的 intermediary 表，也不接受「目标是官方名」 |
| `preflight/host/HostRemapTable` / `HostIndexJarBuilder` | 构造期要 `official → intermediary` 表给宿主 jar 重映射 | 26.x 宿主 jar 本来就带官方名，无需重映射；但也没有 26.x 的宿主索引 jar（`libs/version-tables/host-jars.json` 只有 1.21.1 的两条） |
| `HostNameMappings.fromTinyV2AllPairs` | 支持任意命名空间对（正反两向都有） | **缺的是数据**：没有一张「旧命名空间 → 26.x 官方名」的表 |

一句话：**26.x 的缺环不是「再补一张 mojmap↔intermediary」，而是「没有 intermediary 时，
模组字节里的旧名字要靠什么落到官方名」。** 上游不提供 26.x 的 intermediary，同版本对照表造不出来；
唯一有事实依据的来源是旧版本自己的映射表（1.21.1 是最后一个有 intermediary 的版本）加上
两张 mojmap 符号表的跨版本对上。

## 2. 这条链怎么映射

```
模组 jar 里的名字（按制品来源选源命名空间）
  ├─ intermediary   Fabric 制品：class_xxxx / method_xxxxx / field_xxxxx
  ├─ srg            Forge / NeoForge 制品：类名是 mojmap，成员是 m_/f_ 数字名
  └─ official       更老的制品：混淆名（1.21.1 official 列）
        │
        │  第 1 跳：旧版本自己的映射表（同版本、现成事实）
        ▼
  旧版本 mojmap（1.21.1）
        │
        │  第 2 跳：跨版本对上（同名 / 挪包 / 同一成员形状；描述符先按类映射归一）
        ▼
  目标版本官方名（26.3-snapshot-2 mojmap）
```

- **源命名空间选哪套**：模组字节里写什么就是什么。Fabric 制品是 `intermediary`
  （`MappingProfile.artifactNamespaces` 的格式→命名空间映射原本就回答这个问题）；Forge/NeoForge 是
  类名 `mojmap` + 成员 `srg`；1.14.4 之前的混淆名是 `official`。
- **双向**：产物 tiny v2 表头是 `<源> mojmap`，`HostNameMappings.NamespaceViews` 会同时建
  `<源>→mojmap` 与 `mojmap→<源>` 两对；`OfficialNameChain` 暴露
  `toOfficial` / `fromOfficial`、`memberToOfficial` / `memberFromOfficial` 各一对。
- **不猜**：目标侧对不上（缺失 / 歧义）的行**不进表**，查询返回空 Optional，而不是 identity 或近似名。

### 2.1 数据产物（内容寻址，可复算）

`libs/version-tables/1.26.1/maps/`：

| 文件 | 源命名空间 | 行数 | 说明 |
| --- | --- | --- | --- |
| `intermediary-mojmap-bacf0c93.tiny` (4.3 MB) | `intermediary` | 7315 类 / 55887 成员 | Fabric 制品用 |
| `srg-mojmap-20e3dd8e.tiny` (6.8 MB) | `srg` | 7329 类 / 81766 成员 | Forge/NeoForge 制品用 |
| `official-mojmap-470ac28f.tiny` (2.6 MB) | `official` | 7315 类 / 55887 成员 | 老混淆名用 |

每张表旁边有同名 `.properties`（输入文件与 sha256、行数、未映射数、证据分布、生成器 sha256），
以及 `manifest.json`（格式与 `libs/version-tables/1.21.1/maps/manifest.json` 同族：`file / sha256 /
properties / version / sourceVersion / namespaces / from / to / rows / source`）。

### 2.2 复算

```bash
python tools/version-table/chain-to-official.py \
  --old-mojmap libs/version-tables/1.21.1-mojmap-058c9c6a.tsv.gz \
  --new-mojmap libs/version-tables/26.3-snapshot-2-mojmap-43673019.tsv.gz \
  --old-pairs libs/version-tables/1.21.1/maps/official-mojmap-intermediary-33d365d0.tiny \
  --old-srg   libs/version-tables/1.21.1/maps/mojmap-srg-4273cfaa.tiny \
  --out-dir   libs/version-tables/1.26.1/maps

# 只重算并核对已落盘文件与 manifest 的 sha256（不写盘）
python tools/version-table/chain-to-official.py ... --out-dir libs/version-tables/1.26.1/maps --check
```

生成器只读本地已入仓的输入，不联网；输入文件的 sha256 都记在 `.properties` 与 `manifest.json` 里。
同一个输入字节重复生成得到同一个内容指纹（文件名里的 8 位就是 tiny 文件字节 sha256 的前 8 位）。

### 2.3 读书（Java 侧）

`src/main/java/dev/unimute/preflight/host/OfficialNameChain.java`（新增，L3 面）：

```java
OfficialNameChain chain = OfficialNameChain.load(Path.of("libs/version-tables/1.26.1/maps"));
chain.toOfficial("intermediary", "net/minecraft/class_310");   // -> Optional.of("net/minecraft/client/Minecraft")
chain.fromOfficial("intermediary", "net/minecraft/client/Minecraft"); // -> Optional.of("net/minecraft/class_310")
chain.memberToOfficial("intermediary", "net/minecraft/class_310", "method_1550", "()V", METHOD);
```

- 读 `manifest.json`，按条目核 sha256 与表头命名空间（`from/to` 必须与 manifest 一致，目标必须是
  `mojmap`），不符直接抛（不降级成「表不存在」）。
- 源命名空间不在表里时抛 `IllegalArgumentException`（说明本链覆盖哪些源），不猜、不 identity 放行。
- 成员查询要求「owner + 名字 + 描述符」（描述符写源命名空间那一版）。正反查询都走
  `HostNameMappings.NamespaceViews` 的同一对表，不存第二份名字。
- 用例：`src/test/java/dev/unimute/preflight/host/OfficialNameChainTest.java`（双向、未知源拒、
  指纹不符拒）。

### 2.4 跨版本证据档位与本次读数

第 2 跳（1.21.1 mojmap → 26.3-snapshot-2 mojmap）只有三种证据（与 `preflight/version/Renames` 同口径）：

| 证据 | 规则 | 读数（全命名域） |
| --- | --- | --- |
| `identity` | 类名两版都有 | 6729 类 |
| `moved_simple_name` | 旧类在目标不存在，但「简单名相同、包不同」且目标侧唯一 | 575 类 |
| `same_member_surface` | 成员描述符多重集完全相同（≥4 个成员）且目标侧唯一 | 32 类 |
| `ambiguous` | 多候选：不判 | 17 类 |
| `absent` | 无证据/不上 | 916 类 |

成员（旧 owner 已对上类后，描述符先按类映射归一到目标版）：`identity` 77748、`renamed_by_descriptor`
4231（同描述符唯一候选）、`ambiguous` 4685、`absent` 16200。

落到产物行数：

- `intermediary` / `official`：7315 / 8254 个旧类有目标（88.6%），55887 个成员行；
  未映射 939 类 / 15486 成员行。
- `srg`：7329 类，81766 成员行；未映射 940 类 / 21043 成员行。

已知的典型缺口：`net/minecraft/resources/ResourceLocation`（1.21.1）→
`net/minecraft/resources/Identifier`（26.3）是**纯改名**（简单名不同、成员数 47→50，表面证据不成立），
所以 `class_2960` 不在表里——这类行没有结构证据，**不许猜**，应等一份签字改名表。

## 3. 这版缺什么（按优先级）

1. **26.x 的接线还没做**：`ModByteProjection` 仍把投影目标写死成 `intermediary`；
   `HostMemberProjection` / `ModProjectionTables` 仍要求 `mojmap↔intermediary` 对；
   `MappingProfile` 的 `clientMappings=absent` 档案不许声明非 `mojmap` 的 `artifactNamespaces`。
   在接线完成前，26.x 的模组字节还走不到这条链（表与读者已就绪）。
2. **26.x 的宿主索引没有**（`host-jars.json` 只有 1.21.1 的两条；`known-gaps` 也记着
   `26.1 / 26.3-snapshot-2 无宿主 jar`）。去混淆版本的宿主索引本可以直接用官方名，
   但目前没有产物。
3. **只有 1.21.1 → 26.3-snapshot-2 这一条**：1.20.1 及更早的旧命名空间还没有产出
   （同一生成器可接受 `1.20.1` 的 `libs/maps/*` 输入，但 1.20.1 mojmap → 26.3 mojmap 的
   跨版本证据尚未生成，且 1.26.1 分区 manifest 一行只登记一个 `sourceVersion`）。
4. **26.4 及 26.1/26.2/26.3 的 mojmap 表不在仓**：manifest 登记了它们但文件 `absent`
   （随仓只有 26.3-snapshot-2 一张）。链的目标版本实际是 `26.3-snapshot-2`，`26.4`
   需重新用它的表跑一次生成器。
5. **纯改名类**（如 `ResourceLocation` → `Identifier`）无结构证据、不入表（见 2.4）；
   需要一份（或有签字的）跨版本改名表来补，不能靠猜。
6. **`official` 源只覆盖 1.21.1 的混淆名**：更老版本（1.13–1.14.3）的 `obf` 表只有类行、
   成员级不可判（见 `libs/version-tables/README.md`），这一段在 26.x 上同样缺成员级。
