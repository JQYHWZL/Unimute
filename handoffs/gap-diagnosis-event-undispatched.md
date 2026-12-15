# 缺口诊断：`EVENT_UNMAPPED` —— 真缺口在「没人 post」，不在「派发表」

**一句话**：订阅扫描器只认六条 `EventKind` 投影，而**垫片自己就会投递一大批 Forge 事件**
（`MinecraftForge.EVENT_BUS.post(new …)`）。于是「已经在派发的事件」也被记成 `EVENT_UNMAPPED`——
账本朝悲观方向说谎。修法是给扫描器一张**「我们真的 post 过」**的表，每行带投递点。

> **第一版更正**：初稿只看了 `dev.unimute.host` 里的 `EventDispatch.post`，漏了
> `src/main/java/net/minecraftforge/**` 垫片自身的 post 调用，因此把 5 类「已投递」误判成「没实现」。
> 本文是重查后的版本。

## 三档（逐类查过投递点）

| 档 | 类型 | 依据 |
| --- | --- | --- |
| ① 已投递、扫描器不认 | `TickEvent$ClientTickEvent` | `src/main/java/net/minecraftforge/event/ForgeEventFactory.java:1009` |
| ① | `LivingEvent$LivingTickEvent` | `src/main/java/net/minecraftforge/common/ForgeHooks.java:220` |
| ① | `PlayerEvent$Clone` | `src/main/java/net/minecraftforge/event/ForgeEventFactory.java:580` |
| ① | `PlayerEvent$StartTracking` | `src/main/java/net/minecraftforge/event/ForgeEventFactory.java:380` |
| ① | `FMLCommonSetupEvent` | `src/main/java/dev/unimute/host/RegistryBridge.java:937`（反射 post，grep 不到 `post(new …)` 形态） |
| ② 没人 post（真缺口） | `FMLClientSetupEvent`、`AttachCapabilitiesEvent`、`EntityRenderersEvent$AddLayers`/`$RegisterRenderers`、`RegisterKeyMappingsEvent`、`InputEvent$Key`、`ItemTooltipEvent`、`ScreenEvent$*`、`PlayerInteractEvent$RightClickItem`、`EnderManAngerEvent`、`LivingDropsEvent`、`BlockEvent$BreakEvent`、`OnDatapackSyncEvent`、`EntityAttributeCreationEvent` 等 | 全仓 `post(new <类型>` 0 命中；垫片只有类型壳 |
| ③ 故意不实现 | `UndispatchedClientEvents` 那三条（客户端外观定制） | 走**另一个码**，不在这 24 个里 |

## 本笔做的（①档）

新增 `host/PostedForgeEvents`：事件内部名 → 投递点（`文件:行`）。扫描器在判「我们不认识这个事件类型」之前
先查它；命中则打印 `EVENT_DISPATCHED_BY_SHIM mod=… event=… site=…` 并**不记缺口**。
表里**没有投递点的行不许进**（②档照旧记缺口，反方向用例守着）。

## 实测（同一件、同一模式）

`curios-forge-5.14.1`（计划模式）：`EVENT_UNMAPPED` **23 → 19**，其中 4 条改走
`EVENT_DISPATCHED_BY_SHIM`（ClientTickEvent / Clone / StartTracking / 另一条）；判决仍 `PASS`。
`geckolib-forge-1.20.1-4.8.6`：本轮只量到修后 **4**（修前在同模式下未测——早先那个 9 是装载模式的
重复渲染数，两个模式不能直接比）。

## 下一支（②档）

按成本排：`FMLClientSetupEvent`（启动阶段该发，构造参数现成，需要新投递点 + `ModLoadingStage.CLIENT_SETUP`）
→ `EntityRenderersEvent$*` / `RegisterKeyMappingsEvent`（要合成客户端上下文）→ `ScreenEvent$*` / `InputEvent$Key` /
`ItemTooltipEvent`（要接客户端钩子）。`OnDatapackSyncEvent` / `EntityAttributeCreationEvent` 我们还没有对应阶段。
