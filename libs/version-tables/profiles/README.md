# 版本档案（profile）：先进数据，后进索引

`src/main/resources/dev/unimute/version/profiles/` 里的是**产品真能服务**的版本档案，`index.json` 只列它们
（`ProfileSpecs.supportedVersions()` 会拿来答「我们不支持这一版」）。这个目录里放的是**还没能服务**的档案：
数据照真实值写好、形状按同一套键，但**不进 classpath、不进索引**，因为把还不能服务的版本列进索引等于对玩家撒谎。

加一版的顺序固定：**写这里 → 补齐下面的缺口 → 把文件挪进 `resources/.../profiles/` 并在 `index.json` 加一行**。
第三步是唯一会改变「我们支持哪些版本」的动作。

## 现有

| 档案 | 状态 | 进索引还缺什么 |
| --- | --- | --- |
| `1.21.1.json` | 数据完整、形状可加载（`MappingProfile.load` 的全部不变量通过） | 见下 |
| `26.3-snapshot-2.json` | 去混淆版本声明旧命名空间制品（fabric→intermediary、forge/neoforge→srg），sources 指到 1.26.1 分区跨版本链表 | 还没进正式索引；见 `docs/26x-mod-name-chain.md` |
| `26.4.json` | 占位（去混淆版本，无客户端映射） | 该版本还没有符号表；`sources`/`formats` 为空是如实的，不是没填 |

### 26.x 跨版本链（`docs/26x-mod-name-chain.md`）

26.1 起没有 `intermediary`：旧命名空间制品到 26.x 官方名走「旧版本自己的映射表 + 两张 mojmap
符号表的跨版本证据」，产物在 `libs/version-tables/1.26.1/maps/`（1.20.1 与 1.21.1 两条链，
各 3 张 tiny v2 表），生成器 `tools/version-table/chain-to-official.py`，读者
`preflight/host/OfficialNameChain`。纯改名类的候选清单（待签字）在
`libs/version-tables/1.26.1/identity/renames-needing-signature.tsv`。

### `1.21.1.json` 的缺口（照实写，不许含糊）

1. **Fabric 那一路缺 intermediary 表**：档案现在只声明 `forge` / `neoforge` 两种制品格式（都是 `mojmap`）。
   Fabric 制品的类名是 intermediary（`class_xxxx`），没有 `official->intermediary` 这张表，任何 Fabric 模组
   到 1.21.1 都会投影到空。缺的是：1.21.1 的 intermediary tiny 表，以及把它接进 `sources`。
2. **宿主索引面**：`libs/version-tables/host-jars.json` 里 1.21.1 两个命名空间**各有一条**了
   （mojmap `1.21.1-52.1.20-mojmap-c5f39228.jar`、intermediary `client-intermediary-4c74a547.jar`，`#911` 起），
   所以「1.21.1 还没有宿主索引」这句已经不成立。仍缺的是**中继那条的输入**：它登记的
   `mapping.table=mojmap-intermediary-d858585c.tiny` 不在 `libs/maps/` 里（那里只有 1.20.1 的五张表），
   从仓里的输入复现不出来。清单已经用 `reproducible: no` + 原因把这件事写明了——那是**有意登记，不是缺陷**，
   别再当成新发现报一遍。另注：档案本身不引用 `host-jars.json`，索引有了也不等于这一版能服务（见下一节）。
3. **补丁面**：AT / 内联补丁目前是按 1.20.1 的类名写的，1.21.1 需要自己的一份。
4. **语料**：还没有一件 1.21.1 的真实制品跑通过，`xver` 的覆盖行在 1.21.1 上全是未验。

## 谁在读这份目录（先看这一节，别按「文件存在」推服务面）

- **读 `profiles/*.json` 的入口只有一个**：`preflight/version/ProfileSpecs`。它只读两处——classpath 上的
  `dev/unimute/version/profiles/index.json`，或 `-Dunimute.profiles.dir` 指定的目录。
  `libs/version-tables/profiles/` **不在 classpath 上**，`build.gradle` 对它零引用，**产品侧零读者**。
- 产品侧的消费者是 `MappingProfile.all()/supportedVersions()/requireForVersion()`
  （`MappingProfile.java:482/508/524`；`:579` 硬编码 `require("1.20.1")`）与
  `versions/Versions.loaderLines`（`Versions.java:87`）。
- 用例侧：`ProfileSpecsTest` 会造一份名为 `1.21.1.json` 的档案，但写进 `@TempDir`（源起 `26.4.json`），
  **不读本目录这份**。所以本目录的 `1.21.1.json` 今天没有任何读者——删了它、改坏它，都不会有测试红。
- **能改变「我们服务哪些版本」的动作只有一个**：往 `resources/dev/unimute/version/profiles/index.json` 加一行。
  两处守卫钉着「有了索引也不能服务」：`SecondVersionLineProfileTest#onlyServableVersionsAreListedInTheShippedIndex`
  与 `HostJarManifestTest#oneTwoOneOneHasBothNamespacesButStillIsNotServed`。

**这一节存在的理由**：下一个人看到 `1.21.1.json` 躺在这里，会以为它已经开始服务了。它不是——它只是数据。

## 数据依据（写档案时用的原文）

- Forge 编号线：`libs/version-tables/loader-versions.json`（Forge 官方 Maven `maven-metadata.xml` 派生，
  每行带 `range` 与 `observed.min/max`）。例：`1.21.1` 的 `range=[52.0.0,53.0.0)`、`observed.min=52.0.0`。
- 1.21.1 的符号表与来源指纹：`libs/version-tables/1.21.1-mojmap-058c9c6a.properties`
  （`source.client.jar.url`、`source.mappings.url`、两者的 sha1/sha256、26364 个库 jar 的旁表）。
- NeoForge 编号线：同一份谱系里 `21.1 → 1.21.1`（`47.1` 是 1.20.1 那条 Forge 分叉线）。
