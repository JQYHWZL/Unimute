# AT 描述符核对（P16）

`fill_at_descriptors.py`：给随加载器发布的 AT 数据资产（`src/main/resources/dev/unimute/host/at/*.cfg`）
逐条核对方法描述符。**默认只出报告，不写文件**；`--apply` 才会把缺的描述符补进 cfg。

## 判据：两个来源都要对上

| 来源 | 回答什么 |
| --- | --- |
| `libs/maps/mojmap-srg-*.tiny` | SRG 成员名（`m_…_` / `f_…_`）→ 描述符。AT 原文是「官方类名 + SRG 成员名」，只有这张表能对上 |
| `libs/minecraft-1.20.1-intermediary.jar` | 真实 client 字节（L3 建出的索引 jar）：按 intermediary 名 + 描述符确认成员真的存在 |

只凭映射表就下结论，等于把「表里有」当成「字节里有」——上一轮这两件事各错过一次。所以每条成立的规则
都要两侧同时对上；一侧对不上就是 `UNRESOLVED`，不进「已核对」那一栏。

## 三种结局

| 状态 | 含义 | 处置 |
| --- | --- | --- |
| `ALREADY` / `FILLED` | 唯一候选且字节确认 | 保留 / 补上 |
| `AMBIGUOUS` | 同名候选多于一条、原文没写描述符 | **不猜**，进缺口清单 |
| `UNRESOLVED` | 表里查不到，或表里有但字节里没有 | 进缺口清单，原文不动 |
| `FIELD` | 字段规则 | 保持裸名字（AT 语法没有字段描述符段，硬塞会被 `AccessTransformerParser` 判 `MOD_DEFECT`） |
| `VERSION_UNVERIFIED` | 这份 cfg 的 MC 版本与核对用的字节版本不同 | 不比对（跨版本比对会造出整片假缺口） |

**投影策略（运行期那一跳）**：描述符里的 `L…;` 逐段投到 intermediary，**表里没有的类型沿用原名**
（`java/lang/String`、DFU 的 `Codec` 这类本来就不重命名；一见它们就整条放弃会让 42/251 条规则退化成按名字匹配）；
只有 `net/minecraft/` 前缀的原版类投影不到时才记一条缺口（那是我们自己的表缺行）。
描述符最终匹配不上时，运行期退回按名字落地并记 `access-transformers descriptor-drift`，不会静默失效。

版本口径从 `index.txt` 读（`1.20.1-forge-47.4.28 forge-47.4.28.cfg`），核对用的字节版本从 jar 文件名读；
两侧任一侧认不出来就不拦。

## 当前结论（2026-12-22，基线 `review/arch-audit` 4deb19383）

先看一张**与版本无关**的结构表（`--tally`，不读映射表也不读字节）：

```
forge-47.4.28.cfg           方法:带描述符=251  方法:无描述符=0  字段/其它成员=161  类级=45
forge-52.1.20-ca17680a.cfg  方法:带描述符=222  方法:无描述符=0  字段/其它成员=116  类级=57
upstream-only-47.4.28.cfg   方法:带描述符=41   方法:无描述符=0  字段/其它成员=5    类级=15
合计                         方法:带描述符=514  方法:无描述符=0
```

**P16 的前提被证伪了**：三份资产里 514 条方法规则**一条不缺地带着描述符**，没有任何一条是「只有名字」。
缺的不是数据，是翻译那一步——`AccessTransformers.ruleOf` 把描述符整段丢掉了（`new Rule(name, "", …)`）。
真机 `ItemOverrides <init>` 那条正是这么被一起收窄的：`class_806` 里有 `<init>()V` 与
`<init>(Lclass_7775;Lclass_793;Ljava/util/List;)V`（ModelBaker / BlockModel / List）两条，
规则只写了前者，而丢掉描述符之后两条都命中了。

再看待核那一栏（只有 1.20.1 的两份能核；1.21.1 的在仓里没有对应字节）：

```
forge-47.4.28.cfg           457 条  ALREADY=244 FIELD=161 SKIP=45 UNRESOLVED=7
forge-52.1.20-ca17680a.cfg  395 条  VERSION_UNVERIFIED=395（1.21.1，没有 1.21.1 的字节可核）
upstream-only-47.4.28.cfg    61 条  ALREADY=4  FIELD=5  SKIP=15 UNRESOLVED=37
```

`AMBIGUOUS=0`：1.20.1 的两份里没有一条「同名候选多于一个又没写描述符」的规则。

剩下的 44 条 `UNRESOLVED` 分三类，性质不同，不许并成一个数：

| 类 | 条数 | 位置 | 性质 |
| --- | --- | --- | --- |
| 成员声明在父类上（AT 点名的类里没有这个成员） | 7 | `forge-47.4.28.cfg`（`LocalPlayer#m_8088_`、`ServerLevel#m_142646_`、`Skeleton/Stray/WitherSkeleton#m_7878_`、`TagsProvider/RegistriesDatapackGenerator#m_6055_`） | 规则本身落不了地（`TARGET_ABSENT`），不是描述符问题 |
| 描述符与 1.20.1 字节不同（成员名在、签名变了） | 25 | `upstream-only-47.4.28.cfg` | 该文件派生自 `MinecraftForge-1.20.x` 的 HEAD，不是 1.20.1 那一版上游 |
| 类/成员名在 1.20.1 里不存在 | 10 + 2 | `upstream-only-47.4.28.cfg`（`chunk/status/ChunkStatus`、`m_255038_` 一类） | 同上 |

第二、三类由运行期兜住：描述符对不上而同名成员在时，`WideningPlan` 退回按名字落地并记一条
`ACCESS_TRANSFORMER_UNRESOLVED` + `access-transformers descriptor-drift`（见
`src/test/java/dev/unimute/host/AccessTransformerDescriptorDriftTest.java`）。**数据本身要修得由
`tools/upstream-patches/derive_at_extra.py` 的产出方重出**，本工具只负责把事实摆出来。

## 用法

```bash
python tools/at-descriptors/fill_at_descriptors.py --tally               # 只数结构（带不带描述符），不读字节
python tools/at-descriptors/fill_at_descriptors.py                       # 报告写到 build/at-descriptors-report.txt
python tools/at-descriptors/fill_at_descriptors.py --apply               # 把 FILLED 的描述符写回 cfg
python tools/at-descriptors/fill_at_descriptors.py --jar <某版本的索引jar>  # 换版本核对（版本键对不上的 cfg 自动跳过）
```

工具不起 JVM，直接读 class 文件的常量池与成员表（`javap -s` 给出的同一份事实）。
