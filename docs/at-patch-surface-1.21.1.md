# 1.21.1 的 AT / inline patch 承载情况

一句话：**1.21.1 上「放宽可见性」这件事我们只承载得了一半**——AT 能承载的那一半（原版字节里已有的目标）
可以靠 define 前改 access 位做到；另一半（Forge 二进制补丁加到原版类上的成员与类）AT 打不到，
必须由我们自己的装配通道补。这张表把两半分开数清，并且每条不能承载的行都带码。

本文只讲**承载情况**，不改变「我们不服务 1.21.1」这个事实：`profiles/index.json` 仍只有 1.20.1 一条，
`supportedVersions()` 仍只答 1.20.1（守卫在 `SecondVersionLineProfileTest#onlyServableVersionsAreListedInTheShippedIndex`
与 `HostJarManifestTest#oneTwoOneOneHasBothNamespacesButStillIsNotServed` 两处）。这张表是**服务化之前必须先有的那张表**，
不是「1.21.1 能跑了」的宣告。

## 一、三条通道，不许折成一条

| 通道 | 能承载什么 | 不能承载什么 | 结局 |
| --- | --- | --- | --- |
| AT（名字投影 + define 前改 access 位） | 目标在**原版字节**里存在，且 cfg 写的名字翻得到 intermediary | 名字翻不过去（我们表缺行）；目标只在补丁后字节里 | 前者 `ACCESS_TRANSFORMER_UNRESOLVED`，后者 `ACCESS_TRANSFORMER_TARGET_ABSENT` |
| 装配（我们的 patched-member 通道） | 补丁加到原版类上的成员 / 补丁新增的类 | 补丁放宽的 access 位（那是 AT 的活，装配不需要重复做） | 见 `docs/` 里装配通道那一份 |
| 不承载（模组缺陷） | — | cfg 语法不成形 | `MOD_DEFECT`（唯一登记点 `AccessTransformerParser.Defect#CODE`） |

**为什么必须三通道**：「名字翻不过去」是我们的未实现项，「只在补丁后存在」是通道问题，
「cfg 写坏」是模组的问题。三者的修法完全不同，并成一个数就只能得出「有多少条不行」，
而那正是本仓记过的坏报表形态（数量下降但性质变坏被读成好转）。

## 二、判据：一条 cfg 行怎么判

1. **先判名字，再判字节**。反过来的话，「我们表里缺这一行」会表现成「模组要的成员不存在」，责任就落到模组头上了。
2. 名字这一跳**走运行期同一个解析器**（`AccessTransformerResolver`），承载情况不另写一份判据——
   承载情况说「能承载」而运行期翻不过去，是最坏的一种不一致（表上写着能用，玩家装上去全撞 `IllegalAccessError`）。
   构造器 `Mixin#<init>`、未混淆类的 identity 这两条特例都在那个解析器里，自己判会把 `PotionBrewing$Mix <init>`
   误记成表缺行。
3. 字节这一跳**两侧都查**（原版、补丁后）：查不到原版但查得到补丁后 = `PATCHED_ONLY_*`；
   两侧都没有 = `ABSENT_EVERYWHERE`（版本差或目标写错）。
4. 方法不带描述符是合法写法（上游规范），但**同名多个时不许替模组挑**：记 `NEEDS_DESCRIPTOR` 并列出全部候选。
   同名校验**按种类分开**——字段 `count` 与方法 `count()` 是两个成员，数在一起会把好输入判坏。

## 三、1.21.1 的实测读数

输入（每一份都带 sha256，产物自述里逐条落）：

| 输入 | 文件 | sha256 | 规模 |
| --- | --- | --- | --- |
| 原版客户端（mojmap 名） | `client-1.21.1-official.jar` | `c92f9b0826c9d4d3…` | 8269 类 |
| 补丁后客户端（Forge 52.1.20） | `forge-1.21.1-52.1.20-client.jar` | `e3e35f69c16ee916…` | 8278 类 |
| 投影表 | `mojmap-intermediary-d858585c.tiny` | `d858585c9ba8daaa…` | 8254 类 / 76989 成员行 |
| AT 测试模组集合（3 件真实 1.21.1 模组） | `jei-1.21.1-neoforge`（34 条）、`jade`（57 条）、`cloth-config-15.0.140-neoforge`（3 条） | `22b98e53…` / `1c0cf009…` / `f31eecd7…` | 94 条规则 / 0 条语法坏行 |

读数（`at-surface-1.21.1-*.tsv`）：

| 类别（`kind`） | 判决 | 码 | 性质 | 条数 |
| --- | --- | --- | --- | --- |
| `AT_CLASS` / `AT_FIELD` / `AT_METHOD` | `CARRIED` | — | `VANILLA_PRESENT` | **94**（类级 6 / 字段 66 / 方法 22） |
| `AT_*` | `NOT_CARRIED` | 任意 | 任意 | **0** |
| `PATCHED_CLASS` | `NOT_CARRIED` | `ACCESS_TRANSFORMER_TARGET_ABSENT` | `PATCHED_ONLY_CLASS` | 11 |
| `PATCHED_MEMBER` | `NOT_CARRIED` | `ACCESS_TRANSFORMER_TARGET_ABSENT` | `PATCHED_ONLY_MEMBER` | 1591 |
| `PATCHED_CLASS_ACCESS` + `PATCHED_MEMBER_ACCESS` | `CARRIED` | — | `ACCESS_WIDENED_PATCHED` | 569（类 30 / 成员 539） |

产物：`at-surface-1.21.1-9da9e5a9.tsv`，sha256 `9da9e5a91dc372b1a50597ca5cefabc5a9353af5a5b57ef2ade0a388a7730524`，
2265 行（其中补丁阶段 2171 行），`at.lines=94`、`nested.skipped=0`、生成器指纹
`generator.class.sha256=f9ffbd0d28170080…`。

**94 条真实 AT 一条都没被拒**——这是这张表的误杀范围：三种写法（类级、裸字段名、带描述符的方法）
在三件真实 1.21.1 模组上全部承载。补丁阶段那 1602 条（11 类 + 1591 成员）不是「模组的模组写错了」，
而是「AT 这条通道打不到它们」：它们要么走装配通道，要么就是我们还没补的部分。
569 条补丁放宽的访问位则相反——**AT 能承载**，照原版字节 define 前自己改位即可，
所以它们不该被统计成缺口。

**命名空间覆盖率 1.0000**（表里 8254 行 mojmap 类名，客户端 jar 命中 8254 行）。这个数不是装饰：
它的另一半是 0.0000——Mojang 原始 `client.jar` 是混淆名（`a.class`），给的若是那一份，
每一条 AT 都会变成「字节里没有」，看起来就像「1.21.1 的 AT 全都打不到」。

## 四、两次真实的错法（都是我们自己的判据，不是模组）

1. **命名空间喂错 → 一整片假缺口。** 第一次跑用 `D:/Minecraft/meta/versions/1.21.1-52.1.20/1.21.1-52.1.20.jar`
   当原版侧，它 8269 个类全是混淆名，于是 `PATCHED_ONLY_CLASS=8258`——读起来像「补丁给每个类都加了一份」。
   现在工具自己量覆盖率，低于 0.5 直接带 `HOST_INDEX_PROVENANCE_MISMATCH` 拒，不许算出一张全 `NOT_CARRIED` 的表。
2. **构造器被当成表缺行。** 早先的名字判据自己查表，把 `PotionBrewing$Mix <init>(…)V` 判成
   「表里没有对照」——上层映射从不改名构造器。改成走运行期解析器后消失。

两条都在用例里钉住了方向：能承载的三种写法（类级/字段/带描述符的方法）各一条，
该拒的三种（只在补丁后/表缺行/语法坏）各一条，外加「表字节不是清单那份」的带码拒绝。

## 五、这一步还不能回答什么（如实登记）

- **Forge 52.1.20 自带的 widening 集没有随仓**：`src/main/resources/dev/unimute/host/at/index.txt` 里只有
  `forge-47.4.28.cfg`。这一格缺数据的后果**不是**一条 `ACCESS_TRANSFORMER_SOURCE_MISSING`，见 §八。
- **嵌套 jar 里的 AT 没读**：本次三件输入 `nested.skipped=0`；真有 JiJ 时会计数并进自述
  （`source.at.nested.skipped`），不静默。要读嵌套，得先把嵌套也在模组文件里的条目扫进来。
- **补丁阶段只按「原版 vs 补丁后」两份客户端量**：它回答「模组假设存在的成员在原版里有没有」，
  不回答「我们装配通道已经补到哪一步」——后者归装配通道的清单。
- **本工具只装 `mojmap → intermediary` 一张表**：SRG 名的规则（`m_10595_` 这类）一律落 `TABLE_GAP`。
  运行期解析器同时装 `srg → intermediary`，所以「表翻不过去」这一栏在补齐 SRG 表之前，
  不能直接读成「这个版本的规则全都失效」。

## 六、复现

```bash
CP="build/classes/java/main:$(ls ~/.gradle/caches/modules-2/files-2.1/org.ow2.asm/asm/9.11.1/*/asm-9.11.1.jar)"
CP="$CP:$(ls ~/.gradle/caches/modules-2/files-2.1/com.fasterxml.jackson.core/*/2.23*/*/*.jar | tr '\n' ':')"

java -cp "$CP" dev.unimute.preflight.host.AccessTransformerSurfaceMain \
  --version 1.21.1 \
  --client  ~/.capy/work/client-libs-flat/client-1.21.1-official.jar \
  --patched ~/.capy/work/client-libs-flat/forge-1.21.1-52.1.20-client.jar \
  --table   ~/.capy/work/vt/maps-1.21.1/mojmap-intermediary-d858585c.tiny \
  --at      ~/.capy/work/xv121/jei-1.21.1-neoforge-19.76.1.484.jar \
  --at      ~/.capy/work/xv121/jade.jar \
  --at      ~/.capy/work/xv121/cloth-config-15.0.140-neoforge.jar \
  --out     ~/.capy/work/at-surface-1211
```

产物按内容寻址：`at-surface-<版本>-<sha8>.tsv` + 同名 `.properties`。自述里有每个输入的
名字与 sha256、各类计数、生成者类指纹（`generator.class.sha256`）与跳过计数；
**自述与文件对不上就没有意义**，所以表与自述由同一次调用写出。

`--table` 不给时按版本问 `MappingLibrary`（语义清单 `libs/maps/manifest.json`）；给了路径就核内容：
文件名是清单登记那份、字节不是 → `MAPPING_TABLE_SHA_MISMATCH` 拒绝，不许拿过期表当基准。

## 七、列的含义

| 列 | 取值 | 读法 |
| --- | --- | --- |
| `kind` | `AT_CLASS` / `AT_FIELD` / `AT_METHOD` / `AT_DEFECT` / `PATCHED_CLASS` / `PATCHED_CLASS_ACCESS` / `PATCHED_MEMBER` / `PATCHED_MEMBER_ACCESS` | 这一行是 AT 规则还是补丁阶段事实 |
| `verdict` | `CARRIED` / `NOT_CARRIED` | 能不能承载 |
| `code` | 上面那几个码，`CARRIED` 时为空 | 不能承载时带哪个码（汇总用） |
| `nature` | `VANILLA_PRESENT` / `PATCHED_ONLY_CLASS` / `PATCHED_ONLY_MEMBER` / `ABSENT_EVERYWHERE` / `NEEDS_DESCRIPTOR` / `TABLE_GAP` / `MALFORMED` / `ACCESS_WIDENED_PATCHED` | 性质（与条数分两栏） |
| `subject` | 目标（`类#成员+描述符`） | 复核用 |
| `intermediary` | 投影后的宿主坐标 | 「翻到哪了」 |
| `written` | cfg 原文行 | 拒绝时贴原文 |
| `origin` | 哪个 jar 的哪份 cfg / `patched-jar` | 追到来源 |
| `reason` | 人话 | 回答「这条为什么被拒」 |

## 八、Forge widening 集：1.21.1 缺的那一格，与入仓的三个前置

`src/main/resources/dev/unimute/host/at/` 下的 `*.cfg` 取自 Forge universal jar 的
`META-INF/accesstransformer.cfg`，按 **LGPL 2.1** 随附（上游 jar 内 `LICENSE.txt` 原话：
"Unless noted below, Minecraft Forge, Forge Mod Loader, and all parts herein are licensed under the terms of
the LGPL 2.1"）。随仓只放这份清单与它的来源自述，**不放许可全文**。

### 8.1 1.21.1 那份的确切来源

| 项 | 值 |
| --- | --- |
| 坐标 | `net.minecraftforge:forge:1.21.1-52.1.20:universal` |
| URL | `https://maven.minecraftforge.net/net/minecraftforge/forge/1.21.1-52.1.20/forge-1.21.1-52.1.20-universal.jar` |
| jar sha256 | `aab8963864486381c1db99e2508e57baca3914c17b9ded66d264d9c5289e864c` |
| 条目 | `META-INF/accesstransformer.cfg`，sha256 `ca17680a38ebd7503d49ccc6fa8bd0c626e87895efc0314be43dc5486a760468` |
| 规模 | 48981 字节 / 405 行 / 395 条规则（57 类级 + 338 成员级，其中 207 条成员写的是 SRG 名） |

### 8.2 缺这一格时今天**不**报 `SOURCE_MISSING`

`ACCESS_TRANSFORMER_SOURCE_MISSING`（Owner=`LOADER_DEBT`、clause CLS-006、玩家文案「游戏可以继续，
部分功能可能出错」）只在两种情形产出：`index.txt` 读不到，或 `index.txt` 点名的文件不在 classpath。
结局是**记缺口 + 继续加载**，`--strict` 下由入口统一中止——**不是拒绝**。

1.21.1 上实际发生的是另一种：`index.txt` 里唯一那份是 47.4.28，引擎拿 1.21.1 的表去投影 1.20.1 的规则，
落不上的**每条规则各产一条** `ACCESS_TRANSFORMER_TARGET_ABSENT`，同时 Forge widening 静默缺。实测：

```
47.4.28 的 457 条 @1.21.1：151 承载 / 282 表翻不过去 / 24 两份字节里都没有
52.1.20 的 395 条 @1.21.1：188 承载 / 206 表翻不过去 / 1  两份字节里都没有
```

**判据写清**：缺数据 → 缺口（`SOURCE_MISSING`，继续）；规则翻不过去 → 缺口（`TARGET_ABSENT`，继续）；
两者的共同后果是模组撞 `IllegalAccessError` 而报错指向它自己。只有 `--strict` 才把它变成中止。

### 8.3 三个前置，顺序不许反

1. **A（代码）**：`AccessTransformerEngine.install(mappings, jars, hostClasses)` **没有版本参数**，
   `index.txt` 原本是扁平清单、无版本键。cfg 先落进去 = 两个版本的 widening 每次启动一起加载，
   1.20.1 的规则会去打 1.21.1 的表。必须先做「按版本选集合」——`#926` 正在把清单改成
   `<mc>-forge-<loader> <文件名>` 的版本键形态（`1.20.1-forge-47.4.28 forge-47.4.28.cfg`），
   落 1.21.1 那行时要写成 `1.21.1-forge-52.1.20 forge-52.1.20-ca17680a.cfg`，
   **在它落地前不要把 1.21.1 的行加进扁平清单**（加了就是两个版本一起加载）。
2. **B（数据）**：只入 cfg 只到 **188/395**。206 条是 SRG 名，要 1.21.1 的 `srg → intermediary` 表
   （`libs/maps/manifest.json` 目前只有 1.20.1 的那几张）。
3. **C（数据）**：cfg + `.properties` 自述 + `index.txt` 一行（版本键形态，见上）。

反序没有意义：cfg 先落而选择逻辑仍扁平，等于给 1.20.1 加 395 条注定判缺口的声明。

### 8.4 抽取与核对（`docs/at-assets/extract-forge-at.sh`）

```bash
# 有 jar 的机器上：抽出来的 cfg 与 jar 内条目**字节一致**（不加头注释），名字取 entry sha256 前 8 位
bash docs/at-assets/extract-forge-at.sh extract \
  <forge-<mc>-<loader>-universal.jar> 1.21.1 52.1.20 <out-dir>

# 不需要 jar（CI 走这条）：核对仓里那份与自述是否自洽
bash docs/at-assets/extract-forge-at.sh verify src/main/resources/dev/unimute/host/at/forge-52.1.20-ca17680a.properties

# 独立第三人核对（与脚本无关的一条命令）
unzip -p <universal.jar> META-INF/accesstransformer.cfg | sha256sum
```

自述十一项：`file` / `file.sha256` / `upstream.artifact` / `upstream.url` / `upstream.jar.sha256` /
`upstream.entry` / `upstream.entry.sha256` / `upstream.entry.bytes` / `upstream.entry.rules` /
`license` / `generator`；带头的文件多一项可选 `header.lines=N`。

### 8.5 两种形态，判据不同但都是字节级

| 形态 | 文件 | `verify` 的判据 |
| --- | --- | --- |
| **无头**（新资产默认） | `forge-<loader>-<entry sha8>.cfg`，与上游条目逐字节相同 | `file.sha256 == sha256(文件) == upstream.entry.sha256`、字节数、条数 |
| **有头**（历史文件保留） | `forge-47.4.28.cfg`，正文与上游逐字节相同，前面 12 行是我们写的来源/语法说明 | `sha256(去掉前 `header.lines` 行) == upstream.entry.sha256`，另加 `file.sha256 == sha256(整份文件)`、正文字节数与条数 |

有头这一档为什么必须存在、又为什么必须是 12 行：4 处 javadoc 按**含头的文件行号**点名规则
（`CompileView.java:35` → `:98`、`ModByteProjection.java:1259` → `:220`、`IForgeMenuType.java:17` → `:258`、
`BuildCreativeModeTabContentsEvent.java:41` → `第 261 行`），头多一行少一行这些引用就全部指错。
判据是「正文逐字节相同」而不是「文件逐字节相同」——两者不是一回事，`header.lines` 就是把这件事记下来的那一栏。

两份实测（`verify` 原样输出）：

```
OK forge-47.4.28.cfg sha256=c4543c85ca94800d5f63d2afa52003df00f18638fdea2ff70d4d7f668ef24634 header.lines=12 正文 sha256=4893ed495fdeb55fa03015822e6a15bb0fc1be8893c48b1b2471335bf78785a7 bytes=55381 rules=457
OK forge-52.1.20-ca17680a.cfg sha256=ca17680a38ebd7503d49ccc6fa8bd0c626e87895efc0314be43dc5486a760468 header.lines=0 正文 sha256=ca17680a38ebd7503d49ccc6fa8bd0c626e87895efc0314be43dc5486a760468 bytes=48981 rules=395
```

反例（把 `forge-47.4.28.cfg` 正文里一行 `default` 改成 `protected` 后）：

```
MISMATCH forge-47.4.28.cfg: file.sha256=c4543c85… 实际=73346dcf… 正文 sha=cf58f7d0… upstream.entry.sha256=4893ed49… 正文字节=55381 实际=55383
```

`forge-47.4.28.cfg` 的头注释已按上面的数字改正：第 3 行的条数 `468 → 457`；原来那行 `sha256:` 拆成
`jar.sha256:` 与 `entry.sha256:` 两栏——前者是 jar 的摘要，后者是条目（也是正文）的摘要，两者不是一个东西。
