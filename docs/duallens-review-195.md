# 报错双视图：评审（第一步，只评审不实现）

对象：`docs/duallens-review-195.md`。基线 `origin/batch/next = 90716d565`（含 `#1050` / `#1051`）。
作者线：UNIM-195。

## 1. 现状

### 1.1 用户三段 + 开发者视图现在长什么样

| 组成 | 位置 | 说明 |
| --- | --- | --- |
| 用户视图模型 | `src/main/java/dev/unimute/host/report/RefusalViews.java:26`（`record User(reason, where, action)`） | `lines()` 固定输出 `原因：/定位：/动作：` 三行，顺序即契约 |
| 开发者视图模型 | `RefusalViews.java:35`（`record Developer(code, subject, owner, clause, detail, evidence, suggestion, templateNote)`） | `lines()` 逐行 `code:/subject:/owner:/clause:/detail:/evidence:/suggestion:`，`templateNote` 非空时追加 `template-unfilled:` |
| 两视图同源构造 | `RefusalViews.java:105`（`of(code, subject, detail, evidence)`）、`:115`（带 `facts`）、`:87`/`:92`（`LoadRefusal` 两个重载） | 两视图都从同一份 `code/subject` 出发；文案取自 `CodeLabels` |
| 占位符填充与兜底句 | `src/main/java/dev/unimute/host/report/RefusalTemplate.java:62`（`fill`）、`:25`（`NEUTRAL_CAUSE`）、`:28`/`:31`（两句动作兜底） | 填不满→原因退通用句、动作按归属退兜底句，缺哪格写进 `template-unfilled:` |
| 上屏（启动前失败页） | `src/main/java/dev/unimute/boot/ui/BootFailureWindow.java:173`（玩家三段块）、`:179`（开发者区：码与首帧） | 玩家三段在最上，码/首帧降到开发者区、仍固定可见 |
| 页面数据 | `src/main/java/dev/unimute/boot/ui/BootFailure.java:124`（`Page` 增加 `views`）、`:128`（旧 4 参构造兼容）、`:133`（`playerLines()`）、`:164`（`page(...)` 现渲染） | 旧构造仍按同一份对象现渲染，测试不用改签名 |

三笔的落点：`#1038` = `RefusalViews` 的三段/祈使句/无码三条判据（`src/test/java/dev/unimute/failure/RefusalViewsThreeKindsTest.java`）；`#1051` = `RefusalTemplate` + `facts` 重载 + `templateNote`（`src/test/java/dev/unimute/failure/RefusalTemplateFillTest.java`）；`#1050` = 三节「我们放弃了什么」的唯一数据入口 `src/main/java/dev/unimute/host/StartupGaveUp.java:66`（`StartupGaveUp.of(plan)`），渲染点 `src/main/java/dev/unimute/host/HostLauncher.java:1388-1391`（`HostLauncher:1340` 的注释声明它与另一处逐行相同，由 `StartupGaveUpSectionsTest` 钉住）。

### 1.2 仍在走老渲染（开发者语言）的拒绝路径 —— 逐条带位置

`RefusalViews` 今天的**唯一调用点**是 `boot/ui/BootFailure.java:128,164`。也就是说：**只有「启动前那一条把启动拦下的拒绝」有用户视图**。其余全部仍走 `fetch/RefusalLine`（四段：归属/人话/证据/指路，写给开发者的字段行）：

| 路径 | 位置 | 现状 |
| --- | --- | --- |
| 逐件判决行（stdout） | `host/LoaderMain.java:665`、`:981`、`:1005`、`:1016` | `REFUSED <artifact> refusal 类别/码 clause=… subject=… detail=…` |
| 装载报告 JSON | `host/LoadReportWriter.java:295`、`:314`、`:572` | 同上字段行，进 `unimute-report.json` |
| 加载期「放弃」清单 | `host/LoaderPipeline.java:1939`、`:2052` | `放弃：<码> …` 字段行（玩家可读性最低的一处） |
| 待执行入口点 | `host/PendingEntrypoints.java:410` | 字段行 |
| 仲裁（冲突） | `host/arbitration/Arbitrator.java`（`RefusalLine.fields()` 使用者） | 字段行 |
| 拒绝记录本身 | `failure/LoadRefusal.java:82-85`（`RefusalLine.fields()/head()`） | 字段行的唯一产出者 |
| 失败页的机器行 | `boot/ui/BootProgress.java:766` | `UNIMUTE_PROGRESS outcome=failure-page code=<码>` |
| 游戏内 Mods 屏 | `host/builtin/ModsScreen.java`、`ModsScreenView.java` | **完全不渲染拒绝**（`git grep -n "refusal"` 命中 0） |

## 2. 缺口

### 2.1 用户视图能否保证「无码、无 `class_\d+`、无 `{…}`」

- **有码/无码、`class_\d+`**：`RefusalViewsTest`（`failure` 包）与 `RefusalViewsThreeKindsTest` 两向钉住，三条码（`DEPENDENCY_MISSING` / `MIXIN_CLASS_ABSENT` / `TARGET_VERSION_MISMATCH`）各跑一遍。**但这只覆盖「已登记且文案合格」的码**；`CodeLabels.of(code)` 为空时用户视图整体缺席（`RefusalViews.java:105` 的 `label.map(...)`），那种码在屏上只剩开发者区。
- **`{…}`**：`RefusalTemplateFillTest` 四条钉住「填满→具体值」「填不满→通用句且无 `{`」，渲染器层再断言一次「三段里无 `{`」。**边界**：`CodeLabels` 里目前没有带占位符的模板，所以「填满」这一向是在 filler 层验的，端到端要等 161 的模板。
- **没有覆盖的一条**：`subject` 是**原样拼进「定位」**的（`RefusalViews.java:105` 之后 `ownerPhrase + "：" + subject`）。若某处把 `类#成员` 形态（例如 `class_1297#method_5864`）当 subject 传进来，用户视图就会出现内部类名。今天的调用点传的是 `""`（`BootFailure.java:164`），所以没暴露；**这条没有任何用例守住**。

### 2.2 开发者视图的 `template-unfilled:` 是否「每条填不满都出现」

- `RefusalTemplate.fill(...)` 是唯一的填充入口，`Filled.templateNote()` 在 `unfilled` 非空时必非空（`RefusalTemplate.java:39`），`RefusalViews` 把它放进 `Developer.templateNote`，`lines()` 非空才追加（`RefusalViews.java:47-51`）——**在当前这条链上是「填不满必出现」**。
- 缺口：`facts` 由**调用点**给（`BootFailure.java:164` 目前传空 `Map`），所以「填不满」几乎必然发生；真正的问题是**没人检查 `template-unfilled` 有没有出现在报告里**——它只进屏幕上的开发者区，`LoadReportWriter` 那条 JSON 通路不知道它存在。

### 2.3 游戏内屏接进没有

**没有。** 启动前拒绝挂的是 `boot/ui/BootFailureWindow`（AWT，见 `BootFailure.java:30-40` 的注释：那一刻 GL/资源包都还没起）。游戏内可用的那一块（Mods 屏）至今不渲染任何拒绝（见 1.2 最后一行）。所以「进游戏之后才发现的缺口」目前**只能从日志与 `unimute-report.json` 读**。

## 3. 两条实现路径

### A. 渲染器内出两视图（现状的延伸）

`RefusalViews.of(...)` 继续现算：调用方给 `code/subject/detail/evidence/facts`，拿回 `Both`。

- 代价：小。已落地（`#964`/`#974`/`#1038`/`#1051`），新增部分只要接一个调用点。
- 出错模式：**每一部分自己决定传什么**。`LoaderPipeline` 的「放弃」清单与 `LoaderMain` 的判决行若各自构造 `facts/evidence`，同一条拒绝在两处说不同的话——这正是 `RefusalLine` 当初要修的病（`failure/RefusalLine.java:10-20` 记着那次「四个输出各拼一句」）。

### B. 模型层直接产出两个结构化视图（推荐）

`LoadRefusal`（或它的持有者 `LoadOutcomeModel`）在构造时就产出 `UserView` / `DeveloperView` 两份字段，渲染器只负责排版；所有输出（stdout 判决行、报告 JSON、Mods 屏、失败页）都读同一份。

- 代价：中。要动 `failure/**`（L1/ 主的路径）：`LoadRefusal` 增加两视图字段与不变量（用户视图不得含码、不得含 `{`），`LoadReportWriter` 写两份；`contracts/**` 里与拒绝字段相关的 schema/清单要跟着走一次冻结。
- 出错模式：**文案进模型层**。一旦 `LoadRefusal` 里出现「给人看的一句话」字面量，模型就不再是纯数据，冻结链每次改文案都要改动记录；因此必须把文案留在 `CodeLabels`/`RefusalTemplate`，模型只持有**已渲染好的字符串**并在构造处校验。

## 4. 推荐

**推荐 B，但分两步走，第一步用 A 的现有实现补两件事，第二步再迁模型。**

1. 先补 A 的两个真缺口（成本各一行级）：
   - `subject` 进「定位」前过一道「去掉 `类#成员` 形态里的内部名」的处理（或用例钉住「subject 不得含 `class_\d+`」）；
   - 让 `template-unfilled:` 也进 `LoadReportWriter` 的 JSON（一条字段，而不是只在屏上）。
2. 再迁到 B：`LoadOutcomeModel#gaveUp`（`#1050` 已经做成三节唯一入口）旁边加「两视图」一格，四个输出全部改成读它。

**为什么先不直接做 B**：B 要动 `failure/**` 与 `contracts/**`，而这一轮 `batch/next` 的红有一半在契约与冻结链上；在没有稳定绿基座时迁模型层，会把「文案进模型」这个错误形态钉进冻结清单，之后每次改一句话都要重算。

**为什么否掉「继续只做 A」**：A 的出错模式（每一部分自己决定传什么）这一轮已经出现过两次——`RefusalLine` 的四个输出、以及 `HostLauncher:1340` 那段注释里专门声明「不是第二条渲染路径」的补丁。只要视图还由调用点现算，「同一条拒绝在不同输出上不一致」就只是时间问题。
