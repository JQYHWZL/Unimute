# 26.x：模组名 → 官方名的映射链（没有 intermediary 之后）

> 结论先行：**26.1 起客户端 jar 不再混淆，26.x 没有 `intermediary`，也没有同版本的
> `client_mappings`。** 模组 jar 里残留的旧名字（`intermediary` / `srg` / `official`）要走到
> 26.x 官方名，只能走一条**跨版本**链：旧命名空间 → 旧版本 mojmap（旧版本自己的映射表）→
> 目标去混淆版本 mojmap（两张 mojmap 符号表按证据对上）。这条链已经实现并产出表；
> 1.20.1 与 1.21.1 两条旧版本链都在仓里，接线（`ModByteProjection` 目标可切、`MappingProfile`
> 允许去混淆版本声明旧命名空间制品）也已落地；仍缺 26.x 的宿主索引与旧版本目录级的接线。

## 1. 现状（2026-12-27 查得）

### 1.1 `libs/version-tables/1.26.1/`

最初是空分区目录（`at/ identity/ maps/ patch/ shim/` 各只有一个 `.gitkeep`）。
分区名 `1.26.1` 是 `VersionTableLayers.requireKnownPartition`
（`src/main/java/dev/unimute/preflight/host/VersionTableLayers.java:85`）认的四个分区之一
（`shared / lt-1.20.1 / 1.20.1 / 1.21.1 / 1.26.1`），代表 26.x 这一条线。
现在 `maps/` 里有两条旧版本链的 6 张表（见 §2.2），`identity/` 有一份待签字的改名候选清单（见 §3）。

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
  `tools/symtab/specs/26.3-snapshot-2.json` 也是 `namespace=official`、`remap.kind=identity`。
- 随仓**没有**任何 26.x 的 `*intermediary*` tiny 表（`libs/version-tables/1.21.1/maps/` 里有的是
  1.21.1 的；`libs/maps/` 里有的是 1.20.1 的）。

### 1.3 host 映射投影在 26.x 上缺哪一环（已修与仍缺）

原有投影全仓围着 `mojmap ↔ intermediary` 这一对转（`HostMemberProjection.fromMappings(...)`、
`ModProjectionTables`、`ModByteProjection` 的目标写死 `INTERMEDIARY`、`HostRemapTable` /
`HostIndexJarBuilder` 要 `official → intermediary`）。26.x 缺的环是：**没有 intermediary 时，
模组字节里的旧名字靠什么落到官方名**。

本次已修的两处接线：

- **`host/ModByteProjection` 的目标不再写死**：`projectionTarget()` 读
  `-Dunimute.projectionTarget=mojmap` / 环境变量 `UNIMUTE_PROJECTION_TARGET`（缺省 `intermediary`，
  只认这两个值）。角色判定、按对取投影表（先 `mojmap→目标`，再「第一列→目标」）、
  无表时的「需要投影」形态（目标为 mojmap 时认 intermediary 名）都跟着目标走；
  目标不是 intermediary 时不再走 `ModProjectionTables` 的 intermediary 成套装配
  （`installStartupMappings` 直接按单表/表列表装）。
- **`preflight/host/MappingProfile` 的去混淆档案规则放宽**：`clientMappings=absent` 的档案
  现在允许声明**非运行期命名空间**的制品（`artifactNamespaces` 中与 `runtimeNamespace` 不同的值），
  条件是该命名空间有一张以 `runtimeNamespace` 为目标的 `sources` 表、且 `runtimeRemap=required`；
  同命名空间 + identity + 带表的老拒法保持不变（既有用例语义未变）。
  新增数据档案 `libs/version-tables/profiles/26.3-snapshot-2.json`（fabric→intermediary、
  forge/neoforge→srg、runtime mojmap、`clientMappings=absent`、`runtimeRemap=required`、
  sources 指到 1.21.1 链的三张表）。

现在已补上的两处（2026-12-28）：

- **26.3-snapshot-2 宿主索引 jar**：`~/.capy/work/host-jar-263/26.3-snapshot-2-mojmap-712829c4.jar`
  （sha256 `712829c44b4dbcf5f57cf854d17472be38577178ed2b4ff99684772a33cc85c3`，7,862,969 字节，
  `index.classes=11028`）；清单登记在 `libs/version-tables/host-jars.json`。
  源 jar 是 `D:/Minecraft/meta/versions/26.3-snapshot-2/26.3-snapshot-2.jar`，sha256 与符号表自述一致
  （`df36db5e99d3d58d541af105d6066d6185fe841523a04955c8884521e86af59e`）。
  去混淆版本没有 `client_mappings`，索引生成走 identity 映射：
  `tools/version-table/identity-proguard.py` 从 26.3 mojmap 符号表现生
  `libs/version-tables/1.26.1/identity/26.3-snapshot-2-identity.proguard.txt`（11,726 行类头，
  sha256 `d662f55145983edcc28a82aa597f3e4017aac6becb646e6079f76d873fdb7b38`），
  再 `HostIndexJarMain <client.jar> mojmap <identity.proguard> <out-dir>`。
  `mapped.classes=0 / mapped.members=0`、`namespace=mojmap` 是正确读数（身份映射不该改任何名字）。
- **`HostMemberProjection` 接 `OfficialNameChain`**：
  `HostMemberProjection.fromChain(chain, sourceVersion, sourceNamespace)` 用链表的
  `<源>→mojmap` 与反向 `mojmap→<源>` 两对视图建双向成员投影（`run`/`projectClassTo`/成员坐标都走同一份表）。
  26.x 上的装配点用 `OfficialNameChain.load(mapsDir)` + `fromChain(...)` 即可，不再需要
  `mojmap ↔ intermediary` 那一对。

仍缺：

- `HostMemberProjection` 的现有装配点仍在读 `HostMemberProjection.fromMappings/join`（1.20.1/1.21.1 形态）——
  26.x 的分支要在装配点选 `fromChain`；`HostIndexJarMain` 的 `mojmap` 入口仍要求一个 ProGuard 文本
  （identity 文本由上面那个脚本生成，尚没做成 `identity` 关键字直通）。
- 26.1–26.4 的 mojmap 表不在仓（见 §4）；`ModProjectionTables` 仍按 `mojmap ↔ intermediary` 组表。

## 2. 这条链怎么映射

```
模组 jar 里的名字（按制品来源选源命名空间）
  ├─ intermediary   Fabric 制品：class_xxxx / method_xxxxx / field_xxxxx
  ├─ srg            Forge / NeoForge 制品：类名是 mojmap，成员是 m_/f_ 数字名
  └─ official       更老的制品：混淆名（旧版本 official 列）
        │
        │  第 1 跳：旧版本自己的映射表（同版本、现成事实）
        ▼
  旧版本 mojmap（1.20.1 或 1.21.1）
        │
        │  第 2 跳：跨版本对上（同名 / 挪包 / 同一成员形状；描述符先按类映射归一）
        ▼
  目标版本官方名（26.3-snapshot-2 mojmap）
```

- **源命名空间选哪套**：模组字节里写什么就是什么。Fabric 制品是 `intermediary`
  （`MappingProfile.artifactNamespaces` 的格式→命名空间映射原本就回答这个问题）；Forge/NeoForge 是
  类名 `mojmap` + 成员 `srg`；1.14.4 之前的混淆名是 `official`。
- **选哪个旧版本的链**：按制品声明的 MC 版本（1.20.1 的制品用 1.20.1 的链，1.21.1 的用 1.21.1 的链）。
  两张链的源命名空间相同，靠 `(sourceVersion, sourceNamespace)` 分开，不许串用。
- **双向**：产物 tiny v2 表头是 `<源> mojmap`，`HostNameMappings.NamespaceViews` 会同时建
  `<源>→mojmap` 与 `mojmap→<源>` 两对；`OfficialNameChain` 暴露
  `toOfficial` / `fromOfficial`、`memberToOfficial` / `memberFromOfficial` 各一对。
- **不猜**：目标侧对不上（缺失 / 歧义）的行**不进表**，查询返回空 Optional，而不是 identity 或近似名。

### 2.1 数据产物（内容寻址，可复算）

`libs/version-tables/1.26.1/maps/`（文件名 `<旧版本>-<源>-mojmap-<sha8>.tiny`）：

| 旧版本 | 表 | 行数 | 未映射 |
| --- | --- | --- | --- |
| 1.21.1 | `1.21.1-intermediary-mojmap-bacf0c93.tiny` (4.1 MB) | 7315 类 / 55887 成员 | 939 类 / 15486 成员 |
| 1.21.1 | `1.21.1-srg-mojmap-20e3dd8e.tiny` (6.4 MB) | 7329 类 / 81766 成员 | 940 类 / 21043 成员 |
| 1.21.1 | `1.21.1-official-mojmap-470ac28f.tiny` (2.4 MB) | 7315 类 / 55887 成员 | 939 类 / 15486 成员 |
| 1.20.1 | `1.20.1-intermediary-mojmap-b3743209.tiny` (3.2 MB) | 6202 类 / 44995 成员 | 1221 类 / 17367 成员 |
| 1.20.1 | `1.20.1-srg-mojmap-c8e97016.tiny` (4.3 MB) | 6214 类 / 55305 成员 | 1222 类 / 31668 成员 |
| 1.20.1 | `1.20.1-official-mojmap-fb12298b.tiny` (1.9 MB) | 6202 类 / 44995 成员 | 1221 类 / 17367 成员 |

每张表旁边有同名 `.properties`（输入文件与 sha256、行数、未映射数、证据分布、生成器 sha256），
以及 `manifest.json`（条目含 `file / sha256 / properties / version / sourceVersion / namespaces /
from / to / rows / source`；同一 `(sourceVersion, from)` 唯一，重新生成按这个键合并）。

### 2.2 复算

```bash
# 1.21.1 链
python tools/version-table/chain-to-official.py \
  --old-mojmap libs/version-tables/1.21.1-mojmap-058c9c6a.tsv.gz \
  --new-mojmap libs/version-tables/26.3-snapshot-2-mojmap-43673019.tsv.gz \
  --old-pairs libs/version-tables/1.21.1/maps/official-mojmap-intermediary-33d365d0.tiny \
  --old-srg   libs/version-tables/1.21.1/maps/mojmap-srg-4273cfaa.tiny \
  --out-dir   libs/version-tables/1.26.1/maps

# 1.20.1 链（同一脚本，旧版本自己的表来自 libs/maps/）
python tools/version-table/chain-to-official.py \
  --old-mojmap libs/version-tables/1.20.1-mojmap-fc1c18e0.tsv.gz \
  --new-mojmap libs/version-tables/26.3-snapshot-2-mojmap-43673019.tsv.gz \
  --old-pairs libs/maps/official-mojmap-intermediary-d725f882.tiny \
  --old-srg   libs/maps/mojmap-srg-780bea7c.tiny \
  --out-dir   libs/version-tables/1.26.1/maps

# 只重算并核对已落盘文件与 manifest 的 sha256（不写盘；对每条链分别跑一次）
python tools/version-table/chain-to-official.py ... --out-dir libs/version-tables/1.26.1/maps --check
```

生成器只读本地已入仓的输入，不联网；输入文件的 sha256 都记在 `.properties` 与 `manifest.json` 里。
同一个输入字节重复生成得到同一个内容指纹（文件名里的 8 位就是 tiny 文件字节 sha256 的前 8 位）。

### 2.3 读书（Java 侧）

`src/main/java/dev/unimute/preflight/host/OfficialNameChain.java`（新增，L3 面）：

```java
OfficialNameChain chain = OfficialNameChain.load(Path.of("libs/version-tables/1.26.1/maps"));
chain.sourceVersions();                                   // ["1.20.1", "1.21.1"]
chain.toOfficial("1.21.1", "intermediary", "net/minecraft/class_310");
//   -> Optional.of("net/minecraft/client/Minecraft")
chain.fromOfficial("1.21.1", "intermediary", "net/minecraft/client/Minecraft");
//   -> Optional.of("net/minecraft/class_310")
chain.memberToOfficial("1.21.1", "intermediary", "net/minecraft/class_310", "method_1550", "()V", METHOD);
```

- 读 `manifest.json`，按条目核 sha256 与表头命名空间（`from/to` 必须与 manifest 一致，目标必须是
  `mojmap`），不符直接抛（不降级成「表不存在」）。
- 源 `(旧版本, 命名空间)` 不在链里时抛 `IllegalArgumentException`（说明本链覆盖哪些源），
  不同旧版本的表不串用，不猜、不 identity 放行。
- 成员查询要求「owner + 名字 + 描述符」（描述符写源命名空间那一版）。正反查询都走
  `HostNameMappings.NamespaceViews` 的同一对表，不存第二份名字。
- 用例：`src/test/java/dev/unimute/preflight/host/OfficialNameChainTest.java`（双向、多旧版本隔离、
  未知源拒、指纹不符拒）。

### 2.4 跨版本证据档位与本次读数

第 2 跳（旧 mojmap → 26.3-snapshot-2 mojmap）只有三种证据（与 `preflight/version/Renames` 同口径）：

| 证据 | 规则 | 1.21.1 读数（全命名域） | 1.20.1 读数 |
| --- | --- | --- | --- |
| `identity` | 类名两版都有 | 6729 类 | 5624 类 |
| `moved_simple_name` | 旧类在目标不存在，但「简单名相同、包不同」且目标侧唯一 | 575 类 | 577 类 |
| `same_member_surface` | 成员描述符多重集完全相同（≥4 个成员）且目标侧唯一 | 32 类 | 13 类 |
| `ambiguous` | 多候选：不判 | 17 类 | 22 类 |
| `absent` | 无证据/不上 | 916 类 | 1200 类 |

成员（旧 owner 已对上类后，描述符先按类映射归一到目标版）：

- 1.21.1：`identity` 77748、`renamed_by_descriptor` 4231、`ambiguous` 4685、`absent` 16200。
- 1.20.1：`identity` 51980、`renamed_by_descriptor` 9023、`ambiguous` 7304、`absent` 18666。

已知的典型缺口：`net/minecraft/resources/ResourceLocation`（1.21.1）→
`net/minecraft/resources/Identifier`（26.3）是**纯改名**（简单名不同、成员数 47→50，表面证据不成立），
所以 `class_2960` 不在表里——这类行没有结构证据，**不许猜**，见 §3.2 的签字清单。

## 3. 这版缺什么（按优先级）

1. **26.x 装配点还没切到 `fromChain`**：`HostMemberProjection` 已提供 `fromChain`，但现有装配点
   （`LoaderMain` 等）仍按版本走 `fromMappings/join`（`mojmap ↔ intermediary`）；26.x 要实现服务面还得在
   装配点接 `OfficialNameChain`。
2. **26.4 及 26.1/26.2/26.3 的 mojmap 表不在仓**（详见 §4）：manifest 登记了它们但文件 `absent`
   （随仓只有 26.3-snapshot-2 一张）。链的目标版本实际是 `26.3-snapshot-2`，`26.4`
   需重新用它的表跑一次生成器。
3. **`official` 源只覆盖 1.20.1 / 1.21.1 的混淆名**：更老版本（1.13–1.14.3）的 `obf` 表只有类行、
   成员级不可判（见 `libs/version-tables/README.md`），这一段在 26.x 上同样缺成员级；
   中间版本（1.19.4 等）没有入仓的 tiny 映射表，本脚本的 `--old-pairs/--old-srg` 也就没有输入。
4. **纯改名类需要签字**：见 §3.2。

### 3.1 本次放宽的 MappingProfile 规则（要点）

`clientMappings=absent` 的档案分两种：

- 只声明同运行期命名空间的制品（占位档案/未来纯 mojmap 制品）：沿用旧规则——`runtimeRemap` 必须是
  `identity`、`sources` 必须为空、`assertProjectionAllowed()` 仍抛。
- 声明了“旧命名空间”的制品（26.x 的 fabric→intermediary / forge、neoforge→srg）：`runtimeRemap` 必须是
  `required`，每个非运行期命名空间都要有一张以运行期命名空间为目标的 `sources` 表；
  不满足就带原因拒（不静默当 identity）。因此既有用例（`MappingProfileClientMappingsTest` 的
  absent + required 拒、absent + sources 拒、`assertProjectionAllowed` 拒）语义不变。

### 3.2 需要人签字的改名表（只列候选，不猜）

`tools/version-table/renames-needing-signature.py` 把「absent 且有成员名重合候选」的旧类列出来：

```bash
python tools/version-table/renames-needing-signature.py \
  --old libs/version-tables/1.21.1-mojmap-058c9c6a.tsv.gz \
  --old libs/version-tables/1.20.1-mojmap-fc1c18e0.tsv.gz \
  --new libs/version-tables/26.3-snapshot-2-mojmap-43673019.tsv.gz \
  --out libs/version-tables/1.26.1/identity/renames-needing-signature.tsv
```

产物 `libs/version-tables/1.26.1/identity/renames-needing-signature.tsv`（4703 行候选，按旧版本分列）：

| 列 | 含义 |
| --- | --- |
| `source_version` | 旧版本（1.20.1 / 1.21.1） |
| `old_class` / `old_members` | 旧类名与它声明的成员数 |
| `candidate_class` / `candidate_members` | 候选目标类（旧表里没有、目标表新增且成员覆盖 full） |
| `shared_names` / `score` | 成员（种类+简单名）多重集重合计 / 重合度（≥0.5 才列入，最多 3 个候选） |
| `note` | 固定 `candidate-only:needs-human-signature`：清单只供人审阅，**不是映射表** |

首行示例（1.21.1）：

```
1.21.1  net/minecraft/resources/ResourceLocation  47  net/minecraft/resources/Identifier  50  46  0.920  candidate-only:needs-human-signature
```

候选只是给签字人排疑的线索（同名/近形/成员重合），未签字的行**不许**被当作映射写进任何表。
`--check` 会重算并核对落盘内容是否过期。


## 4. 26.1 / 26.1.1 / 26.1.2 / 26.2 / 26.3 / 26.4 的 mojmap 表：仓里缺什么

`libs/version-tables/manifest.json` 里 26.x 的条目都在（含 sha256、类/成员数、源 jar sha256），
但**随仓实际只有 `26.3-snapshot-2-mojmap-43673019.tsv.gz` 一张**。其余六张 `absent`：

| 版本 | manifest 登记的路径 | 登记 sha256（前 12 位） | 登记行数 | 缺什么 |
| --- | --- | --- | --- | --- |
| 26.1 | `26.1-mojmap-0efbf29e.tsv.gz` | `0efbf29e4979` | 177659 | 表文件不在仓（`not-shipped`） |
| 26.1.1 | `26.1-mojmap-0efbf29e.tsv.gz`（与 26.1 同表） | `0efbf29e4979` | 177659 | 同上 |
| 26.1.2 | `26.1.2-mojmap-d6dd03b2.tsv.gz` | `d6dd03b24420` | 177661 | 同上 |
| 26.2 | `26.2-mojmap-29072678.tsv.gz` | `29072678991f` | 186433 | 同上 |
| 26.3 | `26.3-mojmap-e102f17a.tsv.gz` | `e102f17a7791` | 193485 | 同上 |
| 26.4 | `26.4-mojmap-3fea2e11.tsv.gz` | `3fea2e1123ac` | 199638 | 不在仓（manifest 的 absent 指向 `.gitignore:25-28` 的大文件规则 + 只发 26.3 一张） |

每一条都有官方的客户端 jar sha256（`source.client.jar.sha256`）与 `source.mappings.format=identity`：
26.x 是去混淆版本，**不需要任何映射表**，表本身只是「这一版有哪些符号」的清单。

要补一张表（以 26.4 为例）：

1. 按 `tools/version-table/sources.json` 里的官方 URL + sha1 取回客户端 jar（下载物不进仓库）；
2. `python tools/version-table/gen.py ...`（或 `build-all.py --versions 26.4`）从 jar 现生
   `26.4-mojmap-<sha8>.tsv.gz` 与 `.properties`，放进 `libs/version-tables/`；
3. 用同一脚本把链重新生成一次（`--new-mojmap libs/version-tables/26.4-mojmap-*.tsv.gz`），
   得到新的 `<旧版本>-<源>-mojmap-<sha8>.tiny`（生成器会按 `(sourceVersion, from)` 合并 manifest）；
4. 需要 26.4 的宿主索引时，重复 §1.3 的 identity 映射 + `HostIndexJarMain` 流程，并在
   `host-jars.json` 增一条 `version=26.4 / namespace=mojmap`。

在表不在仓期间：**26.4 及 26.1–26.3 的正常量版本没有可用的 mojmap 符号表**，
链的目标只能是 `26.3-snapshot-2`；`libs/version-tables/1.26.1/identity/renames-needing-signature.tsv`
与宿主索引也都只对 26.3-snapshot-2 成立。
