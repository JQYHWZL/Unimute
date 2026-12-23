# UNIM-328 · `ef91731ea` 上再扫一轮「我们缺什么」（只回答三件事）

只读扫描：没有改产品代码、没有改契约、没起 Java（本轮全部是 python/awk/unzip；收尾时机器上的 3 个 `java.exe` 都不是本线程起的，见 §5）。
逐条清单：`handoffs/UNIM-328/gaps-1223.tsv`（6992 条，列 `bucket / coordinate / member / source_or_upstream_decl / refs45 / refs48 / status / recompute`）。

## 0. 这一轮最重要的一条：当前闸门的读数**不是全量面**

`ga-ef91`（`ef91731ea` 的干净克隆）里 `libs/shim-surface/shim-surface-gaps.tsv` 的表头写着
`# generated from tree unknown (main unknown)`，且它的行只落在 **log4j 与 spongepowered** 两个前缀上：

- `absent-class` 1781 条：log4j 1324 + spoofed/asm 457，**`net/minecraftforge/**`、`net/fabricmc/**`、`cpw/mods/**`、`com/electronwill/**` 一条都没有**；
- `fill` 481 条：log4j **452**、mixin 29，**forge 一条都没有**。

也就是说那次生成的上游输入只含 log4j 与 mixin 两件 jar，而清单里有 33 件。**所以「垫片面 1105 条红」不能当「我们缺多少」的读数**
（它只是两族 jar 的读数），下面第 1 节是我用**全清单 33 件**重算的结果。

## 1. 上游有、我们 surface 里没有的类（全清单 33 件 jar，8 个前缀）

方法：上游 jar 的 `.class` 条目 vs `src/main/java` 的同前缀类；嵌套类型（`Outer$Inner`）按「外层文件里有没有声明它」判，
`@Name` 判错会把它整批算成缺（第一版本就踩了这个，数目从 5126 掉到 4722）。引用证据 = 语料常量池里的 `Class` 条目。

| 栏 | 条数 |
| --- | --- |
| 上游类（8 个前缀，33 件 jar） | 5925 |
| 我们有实现 | 815 |
| **上游有、我们没有** | **4722** |
| └ 被 45 件语料引用 | 183 |
| └ 被 48 件语料引用 | 190 |
| └ **两道语料都引用** | **177** |
| └ 只 45 件引用 | 6 |
| └ 只 48 件引用 | 13 |
| └ 零引用 | 4526 |

被引用的 196 个缺类，按包（括号内为「缺 / 我们有」）：

- **`com/electronwill/nightconfig/core` 138 / 0**、**`com/electronwill/nightconfig/toml` 14 / 0** —— 见 §3 第 1 块；
- `net/minecraftforge/common/data` 8 / 4（`BlockTagsProvider` 一族）；
- `net/minecraftforge/common/world` 7 / 4（`BiomeModifier` 及嵌套）；
- `net/minecraftforge/client/model` 5 / 32；`net/minecraftforge/fml/loading` 4 / 14；
- `net/minecraftforge/fluids/capability` 4 / 3；`net/minecraftforge/common/crafting` 4 / 15；
- 其余（`client/event`、`org/spongepowered/tools/obfuscation`、`cpw/mods/modlauncher/*` 等）各 1–2 条。

最痛的三条坐标：`com/electronwill/nightconfig/core/EnumGetMethod`（45 件 4 / 48 件 3）、
`com/electronwill/nightconfig/core/file/CommentedFileConfig`（4 / 2）、
`net/minecraftforge/common/world/BiomeModifier`（4 / 2）。

复算：

```bash
python ~/.capy/work/gap-hunter/surface_1223.py \
  <repo@ef91731ea 的克隆> <33 件上游 jar 根> ~/.capy/work/corpus1201 ~/.capy/work/corpus-48 absent.tsv
```

（`48 件` 取自 `~/.capy/work/corpus1223/final_rows.json`；我把那 48 件硬链到 `~/.capy/work/corpus-48/` 后扫，
硬链不复制、不动原文件。）

## 2. 我们声明了但成员没真写出来的（`fill` / `absent-class` 两桶现状）

读数取自 `ef91731ea` 树里的 `libs/shim-surface/shim-surface-gaps.tsv`（**表头 tree/main 都是 `unknown`，且只含两族 jar，见 §0**）。

| 桶 | 条数 | 其中被语料引用 | 主要落点 |
| --- | --- | --- | --- |
| `fill`（成员声明缺、开着的工作队列） | **481** | **5** | log4j `core/**` 452 条；mixin `injection/**` 23 条；`util` 4；`logging` 2 |
| `deferred`（已分派） | 492 | — | 同族 |
| `absent-class`（整类没有） | **1781** | **0**（该列结构性为 0，见下） | log4j 1324；strictfp/asm 族 457 |
| `intentional` / `keep` / `declared-gap` | 80 / 3 / 1 | — | — |

两个**必须点出来的缺陷**（这是那 1105 条红的来源之一，也是数字不可信的原因）：

1. **`absent-class` 行的 `refs` 列恒为 0**：生成器 `row()` 里 `refs_of(...)` 只对 `kind=="MEMBER"` 求值，
   CLASS 行走 `(0, "-")`。所以「1781 条整类缺，0 条被引用」不是事实，是**这一列没算**。我的独立扫描给出同一个面的真值：
   **196 个缺类被引用**（§1）。
2. **基线文件与表对不上**：`libs/shim-surface/shim-surface-fill-baseline.txt` 写 `missing.total=926 / missing.open=433`，
   而当前表是 `973 / 481`（481 fill + 492 deferred）。基线是旧树生成的，闸门因此会误报「涨了」。

`fill` 里被引用的 5 条（全部 log4j `core`，各 1 件）：

```
org/apache/logging/log4j/core/Logger#addAppender(Lorg/apache/logging/log4j/core/Appender;)V
org/apache/logging/log4j/core/appender/RandomAccessFileAppender#createAppender(…)
org/apache/logging/log4j/core/config/ConfigurationFactory#getInstance()L…ConfigurationFactory;
org/apache/logging/log4j/core/config/Configurator#reconfigure(L…Configuration;)V
org/apache/logging/log4j/core/layout/PatternLayout#createLayout(…)
```

复算：

```bash
awk -F'\t' '$1=="MEMBER" && $9=="fill"'                 libs/shim-surface/shim-surface-gaps.tsv | wc -l   # 481
awk -F'\t' '$1=="MEMBER" && $9=="fill" && $7>0'         libs/shim-surface/shim-surface-gaps.tsv | wc -l   # 5
awk -F'\t' '$1=="CLASS"  && $9=="absent-class"'         libs/shim-surface/shim-surface-gaps.tsv | wc -l   # 1781
awk -F'\t' '$1=="CLASS"  && $9=="absent-class" && $7>0' libs/shim-surface/shim-surface-gaps.tsv | wc -l   # 0（结构性）
```

## 3. 功能整块缺失（只看「上游有这条能力、我们产不出任何结果」）

| # | 整块 | 规模 | 一句判据 | 证据 |
| --- | --- | --- | --- | --- |
| 1 | **night-config（TOML 配置库）整族** | 152 个被引用缺类（core 138 + toml 14），我们 **0** 个类 | `src/main/java/com/electronwill` 不存在；`ls` 为空即可判定 | 45 件里 4 个制品、48 件里 3 个（`ForgeConfigSpec`/`ModConfig` 的载体就是它） |
| 2 | Forge **datagen provider 族** | 8 个被引用缺类（`BlockTagsProvider` 等） | `src/main/java/net/minecraftforge/common/data/` 下没有 provider 基类 | 45 件 45=4 / 48 件=3 |
| 3 | Forge **生物群系修改器族** | 7 个（`BiomeModifier` 及 `$Phase`/`ModifiableBiomeInfo`） | 该族类名在 `src/main/java` 里一个都没有 | 4 / 2 |
| 4 | **log4j `core/**` 成员面** | 452 条 `fill` | `ef91731ea` 的 revert 把 core 成员面放回来了；`fill` 452 条全在 `core/**` | 闸门表 |
| 5 | Mixin **注入器族** | 12-16 读数 734 条 / 18 件（头号 `@ModifyExpressionValue`） | 注解在 `inject/**` 有分支，但运行期整族产 `MIXIN_INJECTOR_UNSUPPORTED` | `f2j` 日志 `DEBT 放弃` 行 |
| 6 | **事件派发面** | 12-16 读数 542 条 / 18 件 | 订阅扫描能读到，派发路径没有 | 同上 |
| 7 | **refmap 成员名投影** | 12-16 读数 210 条 / 18 件 | 制品 refmap 的成员名没套到选择器 | 同上 |

第 5/6/7 块是**运行期读数**，取自 `~/.capy/work/f2j`（12-16 CI 构建 `8c2ca7c3…`），**不是今日读数**——今天这版没有全量重跑的环境（本机不许跑 Java）。

## 4. 未验证（不算成缺、也不算成有）

1. **`ga-ef91` 那份 `shim-surface-gaps.tsv` 的生成输入**：表头 `tree/main unknown` + 只含两族 jar，
   我无法证明它就是 CI 里报 1105 条红的那一份（可能是本地半成品）。结论里凡用它出数的地方都标了"两族 jar 读数"。
2. **48 件语料的构成**：取自 `corpus1223/final_rows.json`（48 行，含 `loader`/`group` 字段），
   我按 `artifact` 名从 `corpus1223/probe` 硬链，48 件全部命中；但这份清单是不是主导者口径下的"48 件"，我没核对过上游清单。
3. **嵌套类型的判定**按「外层 `.java` 文本里有没有 `class/enum/interface/record <Simple>`」做。
   这条判据会漏两种形态：嵌套类型的名字与外层同名、以及由代码生成/拼接出来的类型。本批没有出现，但判据本身有这个边界。
4. **`fill` 的 5 条被引用**用的是闸门表 `refs` 列（45 件 corpus，digest `0950507e`），没有 48 件的对应列。

## 5. 只读与 Java 的收尾

- 本轮没有调用 `java` / `gradle` / `gradlew`：全部是 `python`（扫 jar 常量池）、`awk`（数表）、`unzip -l`（列条目）。
  因此没有 `gradlew --stop` 可跑——**跑它反而会起一个 JVM**。
- 收尾读数：`powershell -NoProfile -Command "(Get-Process java -ErrorAction SilentlyContinue).Count"` → **3**
  （都是别人那侧的 gradle 守护进程/启动器，命令行里没有 `gap-hunter` 与 `LoaderMain`）。
- 产品代码、契约、`libs/**` 一个字节未改：本轮写入只落在本 thread 的 `~/.capy/work/gap-hunter/` 与
  Captain 的 `handoffs/UNIM-328/`。
