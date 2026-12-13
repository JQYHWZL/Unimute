# EVENT_UNMAPPED：CI 读数复核（2026-12-13，UNIM-167）

只读代码 + CI 产物，**本机没有跑任何测试或脚本**。所有数字来自 GitHub Actions 日志与它上传的 `judge-reports` 产物。

## 结论

1. **「已投递事件表」在真实制品上确实生效**：计划面日志里有 **35 条** `EVENT_DISPATCHED_BY_SHIM`，分布正好落在那 5 个已投递类型上；522 条 `EVENT_UNMAPPED` 里**没有任何一条**属于这 5 个类型。
2. **「计划侧可见性」也生效**：每条 `DEBT 放弃：EVENT_UNMAPPED …` 行尾都带「（计划面可见性：这条在装载期同样记，计划面此前看不见）」。
3. **读数从 0 涨到 522 不是回归，是可见性**：修前那棵树（head `d99a29fe`，run 49026343428）的计划面日志里 `EVENT_UNMAPPED` **一条都没有**——计划面那时根本不打这个码。
4. **「表消掉了几条」这个差值取不到**：没有一个 CI head 是「计划面可见 + 表未落地」的中间态（两笔一起进的 main），所以只能给「表生效」的正向证据，给不出净降数。记**未取到**，不拿跨树相减当趋势。
5. **发现两处与「表不许漂」不符**（见下节）。

## 读数（head ≠ 当前 main，必须一起看）

| 项 | 值 |
| --- | --- |
| 读数 head | `f7a60560a19bd924a1a53b38924785bfea7ed8d5`（run 49087081800，`batch acceptance` success） |
| 当前 main | `344c8a641ff564292fe2e2e0cf6ba323b26da9b5`（读数之后 main 又合了 docs 件） |
| 语料 | 45 件，`ACCEPTANCE_BATCH group=all total=45 PLAN_OK=4 PLAN_PARTIAL=22 REFUSED_OURS=1 REFUSED_MOD=18` |
| `EVENT_DISPATCHED_BY_SHIM` | **35** 条（TickEvent$ClientTickEvent 14 / FMLCommonSetupEvent 7 / PlayerEvent$Clone 6 / LivingEvent$LivingTickEvent 5 / PlayerEvent$StartTracking 3） |
| `EVENT_UNMAPPED` | **522** 条，属于上表 5 个类型的 **0** 条 |
| 基线 head `d99a29fe` | run 49026343428，同样 45 件，`EVENT_UNMAPPED` **0** 条（计划面尚未可见） |

样例（原文，来自 CI 产物 `judge-reports/logs/*.stdout`）：

```
EVENT_DISPATCHED_BY_SHIM mod=farmersdelight event=net/minecraftforge/event/TickEvent$ClientTickEvent site=src/main/java/net/minecraftforge/event/ForgeEventFactory.java:1009 callback=vectorwing/farmersdelight/client/event/KeybindEvents#preClientTick
DEBT 放弃：EVENT_UNMAPPED 模组=balm EV001 eventType [attachBlockEntityCapabilities(Lnet/minecraftforge/event/AttachCapabilitiesEvent;)V] 订阅的 Forge 事件类型 net/minecraftforge/event/AttachCapabilitiesEvent 不在宿主的规范事件身份表里（只有 [ … 六种]）：这条不会被派发，是我们没承载，不是模组写错了 @net/blay09/mods/balm/forge/capability/ForgeBalmCapabilities（计划面可见性：这条在装载期同样记，计划面此前看不见）
```

装载面那一侧：run 49087081800 的 `load-side acceptance` 作业日志里 `EVENT_UNMAPPED` 与 `EVENT_DISPATCHED_BY_SHIM` **都是 0 行**——那件作业只到 assemble，事件扫描在这个路径上没有产出，所以事件面只能在计划面观测。

## 两处「表不许漂」名不副实（建议派给 L5）

1. **javadoc 点名的闸门不存在**。`src/main/java/dev/unimute/host/PostedForgeEvents.java:24` 写着「`PostedForgeEventsDriftTest` 会对着源码扫 `EVENT_BUS.post(new …)`，表与扫出来的集合必须一致——多一条、少一条都红」。但 `git ls-files | grep -i PostedForgeEvents` 只有 `PostedForgeEvents.java` 与 `src/test/java/dev/unimute/host/PostedForgeEventSubscriptionTest.java`；后者两条用例是 `aPostedEventStopsBeingAGap`（表里的类型不再记缺口）与 `anEventNobodyPostsStillCountsAsAGap`（表外的照样记），**没有一条扫源码比对表**；`grep -rl "EVENT_BUS.post" src/test/java` 也是 0 个文件。也就是说：**表漂了没有任何东西会红**，而这正是「定义了失败形态却从不产出」那一族。
2. **缺口行的理由文案看不见表**。`HostRunner` 的理由写的是「不在宿主的规范事件身份表里（只有 […] 这六种）」，只提六种 `EventKind`，不提「另有 5 个类型我们真的投递过」。今天这 5 个类型不会出现在缺口行里（上面读数已证），所以现在只是措辞不完整；但只要有一条已投递类型的订阅掉了 post 点，读日志的人就无法从这行看出区别。修法：在理由末尾追加「（已投递表另计 N 条：<类型>）」，或把表里的类型一并列进括号。

## 判定

- 「已投递表 / 计划侧可见性」两笔：**按 CI 读数是生效的**，可以作为 EVENT_UNMAPPED 改善的依据引用（引 run 49087081800 / head `f7a60560a19b`，不要写成当前 main 的读数）。
- 净降数：**未取到**。
- 表漂闸门：**不存在**，按缺口挂给 L5（`host/**`），不是本笔修的。
