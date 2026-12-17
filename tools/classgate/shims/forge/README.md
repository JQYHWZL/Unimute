# B 泳道：`net/minecraftforge/**` 垫片面（按版本线量出来）

## 这个目录是干什么的

`tools/classgate/upstream/manifest.tsv` 只声明了 1.20.1 与 1.21.1 两条线，且它是别人的路径。
垫片要按 **1.13 → 26.4** 的参数化，需要「每条线取哪只 jar、sha 多少、面多大、和我们树里差多少」的
独立清单，所以这里自持一份，不改别人的表。

## 文件

| 文件 | 内容 |
| --- | --- |
| `versions.tsv` | 版本线清单：`line / mc / loader / loader_version / url / jar / sha256`。sha256 由 `--record-sha` 下载后回填 |
| `surface_matrix.py` | 产出本目录其余所有文件 |
| `surface-<line>.tsv` | 每条线一个：`class / kind / members / digest / name_digest` |
| `cross-version.tsv` | 类 × 线交叉表：`lines_present / verdict(全签名) / names_verdict(只看成员名) / shim_present` |
| `summary.tsv` | 每条线一行：上游类数 / 树里命中 / 树里缺席 / jar sha256 |
| `cache/` | 上游 jar（不进版本库） |

## 怎么跑

```bash
python tools/classgate/shims/forge/surface_matrix.py --fetch --record-sha   # 首次：下载 + 回填 sha
python tools/classgate/shims/forge/surface_matrix.py --offline              # 之后：只用 cache
```

`--fetch` 会把 jar 下到 `cache/`。`maven.minecraftforge.net` 对 urllib 默认 UA 返 **403**，
所以脚本带显式 `User-Agent`（实测：curl 可以、urllib 默认不可以）。

### 生成器一律不许把仓库当缺省输出目录（2026-12-17）

`forge_patch_census.py` 是**生成器**，产出 `handoffs/forge-vanilla-member-patches.tsv`。
它的 `--out` **没有缺省**：不给就退 2 并打印 `[CENSUS_OUT_REQUIRED]`；目标落在 `handoffs/` 下但没带
`--in-place` 也退 2（`[CENSUS_OUT_TRACKED]`）。维护批要更新那张被跟踪的表时显式写：

```bash
python tools/classgate/shims/forge/forge_patch_census.py --corpus <dir> --out build/census.tsv   # 看结果
python tools/classgate/shims/forge/forge_patch_census.py --corpus <dir> --in-place               # 写回跟踪表
```

事故根因是「缺省输出写进仓库 + 提交惯用 `git add -A`」，同一族当月出现过两次（另一次是 `.pyc` 被
`pr_create` 一并提交）。判据在 `src/test/java/dev/unimute/host/HandoffOutputStaysOutOfRepoTest.java`：
两个负向（仓库 `handoffs/` 跑完必须干净；脚本源码里不存在指向仓库的 `--out` 缺省）加两个正向
（不给 `--out` 退 2 且不落盘；给了 `--out` 只写到那里、仓库仍干净）。正向用空语料 + 空上游件跑，
所以它在 CI 上也能执行，不需要跳过。

## 判据（写清楚，免得后来的人把它当万用表）

1. **只数「上游面」与「我们树里的同名类」，不判「缺席」。**
   判缺席要该版本的 host jar：`tools/classgate/upstream_surface.py:304` 是
   `same_version = surf["mc"] == args.host_mc`，第 318–320 行其它版本整片落
   `OTHER_VERSION "该 surface 是 X 线，宿主是 Y，不判"`。本机只有 1.20.1 的 host jar
   与 1.20.1 的 mojmap→intermediary 映射表，所以**跨版本缺席判定现在做不了**，别拿这张表当它。
2. **签名一致性给两个摘要，因为一个不够。**
   - `digest`：`access name descriptor` 全量哈希。描述符里的 MC 类型名**本身随版本搬包**
     （1.13/1.16 的 `net/minecraft/item/Item` 在 1.17+ 变成 `net/minecraft/world/item/Item`），
     所以跨世代直接比描述符会把「同一个 API」判成「变了」。这是判据的已知偏差，不是发现。
   - `name_digest`：只看公开成员的名字集合，与命名空间无关。
     **要判「这个类的 API 形状变没变」，用 `names_verdict`；要判「字节签名是否一致」，用 `verdict`。**
   两个数一起看，偏差有多大是可见的（实测见下）。
3. **匿名类（`Foo$1`）不进面**：模组无法按名引用，`upstream_surface.py` 同样用 `SYNTHETIC` 剔掉。
4. **只覆盖 Forge universal jar。** `net/minecraftforge/eventbus/**`、`fml/**`、`forgespi/**` 在
   独立制品里（`eventbus-6.2.33.jar` 等），本表**不含**它们。实测证据：`net/minecraftforge/eventbus/api/Event`
   在 1.13.2 / 1.16.5 / 1.17.1 / 1.20.1 四只 universal jar 里都 `ABSENT`。
5. **私有成员不进摘要**：链接期看不到它们，私有差异不构成「不能共用一份垫片」。

## 2026-12-16 实测（9 条 Forge 线，全部 jar 的 sha256 在 `versions.tsv` 里）

```
line           classes  shim-hit shim-miss
forge-1.13.2   990      174      816
forge-1.14.4   1048     199      849
forge-1.15.2   1007     202      805
forge-1.16.5   1104     225      879
forge-1.17.1   1041     231      810
forge-1.18.2   1048     284      764
forge-1.19.2   1083     367      716
forge-1.20.1   1116     385      731
forge-1.20.6   1109     355      754
```

交叉表（2349 个去重类）：

```
只看成员名（可用信号）        全签名（含版本内 MC 包名，会高估变化）
ALL_LINES_SAME        158     50
ALL_LINES_VARIANT     124    232
SOME_LINES_SAME      1139    755
SOME_LINES_VARIANT    471    855
ONLY_IN_<line> 合计   457    457
```

**直接可用的结论**：

- 9 条线全部存在、但成员名集合一致（`names_verdict=ALL_LINES_SAME`）的只有 **158 / 2349**。
  也就是说 **绝大多数类的 API 形状在 9 条线上并不相同**——把 1.16.5 与 1.20.1 的同一个类
  合并成一份源码，改一版就会打断另一版。这正是「按版本线分目录」的量化依据。
- 全签名口径 50 vs 成员名口径 158：差的 108 条就是「描述符里 MC 包名搬了、API 形状没变」。
  这个差额是判据偏差的可见量，不要当成发现了 108 个真变更。
- 只属于某一条线的类合计 457（1.13.2 独有 87、1.17.1 独有 112、1.20.6 独有 120 最大）。
  这些天然只在一条线上有垫片。

## `UNJUDGED` 不是 `ABSENT=0`

`tools/classgate/upstream_surface.py` 对「surface 的 mc ≠ `--host-mc`」的线整片输出 `ABSENT=0`，
那是**没判**，不是「补齐了」。原始出处：

```
upstream_surface.py:304:  same_version = surf["mc"] == args.host_mc
upstream_surface.py:318-320: elif not same_version:
                                status, evidence = "OTHER_VERSION", "该 surface 是 %s 线，宿主是 %s，不判" % (...)
```

本机实测：`fabric-1.21.1` 571 条、`neoforge-1.21.1` 1040 条落在这个状态。

**凡是引用这条工具产出的数字，都要把这一格写成 `UNJUDGED`，不许写成 `ABSENT=0`。**
`ABSENT=0` 是一个会被读成好消息的数字，`UNJUDGED` 不会。

## 交接文档

| 文件 | 给谁 | 内容 |
| --- | --- | --- |
| `handoff-generator-defects.md` | 145 → `tools/classgate/**` 的写者 | `make_shims.py` 两个真缺陷的最小复现（20 条），以及「73 条是级联、不是缺陷」的划分 |
| `handoff-build-wiring.md` | 145 → `build.gradle` 的写者 | 「生成器是真源」落法需要的属性 / source dir / 四条校验断言 / 迁移三步 |


## 写垫片时避开匿名类（2026-12-16 实测）

`ShimSurfaceCompletenessTest` 是拿**上游有哪些类**跟我们的树比对的，而 `new Interface(){...}` 会让 javac
多生成一个类型。真实事故：`JsonUtils` 里用匿名 `ParameterizedType` 造 `List<E>`，于是树里多出
`net/minecraftforge/common/util/JsonUtils$1`，测试原样报：

```
EXTRA net/minecraftforge/common/util/JsonUtils$1#getActualTypeArguments()[Ljava/lang/reflect/Type;
EXTRA net/minecraftforge/common/util/JsonUtils$1#getOwnerType()Ljava/lang/reflect/Type;
EXTRA net/minecraftforge/common/util/JsonUtils$1#getRawType()Ljava/lang/reflect/Type;
—— 缺口表里没有这一行（新增差异必须先登记处置）
```

`$1` 在上游是空的，所以它一定是 EXTRA，而且**三条**。改法是让实现不产生新类型
（`JsonUtils` 改成按元素类型逐项处理，语义相同）。

同一条规则还管到另外两种形态：
- **enum 常量体**（`INSTANCE { ... }`）与**方法引用捕获**不会产生新类，安全；
- **lambda** 安全（`invokedynamic` 不是类），但 `Foo$1` / `Foo$2` 这类**匿名类不安全**。

所以：垫片里需要「多态的小对象」时，优先用 lambda 或具名的 `private static` 成员——
后者虽然也是一个类，但它**在缺口表里能登记**，而 `$1` 这种名字连登记都是噪声。

## 已知未做

- 跨版本**缺席判定**（需要每版本的 host jar + 每版本的 mojmap→intermediary 表）。
- 每版本的 artifact 语料 → 引用热度（`--weights` 口径）。目前只有 1.20.1 的语料，
  所以「按引用面热度排」现在只能排在 1.20.1 这一条线上。
- fml / eventbus / forgespi 三族模块（在上游是独立 jar，本表未含）。

## 生成器方法论：按擦除描述符补上层抽象方法必漏三类（2026-12-16，UNIM-188）

`make_shims.py` 的 `inherited_abstract()` 只镜像「上游这个类自己声明的成员」，而抽象方法常挂在父类/接口链上，
需要在子类补一条覆盖（否则「不是抽象的，并且未覆盖抽象方法」）。**按擦除后的描述符判/补，这三类必错**——
这是 7 条成员级 `compileJava` 冲突（`ForgeLootTableProvider` / `LootModifierManager` / `AABBTicket`）的根因：

1. **上层已有实现体**（非合成、`code=True`，含 `final`）仍被当抽象补出 → 覆盖 `final` 报错或返回型不兼容。
   实例：`class_2438.method_10321`（FINAL 具体）、`class_4080.method_25931`（FINAL 具体）。
2. **泛型抽象方法被擦成 `Object`，认不出子类已用实参覆盖** → 重复补一条同擦除方法，名称冲突。
   实例：`SimpleTicket<T>.matches(T)` 擦成 `matches(Object)`，而子类已声明 `matches(class_243)`。
3. **补出的签名用擦除类型而非代入后的类型** → 覆盖失败。实例：`class_4080.method_18788` 的 `TT;` 应为 `Map<…>`。

判据（只向保守方向收，绝不多写成员）：

- 上层任何 `code=True` 且**非合成**的同擦除键方法 → 不补；
- 沿继承路径把类签名的类型实参代入后，本类已声明覆盖 → 不补；
- 其余用**代入后的源码签名**补；代入后仍残留未绑定类型变量 → **整类跳过并点名宿主成员**
  （`inherited-abstract-unsubstitutable:owner#member`），不产出编不过的源码。

**合成桥 ≠ 具体实现**：`class_4309.method_18789(...)Object` 是合成桥，javac 不认它实现了返回 `T`（`T=Map`）的抽象方法——
把合成方法当「已实现」会漏补。`--selfcheck` 为此配了「泛型代入」与「代入不出」两条正反例。

判「编译器能不能接受」时，判据输入必须是编译器实际看的那份产物（`build/at-view/*-widened.jar`），不是 `libs/` 那份。

## 方法论：上游字节码里的成员名不能直接抄进源码（2026-12-17，P0-2 实测）

照 `javap -p -c` 抄一个 Forge 命令类时，字节码里的成员名是 **SRG**（`m_82127_` / `f_256787_`），
而我们的编译面（`libs/minecraft-1.20.1-intermediary.jar` 与 `build/at-view/*-widened.jar`）是 **intermediary**。
两者只差一个字符的位置，抄错了报的是「找不到符号」，看起来像索引缺成员——**这是最容易走偏的一类假缺口**。

| 命名空间 | 方法 | 字段 | 例 |
| --- | --- | --- | --- |
| SRG（上游 jar 里） | `m_` + 数字 + **尾下划线** | `f_` + 数字 + **尾下划线** | `m_82127_`、`f_256787_` |
| intermediary（我们的编译面） | `method_` + 数字、**无尾下划线** | `field_` + 数字、**无尾下划线** | `method_9247`、`field_41241` |

判据（照做即可，不要靠描述符猜）：

1. **查表，不猜**：`libs/maps/mojmap-srg-780bea7c.tiny`（mojmap 名 → SRG）与
   `libs/maps/srg-intermediary-a11f5271.tiny`（SRG → intermediary）串起来查，两张都是 tiny-v2，
   **成员行以制表符开头**（`\tm\t<desc>\t<名1>\t<名2>`），按 `line[0] == 'm'` 判会永远查不到；
   脚本参考 `~/.capy/work/forge-shims/map.py`（`python map.py srg m_82127_` → `method_9247`）。
2. **描述符在两个表里不是同一个命名空间**：mojmap 表里的描述符写 `net/minecraft/commands/CommandSourceStack`，
   srg 表里写 `net/minecraft/class_2168`，**不能拿描述符做跨表连接键**；SRG 名本身全局唯一，按名字连接。
3. **类名同理要查**，不要从 `libs/` 的 jar 里看到什么就写什么：`net/minecraft/server/MinecraftServer`
   在 intermediary 里既存在 `class_1132` 又存在原名条目（Forge 补丁类），
   `getAllLevels()` 只在原名条目上；写 `class_1132` 会得到「找不到符号」，写原名才对。

代价实例：第一版 6 个命令类里 5 处 `method_XXXX_` 带尾下划线，`compileJava` 一次性红 5 处
「找不到符号 方法 method_8597_()」，而同一时刻 `javap` 直接能看到 `class_1937.method_8597()` 存在——
**先贴字节、再下结论**在这里省下的是一轮「以为索引缺成员」的误判。
