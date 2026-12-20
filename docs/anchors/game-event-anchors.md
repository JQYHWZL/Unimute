# 游戏内事件的锚点分桶（2026-12-20）

## 这份文件是什么

「游戏内事件」这一桶（UNIM-288 记的 325 行 / 137 类：输入、渲染、实体、世界、方块）的**逐类归属**，
以及每个归属的判据。分桶数据在 `game-event-anchor-buckets.tsv`（同目录），每行五栏：
`event / lines / artifacts / bucket / anchor_evidence`。

## 判据怎么来的（可复算）

1. **名册**：13 件 C 桶制品逐件跑判定面（`LoaderMain`，不出注入、不进世界），取 `EVENT_UNMAPPED` 行里的
   `eventType`。改前 367 行 / 11 件；按 `net/minecraftforge/**` 事件类聚合得 **143 类 / 342 行**
   （余下 25 行不是 Forge 事件类：Fabric 常量、`@Mod.EventBusSubscriber` 类级证据、模组自有事件，归别的桶）。
2. **一跳普查**（`census.py`）：把 172 个 `net/minecraftforge/**/event` 垫片类逐个在
   `forge-1.20.1-47.4.28-client.jar` 里搜常量池引用，命中的原版类再 `javap -p -c` 定位到成员。
3. **二跳普查**（`census2.py` / `census3.py`）：绝大多数事件不是原版类直接 `new` 的，而是原版类调
   `ForgeEventFactory.xxx(...)` / `ForgeHooks.yyy(...)`，投递发生在那个方法里。所以第二跳先扫垫片里
   「构造事件 + post」的方法，再反查原版类对它们的引用。三张表合计 390 + 166 + 223 行。
4. **成员级复核**：要真接的那几条，另用 `javap -p -s` 在 `libs/minecraft-1.20.1-intermediary.jar`
   上逐条核成员名与**完整描述符**，并写进 `dev.unimute.host.GameEventAnchors`，由
   `GameEventAnchorLedgerTest` 在真实客户端 jar 上解析一次（返回类型也比，因为 Mixin 按完整描述符匹配，
   而反射 `getDeclaredMethod` 只比名字与形参）。

## 三桶（改后口径）

| 桶 | 事件类 | 行 | 含义 |
| --- | --- | --- | --- |
| A 已接（真派发） | 5 | 36 | 钩子已写、投递点在 `DispatchSites`、有正例/反例用例 |
| B 锚点已知未接 | 44 | 106 | 普查点得出原版落点，但本轮没接（排期项，不是能力边界） |
| C 原版无引用点 | 94 | 200 | 原版类里既不构造它，也不调用发它的 Forge 方法 |

**A 桶的 5 条**：

| 事件 | 原版落点（intermediary + 描述符） | 取消语义 |
| --- | --- | --- |
| `InputEvent$Key` | `class_309#method_1466(JIIII)V` HEAD | 上游不可取消 → 不声明 `cancellable`，`setCanceled` 抛 |
| `EntityJoinLevelEvent` | `class_5579#method_31820(Lclass_5568;Z)Z` HEAD | `@Cancelable`，取消即这次实体不进世界（返回 `false`） |
| `ItemTooltipEvent` | `class_1799#method_7950(...)Ljava/util/List;` RETURN | 上游不可取消；改的是原版那张可变表 |
| `LivingAttackEvent` | `class_1309#method_5643(Lclass_1282;F)Z` HEAD | `@Cancelable`，取消即这次攻击不结算（返回 `false`） |
| `RegisterKeyMappingsEvent` | **无原版锚点**：上游 `ClientModLoader` 自己发，次序紧跟 `FMLClientSetupEvent` | 不可取消；由宿主序列投递 |

最后一条是这轮**分桶纠错**：它本来被记在「需原版锚点」那桶里，但它在上游根本不是原版方法里发的
（对 Forge 打过补丁的客户端 jar 做普查，原版引用数 = 0）。挂在原版上的做法既不存在也没必要。

## B 桶要接着做的读法

`anchor_evidence` 栏给出原版落点。**顶层类**那一栏可以直接用（形如 `类#成员`）；
**嵌套子类**（`Foo$Pre` / `Foo$Post` 这类）那一栏只到外层类——普查按键名搜，认不出是哪个子类的触发点，
接的时候必须再读一次补丁点的字节（哪条 INVOKE 之前/之后、有没有条件分支）。

## C 桶为什么不是「做不到」

`两个跳都为空` 只说明**原版客户端 jar 里没有引用点**，可能有两种：
① 上游从 Forge 自己的阶段/配置代码里发它（那就该走「宿主可自主投递」，像 `RegisterKeyMappingsEvent`）；
② 需要原版私有状态或返回值替换，我们没有等价推力。

这两种在报表里必须分开，所以 C 桶的每一行在真接之前都要先贴出补丁点字节。**不许**把「我们没取到」
写成「原版没有」。

## 复算

```bash
python ~/.capy/work/evmap2/census.py  <事件内部名清单> > anchors-all.tsv
python ~/.capy/work/evmap2/census3.py > anchors-forgeclasses.tsv
python ~/.capy/work/evmap2/gen-ledger.py "after/single/*.out"   # 机械分类（含上述嵌套类限制）
```
