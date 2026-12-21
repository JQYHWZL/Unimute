# C 桶（原「需原版锚点」）逐类取证结论

> 一句话：**137 个类里 70 类（149 行）其实挂得上**——上一轮把其中 42 类记成「原版无引用点」是**判据的错**，
> 不是原版没有。逐类表在本目录的 `c-bucket-evidence.tsv`。

## 判据怎么来的（四跳，第四跳是这一轮的纠正）

| 跳 | 做什么 | 产出 |
| --- | --- | --- |
| ① | 按**外层类简单名**在 Forge 打过补丁的客户端 jar 里搜常量池，命中的类 `javap -p -c` 归到成员 | 55 个类有引用点 |
| ② | 原版类调 `ForgeEventFactory`/`ForgeHooks`、投递在那个方法里（绝大多数事件是这个形态） | 126 个投递方法 / 223 行 |
| ③ | 按外层简单名做 **mod 自有事件 / 宿主可自主投递** 归类 | 生成上一轮的三桶 |
| ④ | **按完整内部名（含 `$嵌套子类`）重搜一遍** | **37 个类有精确引用点**，其中 42 个是③里被误判的 |

**③ 错在哪**：`ScreenEvent$Render$Post`、`EntityRenderersEvent$RegisterRenderers`、`InputEvent$MouseButton$Pre`
这些事件的构造点原版里都有（`Screen#m_232761_`、`EntityRenderDispatcher#m_6213_`、`Minecraft#m_91277_`），
但③用「外层类名」去聚合，`$` 之后那一截被抹掉，于是一整批嵌套子类被记成「原版无引用点」。
这与仓里那条老教训是同一形状：**「查不到」先要排除「我们的判据写错了」**。

## 四档结论（136 个类 / 296 行）

| 档 | 类 | 行 | 含义 | 下一步 |
| --- | --- | --- | --- | --- |
| **A 已接** | 2 | 17 | 本轮接上投递点（`RegisterEvent`、`RegisterCommandsEvent`）或接上调用方（`ModConfigEvent$Loading/Reloading/Unloading`） | 无 |
| **B 可挂未接** | 70 | 149 | 客户端 jar 里点得出「类#成员」，钩子写出来就能接 | 排期项，落点已给 |
| **C 垫片自投但零调用方** | 2 | 2 | 我们的垫片里构造了它，投递方法全仓没有调用方 | 接一条调用即可 |
| **D 无构造点** | 62 | 128 | 客户端打补丁 jar 内**零引用点**（原版与 Forge 类都没有） | 见下「不做清单的理由」 |

余量：名册总行 321，上表覆盖 296 行；差 25 行不是 `net/minecraftforge/**` 事件类（Fabric 常量、
`@Mod.EventBusSubscriber` 类级证据、模组自有事件），归别的桶。

## B 桶前 10（可挂、未接；落点已给）

| 行 | 事件 | 锚点（intermediary / mojmap） |
| --- | --- | --- |
| 11 | `RenderLevelStageEvent` | `LevelRenderer#m_109599_`（`renderLevel`）、`GameRenderer#m_109089_` |
| 10 | `PlayerInteractEvent$EntityInteract` | `MultiPlayerGameMode#m_233746_` 一族、`ServerPlayerGameMode` |
| 7 | `LevelEvent$Unload` | `Minecraft#m_91156_`（换世界） |
| 6 | `LevelEvent$Load` | `ClientLevel` 构造 / `MinecraftServer#m_129815_` |
| 6 | `EntityRenderersEvent$RegisterRenderers` | `EntityRenderDispatcher#m_6213_`（资源重载） |
| 5 | `ScreenEvent$Render$Post` | `Screen#m_88315_`（`render`）RETURN |
| 4 | `BlockEvent$BreakEvent` | `ServerLevel#m_46590_` 一族 |
| 4 | `PlayerInteractEvent$RightClickItem` | `MultiPlayerGameMode` 私有入口 |
| 3 | `ScreenEvent$Init$Post` | `Screen#m_232761_`（`init`）RETURN |
| 3 | `EntityJoinLevelEvent`（子类形态） | 已在 A 桶接上，子类另算 |

**这些不是「再说吧」**：每一条的落点都是普查读出来的；接的时候仍要按
`handoffs`→`docs/anchors/game-event-anchors.md` 那道门，用 `javap -p -s` 核描述符，并在
`GameEventAnchors` 里登记（记录表不写理由 → 用例红）。

## 不做清单的理由（D 桶 62 类 / 128 行）

判据：**Forge 打过补丁的客户端 jar 里零引用点** —— 原版类不构造它，Forge 自己的类也不构造它。
这不是「我们没找到」，是「在两个来源里都没有」。落在这一档的事件按形态收进三类，理由各不相同：

1. **服务端专属**（例如 `MissingMappingsEvent`、`RegisterGuiOverlaysEvent` 的部分子类）：
   构造点在**专用服务器包**或客户端专用的另一份入口里，而手上只有客户端 jar。要定锚必须先取得
   对应 jar 并重跑 ④ —— 现在写「接不了」是撒谎，写「接上了」更是。
2. **上游由 Forge 自己的管理器发**（不在原版方法里，也不在补丁点里）：
   例如 `ModelEvent$BakingCompleted`（模型烘焙收尾）与 `ClientPlayerNetworkEvent$*`（连接生命周期）。
   这类要么给一条宿主自建的时机（像 `RegisterKeyMappingsEvent` 那样紧跟某个阶段），要么承认我们没有那个管理器。
3. **由模组或第三方自己发**：这一类本该在扫描器里走 `EVENT_SELF_DISPATCHED`，出现在这里说明它的类
   在 `net/minecraftforge/**` 底下却由模组构造——需要逐条看调用方，不能整批处理。

**所以 D 桶的正确表述是「缺锚点，且缺的是哪一类锚点还没取证到」**，不是「原版没有这个事件」。
下一步动作（写入交接、不在本轮做）：取专用服务器 jar + 逐个 `javap -c` 找构造点，把 D 桶压成 B 或 C。

## 本轮真接上的三条（A 桶）

| 事件 | 原来为什么零投递 | 本轮接法 | 判据 |
| --- | --- | --- | --- |
| `RegisterEvent`（11 行 / 6 件） | 垫片里 `RegisterEvent` 与 `register(...)` 都实现了，**没有一处构造并投递它** | `RegistryBridge#postRegisterEvents`：落地**之前**按「注册表 × 模组」各投一次（`postModBus`），只投这次真要落地的那几张表 | `DispatchSites` 行 + `DispatchSitesEvidenceTest`；13 件判定面读数 |
| `RegisterCommandsEvent`（6 行 / 4 件） | 投递点早就在（`ForgeEventFactory#onCommandRegister`，`Commands#<init>` RETURN 调它），**记录表里没有这一行** | 补 `DispatchSites` 行（证据：`new RegisterCommandsEvent(...)` + `MinecraftForge.EVENT_BUS.post(event)`） | 同上 |
| `ModConfigEvent$Loading/Reloading/Unloading`（3+4+1 行） | `ConfigTracker#loadConfigs` 四步齐全，`ModConfigLoading.afterEntrypoints` **全仓零调用方** | `HostLauncher` 在 `FMLConstructModEvent` 之后、落地与 COMMON_SETUP 之前调一次（上游同序） | `ModConfigLoadingDispatchTest`：从盘上的 TOML 走到监听器，值必须是盘上的值 |

## 改前 / 改后读数（13 件判定面，同一棵树两栏实测）

| | `EVENT_UNMAPPED` | 涉及制品 | 事件类 |
| --- | --- | --- | --- |
| 改前 | **321** | 11 | 136 |
| 改后 | **304** | 11 | 134 |
| 差额 | **−17** | 0 | −2 |

差额逐条对上：`RegisterEvent` **−11**、`RegisterCommandsEvent` **−6**。`ModConfigEvent$*` 在改前就已经是
`EVENT_DISPATCHED_BY_SITE`（投递点在 `ModContainer#dispatchConfigEvent`），本轮补的是**调用方**，不影响这两栏。

**必须说清的口径**：判定面（`LoaderMain` 的静态计划）**不走落地**，所以 `postRegisterEvents` 的
`registry-event …` 自证行在这一轮 13 件读数里**一条都没有出现**——这是「没被驱动」，不是「没派发」。
`DispatchSites` 证明的是「投递点在、且从这个文件之外能被走到」（源码级判据，与 13 条生命周期行同一档），
**真机上第一次经过落地**才是它的首次真实取证，由 CI/真机给。别把上表的 −17 读成「这 17 行在游戏里已经通了」。

## 复算

```bash
python ~/.capy/work/evmap2/census4.py      c-evidence.tsv > anchors-nested.tsv   # 第四跳（完整内部名）
python ~/.capy/work/evmap2/classify-c.py   "cbefore/single/*.out" > c-evidence.tsv
```
