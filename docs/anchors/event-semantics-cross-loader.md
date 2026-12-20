# 事件层的时序与线程语义：三家上游对照 + 我们的选择

> 用户 2026-12-20 定调：**借鉴三家上游，只借鉴；我们做得更好的地方不借鉴。**
> 每条结论带出处行号；取不到的写「未取到」+ 取不到的原因，**不写「大同小异」**。

## 取证来源（同一次取数）

| 上游 | 版本 / 引用 | 取到的文件 |
| --- | --- | --- |
| Forge FML | `~/.capy/work/unim315/upstream/forge`（本地检出，47.x 系列） | `fmlcore/src/main/java/net/minecraftforge/fml/ModLoader.java`、`ModLoadingStage.java` |
| Forge EventBus | `MinecraftForge/EventBus@6.2.x`，`src/main/java/net/minecraftforge/eventbus/EventBus.java`（372 行） | 已取 |
| Fabric loader | `fabric-loader-0.15.11-sources.jar`（本地 `~/.capy/work/shimA/upstream/`） | `FabricLoaderImpl.java`、`EntrypointContainerImpl.java`、`EntrypointStorage.java` |
| NeoForge | — | **未取到**：`neoforged/NeoForge@1.20.1`、`@1.20.x`、`neoforged/FancyModLoader@1.20.1` 三个路径 + `maven.neoforged.net/releases/net/neoforged/neoforge/` 全部 404 / 空响应（本机到该 host 取不到） |
| Fabric API（事件总线实现） | `FabricMC/fabric-api@1.20.1` 的 `fabric-api-base/.../api/event/ArrayBackedEvent.java` | **未取到**：该路径在 1.20.1 分支上返回 404（仓库已改版为 `26.x` 布局，1.20.1 的旧路径不再服务） |

**因此下面「Fabric」「NeoForge」两栏的事件总线实现对比不完整**——Fabric 一栏的结论只覆盖 loader 侧（入口点次序/线程/异常），
事件总线侧的「取消与并行」「异常传播」两轴**未取到**；NeoForge 一栏四轴全部**未取到**。
不许把这两格读成「一样」，它们只是没取到。

---

## 轴 ①：入口点 / 生命周期事件的次序

| | 证据 | 行为 |
| --- | --- | --- |
| **Forge** | `ModLoader.java:190` `stateList.forEach(mls->dispatchAndHandleError(...))`；阶段枚举 `ModLoadingStage.java:29/33/39/43/47/51` = `CONSTRUCT → COMMON_SETUP → SIDED_SETUP → ENQUEUE_IMC → PROCESS_IMC → COMPLETE` | 阶段**串行**推进；每个阶段内部由 `ModWorkManager` 决定并行度（`ModLoader.java:202-212` 的 `syncExecutor`/`parallelExecutor`） |
| **Fabric** | `FabricLoaderImpl.java:371-378` `invokeEntrypoints` 先取 `Collection<EntrypointContainer<T>>` 再逐个 `invoker` | 同一入口点 key 的模组**按容器集合顺序串行**调用；没有 Forge 那种阶段机 |
| **NeoForge** | **未取到** | — |

**我们的选择**：抄 Forge 的阶段名与次序（`RegistryBridge.lifecycleStageNames()` 的五条与上表 5 个阶段一一对应，
`HostLauncher` 里写死 `construct → 落地 → common setup → enqueue → process → client setup → complete`），
**不抄**它的 `VALIDATE/LOAD/ERROR` 前段（那是 FML 自己的装载期，我们由转换/预检两段代替）。
`RegisterKeyMappingsEvent` 的位置按上游 `ClientModLoader` 的次序（紧跟 `FMLClientSetupEvent`）——这条不在阶段枚举里，是客户端专属。

## 轴 ②：事件派发的线程

| | 证据 | 行为 |
| --- | --- | --- |
| **Forge** | `EventBus.java:302-319` `post(Event, IEventBusInvokeDispatcher)`：`for (; index < listeners.length; index++) wrapper.invoke(...)`——**没有任何 executor / 线程切换** | 派发在**调用方线程**上同步完成；主线程轮询 tick 就派 tick 事件，渲染线程触发就派渲染事件 |
| **Fabric** | `FabricLoaderImpl.java:371-378`：`invokeEntrypoints` 直接在当前线程 `invoker.accept(...)` | 同上：调用方线程 |
| **NeoForge** | **未取到** | — |

**我们的选择**：与两家一致——**派发在调用方线程**，我们从不搬运线程。这一条的后果必须写清：
`InputEvent$Key` 的钩子挂在 `KeyboardHandler#keyPress` 上，于是监听器**在渲染线程**跑；
`EntityJoinLevelEvent` 挂在实体入世界上，服务端与客户端各自在自己的线程上跑。模组代码里 `@SubscribeEvent`
不保证在主线程——这与上游完全一致，**不是我们的缺口**。

判据：`EventThreadSemanticsTest` —— 在另一个线程 `post`，监听器观察到的线程必须是**那个线程**（不是主线程）。

## 轴 ③：可取消与可并行

| | 证据 | 行为 |
| --- | --- | --- |
| **Forge** | `EventBus.java:167` `checkCancelled = e -> !e.isCanceled()`；`:318` 返回值 `event.isCanceled()`；派发循环 `:314-317` 中出事即抛 | 取消是**事件对象上的状态**，派发机据此跳过 `receiveCancelled=false` 的监听器；「并行」只存在于**装载期**（阶段内部的 mod work），**派发本身从不并行** |
| **Fabric loader** | 入口点 invoker 串行（`FabricLoaderImpl.java:378`） | loader 侧无取消概念 |
| **Fabric API（事件总线）** | **未取到**（见上） | — |
| **NeoForge** | **未取到** | — |

**我们的选择**：取消语义照 Forge（`@Cancelable` 才允许 `setCanceled`，否则抛 `UnsupportedOperationException`；
派发时读 `isCanceled` 决定跳过），**并加一条上游没有的判据**：`EventDispatch.Subscriber` 带 `bus` 字段，
游戏总线与每模组 mod 总线互不投递（见 `EventBusIdentityTest`）。派发**不并行**——与 Forge 一致：
并行派发会让「谁先看到事件」变成调度问题，而模组的回调从来不是按并行写的。

## 轴 ④：异常传播

| | 证据 | 行为 |
| --- | --- | --- |
| **Forge EventBus** | `EventBus.java:313-317`：`catch (Throwable throwable) { exceptionHandler.handleException(...); throw throwable; }` | **立即中止**：一个监听器抛，后面的监听器**一个都不跑**，异常继续往上抛 |
| **Forge FML** | `ModLoader.java:230-236`：`catch (CompletionException e) { loadingStateValid = false; ... LOGGER.fatal(...) }` | 阶段失败即**整场装载失败**，不再推进下一阶段 |
| **Fabric loader** | `EntrypointContainerImpl.java:50-56`：`getEntrypoint()` 里 `catch (Exception ex) { throw new EntrypointException(key, modId, ex); }` | 入口点抛错**立即上抛**中止启动 |
| **NeoForge** | **未取到** | — |

**我们有意不抄这一条**（用户 2026-11-29 定，本节给出对照量化）：

- **逐监听器隔离**：一个监听器抛异常只让**这一条**这一轮不生效，派发继续，失败按「监听器 + 根因」归族记账
  （`EventDispatch.listenerFailures()` / `failureSummaryLine()`），启动摘要里逐条打印。
  理由是可观测性：Forge 那种「一个抛了就全停」在真机上**一次只能暴露一个缺陷**，
  而 A 组（车万女仆 + 2 附属）实测第一个缺陷在 tick 上就把进程带走了。
- **`--strict` 保留上游行为**：`EventDispatch.strict(true)` 时第一个失败即带码抛出，玩家的选择权不被我们剥夺。
- 会话末尾 \(\text{（不是缺口）}\)：我们**没有** FML 那种「阶段失败即拒绝启动」的语义——阶段事件投不出去时记缺口并继续，
  这与「能力缺口默认继续加载」的既定口径一致。

判据：`EventDispatchFailureIsolationTest` —— 三个监听器（抛 / 正常 / 抛），断言：正常的那个**仍然被调用**、
失败按族记账为 2、`--strict` 下第一个就抛。

---

## 我们做得比三家都好的两处（保持，不借鉴）

1. **跨模组继续并记账**：见轴 ④。上游三家都是「抛了就停」，我们是「隔离 + 归族 + 摘要 + `--strict` 可选」。
2. **每模组总线真隔离**：`ForgeEventBus.modBus(id)` 按 id 缓存、`Subscriber.bus` 参与过滤（`EventBusIdentityTest` 五条）。
   Forge 的 mod bus 隔离是**靠每模组一个对象**实现的；我们同样是每模组一份对象，**且**在单表里再带一层
   `(bus, owner)` 判据——两条判据同时成立才算投递，所以「对象拿错了」与「过滤写错了」不会互相掩盖。

## 没做的（如实登记）

- **NeoForge 全部四轴**：本机取不到源码（见首表），不许用「它是 Forge 的 fork」当证据——那是转述，不是行号。
- **Fabric API 事件总线的两轴**（取消与并行、异常传播）：路径已不服务，同样不许拿 loader 的行为代答。
- **下游要补的**：等 CI 机器上有网时取 `neoforged/NeoForge@1.20.1` 的 `net/neoforged/bus/api/*` 与
  `fabric-api@1.20.1` 的 `ArrayBackedEvent.java`，把上表两格补齐；补齐前这两格一律按「未取到」引用。
