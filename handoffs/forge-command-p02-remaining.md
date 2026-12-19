# `/forge` 六子命令：已完成 4 个，余 2 个的接口就位状态

分支 `lane/b/forge-command`（起点 `origin/main` = `4039b3ea0`）。本文件记的是**余下两个类的确切依赖面**，
不是「大致方向」——接手的人不需要重新 dump 上游。

## 已完成（按上游字节码逐条对照，`compileJava` + `staticCheck` 均过）

| 类 | 上游成员面 | 备注 |
| --- | --- | --- |
| `DimensionsCommand` | 包私有类 + 包私有 `static register()` | 命令树/聚合/拼接常量全部照字节码 |
| `EntityCommand` + `EntityCommand$EntityListCommand` | 同上；嵌套类是 `NestHost` | 过滤换算、单类型 10 行上限、两个比较器次序 |
| `GenerateCommand` | 同上 | 折区块坐标 `x>>4,0,z>>4`、interval 缺省 `-1` |
| `ModListCommand` | 同上 | 依赖新补的 `ModList#applyForEachModFile(Function<IModFile,T>): Stream<T>` |

## 余下 1：`TagsCommand`（上游字节码 870 行，本类最大）

已经读出来的**全部事实**（不需要再 dump）：

- 静态成员：`PAGE_SIZE`（`long 8l`）、`ROOT_REGISTRY_KEY = ResourceKey.createRegistryKey(new ResourceLocation("root"))`、
  三个异常类型（`UNKNOWN_REGISTRY` = `DynamicCommandExceptionType`，`UNKNOWN_TAG` / `UNKNOWN_ELEMENT` = `Dynamic2CommandExceptionType`）。
- 命令树：`tags` → `requires(hasPermission(2))` → `registry` 参数（`ResourceKeyArgument.argument(ROOT_REGISTRY_KEY)`，
  suggestions = `suggestRegistries`）→ 三个子命令 `list [page]` / `get <tag> [page]` / `query <element> [page]`，
  `page` 一律 `IntegerArgumentType.integer(1)`。
- 三个执行体的公共骨架：`getResourceKey(ctx,"registry",ROOT_REGISTRY_KEY).orElseThrow()` →
  `source.getServer().registryAccess()`（`RegistryAccess$Frozen`）→ `.registry(key)` 或 `orElseThrow(UNKNOWN_REGISTRY)` →
  取 tag/element → 发一行 `sendSuccess(..., false)` → 返回条数（`long → int`）。
- `createMessage(header, countKey, copyKey, total, page, color, supplier)` 的字节码结构已完整读出：
  `supplier.get().sorted().collect(joining("\n"))` 拼剪贴板文本；`pages = (total-1)/8 + 1`；
  `page = Mth.clamp(page, 1f, pages)`；`Component.translatable(countKey, total)`；`total>0` 时
  `withStyle(Style → applyFormat(GREEN) + ClickEvent(COPY_TO_CLIPBOARD, all) + HoverEvent(SHOW_TEXT, translatable(copyKey)))`
  再 `ComponentUtils.updateForEntity` 那一步；`Component.translatable("commands.forge.tags.page_info", msg, page, pages)`；
  末尾 `stream.skip(8*(page-1)).limit(8).map(literal).map(withStyle(color)).map(translatable("\n -").append)`
  逐条 `append` 进 `Component.literal("")`，最后 `header.append("\n").append(out)`。

**未定的只剩 4 个 deep lambda 的精确形态**（它们只影响「列出来的名字长什么样」，不影响命令是否可分发）：

- `lambda$listTags$14` 里 `getTags()` 之后那**两次** `map` 分别是谁（`$13` 已确认是
  `Named#unwrap()` → `Either.map(TagKey#location()::toString, Object::toString)`，第二次 `map` 的目标还没读出）。
- `lambda$listTagElements$19` 的 `Holder#unwrap()` → `Either.map(f1,f2)` 两个函数各是什么。
- 同上，`queryElementTags$25` 的 `Holder#tags()` 之后那一次 `map`。
- `suggestRegistries` 里 `registryAccess().registries().map(...).map(...).map(...)` 三段各是什么。

这四条要么把 `tags.txt` 中对应 lambda 的 `BootstrapMethods` #38/#39/#40/#41/#32/#34/#35/#36/#23/#24/#25 逐条读出来
（`javap -v` 里已经带着 `REF_invokeVirtual …` 的原文），要么就停在这里——**不许按想象写**（`net.minecraftforge/**` 的规矩：
假值比缺口更贵）。

## 余下 2：`TrackCommand`（4 个嵌套类）

4 个嵌套类的字节码都已 dump 到 `~/.capy/work/forge-shims/track-*.txt`，命令树与文案键全部读出：

- `StartTrackingCommand`：`start` → `te <duration>` / `entity <duration>`，`IntegerArgumentType.integer(1)`，
  文案 `commands.forge.tracking.be.enabled` / `commands.forge.tracking.entity.enabled`。
- `ResetTrackingCommand`：`reset` → `te` / `entity`，文案 `commands.forge.tracking.be.reset` / `commands.forge.tracking.entity.reset`。
- `TrackResultsEntity` / `TrackResultsBlockEntity`：两个「看结果」子命令（dump 在 `track-TrackResults*.txt`，
  读的时候注意那两个文件是 GBK 落盘的，`read` 会报 not valid UTF-8，用 `iconv -f gbk -t utf-8` 先转）。
- `TrackCommand` 本体：`TIME_FORMAT = new DecimalFormat("#####0.00")`（`static {}` 原文）、
  `track` 挂 `start` / `reset` / 两个结果子命令（注意字节码里 **`start` 被挂了两次**，第 41 与 44 行都是
  `StartTrackingCommand.register()`——这是上游的真实形态，照抄）。

**已落地（2026-12-18）**：`net/minecraftforge/server/timings` 的两个类与本类都已补上——
`TimeTracker` + `ForgeTimings` 在 `lane/b/server-timings`（`2263c4856`），`TrackCommand` 与 `TPSCommand` 在
`lane/b-timings-track`。

**更正上一版这里的一条猜**：本文件早先写「两个结果子命令大概还用到它的 `TimeRecord` 列表」——
**上游 47.4.28 的 `server/timings` 包里没有 `TimeRecord` 这个类型**，只有 `TimeTracker` 与 `ForgeTimings`
（`javap -p` 两只类、源码树同样两只）。“统计列表”就是 `TimeTracker#getTimingData()` 返回的
`ImmutableList<ForgeTimings<T>>`：每个被统计对象一条，内部是 `int[101]`（0..98 是耗时、100 是环形写指针）。
读 `TrackCommand$TrackResults*` 那两份 dump 时照这个模型读，不要再去找 `TimeRecord`。

## 工具（可复用，已在 `~/.capy/work/forge-shims/`）

- `map.py`：`mojmap 名 → SRG m_/f_ → intermediary method_/field_` 三段串查。
  `python map.py srg m_82127_` → `method_9247`；`python map.py mem <mojmap类> <成员名…>`。
  **注意 intermediary 的成员名不带尾下划线**（`method_9247`），SRG 名带（`m_82127_`）——第一版按 SRG 写，
  编译直接红 5 处「找不到符号」。
- `dims.txt` / `entity-list.txt` / `gen.txt` / `modlist.txt` / `tags.txt` / `track*.txt`：6 个命令类与嵌套类的
  `javap -p -c -s` 原文 dump。
