# 1.21.1 的 AT / inline patch 承载面

一句话：**1.21.1 上「放宽可见性」这件事我们只承载得了一半**——AT 能承载的那一半（原版字节里已有的目标）
可以靠 define 前改 access 位做到；另一半（Forge 二进制补丁加到原版类上的成员与类）AT 打不到，
必须由我们自己的装配通道补。这张面把两半分开数清，并且每条不能承载的行都带码。

本文只讲**承载面**，不改变「我们不服务 1.21.1」这个事实：`profiles/index.json` 仍只有 1.20.1 一条，
`supportedVersions()` 仍只答 1.20.1（守卫在 `SecondVersionLineProfileTest#onlyServableVersionsAreListedInTheShippedIndex`
与 `HostJarManifestTest#oneTwoOneOneHasBothNamespacesButStillIsNotServed` 两处）。这张表是**服务化之前必须先有的那张账**，
不是「1.21.1 能跑了」的宣告。

## 一、三条通道，不许折成一条

| 通道 | 能承载什么 | 不能承载什么 | 结局 |
| --- | --- | --- | --- |
| AT（名字投影 + define 前改 access 位） | 目标在**原版字节**里存在，且 cfg 写的名字翻得到 intermediary | 名字翻不过去（我们表缺行）；目标只在补丁后字节里 | 前者 `ACCESS_TRANSFORMER_UNRESOLVED`，后者 `ACCESS_TRANSFORMER_TARGET_ABSENT` |
| 装配（我们的 patched-member 通道） | 补丁加到原版类上的成员 / 补丁新增的类 | 补丁放宽的 access 位（那是 AT 的活，装配不需要重复做） | 见 `docs/` 里装配通道那一份 |
| 不承载（模组缺陷） | — | cfg 语法不成形 | `MOD_DEFECT`（唯一登记点 `AccessTransformerParser.Defect#CODE`） |

**为什么必须三通道**：「名字翻不过去」是我们的债，「只在补丁后存在」是通道问题，
「cfg 写坏」是模组的问题。三者的修法完全不同，并成一个数就只能得出「有多少条不行」，
而那正是本仓记过的坏报表形态（数量下降但性质变坏被读成好转）。

## 二、判据：一条 cfg 行怎么判

1. **先判名字，再判字节**。反过来的话，「我们表里缺这一行」会表现成「模组要的成员不存在」，账就记到模组头上了。
2. 名字这一跳**走运行期同一个解析器**（`AccessTransformerResolver`），承载面不另写一份判据——
   承载面说「能承载」而运行期翻不过去，是最坏的一种不一致（表上写着能用，玩家装上去全撞 `IllegalAccessError`）。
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
| AT 语料（3 件真实 1.21.1 模组） | `jei-1.21.1-neoforge`（34 条）、`jade`（57 条）、`cloth-config-15.0.140-neoforge`（3 条） | `22b98e53…` / `1c0cf009…` / `f31eecd7…` | 94 条规则 / 0 条语法坏行 |

读数（`at-surface-1.21.1-*.tsv`）：

| 类别（`kind`） | 判决 | 码 | 性质 | 条数 |
| --- | --- | --- | --- | --- |
| `AT_CLASS` / `AT_FIELD` / `AT_METHOD` | `CARRIED` | — | `VANILLA_PRESENT` | **94**（类级 6 / 字段 66 / 方法 22） |
| `AT_*` | `NOT_CARRIED` | 任意 | 任意 | **0** |
| `PATCHED_CLASS` | `NOT_CARRIED` | `ACCESS_TRANSFORMER_TARGET_ABSENT` | `PATCHED_ONLY_CLASS` | 11 |
| `PATCHED_MEMBER` | `NOT_CARRIED` | `ACCESS_TRANSFORMER_TARGET_ABSENT` | `PATCHED_ONLY_MEMBER` | 1591 |
| `PATCHED_CLASS_ACCESS` + `PATCHED_MEMBER_ACCESS` | `CARRIED` | — | `ACCESS_WIDENED_PATCHED` | 569（类 30 / 成员 539） |

产物：`at-surface-1.21.1-9da9e5a9.tsv`，sha256 `9da9e5a91dc372b1a50597ca5cefabc5a9353af5a5b57ef2ade0a388a7730524`，
2265 行（其中补丁面 2171 行），`at.lines=94`、`nested.skipped=0`、生成器指纹
`generator.class.sha256=f9ffbd0d28170080…`。

**94 条真实 AT 一条都没被拒**——这是这张表的误杀面：三种写法（类级、裸字段名、带描述符的方法）
在三件真实 1.21.1 模组上全部承载。补丁面那 1602 条（11 类 + 1591 成员）不是「模组的模组写错了」，
而是「AT 这条通道打不到它们」：它们要么走装配通道，要么就是我们还没补的面。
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

## 五、这一面还不能回答什么（如实登记）

- **Forge 52.1.20 自带的 widening 集没有随仓**：`src/main/resources/dev/unimute/host/at/index.txt` 里只有
  `forge-47.4.28.cfg`。1.21.1 上「模组假设 Forge 那批 widening 已生效」这一格因此**没有数据**，
  运行时会是 `ACCESS_TRANSFORMER_SOURCE_MISSING`。补法是把 Forge 52.1.20 的那份 cfg 按同一形状入仓。
- **嵌套 jar 里的 AT 没读**：本次三件输入 `nested.skipped=0`；真有 JiJ 时会计数并进自述
  （`source.at.nested.skipped`），不静默。要读嵌套，得先把嵌套也在制品里的条目扫进来。
- **补丁面只按「原版 vs 补丁后」两份客户端量**：它回答「模组假设存在的成员在原版里有没有」，
  不回答「我们装配通道已经补到哪一步」——后者归装配通道的台账。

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
| `kind` | `AT_CLASS` / `AT_FIELD` / `AT_METHOD` / `AT_DEFECT` / `PATCHED_CLASS` / `PATCHED_CLASS_ACCESS` / `PATCHED_MEMBER` / `PATCHED_MEMBER_ACCESS` | 这一行是 AT 规则还是补丁面事实 |
| `verdict` | `CARRIED` / `NOT_CARRIED` | 能不能承载 |
| `code` | 上面那几个码，`CARRIED` 时为空 | 不能承载时带哪个码（汇总用） |
| `nature` | `VANILLA_PRESENT` / `PATCHED_ONLY_CLASS` / `PATCHED_ONLY_MEMBER` / `ABSENT_EVERYWHERE` / `NEEDS_DESCRIPTOR` / `TABLE_GAP` / `MALFORMED` / `ACCESS_WIDENED_PATCHED` | 性质（与条数分两栏） |
| `subject` | 目标（`类#成员+描述符`） | 复核用 |
| `intermediary` | 投影后的宿主坐标 | 「翻到哪了」 |
| `written` | cfg 原文行 | 拒绝时贴原文 |
| `origin` | 哪个 jar 的哪份 cfg / `patched-jar` | 追到来源 |
| `reason` | 人话 | 回答「这条为什么被拒」 |
