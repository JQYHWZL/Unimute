# 双视图评审（UNIM-199）：「报错双视图」的现状、缺口与两条路径

> 评审对象：启动摘要的三节（修饰符差异 / 按条件适用跳过 / 注册默认键）与「玩家可见三段」（原因 / 定位 / 动作）。
> 视角：启动摘要三节 + 「隐藏未实现项」那条线。**本文件只评审，不含实现。**

## 1. 现状：两条视图共用哪一份数据，开发者细节现在打在哪

**共用的一份**（玩家看到的界面）：

| 出处 | 数据来源 | 谁在渲染 |
| --- | --- | --- |
| 三节正文（修饰符差异 / 按条件跳过 / 注册默认键） | `StartupGaveUp`（静态例外表 + `MixinPreflight.Plan` + `RegistrationDefaults`） | `StartupGaveUp#lines()` **一处**；`LoadOutcomeModel#gaveUp` 只转发（#1050） |
| `abandoned …` 逐条 | `LoadReport#abandonedLines()` | `HostLauncher#reportAbandoned` 转发 |
| `abandoned-host …`（宿主界面缺失） | `HostBridge.gaps()` | 同上（`FacadeGap#line()` 同一份文本） |
| `gap-line …`（一件模组文件一句人话） | `GapNotice.notices(report)` | 同上 |
| `class-reference …`（缺类三数 + 前 10） | `ClassReferenceSweep.Result`（`publish`/`last` 同一对象） | 同上 |
| `class-transform …`（我们改过的原版 access） | `ClassTransforms.appliedLines()/skippedLines()` | 同上 |

结论：**玩家看到的界面已经是「一份数据、一处渲染」**——这点是今天几笔（#919 / #1050 / #1014）刚收口的，别再动它。

**开发者细节**（玩家不那么需要、排障必需）现在分散在四处：

1. stdout 判决行：`PASS` / `REFUSED` / `refusal 类别/码 clause=… subject=… detail=…`；
2. `--dump-unmapped` 的完整未承载声明清单；
3. 游戏目录 `unimute-report.json`（artifacts + details）；
4. 日志里的过程行：`mod-mappings.walk-miss …`、`host-index …`、`references skipped reason=…`、`CONFIG_FILE_CONFLICT …`、`static-member-patch unavailable …`。

**问题就在这里**：第 4 类里有几条**实际上是玩家看得见的未实现项**，却只活在日志里——见下一节。

## 2. 缺口：玩家知情权在启动摘要里缺哪几行（逐条带码）

| 缺口 | 现在只在哪 | 后果（玩家视角） | 码 |
| --- | --- | --- | --- |
| **模组配置整条不生效** | 日志 `mod-mappings.walk-miss owner=…/BalmConfig member=registerConfig(…)` | 玩家改了 `config/*.toml` 完全没反应，界面上没有任何一行说「这个模组的配置没被读」 | `MOD_MAPPINGS_WALK_MISS`（**建议新登**；今天是裸日志行） |
| **配置文件抢同一个文件名** | stdout `CONFIG_FILE_CONFLICT file=… first=… second=…` | 两个模组抢一个文件名时，玩家只看到其中一方的键生效，摘要里没有这一行 | 既有 `CONFIG_FILE_*` 一族（登记表里查得到，摘要未消费） |
| **静态成员补丁整批不可用** | 日志 `static-member-patch unavailable code=STATIC_MEMBER_PATCH_UNAVAILABLE table-rows=16 donors=absent` | Forge 补丁形态的成员一个都没长出来，引用它们的模组会在运行期 `NoSuchMethodError`，摘要无此行 | `STATIC_MEMBER_PATCH_UNAVAILABLE`（登记过，**产出点未进摘要**） |
| **引用扫描没跑**（读不出映射表） | 日志 `references unavailable code=REFERENCE_SCAN_IO` + 界面缺失（#1035 刚补登记） | 「我们瞎了」现在有记录，但仍**不是玩家看到的界面的一行**（玩家看不到三数） | `BootCode.MAPPINGS_UNREADABLE`（#1035 起有登记） |
| **按条件跳过只报 0 条的说明行** | 摘要 `plugin-gated 0 条：…`（有）／非 0 时逐条（有） | 这一条**没有缺口**，列在这里是为了说明「已有」与「缺」的边界 | — |

判据口径：**凡是「模组按上游写法做了某件事，而我们没做」的，都必须在摘要里有一行**；「我们没有这条能力」与「模组写错了」不许合成一句。

## 3. 两条路径

### A. 现状加三条产出点（不新建模型）

把上表前三条各自接到**已有的**产出点：`HostBridge.recordGap(code, subject, detail, attribution)`。
摘要那一节的渲染不动（`reportAbandoned` 已经逐条打 `abandoned-host …`）。

- **代价**：三条 `recordGap` 调用点 + 三条用例（每条一个「空态也打」+ 一个「命中即打」）。
- **出错模式**：容易把「开发者视角的细节」整段塞进 summary（噪音），所以要**每人一句人话**、细节指到日志行号；
  另一个风险是 `recordGap` 被当成垃圾桶——凡是「想记点什么」都往里扔，最后这一节读者不看了。约束：只收「玩家能感知的功能缺失」。

### B. 新建「玩家看到的界面摘要」独立模型（`PlayerFacingDigest`）

从 `LoadReport` + 界面缺失 + 三节数据**再合成一份**专供玩家看到的界面（三段式：原因 / 定位 / 动作），开发者视图保持日志。

- **代价**：一个新模型 + 一套三段式渲染 + 与 `LoadReport` 的核对用例（否则两份数）。
- **出错模式**：**第二份数据源**。这正是本仓反复吃亏的形态（「摘要说 11 条、文件里 11 条」对不上），
  而且新模型的每个字段都要回答「它从哪来、谁喂」，维护成本随字段线性增长。

## 4. 推荐：A。为什么否掉 B

- **A 把缺口补在已有的唯一合成点上**：`HostBridge` 的界面缺失一节本来就是「我们没做到」的出口，
  三节 + 界面缺失 + `abandoned` 已经是同一份渲染；再多一个模型只会让「谁在渲染」重新变成三个答案。
- **B 的唯一收益是「玩家三段式文案更整齐」**，而这个收益可以靠**给每条 gap 加一个 `userAction` 字段**拿到
  （行走在 A 的路上），不需要第二份数据。
- 反过来说：**如果将来要按「玩家/开发者」两种读者各出一份文件**，那才值得 B；现在两份读者读的是同一屏，
  分家只会先出分歧。

## 5. 与 195 互驳时要先核的三件事

1. `MOD_MAPPINGS_WALK_MISS` 该不该新登（今天是裸日志行）——若 195 主张复用既有码，请它指出是哪一枚、语义为何覆盖「模组自带 API 的成员投影走不到」；
2. 三条缺口是否**同优先级**：我倾向「配置不生效」>「静态成员补丁不可用」>「引用扫描没跑」，理由是前者玩家必感、后者是观测；
3. 摘要长度：三条各加一行后，零模组启动的摘要正文会多 3 行——**不许为此压缩已有行**（`-` 一行也不许省）。
