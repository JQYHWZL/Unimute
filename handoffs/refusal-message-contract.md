# 拒绝与缺口的对外告知：四段式契约（UNIM-72）

**基线**：`origin/round19/integration @ 44501849e`（2026-11-30 取尖）。全文只读：`git archive` 解到
`~/.capy/work/unim-refusal-msg/base`，不改 `src/**`、不改 `contracts/**`。所有 `file:line` 指该 sha 的树。

**一句话结论**：我们现在**没有一条拒绝或缺口能同时说清「谁的锅、会不会影响你、凭什么这么说、你要改哪里」**。
295 条登记码里四段齐全的是 **0** 条；83 条有机器可读归属，10 条有人话文本（而那句人话产品里**一次都没打印过**），
277 条没有任何修复指引；另有 41 个正在拒绝路径上跑、却根本没登记的码，和 18 个登记了却从不产出的码。

这不是措辞问题。用户的口径是「不是我们的责任就全抛给别人，是我们的责任就一定要做好」，而做到这一点
需要的是**数据**（一条码对应一段归属、一段人话、一段指路），不是让每个产出点各写一段散文：
当前 36 个码名在两三张表里各有一份声明、含义与结局都不同，同一个码在拒绝行里印 `MOD_DEFECT`、
在统计里进 `CAPABILITY_GAP` —— 这就是「一个码两个答案」。

---

## 一、四段式契约

一条拒绝 / 缺口 / 降级，四段缺一段就不算完整。**缺段不许打印，直接抛**（沿用 `LoadRefusal` 构造即校验的风格：
`src/main/java/dev/unimute/failure/LoadRefusal.java:59-83`，理由过短、条款不存在都当场抛）。

### 段 1 · 归属（机器可读，唯一值）

| 值 | 含义 | 机器字段 | 谁能修 |
| --- | --- | --- | --- |
| `LOADER_DEBT` | 我们没做到：能力缺口、判据错、索引不全、接线错 | `debt=<台账编号>` | 我们；模组作者**无需**改动 |
| `MOD_DEFECT` | 模组自己写坏了：描述符不成形、声明与自己矛盾、同一制品重复注册 | `decl=<文件#键>` | 模组作者 |
| `MOD_CONFLICT` | 两件制品撞车：模组 id 重名、注册项 id 重名、provides 冒充 | `peer=<另一件制品>` | 玩家（去掉/换成兼容版本） |
| `ENVIRONMENT` | 环境不满足：MC 版本、加载器版本区间、缺依赖、缺 java/资源 | `need=<要求> have=<实际>` | 玩家（装/升级/对齐） |

标签层另有**两档**，只用于措辞与报表分节，不改变上面的四类归属（主导者 2026-11-30 批）：

- `LOADER_DEFECT`：**我们坏了**（记录不自洽、前提被破坏），本次启动停止、请玩家交报告。它区别于「我方债」——
  债是「继续加载、把放弃的列出来」，缺陷是「停下」。
- `OBSERVATION`：既不是谁的债，也不影响加载（例：模组没声明面向哪个版本）。**不进 `AttributionTable`、不进通过率分母**，
  报表里单列一节「观察」。

四条硬规则：

1. **不许写「未知」**。判不了时用 `ATTRIBUTION_UNPROVEN`，并在证据段列出**我们查了什么**（表、sha、条数），
   让读的人能自己判我们是不是没查。现状见 §4 的 M5。
2. **归属与「是不是缺口」是两件事**，两个字段都要有：`SYSTEM GAP`（我们没做到，但服务继续）与
   `MOD_DEFECT`（模组自己的事）不许互相折算——这条已经写在 `AttributionTable` 的类注释里，契约沿用。
3. **冲突必须给双方**：`subject` 是 A，`peer` 是 B，缺一个就不是冲突而是猜测。
4. **归模组必须有正面证据**：`classCoverage==COMPLETE` 这类「我们的视野是完整的」证明要进证据段
   （同 `AttributionTable.of(code, coverageComplete)` 的两档设计，`AttributionTable.java:96-115`）。

### 段 2 · 人话（给玩家，≤120 字，不许有术语）

三句话缺一不可：**发生了什么 / 少了什么功能、能不能继续玩 / 你可以做什么**。

- 不许出现：码、类名、描述符、异常类名、`null`、「未知错误」「不支持」这种没有宾语的话。
- 允许出现的动作只有玩家真能做的：等我们修、去掉某件制品、升级某件制品、把游戏内存调大、把报告交给我们。
- 同一件事在**启动摘要、模组屏、报告 JSON** 三处必须是**同一句话**（现状三处各写一套，见 §3.3）。

正例（可以直接抄）：

```
这个模组有一部分方块的显示效果没接上，游戏可以继续玩，只是那部分效果不会出现。
这是加载器还没做到的部分，我们已经记下来，修好之后这个模组会自动恢复，你不需要做任何事。
```

### 段 3 · 证据（给开发者，能独立复核）

四样齐全才算证据：**码 + 制品名 + 具体符号/成员/依赖 + 我们查过哪张表、哪个 sha、查了多少条**。

- 符号要贴原文（`@Inject(method="method_11107(Lnet/minecraft/class_2666;)V")` 这种），不是「某个方法」。
- 我们这一侧的视野必须自证：`source=client-jar+libraries libs=3 provenance=present coverage=COMPLETE`，
  且**同一次取出、同一行打印**（AGENTS.md 已把这条写成规矩）。
- 长度超限要留痕（`LoadRefusal` 现在会写「截去 N 字节」，保留）。
- 现状：拒绝有 `clause=`/`subject=`/`detail=`（`LoadRefusal.java:79-82`），但**逐件判决行把它们丢了**（§3.1）。

### 段 4 · 指路（按归属给不同的下一步）

| 归属 | 必须写出的内容 |
| --- | --- |
| `LOADER_DEBT` | 台账编号（`debt=B-0417`）+「模组作者无需改动」+ 修好之后这件制品会**自己**变好，不需要重新发布 |
| `MOD_DEFECT` | 具体到**哪个文件的哪个键/哪行声明**、该改成什么形态、改完会过哪一条判据（码 + 条款） |
| `MOD_CONFLICT` | 两件制品的文件名与 id + 玩家该保留哪一个 / 换成哪个版本 |
| `ENVIRONMENT` | 制品要求什么、我们是什么、装/升级/对齐哪一个具体东西 |

现状：277 条码没有任何一段指路文本；`HostCodes` 里那 10 句人话是唯一接近「指路」的东西，而它零读者（§3.4）。

### 一行的最终形态（建议）

```
REFUSED create-1.20.1-0.5.1.f.jar
  code=LOADER_DEBT/MIXIN_TARGET_MEMBER_UNRESOLVED clause=CLS-005
  玩家: 这个模组的一部分方块行为没接上，游戏可以继续；不用你做什么，修好后会自动恢复。
  证据: create 的 create.mixins.json#mixins[3] 声明 targets=net.minecraft.class_1937#method_8597(Lnet/minecraft/class_2680;)V；
        索引 minecraft-1.20.1-intermediary-3f9a1c2e.jar（source=client-jar+libraries libs=3 provenance=present）
        成员表命中 0 条，父类链查 2 层，库 jar 3 份。
  指路: LOADER_DEBT debt=B-0417；模组作者无需改动。
```

机器前缀 `REFUSED <artifact>` 与 `code=` 保留（脚本按它判），四段在它下面逐行给出——**一行一条，不聚合**，
这是 AGENTS.md 已经定下的口径（`LoaderMain.java:427-462`）。

---

## 二、现状是怎么量出来的

| 步骤 | 方法 | 结果 |
| --- | --- | --- |
| 码表清点 | 解析 12 个码表类的常量/枚举 | **295 条登记项 / 245 个不同名字 / 36 个名字在 ≥2 张表里** |
| 产出点 | 对每个码名在 `src/main/java` 全文找引用，排除码表自身 | 277 条在码表外有引用点；**18 条零引用**（附录 D） |
| 归属 | 读 `AttributionTable`（83 个键）+ 各表 javadoc | 83 条有机器可读归属；212 条只有散文里的说法 |
| 人话 | 找「码 → 人话」的表与它的读者 | 10 条有人话（`HostCodes`），**产品里 0 个读者** |
| 指路 | 找「码 → 修复动作」的表 | **0 条**；产出点里带修复措辞的字符串共 9 处 |
| 未登记码 | 全仓大写串 - 12 张表 | **41 个正在失败路径上使用的未登记码**（附录 B） |
| 四段齐全 | 上面的矩阵 | **0 / 295** |

逐码矩阵在**附录 A**（295 行：码 / 表 / 首个产出点 / 四段）。图例：`✓` 有、`△` 部分、`○` 有表无读者、`✗` 无、`—` 不适用。

汇总：

| 段 | ✓ | △ | ○ | ✗ | — |
| --- | --- | --- | --- | --- | --- |
| 归属 | 0 | 104 | 0 | 182 | 9 |
| 人话 | 0 | 18 | 10 | 267 | 0 |
| 证据 | 257 | 38 | 0 | 0 | 0 |
| 指路 | 0 | 18 | 0 | 277 | 0 |

**证据是唯一及格的一段，也是最容易及格的一段**（写散文的地方正好都在这儿）；归属、人话、指路三段基本为零。

---

## 三、四个输出面，四种形状，四种缺法

### 3.1 逐件判决行 —— 丢了条款与主体

`src/main/java/dev/unimute/host/LoaderMain.java:322-330`：

```java
out.println("REFUSED " + outcome.artifact() + " code=" + refusal.code()
        + " detail=" + refusal.detail());
```

`clause` 与 `subject` 在这一行被丢掉。而 `LoadRefusal.toString()` 是有这两项的
（`LoadRefusal.java:79-82`：`bucket + "/" + code + " clause=… subject=… detail=…`）。同一份拒绝记录，两种形状，
脚本按前者读、审计按后者读。**验收要求「拒绝必须指条款」，这一行做不到。**

### 3.2 汇总判决行 —— 有桶名，没有归属的理由

`refusal <bucket>/<code> clause=… subject=… detail=…`（`LoadRefusal.java:80`）。
桶名是 `CAPABILITY_GAP / LOADER_DEFECT / MOD_DEFECT / MOD_CONFLICT`（`RefusalTally.java:35-40`），
它回答「算谁的」，但不回答「为什么算他的」——`residual=true`（证据不足）时也没有任何标记进这一行。
`ATTRIBUTION_UNPROVEN` 的 detail 里虽然有残余原因，但它把**原始码与制品名都降级成了文字**（§4 的 M5）。

### 3.3 启动摘要「本次加载我们放弃了什么」 —— 最接近人话的一段

`src/main/java/dev/unimute/host/LoaderMain.java:434-462` 产出：

```
=== 本次加载我们放弃了什么（共 N 条）===
DEBT 模组 create 的 <声明原文> 没有生效（MIXIN_TARGET_MEMBER_UNRESOLVED）
N/A  模组 create 的注入目标 <声明> 不在宿主里，跳过（TARGET_CLASS_ABSENT）
```

这是全仓唯一按「哪个模组的什么没生效」写的地方，方向是对的。缺两样：**没有归属与指路**（`DEBT` 只说是我方债，
不说什么债、什么时候好），以及**这句人话只存在于 stdout**——模组屏用的是另一条路径。

### 3.4 模组屏 / 报告 —— 把码和人话拼在一起，但没有「为什么」

`src/main/java/dev/unimute/host/builtin/LoadOutcomeModel.java:292-300`：

```java
line.append(detail.code() == null ? "无码" : detail.code());
line.append("：").append(detail.subject());
if (detail.detail() != null) line.append(" → ").append(detail.detail());
```

产物形如 `MIXIN_TARGET_MEMBER_UNRESOLVED：create#method_8597 → 宿主索引里找不到成员…`。
给玩家看的是**码在前**，而码是给开发者读的；`HostCodes` 那 10 句人话（`HostCodes.java:78-90`）本该在这里，
但 `HostCodes.describe()` 的唯一调用者在测试里（`src/test/java/dev/unimute/failure/HostCodesTest.java:35-36`）——
**人话表建好了，产品一个读者都没有**，这是审计器 `[test-only]` 那一栏的教科书形态。

### 3.5 引导链失败页 —— 四段最齐的一处，值得照抄结构

`boot/ui/BootFailure.java:120-200`：结论 = `措辞（拒绝/崩溃）+ 码 + 完整理由`，落到
`crash-reports/unimute-boot-<时间>.txt`（带环境与完整栈）+ `unimute-report.json`（宿主没写过才补），
崩溃路径还按「内存不足 → 先把游戏内存调大」「我们自己的前提被破坏 → 把报告交给我们」分了两类**处置**。
它缺的是「按码的一句话」：18 个 `BootCode` 共用「启动被拒绝」一句（`boot/ui/SplashText.java:30-31`），
`BootCode.text()` 只是把枚举名原样返回（`boot/BootCode.java:96-98`）。**结构对了，缺的是那张表。**

---

## 四、误归因：五条实锤 + 三条结构性

### M1 `ENTRYPOINT_METHOD_REFERENCE_UNSUPPORTED` —— 我方缺口记成模组缺陷（甩锅）

- 码自己的 javadoc 写着：「这不是模组写错：Fabric 的 `entrypoints` 允许方法引用，是我们没实现它的调用形态」
  （`failure/Refusals.java:88-93`）。
- 产出点用 `refuseModDefect(...)`：构造 `Attribution.SingleModArtifact` + 条款 `CLS-006`
  （`convert/FabricConverter.java:1679-1687`；调用点 `:1226 / :1235 / :1244`）。
- 这个码**不在** `AttributionTable` 里（该表只有 14 条 `Refusals.*`，`AttributionTable.java:61-81`），
  于是 `RefusalTally.bucketOf` 落到 `refusal.kind()`（`RefusalTally.java:116-126`）→ **MOD_DEFECT**。
- 后果：合法 Fabric 写法被算成「模组缺陷」，通过率里这一件不进分子、且玩家被告知是模组坏了。
  UNIM-39 的 architectury 正好撞的就是这个码。

**改法**：进 `AttributionTable` 记 `OUR_DEBT`；产出点改 `Refusals.capabilityGap(...)`；人话写「这件模组用了 Fabric
支持的一种入口点写法，我们还没支持，游戏可以继续，这个模组的初始化不会执行」。

### M2 `DEPENDENCY_RANGE_UNPARSEABLE` —— 同一个码承担两种性质（替人背锅）

- 它登记在能力缺口表（`failure/CapabilityGapCodes.java:288`）→ `AttributionTable` 推出 `OUR_DEBT`。
- 但它的真实产出点是「**语法坏**」：`TargetVersion.Unparseable` → `modDefect(...)`，
  detail 写着「制品写坏了，不是我们没实现」（`convert/FabricConverter.java:427-437`）。
- AGENTS.md 的判据表写死了三档：解析成功不满足 → `MOD_DEFECT`；**语法坏 → `MOD_DEFECT`**；
  「我们没实现这类区间」→ 我方债。现在后两档共用一个码，桶按前者落、kind 按后者落。
- **改法**：拆两枚码（`VERSION_RANGE_SYNTAX_INVALID` / `VERSION_RANGE_UNSUPPORTED`），各自进表。

### M3 `MIXIN_SLICE_UNSUPPORTED` —— 一个码两个答案（结构性，最危险）

- 同时存在于 `Refusals`（`Refusals.java:117`）与 `CapabilityGapCodes.Code`（`:105`），
  还是 `InjectionRejectionCode`、`TransformRejectionCode` 的同名项（附录 C）。
- 产出点用 `refuseModDefect`（`FabricConverter.java:1624`、`NeoForgeConverter.java:1100`）→ kind = `MOD_DEFECT`；
  统计侧查 `AttributionTable`（它来自 gap 表）→ 桶 = `CAPABILITY_GAP`。
- `RefusalTally` 的类注释专门警告过这种「数字一致、结论相反」（`RefusalTally.java:13-18`），此处又长回来了。
- **改法**：这个名字只留一处；`@At("STORE")` 这类上游合法形态记 `OUR_DEBT`，不写 `CLS-006`。

### M4 `MOD_METADATA_MISSING` —— 归因写死，已知红清单说它在误杀

- `AttributionTable.java:61` 写死 `MOD_DEFECT`；detail 由 `LoaderClaims.java:344` 产出（裸字符串）。
- 而 AGENTS.md 的已知红清单里，**11 条真实制品**正是被这条判成「未实质化」，性质是**误杀**（我们的判据问题）。
- 归因一旦写死，我们的判据 bug 会稳定地记在模组账上，而玩家会以为是模组坏了。
- **改法**：这条码归因依赖「我们查全了三种描述符来源 + 实质化判据本身有正例」，与 `COVERAGE_DEPENDENT`
  同一形态；判据修好之前按 `OUR_DEBT` 记，修好之后由证据翻转。

### M5 `ATTRIBUTION_UNPROVEN` —— 兜底把原码与制品名一起吞了

`FailureClassifier.residual`（`FailureClassifier.java:157-175`）把原码换成 `ATTRIBUTION_UNPROVEN`，
`subject` 固定成 `failure-classifier`，原始码只作为 detail 里的一句散文出现。后果：

- 报表按 `subject` 聚合时，**这件制品**从行里消失（剩下 `failure-classifier`）；
- 原始码不再进 `byCode()` 统计，按码聚合的报表看不见它；
- 归属恒为 `LOADER_DEFECT`，即使真实原因是模组。

**改法**：兜底码保留，但必须带 `original=<码>` 与 `artifact=<制品>` 两个机器字段，`subject` 仍是制品名。

### M6 `FORGE_ENTRYPOINT_ABSENT` / `NEOFORGE_ENTRYPOINT_ABSENT` —— 归模组，但前置证据没进输出

这两个码的注释承认过一次事故：Fabric 制品带一份 `neoforge.mods.toml` 桩，被判成 FORGE，于是「没有 @Mod 类」
成了它的罪名（`CapabilityGapCodes.java` 的 `NOT_A_CAPABILITY_GAP` 注释）。今天归因仍是 `MOD_DEFECT`，
但**输出里没有「格式是怎么判定的」这条证据**（`CLASSIFY_CHOICE`/`CLASSIFY_TIE` 是事件码，不进拒绝行）。
**改法**：拒绝行证据段强制带 `format=fabric|forge|neoforge by=<evidence>`。

### M7 41 个未登记码 —— 码表不是唯一入口

附录 B 的 41 个码在失败路径上使用，但不在任何码表里，例如 `MOD_METADATA_INVALID`（10 处）、
`MIXIN_CONFIG_INVALID`（43 处）、`TARGET_VERSION_MISMATCH`（3 处）、`MOD_METADATA_MISSING` 的三个产出点本身。
它们不进 `byCode()`，报表里被算成「未登记码」；也没有任何归属与人话。

### M8 `INTERNAL_DEFECT` 一码两义

`CrashDiagnostic.CODE = INTERNAL_DEFECT` 表示「进程崩了」（`failure/CrashDiagnostic.java:30`）；
`LoadReportWriter.reportDefect` 也用它表示「报表这一行拼不出来，但加载照常」（`host/LoadReportWriter.java`）。
玩家看到的同一句话，处置完全不同（交报告 vs 什么都不用做）。
**改法**：报表侧另立 `REPORT_ASSEMBLY_FAILED`，并把制品名留在 subject。

---

## 五、这是什么性质的问题

不是「文案不好看」。是**同一个事实有 4 个产出面、12 张码表、295 条码、36 个重名**，而「谁的锅」只写在
83 条码的一张表里，「怎么说人话」只写在 10 条码的另一张表里且没人读。只要这个形状不变，每加一条码就多一处
可以走偏的地方——上一轮 36 个重名、41 个裸串、12 个零产出码，都是这个形状长出来的，不是谁粗心。

所以修法必须是**收口**，不是补丁：

1. **一张标签表**（建议 `failure/CodeLabels.java`，`HostCodes` 并进去）：`code → (归属, 人话模板, 指路模板, 条款, 产出点)`。
   表里没有的码**不许产出**——产出点写裸串时编译期就能发现（常量引用），运行期再兜一层抛。
2. **一个格式化器**（`failure/RefusalLine.java`）：接 `LoadRefusal` / `CapabilityGap` / 台账行 / 报告 `Detail`，
   只认标签表，缺段抛。四个输出面全部改调它，`REFUSED` 行不再自己拼字符串。
3. **一个人话字段**：段 2 是模板 + 证据填充（`{mod}`、`{feature}`），不是每条码手写一句；
   这样 295 条码的人话可以分批补，缺的会被格式化器挡住而不是悄悄印个码。
4. **合并重名**：36 个名字先合并同名同义的（12 条 ledger 重名、`AT_*` 家族），再拆同名不同义的
   （`MIXIN_SLICE_UNSUPPORTED`、`DEPENDENCY_RANGE_UNPARSEABLE`）。
5. **清理零产出码**：18 条要么补产出点，要么删；「登记即契约」这两边必须对上。

**验收判据**（可机械检查，不用读散文）：

- `grep` 得出 0 条码缺任一段；0 个未登记码在失败路径上；
- 每条码至少在一个真实输入上被格式化过一次（否则记「纸面分支」，与 AGENTS.md「一条判决路径的价值在于它分过一次类」同口径）；
- 三个输出面同一件事同一句话：同一条拒绝在 stdout / 摘要 / 报告里的段 1–4 逐字相同。

---

## 六、玩家真的会看到几条（路径级，不是语料频率）

判法：沿四个输出面的**数据路径**判，不靠词频。会打到的路径是——`LoaderMain:324` 的逐件判决行（stdout）、
`LoaderMain:450` 的 `DEBT` 行、`LoadReport.Detail.code`（报告 JSON + 模组屏，入口含 `InjectionDetails` 从
`LedgerEntry.code` 透传）、`BootFailure` 的失败页、`BootProgress:358-360` 的启动屏。

| 面 | 条数 | 依据 |
| --- | --- | --- |
| **玩家会看到** | **255** | Refusals 10（16 减 6 零引用）走 `LoaderMain:324`；gap 60（69 减 9 零引用）走 `DEBT`/报告；inject 台账 25、`InjectionRejectionCode` 30、`ArgRefusalCode` 54、`TransformRejectionCode` 46 经 `parseRefusal`/`refused` 落 `LedgerEntry.code` 再进报告；`BootCode` 18 进失败页；`EventCodes` 3 进启动屏；`HostCodes` 9（按码形态判，未逐条跑）|
| 只进开发者视角 | **4** | `ArgGapCode` 1（被并进台账码）、`SelectorResolver.Code` 3（解析后映射成 `MIXIN_TARGET_*`） |
| 完全不出现 | **36** | Refusals 6 + gap 9 + `HostCodes` 1 + `LedgerCodes(failure)` 13（零消费者）+ `EventCodes` 6 + `TransformRejectionCode` 1 |

三件事值得据此拍板：

1. **人话的优先级不是平均的。** 上面 255 条里只有 **85 条**（Refusals 16 + gap 69）决定「整件制品被拒 / 带着缺口继续」，
   其余 **170 条**只决定「某个注入点没落地」。先给这 85 条写人话，玩家感知到的差别最大。
2. **36 条永远不会出现**，其中 13 条（`failure/LedgerCodes`）根本没有消费者——这是「码表不是唯一入口」的残留，
   先删或先接，不要给人话。
3. **`EventCodes` 的 3 条已经在启动屏上了**（`BootProgress:358-360`），那 3 条的人话现在就是「报告不可用 / 等待 / 旧报告」，
   是全仓最接近玩家语言的三个词，可以直接当样板。

**这份数是路径级上限**：真实整合包里一个码是否触发取决于制品，255 不等于「玩家一次会读到 255 条」；
它的用途是回答「人话该写给谁」。

---

## 七、骨架（只出 diff，未落地）

`handoffs/refusal-line-skeleton.diff`：两个新文件，`git apply --check` 通过，且在基线树上用
`javac 25.0.1` 编译通过（`-d out` 产出 7 个 class）：

- `failure/CodeLabels.java`：码 → `(Owner, player, fix, clause)`；**84 条已逐条写好**归属/人话/指路
  （Refusals 16 + 能力缺口 69，其中 `MIXIN_SLICE_UNSUPPORTED` 两边同名只登记一次）；每条上方带一行
  `// evidence:` 说明这条该带什么证据，填不出的写「待补证据」（当前 2 条：两个窗口标题码）。
  `require(code)` 取不到直接抛（新码忘登记 = 第一次产出就炸）；
- `failure/RefusalLine.java`：四段渲染 + 校验——人话里不许出现码名/类名/「未知」，证据必须带一处
  「我们查过什么」（索引/sha/覆盖/条目/查过/候选），指路按归属校验形状（我方债必须带 `debt=` 且写明
  「无需改动」；模组缺陷必须点出要改的声明；冲突必须点出两边；环境必须点出装/升级/对齐）。

**验过什么**：`javac 25.0.1`（`D:/Minecraft/meta/java_versions/…epsilon…/bin/javac.exe`）在基线树上编译通过；
- 校验器行为七条各跑一次：四段齐全的样例打印正确、未登记码抛 `CodeLabelMissing`、人话里带码名在**登记那一刻**就抛、
  证据没有「查过什么」抛、我方债指路缺 `debt=` 抛、模组缺陷指路没有动作动词抛、冲突件正常渲染；
- 全表遍历：**84 条标签，无效 0，措辞分档不符 0**——「整件被拒」的 22 条一律说「这件模组这次没有加载 / 装不上 / 启动停了 / 去掉其中一个」，
  「带缺口继续」的其余各条一律带「游戏可以继续」，观察类说「不影响」。**没跑 gradle、没跑 `check`。**

**M9 的最终形态（主导者 2026-11-30 裁定，4 条改行为 / 2 条改归因，没有一条只改文案）**：

| 码 | 裁定 | 标签里的措辞 |
| --- | --- | --- |
| `MIXIN_SLICE_UNSUPPORTED`、`UNMAPPED_DECLARATIONS`、`MIXIN_WILDCARD_NOT_EXPANDED`、`ENTRYPOINT_METHOD_REFERENCE_UNSUPPORTED` | 归属=我方债 → **行为改成缺口继续**（默认继续 + 摘要列「放弃了什么」，`--strict` 才停） | 「游戏可以继续，……不会生效」 |
| `REGISTRY_DUPLICATE_ENTRY` | **归因改成冲突**（注册项重名），行为整件拒是对的 | 「去掉其中一个再启动」 |
| `TRACE_INVALID` | **归因改成我方缺陷**，走 `INTERNAL_DEFECT` 那条路（唯一一条「我们坏了」而不是「我们没做」） | 「这次启动停了……把报告交给我们」 |

为此标签层多了一个 `Owner.LOADER_DEFECT`：债是「继续加载、列出放弃的」，缺陷是「停下、请玩家交报告」，混用会让玩家
以为还能继续玩而我们其实已经停了。`Owner.OBSERVATION` 的两条规矩按裁定写死：**不进 `AttributionTable`、不进通过率分母**，
报表里单列一节「观察」，玩家与开发者都不把它当错。

**闸（主导者采纳，机械可查）**：凡 `AttributionTable = OUR_DEBT` 的码，其产出路径**不得以整件拒收尾**，除非显式登记为例外。
本轮 84 条标签已按裁定写过一遍，并用检查程序断言了 6 条裁定的归属（`labels=84 invalid=0 mismatch=0`）。

**没做的**：没有改任何调用点（`LoaderMain`、`LoadOutcomeModel`、`LoadReportWriter` 都未动），
没有把 gap/ledger/arg/transform 家族的标签补齐（只留了 16 条样板），没有接 `contracts/**`。

---

## 附录 A · 295 条登记码 × 四段

图例：`✓` 有 / `△` 部分 / `○` 有表无读者 / `✗` 无 / `—` 不适用。

`首个引用点` 的取法：该码名在**码表与 `AttributionTable` 之外**的第一次「限定引用或字符串」出现。
它是一个**可复核的锚点**，不保证那里就是产出点——有些行指到的是第二处声明（例：`DEPENDENCY_CYCLE` 指到
`depend/DependencyGraph.java:49` 自己又抄了一份同名常量），那本身也是漂移的证据。

`—` 有 23 行，三种情况：真的没有产出点（附录 D 的 18 条）；产出点在该码自己的枚举文件里
（`SelectorResolver.java:163/180/196`）；或以裸标识符形态被引用（事件码 `HYBRID_FORMAT_CHOSEN` 这类）。

共 295 条登记项，245 个不同码名；跨表重名 36 个。

| 码 | 表 | 首个产出点 | 归属 | 人话 | 证据 | 指路 |
| --- | --- | --- | --- | --- | --- | --- |
| `AT_SLICE_ID_UNKNOWN` | Refusals | AtReader.java:50 | △ | ✗ | ✓ | ✗ |
| `DEPENDENCY_CYCLE` | Refusals | DependencyGraph.java:49 | △ | ✗ | ✓ | ✗ |
| `ENTRYPOINT_METHOD_REFERENCE_UNSUPPORTED` | Refusals | FabricConverter.java:1226 | △ | ✗ | ✓ | ✗ |
| `ENTRYPOINT_NOT_REACHED` | Refusals | LoadReportWriter.java:191 | △ | ✗ | ✓ | ✗ |
| `MIXIN_SLICE_UNSUPPORTED` | Refusals | FabricConverter.java:1624 | △ | ✗ | ✓ | ✗ |
| `MIXIN_WILDCARD_NOT_EXPANDED` | Refusals | — | △ | ✗ | ✓ | ✗ |
| `MOD_ARCHIVE_UNREADABLE` | Refusals | — | △ | ✗ | ✓ | ✗ |
| `MOD_ID_DUPLICATE` | Refusals | LoaderPipeline.java:370 | △ | ✗ | ✓ | ✗ |
| `MOD_METADATA_AMBIGUOUS` | Refusals | LoaderClaims.java:336 | △ | ✗ | ✓ | ✗ |
| `MOD_METADATA_MISSING` | Refusals | FabricConverter.java:601 | △ | ✗ | ✓ | ✗ |
| `PROVIDES_IMPERSONATES` | Refusals | DependencyGraph.java:51 | △ | ✗ | ✓ | ✗ |
| `REGISTRY_DUPLICATE_ENTRY` | Refusals | — | △ | ✗ | ✓ | ✗ |
| `REGISTRY_IDENTIFIER_DUPLICATE` | Refusals | — | △ | ✗ | ✓ | ✗ |
| `REGISTRY_IDENTIFIER_REDECLARED` | Refusals | — | △ | ✗ | ✓ | ✗ |
| `TRACE_INVALID` | Refusals | — | △ | ✗ | ✓ | ✗ |
| `UNMAPPED_DECLARATIONS` | Refusals | FabricConverter.java:342 | △ | ✗ | ✓ | ✗ |
| `ACCESS_TRANSFORMER_SOURCE_MISSING` | CapabilityGapCodes | AccessTransformers.java:76 | △ | ✗ | ✓ | ✗ |
| `ACCESS_TRANSFORMER_UNRESOLVED` | CapabilityGapCodes | AccessTransformers.java:67 | △ | ✗ | ✓ | ✗ |
| `ACCESS_TRANSFORMER_UNSUPPORTED` | CapabilityGapCodes | GapLedger.java:200 | △ | ✗ | ✓ | ✗ |
| `ACCESS_WIDENER_UNSUPPORTED` | CapabilityGapCodes | GapLedger.java:194 | △ | ✗ | ✓ | ✗ |
| `AT_ELEMENT_UNSUPPORTED` | CapabilityGapCodes | AtReader.java:57 | △ | ✗ | ✓ | ✗ |
| `AT_KIND_UNKNOWN` | CapabilityGapCodes | AtReader.java:69 | △ | ✗ | ✓ | ✗ |
| `AT_SHIFT_BY_UNSUPPORTED` | CapabilityGapCodes | ArgInjectionParser.java:506 | △ | ✗ | ✓ | ✗ |
| `CLAUSE_REGISTRY_UNAVAILABLE` | CapabilityGapCodes | ClauseRegistry.java:153 | △ | ✗ | ✓ | ✗ |
| `CLIENT_HOOK_UNRESOLVED` | CapabilityGapCodes | HostRunner.java:1016 | △ | ✗ | ✓ | ✗ |
| `CLIENT_UNMAPPED` | CapabilityGapCodes | ClientBinder.java:67 | △ | ✗ | ✓ | ✗ |
| `DEPENDENCY_METADATA_INVALID` | CapabilityGapCodes | DependencyMappingResult.java:32 | △ | ✗ | ✓ | ✗ |
| `DEPENDENCY_RANGE_UNPARSEABLE` | CapabilityGapCodes | DependencyGraph.java:46 | △ | ✗ | ✓ | ✗ |
| `ELEMENT_UNSUPPORTED` | CapabilityGapCodes | AccessorParser.java:70 | △ | ✗ | ✓ | ✗ |
| `ENTRYPOINT_ARGUMENT_UNSUPPORTED` | CapabilityGapCodes | EntrypointInvoker.java:218 | △ | ✗ | ✓ | ✗ |
| `EVENT_LISTENER_UNRESOLVED` | CapabilityGapCodes | HostEvents.java:173 | △ | ✗ | ✓ | ✗ |
| `EVENT_UNMAPPED` | CapabilityGapCodes | EventBinder.java:66 | △ | ✗ | ✓ | ✗ |
| `FORGE_ENTRYPOINT_ABSENT` | CapabilityGapCodes | ForgeConverter.java:699 | △ | ✗ | ✓ | ✗ |
| `HOST_INDEX_PROVENANCE_MISMATCH` | CapabilityGapCodes | JarInjectionTargetRegistry.java:518 | △ | ✗ | ✓ | ✗ |
| `INJECTION_NO_PLAN` | CapabilityGapCodes | InjectionWiring.java:102 | △ | ✗ | ✓ | ✗ |
| `INJECT_PLAN_UNRESOLVED_AT_ARBITRATION` | CapabilityGapCodes | UnresolvedDescriptorException.java:17 | △ | ✗ | ✓ | ✗ |
| `INJECT_TARGET_AMBIGUOUS` | CapabilityGapCodes | — | △ | ✗ | ✓ | ✗ |
| `LANGUAGE_ADAPTER_UNSUPPORTED` | CapabilityGapCodes | GapLedger.java:197 | △ | ✗ | ✓ | ✗ |
| `LAUNCH_PLUGIN_UNSUPPORTED` | CapabilityGapCodes | — | △ | ✗ | ✓ | ✗ |
| `MC_VERSION_UNDECLARED` | CapabilityGapCodes | GapLedger.java:229 | △ | ✗ | ✓ | ✗ |
| `METADATA_KEY_UNSUPPORTED` | CapabilityGapCodes | GapLedger.java:235 | △ | ✗ | ✓ | ✗ |
| `MIXIN_CLASS_BYTES_ABSENT` | CapabilityGapCodes | InjectionWiring.java:206 | △ | ✗ | ✓ | ✗ |
| `MIXIN_CONFIG_PARENT_UNSUPPORTED` | CapabilityGapCodes | GapLedger.java:232 | △ | ✗ | ✓ | ✗ |
| `MIXIN_DECLARATION_MISSING` | CapabilityGapCodes | — | △ | ✗ | ✓ | ✗ |
| `MIXIN_INJECTOR_UNSUPPORTED` | CapabilityGapCodes | GapLedger.java:206 | △ | ✗ | ✓ | ✗ |
| `MIXIN_PLUGIN_UNSUPPORTED` | CapabilityGapCodes | GapLedger.java:203 | △ | ✗ | ✓ | ✗ |
| `MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT` | CapabilityGapCodes | MixinPreflight.java:284 | △ | ✗ | ✓ | ✗ |
| `MIXIN_REQUIRED_TARGET_UNRESOLVED` | CapabilityGapCodes | MixinPreflight.java:301 | △ | ✗ | ✓ | ✗ |
| `MIXIN_REQUIRE_COUNT_UNSUPPORTED` | CapabilityGapCodes | — | △ | ✗ | ✓ | ✗ |
| `MIXIN_SLICE_UNSUPPORTED` | CapabilityGapCodes | FabricConverter.java:1624 | △ | ✗ | ✓ | ✗ |
| `MIXIN_TARGET_CLASS_UNRESOLVED` | CapabilityGapCodes | GapLedger.java:191 | △ | ✗ | ✓ | ✗ |
| `MIXIN_TARGET_COVERAGE_UNPROVEN` | CapabilityGapCodes | JarInjectionTargetRegistry.java:744 | △ | ✗ | ✓ | ✗ |
| `MIXIN_TARGET_DESCRIPTOR_UNTRANSLATED` | CapabilityGapCodes | JarInjectionTargetRegistry.java:1760 | △ | ✗ | ✓ | ✗ |
| `MIXIN_TARGET_INHERITED_UNSUPPORTED` | CapabilityGapCodes | ViewTargetRegistry.java:177 | △ | ✗ | ✓ | ✗ |
| `MIXIN_TARGET_MEMBER_AMBIGUOUS` | CapabilityGapCodes | ViewTargetRegistry.java:104 | △ | ✗ | ✓ | ✗ |
| `MIXIN_TARGET_MEMBER_MALFORMED` | CapabilityGapCodes | ViewTargetRegistry.java:71 | △ | ✗ | ✓ | ✗ |
| `MIXIN_TARGET_MEMBER_UNRESOLVED` | CapabilityGapCodes | GapLedger.java:212 | △ | ✗ | ✓ | ✗ |
| `MIXIN_TARGET_NAME_NOT_PROJECTED` | CapabilityGapCodes | JarInjectionTargetRegistry.java:1188 | △ | ✗ | ✓ | ✗ |
| `MIXIN_TARGET_NOT_ACCESSIBLE` | CapabilityGapCodes | — | △ | ✗ | ✓ | ✗ |
| `MIXIN_TARGET_SCOPE_UNSUPPORTED` | CapabilityGapCodes | — | △ | ✗ | ✓ | ✗ |
| `MIXIN_TARGET_SELECTOR_NAMESPACE_UNKNOWN` | CapabilityGapCodes | GapLedger.java:223 | △ | ✗ | ✓ | ✗ |
| `MIXIN_TARGET_SELECTOR_REGEX_UNSUPPORTED` | CapabilityGapCodes | ViewTargetRegistry.java:93 | △ | ✗ | ✓ | ✗ |
| `MIXIN_TARGET_SIGNATURE_MISMATCH` | CapabilityGapCodes | JarInjectionTargetRegistry.java:1771 | △ | ✗ | ✓ | ✗ |
| `MIXIN_TARGET_TYPE_REFERENCE_UNSUPPORTED` | CapabilityGapCodes | JarInjectionTargetRegistry.java:1914 | △ | ✗ | ✓ | ✗ |
| `MIXIN_TARGET_WILDCARD_UNSUPPORTED` | CapabilityGapCodes | GapLedger.java:188 | △ | ✗ | ✓ | ✗ |
| `MOD_ARTIFACT_UNRESOLVED` | CapabilityGapCodes | InjectionWiring.java:99 | △ | ✗ | ✓ | ✗ |
| `MOD_CLASS_UNRESOLVED` | CapabilityGapCodes | HostFailure.java:29 | △ | ✗ | ✓ | ✗ |
| `MOD_IDENTITY_UNKNOWN` | CapabilityGapCodes | LoadReport.java:180 | △ | ✗ | ✓ | ✗ |
| `MULTI_MOD_ARTIFACT_UNSUPPORTED` | CapabilityGapCodes | ForgeConverter.java:337 | △ | ✗ | ✓ | ✗ |
| `NEOFORGE_ENTRYPOINT_ABSENT` | CapabilityGapCodes | NeoForgeConverter.java:588 | △ | ✗ | ✓ | ✗ |
| `NESTED_JAR_UNSUPPORTED` | CapabilityGapCodes | GapLedger.java:209 | △ | ✗ | ✓ | ✗ |
| `NESTED_LIBRARY_SKIPPED` | CapabilityGapCodes | NestedModules.java:248 | △ | ✗ | ✓ | ✗ |
| `REFMAP_DECLARED_BUT_ABSENT` | CapabilityGapCodes | — | △ | ✗ | ✓ | ✗ |
| `REGISTRY_SLOT_UNSUPPORTED` | CapabilityGapCodes | HostRegistry.java:72 | △ | ✗ | ✓ | ✗ |
| `REGISTRY_UNMAPPED` | CapabilityGapCodes | RegistryBinder.java:88 | △ | ✗ | ✓ | ✗ |
| `REGISTRY_VALUE_CLASS_UNSUPPORTED` | CapabilityGapCodes | HostRegistry.java:107 | △ | ✗ | ✓ | ✗ |
| `SELECTOR_DESCRIPTOR_UNDECLARED_AT_ARG` | CapabilityGapCodes | SelectorShapes.java:201 | △ | ✗ | ✓ | ✗ |
| `SELECTOR_DESCRIPTOR_UNDECLARED_AT_KIND` | CapabilityGapCodes | SelectorShapes.java:202 | △ | ✗ | ✓ | ✗ |
| `SELECTOR_TARGET_ARRAY_UNSUPPORTED` | CapabilityGapCodes | ArgInjectionParser.java:131 | △ | ✗ | ✓ | ✗ |
| `SLICE_ELEMENT_UNSUPPORTED` | CapabilityGapCodes | SliceReader.java:55 | △ | ✗ | ✓ | ✗ |
| `SLICE_SPECIFIER_UNSUPPORTED` | CapabilityGapCodes | ArgInjectionParser.java:369 | △ | ✗ | ✓ | ✗ |
| `SOURCE_LOADER_UNSUPPORTED` | CapabilityGapCodes | — | △ | ✗ | ✓ | ✗ |
| `UI_BRAND_TITLE_FAILED` | CapabilityGapCodes | WindowTitle.java:219 | △ | ✗ | ✓ | ✗ |
| `UI_BRAND_TITLE_THREAD_UNPROVEN` | CapabilityGapCodes | WindowTitle.java:337 | △ | ✗ | ✓ | ✗ |
| `UNIQUE_CLASS_LEVEL_UNSUPPORTED` | CapabilityGapCodes | — | △ | ✗ | ✓ | ✗ |
| `CLIENT_HOOK_FAILED` | HostCodes | ClientHooks.java:168 | ✗ | ○ | ✓ | ✗ |
| `CLIENT_HOOK_UNSUPPORTED` | HostCodes | ClientBinder.java:122 | ✗ | ○ | ✓ | ✗ |
| `CRASH_PAGE_UNAVAILABLE` | HostCodes | HostLauncher.java:586 | ✗ | ○ | ✓ | ✗ |
| `REGISTRY_IDENTIFIER_INVALID` | HostCodes | HostRegistry.java:81 | ✗ | ○ | ✓ | ✗ |
| `UI_BUTTON_BUILD_FAILED` | HostCodes | ModsButton.java:29 | ✗ | ○ | ✓ | ✗ |
| `UI_BUTTON_DIMENSIONS_UNRESOLVED` | HostCodes | ModsButton.java:32 | ✗ | ○ | ✓ | ✗ |
| `UI_MODS_DETAIL_OVERFLOW` | HostCodes | — | ✗ | ○ | ✓ | ✗ |
| `UI_MODS_FIELD_UNKNOWN` | HostCodes | ModsScreen.java:37 | ✗ | ○ | ✓ | ✗ |
| `UI_MODS_SCREEN_UNRESOLVED` | HostCodes | ModsScreen.java:34 | ✗ | ○ | ✓ | ✗ |
| `UI_MODS_SEARCH_UNSUPPORTED` | HostCodes | ModsScreen.java:40 | ✗ | ○ | ✓ | ✗ |
| `ARG_SELECTOR_UNIMPLEMENTED` | LedgerCodes(failure) | — | ✗ | ✗ | △ | ✗ |
| `ARG_TRANSFORM_UNIMPLEMENTED` | LedgerCodes(failure) | InjectionEngine.java:1223 | ✗ | ✗ | △ | ✗ |
| `HANDLER_ABSENT` | LedgerCodes(failure) | InjectionEngine.java:1186 | ✗ | ✗ | △ | ✗ |
| `HANDLER_OWNER_UNAVAILABLE` | LedgerCodes(failure) | InjectionEngine.java:851 | ✗ | ✗ | △ | ✗ |
| `INJECTION_REQUIRE_COUNT_UNMET` | LedgerCodes(failure) | InjectionEngine.java:993 | ✗ | ✗ | △ | ✗ |
| `OVERWRITE_TARGET_ALREADY_REPLACED` | LedgerCodes(failure) | InjectionEngine.java:887 | ✗ | ✗ | △ | ✗ |
| `SHADOW_MEMBER_ABSENT` | LedgerCodes(failure) | InjectionEngine.java:1366 | ✗ | ✗ | △ | ✗ |
| `SKIPPED_OPTIONAL_TARGET` | LedgerCodes(failure) | InjectionEngine.java:800 | ✗ | ✗ | △ | ✗ |
| `TARGET_CLASS_ABSENT` | LedgerCodes(failure) | InjectionEngine.java:804 | ✗ | ✗ | △ | ✗ |
| `TARGET_MEMBER_AMBIGUOUS` | LedgerCodes(failure) | InjectionEngine.java:476 | ✗ | ✗ | △ | ✗ |
| `TARGET_MEMBER_UNRESOLVED` | LedgerCodes(failure) | InjectionEngine.java:481 | ✗ | ✗ | △ | ✗ |
| `TARGET_OVERRIDE_AMBIGUOUS` | LedgerCodes(failure) | InjectionEngine.java:667 | ✗ | ✗ | △ | ✗ |
| `TARGET_PROVIDED_BY_PLATFORM` | LedgerCodes(failure) | InjectionEngine.java:796 | ✗ | ✗ | △ | ✗ |
| `CLASSIFY_CHOICE` | EventCodes | LoaderClaims.java:142 | — | ✗ | ✓ | ✗ |
| `CLASSIFY_TIE` | EventCodes | LoaderClaims.java:139 | — | ✗ | ✓ | ✗ |
| `CLASSIFY_UNKNOWN` | EventCodes | LoaderClaims.java:145 | — | ✗ | ✓ | ✗ |
| `HYBRID_FORMAT_CHOSEN` | EventCodes | — | — | ✗ | ✓ | ✗ |
| `LAUNCHER_CONTRADICTS_ARTIFACT` | EventCodes | LoaderClaims.java:148 | — | ✗ | ✓ | ✗ |
| `METADATA_STUB_IGNORED` | EventCodes | — | — | ✗ | ✓ | ✗ |
| `REPORT_ENTRY_MISSING` | EventCodes | BootProgress.java:358 | — | ✗ | ✓ | ✗ |
| `REPORT_PENDING` | EventCodes | BootProgress.java:359 | — | ✗ | ✓ | ✗ |
| `REPORT_STALE` | EventCodes | BootProgress.java:360 | — | ✗ | ✓ | ✗ |
| `ACCESSOR_FIELD_ABSENT` | LedgerCodes(inject) | GeneratedMemberTransform.java:129 | ✗ | ✗ | △ | ✗ |
| `ACCESSOR_FIELD_DESCRIPTOR_MISMATCH` | LedgerCodes(inject) | GeneratedMemberTransform.java:127 | ✗ | ✗ | △ | ✗ |
| `ACCESSOR_STATIC_MISMATCH` | LedgerCodes(inject) | GeneratedMemberTransform.java:133 | ✗ | ✗ | △ | ✗ |
| `ARG_TRANSFORM_UNIMPLEMENTED` | LedgerCodes(inject) | InjectionEngine.java:1223 | ✗ | ✗ | △ | ✗ |
| `GENERATED_MEMBER_EXISTS` | LedgerCodes(inject) | GeneratedMemberTransform.java:114 | ✗ | ✗ | △ | ✗ |
| `GENERATED_MEMBER_SKIPPED` | LedgerCodes(inject) | InjectionEngine.java:912 | ✗ | ✗ | △ | ✗ |
| `GROUP_MAX_EXCEEDED` | LedgerCodes(inject) | InjectionEngine.java:1041 | ✗ | ✗ | △ | ✗ |
| `GROUP_MIN_UNMET` | LedgerCodes(inject) | InjectionEngine.java:1040 | ✗ | ✗ | △ | ✗ |
| `HANDLER_ABSENT` | LedgerCodes(inject) | InjectionEngine.java:1186 | ✗ | ✗ | △ | ✗ |
| `HANDLER_OWNER_UNAVAILABLE` | LedgerCodes(inject) | InjectionEngine.java:851 | ✗ | ✗ | △ | ✗ |
| `INJECTION_REQUIRE_COUNT_UNMET` | LedgerCodes(inject) | InjectionEngine.java:993 | ✗ | ✗ | △ | ✗ |
| `INJECT_LANDING_CONFLICT` | LedgerCodes(inject) | InjectionEngine.java:930 | ✗ | ✗ | △ | ✗ |
| `INVOKER_FACTORY_SHAPE_UNSUPPORTED` | LedgerCodes(inject) | GeneratedMemberTransform.java:197 | ✗ | ✗ | △ | ✗ |
| `INVOKER_METHOD_ABSENT` | LedgerCodes(inject) | GeneratedMemberTransform.java:190 | ✗ | ✗ | △ | ✗ |
| `INVOKER_METHOD_DESCRIPTOR_MISMATCH` | LedgerCodes(inject) | GeneratedMemberTransform.java:188 | ✗ | ✗ | △ | ✗ |
| `INVOKER_STATIC_MISMATCH` | LedgerCodes(inject) | GeneratedMemberTransform.java:209 | ✗ | ✗ | △ | ✗ |
| `INVOKER_TARGET_ABSTRACT` | LedgerCodes(inject) | GeneratedMemberTransform.java:214 | ✗ | ✗ | △ | ✗ |
| `OVERWRITE_TARGET_ALREADY_REPLACED` | LedgerCodes(inject) | InjectionEngine.java:887 | ✗ | ✗ | △ | ✗ |
| `SHADOW_MEMBER_ABSENT` | LedgerCodes(inject) | InjectionEngine.java:1366 | ✗ | ✗ | △ | ✗ |
| `SKIPPED_OPTIONAL_TARGET` | LedgerCodes(inject) | InjectionEngine.java:800 | ✗ | ✗ | △ | ✗ |
| `TARGET_CLASS_ABSENT` | LedgerCodes(inject) | InjectionEngine.java:804 | ✗ | ✗ | △ | ✗ |
| `TARGET_MEMBER_AMBIGUOUS` | LedgerCodes(inject) | InjectionEngine.java:476 | ✗ | ✗ | △ | ✗ |
| `TARGET_MEMBER_UNRESOLVED` | LedgerCodes(inject) | InjectionEngine.java:481 | ✗ | ✗ | △ | ✗ |
| `TARGET_OVERRIDE_AMBIGUOUS` | LedgerCodes(inject) | InjectionEngine.java:667 | ✗ | ✗ | △ | ✗ |
| `TARGET_PROVIDED_BY_PLATFORM` | LedgerCodes(inject) | InjectionEngine.java:796 | ✗ | ✗ | △ | ✗ |
| `ACCESSOR_FIELD_MISSING` | InjectionRejectionCode | AccessorParser.java:90 | ✗ | ✗ | ✓ | ✗ |
| `ACCESSOR_SHAPE_UNSUPPORTED` | InjectionRejectionCode | AccessorParser.java:78 | ✗ | ✗ | ✓ | ✗ |
| `AT_CONSTANT_DISCRIMINATOR_MISSING` | InjectionRejectionCode | AtReader.java:145 | ✗ | ✗ | ✓ | ✗ |
| `AT_ELEMENT_UNSUPPORTED` | InjectionRejectionCode | AtReader.java:57 | ✗ | ✗ | ✓ | ✗ |
| `AT_KIND_UNKNOWN` | InjectionRejectionCode | AtReader.java:69 | ✗ | ✗ | ✓ | ✗ |
| `AT_KIND_UNSUPPORTED` | InjectionRejectionCode | AtReader.java:74 | ✗ | ✗ | ✓ | ✗ |
| `AT_MISSING` | InjectionRejectionCode | AtReader.java:41 | ✗ | ✗ | ✓ | ✗ |
| `AT_SLICE_ID_UNKNOWN` | InjectionRejectionCode | AtReader.java:50 | ✗ | ✗ | ✓ | ✗ |
| `AT_TARGET_MALFORMED` | InjectionRejectionCode | SliceReader.java:195 | ✗ | ✗ | ✓ | ✗ |
| `AT_TARGET_MISSING` | InjectionRejectionCode | AtReader.java:80 | ✗ | ✗ | ✓ | ✗ |
| `AT_TARGET_UNEXPECTED` | InjectionRejectionCode | AtReader.java:85 | ✗ | ✗ | ✓ | ✗ |
| `CONSTANT_DISCRIMINATOR_CONFLICT` | InjectionRejectionCode | AtReader.java:157 | ✗ | ✗ | ✓ | ✗ |
| `CONSTANT_ZERO_CONDITION_UNSUPPORTED` | InjectionRejectionCode | AtReader.java:159 | ✗ | ✗ | ✓ | ✗ |
| `ELEMENT_UNSUPPORTED` | InjectionRejectionCode | AccessorParser.java:70 | ✗ | ✗ | ✓ | ✗ |
| `GROUP_CONSTRAINT_INVALID` | InjectionRejectionCode | InjectionPlanParser.java:310 | ✗ | ✗ | ✓ | ✗ |
| `INJECT_LOCALS_UNSUPPORTED` | InjectionRejectionCode | InjectParser.java:45 | ✗ | ✗ | ✓ | ✗ |
| `INVOKER_FACTORY_SHAPE_UNSUPPORTED` | InjectionRejectionCode | GeneratedMemberTransform.java:197 | ✗ | ✗ | ✓ | ✗ |
| `INVOKER_TARGET_NAME_MISSING` | InjectionRejectionCode | InvokerParser.java:84 | ✗ | ✗ | ✓ | ✗ |
| `MIXIN_ANNOTATION_MISSING` | InjectionRejectionCode | InjectionPlanParser.java:145 | ✗ | ✗ | ✓ | ✗ |
| `MIXIN_SLICE_UNSUPPORTED` | InjectionRejectionCode | FabricConverter.java:1624 | ✗ | ✗ | ✓ | ✗ |
| `MIXIN_TARGETS_MISSING` | InjectionRejectionCode | InjectionPlanParser.java:152 | ✗ | ✗ | ✓ | ✗ |
| `SELECTOR_MALFORMED` | InjectionRejectionCode | SelectorParser.java:244 | ✗ | ✗ | ✓ | ✗ |
| `SELECTOR_MISSING` | InjectionRejectionCode | SelectorParser.java:60 | ✗ | ✗ | ✓ | ✗ |
| `SELECTOR_WITHOUT_DESCRIPTOR` | InjectionRejectionCode | SelectorParser.java:335 | ✗ | ✗ | ✓ | ✗ |
| `SLICE_ELEMENT_UNSUPPORTED` | InjectionRejectionCode | SliceReader.java:55 | ✗ | ✗ | ✓ | ✗ |
| `TARGET_CLASS_ABSENT` | InjectionRejectionCode | InjectionEngine.java:804 | ✗ | ✗ | ✓ | ✗ |
| `TARGET_CLASS_NOT_INDEXED` | InjectionRejectionCode | InjectionPlanParser.java:184 | ✗ | ✗ | ✓ | ✗ |
| `TARGET_CLASS_NOT_IN_VERSION` | InjectionRejectionCode | InjectionPlanParser.java:177 | ✗ | ✗ | ✓ | ✗ |
| `UNMAPPED_ANNOTATION` | InjectionRejectionCode | InjectionPlanParser.java:348 | ✗ | ✗ | ✓ | ✗ |
| `UNREADABLE_CLASS` | InjectionRejectionCode | InjectionPlanParser.java:356 | ✗ | ✗ | ✓ | ✗ |
| `ARG_INDEX_AMBIGUOUS` | ArgRefusalCode | ArgPointResolver.java:468 | ✗ | ✗ | ✓ | ✗ |
| `ARG_INDEX_NEGATIVE` | ArgRefusalCode | ArgInjectionParser.java:189 | ✗ | ✗ | ✓ | ✗ |
| `ARG_INDEX_NOT_FOUND` | ArgRefusalCode | ArgPointResolver.java:477 | ✗ | ✗ | ✓ | ✗ |
| `ARG_INDEX_OUT_OF_RANGE` | ArgRefusalCode | ArgPointResolver.java:448 | ✗ | ✗ | ✓ | ✗ |
| `ARG_INDEX_TYPE_MISMATCH` | ArgRefusalCode | ArgPointResolver.java:454 | ✗ | ✗ | ✓ | ✗ |
| `AT_CONSTANT_DISCRIMINATOR_CONFLICT` | ArgRefusalCode | ArgInjectionParser.java:457 | ✗ | ✗ | ✓ | ✗ |
| `AT_CONSTANT_DISCRIMINATOR_MISSING` | ArgRefusalCode | AtReader.java:145 | ✗ | ✗ | ✓ | ✗ |
| `AT_CONSTANT_ZERO_CONDITION_UNSUPPORTED` | ArgRefusalCode | ArgInjectionParser.java:459 | ✗ | ✗ | ✓ | ✗ |
| `AT_ELEMENT_UNSUPPORTED` | ArgRefusalCode | AtReader.java:57 | ✗ | ✗ | ✓ | ✗ |
| `AT_KIND_UNKNOWN` | ArgRefusalCode | AtReader.java:69 | ✗ | ✗ | ✓ | ✗ |
| `AT_KIND_UNSUPPORTED` | ArgRefusalCode | AtReader.java:74 | ✗ | ✗ | ✓ | ✗ |
| `AT_MISSING` | ArgRefusalCode | AtReader.java:41 | ✗ | ✗ | ✓ | ✗ |
| `AT_SHIFT_BY_UNSUPPORTED` | ArgRefusalCode | ArgInjectionParser.java:506 | ✗ | ✗ | ✓ | ✗ |
| `AT_TARGET_MALFORMED` | ArgRefusalCode | SliceReader.java:195 | ✗ | ✗ | ✓ | ✗ |
| `AT_TARGET_MISSING` | ArgRefusalCode | AtReader.java:80 | ✗ | ✗ | ✓ | ✗ |
| `AT_TARGET_UNEXPECTED` | ArgRefusalCode | AtReader.java:85 | ✗ | ✗ | ✓ | ✗ |
| `AT_TARGET_WITHOUT_DESCRIPTOR` | ArgRefusalCode | ArgInjectionParser.java:487 | ✗ | ✗ | ✓ | ✗ |
| `ELEMENT_UNSUPPORTED` | ArgRefusalCode | AccessorParser.java:70 | ✗ | ✗ | ✓ | ✗ |
| `HANDLER_SHAPE_UNSUPPORTED` | ArgRefusalCode | ArgPointResolver.java:364 | ✗ | ✗ | ✓ | ✗ |
| `INVOCATION_HAS_NO_ARGUMENTS` | ArgRefusalCode | ArgPointResolver.java:441 | ✗ | ✗ | ✓ | ✗ |
| `MIXIN_ANNOTATION_MISSING` | ArgRefusalCode | InjectionPlanParser.java:145 | ✗ | ✗ | ✓ | ✗ |
| `MIXIN_TARGETS_MISSING` | ArgRefusalCode | InjectionPlanParser.java:152 | ✗ | ✗ | ✓ | ✗ |
| `POINT_EXPECT_MISMATCH` | ArgRefusalCode | ArgPointResolver.java:131 | ✗ | ✗ | ✓ | ✗ |
| `POINT_NOT_UNIQUE` | ArgRefusalCode | ArgPointResolver.java:248 | ✗ | ✗ | ✓ | ✗ |
| `POINT_ORDINAL_OUT_OF_RANGE` | ArgRefusalCode | ArgPointResolver.java:239 | ✗ | ✗ | ✓ | ✗ |
| `POINT_REQUIRE_UNMET` | ArgRefusalCode | ArgPointResolver.java:124 | ✗ | ✗ | ✓ | ✗ |
| `POINT_SHIFT_OUT_OF_RANGE` | ArgRefusalCode | ArgPointResolver.java:406 | ✗ | ✗ | ✓ | ✗ |
| `POINT_UNMATCHED` | ArgRefusalCode | ArgPointResolver.java:101 | ✗ | ✗ | ✓ | ✗ |
| `SELECTOR_MALFORMED` | ArgRefusalCode | SelectorParser.java:244 | ✗ | ✗ | ✓ | ✗ |
| `SELECTOR_MISSING` | ArgRefusalCode | SelectorParser.java:60 | ✗ | ✗ | ✓ | ✗ |
| `SELECTOR_TARGET_ARRAY_UNSUPPORTED` | ArgRefusalCode | ArgInjectionParser.java:131 | ✗ | ✗ | ✓ | ✗ |
| `SLICE_ELEMENT_UNSUPPORTED` | ArgRefusalCode | SliceReader.java:55 | ✗ | ✗ | ✓ | ✗ |
| `SLICE_ENDPOINT_NOT_UNIQUE` | ArgRefusalCode | ArgPointResolver.java:186 | ✗ | ✗ | ✓ | ✗ |
| `SLICE_ENDPOINT_UNMATCHED` | ArgRefusalCode | ArgPointResolver.java:168 | ✗ | ✗ | ✓ | ✗ |
| `SLICE_REVERSED` | ArgRefusalCode | ArgPointResolver.java:149 | ✗ | ✗ | ✓ | ✗ |
| `SLICE_SPECIFIER_UNSUPPORTED` | ArgRefusalCode | ArgInjectionParser.java:369 | ✗ | ✗ | ✓ | ✗ |
| `TARGET_CLASS_ABSENT` | ArgRefusalCode | InjectionEngine.java:804 | ✗ | ✗ | ✓ | ✗ |
| `UNREADABLE_CLASS` | ArgRefusalCode | InjectionPlanParser.java:356 | ✗ | ✗ | ✓ | ✗ |
| `VARIABLE_IMPLICIT_AMBIGUOUS` | ArgRefusalCode | ArgPointResolver.java:637 | ✗ | ✗ | ✓ | ✗ |
| `VARIABLE_IMPLICIT_NOT_FOUND` | ArgRefusalCode | ArgPointResolver.java:632 | ✗ | ✗ | ✓ | ✗ |
| `VARIABLE_IMPLICIT_WITHOUT_LVT` | ArgRefusalCode | ArgPointResolver.java:621 | ✗ | ✗ | ✓ | ✗ |
| `VARIABLE_INDEX_NEGATIVE` | ArgRefusalCode | ArgInjectionParser.java:209 | ✗ | ✗ | ✓ | ✗ |
| `VARIABLE_INDEX_NOT_FOUND` | ArgRefusalCode | ArgPointResolver.java:559 | ✗ | ✗ | ✓ | ✗ |
| `VARIABLE_INDEX_THIS` | ArgRefusalCode | ArgPointResolver.java:550 | ✗ | ✗ | ✓ | ✗ |
| `VARIABLE_INDEX_TYPE_MISMATCH` | ArgRefusalCode | ArgPointResolver.java:565 | ✗ | ✗ | ✓ | ✗ |
| `VARIABLE_INDEX_WITHOUT_LVT` | ArgRefusalCode | ArgPointResolver.java:574 | ✗ | ✗ | ✓ | ✗ |
| `VARIABLE_NAME_AMBIGUOUS` | ArgRefusalCode | ArgPointResolver.java:610 | ✗ | ✗ | ✓ | ✗ |
| `VARIABLE_NAME_NOT_FOUND` | ArgRefusalCode | ArgPointResolver.java:603 | ✗ | ✗ | ✓ | ✗ |
| `VARIABLE_NAME_WITHOUT_LVT` | ArgRefusalCode | ArgPointResolver.java:591 | ✗ | ✗ | ✓ | ✗ |
| `VARIABLE_ORDINAL_NEGATIVE` | ArgRefusalCode | ArgInjectionParser.java:204 | ✗ | ✗ | ✓ | ✗ |
| `VARIABLE_ORDINAL_NOT_FOUND` | ArgRefusalCode | ArgPointResolver.java:538 | ✗ | ✗ | ✓ | ✗ |
| `VARIABLE_ORDINAL_WITHOUT_LVT` | ArgRefusalCode | ArgPointResolver.java:526 | ✗ | ✗ | ✓ | ✗ |
| `VARIABLE_OUT_OF_SCOPE` | ArgRefusalCode | ArgPointResolver.java:383 | ✗ | ✗ | ✓ | ✗ |
| `VARIABLE_PRINT_UNSUPPORTED` | ArgRefusalCode | ArgInjectionParser.java:198 | ✗ | ✗ | ✓ | ✗ |
| `SELECTOR_SHAPE_UNIMPLEMENTED` | ArgGapCode | ArgInjectionParser.java:150 | △ | ✗ | ✓ | ✗ |
| `ARG_HANDLER_DESCRIPTOR_MISMATCH` | TransformRejectionCode | ArgTransform.java:219 | ✗ | ✗ | ✓ | ✗ |
| `ARG_HANDLER_NOT_STATIC` | TransformRejectionCode | ArgTransform.java:79 | ✗ | ✗ | ✓ | ✗ |
| `ARG_POINT_UNMATCHED` | TransformRejectionCode | ArgTransform.java:75 | ✗ | ✗ | ✓ | ✗ |
| `AT_KIND_UNSUPPORTED` | TransformRejectionCode | AtReader.java:74 | ✗ | ✗ | ✓ | ✗ |
| `AT_MISSING` | TransformRejectionCode | AtReader.java:41 | ✗ | ✗ | ✓ | ✗ |
| `AT_TARGET_ABSENT_IN_METHOD` | TransformRejectionCode | InjectionEngine.java:1120 | ✗ | ✗ | ✓ | ✗ |
| `AT_TARGET_MALFORMED` | TransformRejectionCode | SliceReader.java:195 | ✗ | ✗ | ✓ | ✗ |
| `AT_TARGET_MISSING` | TransformRejectionCode | AtReader.java:80 | ✗ | ✗ | ✓ | ✗ |
| `CANCELLABLE_RETURN_VALUE_UNSUPPORTED` | TransformRejectionCode | InjectTransform.java:202 | ✗ | ✗ | ✓ | ✗ |
| `CONSTANT_HANDLER_CAPTURE_MISMATCH` | TransformRejectionCode | ConstantTransform.java:289 | ✗ | ✗ | ✓ | ✗ |
| `CONSTANT_HANDLER_SHAPE_UNSUPPORTED` | TransformRejectionCode | ConstantTransform.java:276 | ✗ | ✗ | ✓ | ✗ |
| `CONSTANT_INSTANCEOF_HANDLER_UNSUPPORTED` | TransformRejectionCode | ConstantTransform.java:317 | ✗ | ✗ | ✓ | ✗ |
| `CONSTANT_POINT_UNSUPPORTED` | TransformRejectionCode | ConstantTransform.java:267 | ✗ | ✗ | ✓ | ✗ |
| `FRAME_HIERARCHY_UNRESOLVED` | TransformRejectionCode | ArgTransform.java:129 | ✗ | ✗ | ✓ | ✗ |
| `HANDLER_ABSENT` | TransformRejectionCode | InjectionEngine.java:1186 | ✗ | ✗ | ✓ | ✗ |
| `HANDLER_NOT_ACCESSIBLE` | TransformRejectionCode | HandlerLookup.java:61 | ✗ | ✗ | ✓ | ✗ |
| `HANDLER_NOT_STATIC` | TransformRejectionCode | HandlerLookup.java:55 | ✗ | ✗ | ✓ | ✗ |
| `HANDLER_OWNER_UNAVAILABLE` | TransformRejectionCode | InjectionEngine.java:851 | ✗ | ✗ | ✓ | ✗ |
| `HOST_UNREADABLE` | TransformRejectionCode | ArgTransform.java:88 | ✗ | ✗ | ✓ | ✗ |
| `INJECT_CAPTURE_SLOT_REWRITTEN` | TransformRejectionCode | InjectTransform.java:533 | ✗ | ✗ | ✓ | ✗ |
| `INJECT_HANDLER_PARAMETERS_MISMATCH` | TransformRejectionCode | InjectTransform.java:433 | ✗ | ✗ | ✓ | ✗ |
| `INJECT_HANDLER_SHAPE_UNSUPPORTED` | TransformRejectionCode | InjectTransform.java:428 | ✗ | ✗ | ✓ | ✗ |
| `INJECT_HEAD_IN_CONSTRUCTOR_UNSUPPORTED` | TransformRejectionCode | InjectTransform.java:180 | ✗ | ✗ | ✓ | ✗ |
| `INJECT_OUTPUT_BYTECODE_INVALID` | TransformRejectionCode | InjectionEngine.java:548 | ✗ | ✗ | ✓ | ✗ |
| `INSTANCE_HANDLER_IN_STATIC_TARGET` | TransformRejectionCode | ConstantTransform.java:115 | ✗ | ✗ | ✓ | ✗ |
| `KIND_UNSUPPORTED` | TransformRejectionCode | ArgTransform.java:182 | ✗ | ✗ | ✓ | ✗ |
| `MERGE_CLASS_TABLE_UNREADABLE` | TransformRejectionCode | MixinMerge.java:233 | ✗ | ✗ | ✓ | ✗ |
| `MERGE_MEMBER_ABSENT` | TransformRejectionCode | MixinMerge.java:180 | ✗ | ✗ | ✓ | ✗ |
| `MERGE_MIXIN_UNREADABLE` | TransformRejectionCode | MixinMerge.java:1018 | ✗ | ✗ | ✓ | ✗ |
| `MERGE_SELF_TYPE_REFERENCE` | TransformRejectionCode | MixinMerge.java:460 | ✗ | ✗ | ✓ | ✗ |
| `MERGE_SHADOW_MEMBER_ABSENT` | TransformRejectionCode | MixinMerge.java:238 | ✗ | ✗ | ✓ | ✗ |
| `MIXIN_SLICE_UNSUPPORTED` | TransformRejectionCode | FabricConverter.java:1624 | ✗ | ✗ | ✓ | ✗ |
| `ORDINAL_NEGATIVE_UNSUPPORTED` | TransformRejectionCode | — | ✗ | ✗ | ✓ | ✗ |
| `OVERWRITE_HANDLER_SIGNATURE_MISMATCH` | TransformRejectionCode | OverwriteTransform.java:99 | ✗ | ✗ | ✓ | ✗ |
| `OVERWRITE_SHADOW_MEMBER_ABSENT` | TransformRejectionCode | OverwriteTransform.java:159 | ✗ | ✗ | ✓ | ✗ |
| `OVERWRITE_SUPER_CALL_UNSUPPORTED` | TransformRejectionCode | OverwriteTransform.java:145 | ✗ | ✗ | ✓ | ✗ |
| `REDIRECT_AT_KIND_UNSUPPORTED` | TransformRejectionCode | RedirectTransform.java:167 | ✗ | ✗ | ✓ | ✗ |
| `REDIRECT_EXPECT_MISMATCH` | TransformRejectionCode | RedirectTransform.java:425 | ✗ | ✗ | ✓ | ✗ |
| `REDIRECT_HANDLER_CAPTURE_MISMATCH` | TransformRejectionCode | RedirectTransform.java:484 | ✗ | ✗ | ✓ | ✗ |
| `REDIRECT_HANDLER_DESCRIPTOR_MISMATCH` | TransformRejectionCode | RedirectTransform.java:248 | ✗ | ✗ | ✓ | ✗ |
| `REDIRECT_INIT_UNSUPPORTED` | TransformRejectionCode | RedirectTransform.java:200 | ✗ | ✗ | ✓ | ✗ |
| `REDIRECT_REQUIRE_UNMET` | TransformRejectionCode | RedirectTransform.java:419 | ✗ | ✗ | ✓ | ✗ |
| `SLICE_ENDPOINT_NOT_UNIQUE` | TransformRejectionCode | ArgPointResolver.java:186 | ✗ | ✗ | ✓ | ✗ |
| `SLICE_ENDPOINT_UNMATCHED` | TransformRejectionCode | ArgPointResolver.java:168 | ✗ | ✗ | ✓ | ✗ |
| `SLICE_REVERSED` | TransformRejectionCode | ArgPointResolver.java:149 | ✗ | ✗ | ✓ | ✗ |
| `TARGET_CLASS_MISMATCH` | TransformRejectionCode | ConstantTransform.java:97 | ✗ | ✗ | ✓ | ✗ |
| `TARGET_METHOD_ABSENT_IN_CLASS` | TransformRejectionCode | ArgTransform.java:97 | ✗ | ✗ | ✓ | ✗ |
| `SELECTOR_AMBIGUOUS` | SelectorResolver.Code | — | ✗ | ✗ | ✓ | ✗ |
| `SELECTOR_UNRESOLVED` | SelectorResolver.Code | — | ✗ | ✗ | ✓ | ✗ |
| `SELECTOR_WILDCARD_UNSUPPORTED` | SelectorResolver.Code | — | ✗ | ✗ | ✓ | ✗ |
| `ASSETS_DIRECTORY_MISSING` | BootCode | CommandPlanner.java:107 | △ | △ | ✓ | △ |
| `BOOT_LOADER_LIBRARY_REFUSED` | BootCode | CommandPlanner.java:185 | △ | △ | ✓ | △ |
| `BOOT_LOADER_PROFILE_REFUSED` | BootCode | BootMain.java:235 | △ | △ | ✓ | △ |
| `ENTRYPOINT_UNREACHABLE` | BootCode | BootLayerClasses.java:28 | △ | △ | ✓ | △ |
| `GAME_DIRECTORY_MISSING` | BootCode | CommandPlanner.java:108 | △ | △ | ✓ | △ |
| `HOST_JAR_UNRESOLVED` | BootCode | LaunchRequest.java:95 | △ | △ | ✓ | △ |
| `JAVA_RUNTIME_MISSING` | BootCode | JavaRuntime.java:32 | △ | △ | ✓ | △ |
| `LAUNCHER_ALIAS_INCOMPLETE` | BootCode | AliasAudit.java:68 | △ | △ | ✓ | △ |
| `LIBRARY_JAR_MISSING` | BootCode | CommandPlanner.java:175 | △ | △ | ✓ | △ |
| `LIBRARY_JAR_UNUSABLE` | BootCode | UnimuteEntry.java:242 | △ | △ | ✓ | △ |
| `MAPPINGS_UNREADABLE` | BootCode | LaunchRequest.java:104 | △ | △ | ✓ | △ |
| `MODS_DIRECTORY_UNREADABLE` | BootCode | UnimuteEntry.java:98 | △ | △ | ✓ | △ |
| `NATIVES_DIRECTORY_MISSING` | BootCode | CommandPlanner.java:230 | △ | △ | ✓ | △ |
| `PLACEHOLDER_UNBOUND` | BootCode | CommandPlanner.java:204 | △ | △ | ✓ | △ |
| `USAGE` | BootCode | BootMain.java:90 | △ | △ | ✓ | △ |
| `VERSION_JAR_MISSING` | BootCode | CommandPlanner.java:104 | △ | △ | ✓ | △ |
| `VERSION_JSON_INVALID` | BootCode | VersionManifest.java:63 | △ | △ | ✓ | △ |
| `VERSION_JSON_MISSING` | BootCode | BootMain.java:99 | △ | △ | ✓ | △ |

## B. 跨表重名（同一名字在多张表里各有一份声明）
（同一个名字在两处各有一份声明）

- `MIXIN_SLICE_UNSUPPORTED` — Refusals, CapabilityGapCodes, InjectionRejectionCode, TransformRejectionCode
- `TARGET_CLASS_ABSENT` — LedgerCodes(failure), LedgerCodes(inject), InjectionRejectionCode, ArgRefusalCode
- `AT_ELEMENT_UNSUPPORTED` — CapabilityGapCodes, InjectionRejectionCode, ArgRefusalCode
- `AT_KIND_UNKNOWN` — CapabilityGapCodes, InjectionRejectionCode, ArgRefusalCode
- `AT_KIND_UNSUPPORTED` — InjectionRejectionCode, ArgRefusalCode, TransformRejectionCode
- `AT_MISSING` — InjectionRejectionCode, ArgRefusalCode, TransformRejectionCode
- `AT_TARGET_MALFORMED` — InjectionRejectionCode, ArgRefusalCode, TransformRejectionCode
- `AT_TARGET_MISSING` — InjectionRejectionCode, ArgRefusalCode, TransformRejectionCode
- `ELEMENT_UNSUPPORTED` — CapabilityGapCodes, InjectionRejectionCode, ArgRefusalCode
- `HANDLER_ABSENT` — LedgerCodes(failure), LedgerCodes(inject), TransformRejectionCode
- `HANDLER_OWNER_UNAVAILABLE` — LedgerCodes(failure), LedgerCodes(inject), TransformRejectionCode
- `SLICE_ELEMENT_UNSUPPORTED` — CapabilityGapCodes, InjectionRejectionCode, ArgRefusalCode
- `ARG_TRANSFORM_UNIMPLEMENTED` — LedgerCodes(failure), LedgerCodes(inject)
- `AT_CONSTANT_DISCRIMINATOR_MISSING` — InjectionRejectionCode, ArgRefusalCode
- `AT_SHIFT_BY_UNSUPPORTED` — CapabilityGapCodes, ArgRefusalCode
- `AT_SLICE_ID_UNKNOWN` — Refusals, InjectionRejectionCode
- `AT_TARGET_UNEXPECTED` — InjectionRejectionCode, ArgRefusalCode
- `INJECTION_REQUIRE_COUNT_UNMET` — LedgerCodes(failure), LedgerCodes(inject)
- `INVOKER_FACTORY_SHAPE_UNSUPPORTED` — LedgerCodes(inject), InjectionRejectionCode
- `MIXIN_ANNOTATION_MISSING` — InjectionRejectionCode, ArgRefusalCode
- `MIXIN_TARGETS_MISSING` — InjectionRejectionCode, ArgRefusalCode
- `OVERWRITE_TARGET_ALREADY_REPLACED` — LedgerCodes(failure), LedgerCodes(inject)
- `SELECTOR_MALFORMED` — InjectionRejectionCode, ArgRefusalCode
- `SELECTOR_MISSING` — InjectionRejectionCode, ArgRefusalCode
- `SELECTOR_TARGET_ARRAY_UNSUPPORTED` — CapabilityGapCodes, ArgRefusalCode
- `SHADOW_MEMBER_ABSENT` — LedgerCodes(failure), LedgerCodes(inject)
- `SKIPPED_OPTIONAL_TARGET` — LedgerCodes(failure), LedgerCodes(inject)
- `SLICE_ENDPOINT_NOT_UNIQUE` — ArgRefusalCode, TransformRejectionCode
- `SLICE_ENDPOINT_UNMATCHED` — ArgRefusalCode, TransformRejectionCode
- `SLICE_REVERSED` — ArgRefusalCode, TransformRejectionCode
- `SLICE_SPECIFIER_UNSUPPORTED` — CapabilityGapCodes, ArgRefusalCode
- `TARGET_MEMBER_AMBIGUOUS` — LedgerCodes(failure), LedgerCodes(inject)
- `TARGET_MEMBER_UNRESOLVED` — LedgerCodes(failure), LedgerCodes(inject)
- `TARGET_OVERRIDE_AMBIGUOUS` — LedgerCodes(failure), LedgerCodes(inject)
- `TARGET_PROVIDED_BY_PLATFORM` — LedgerCodes(failure), LedgerCodes(inject)
- `UNREADABLE_CLASS` — InjectionRejectionCode, ArgRefusalCode

## C. 正在失败路径上使用、但没有登记码（41 个）

判定方法：全仓扫大写串（`[A-Z][A-Z0-9_]*`），减去 12 张表的并集，再筛出「出现在 refusal / Draft /
LoadReport.Detail / gap / modDefect 附近」的 41 个。括号里是出现次数，右侧是首个位置。
它们不进 `byCode()` 统计，报表上算「未登记码」，也没有归属与人话。

| 码 | 次数 | 首个位置 |
| --- | --- | --- |
| `MIXIN_CONFIG_INVALID` | 43 | convert/FabricConverter.java:1001 |
| `NEOFORGE_MOD_METADATA_INVALID` | 11 | convert/NeoForgeConverter.java:343 |
| `MOD_METADATA_INVALID` | 10 | convert/FabricConverter.java:378 |
| `FORGE_MOD_METADATA_INVALID` | 10 | convert/forge/ForgeConverter.java:461 |
| `MIXIN_CONFIG_UNREADABLE` | 4 | convert/FabricConverter.java:934 |
| `MIXIN_CONFIG_ABSENT` | 3 | convert/FabricConverter.java:924 |
| `MIXIN_CONFIG_MISSING_FIELD` | 3 | convert/FabricConverter.java:953 |
| `MIXIN_CLASS_ABSENT` | 3 | convert/FabricConverter.java:1484 |
| `EVENT_DISPATCH_FAILED` | 3 | host/HostEvents.java:232 |
| `TARGET_VERSION_MISMATCH` | 3 | convert/NeoForgeConverter.java:423 |
| `REGISTRY_DUPLICATE` | 3 | adapt/registry/RegistryBinder.java:139 |
| `ACCESS_WIDENER_INVALID` | 2 | convert/FabricConverter.java:682 |
| `NOT_A_NEOFORGE_MOD_ARTIFACT` | 2 | convert/NeoForgeConverter.java:260 |
| `NEOFORGE_MOD_VERSION_PLACEHOLDER_UNRESOLVED` | 2 | convert/NeoForgeConverter.java:518 |
| `FORGE_MOD_VERSION_PLACEHOLDER_UNRESOLVED` | 2 | convert/forge/ForgeConverter.java:519 |
| `FORGE_MANIFEST_MALFORMED` | 2 | convert/forge/ForgeConverter.java:573 |
| `NOT_A_FABRIC_MOD_ARTIFACT` | 2 | convert/FabricConverter.java:201 |
| `MIXIN_CONFIG_ROOT_NOT_OBJECT` | 2 | convert/NeoForgeConverter.java:722 |
| `NEOFORGE_MOD_METADATA_MISSING_FIELD` | 2 | convert/NeoForgeConverter.java:335 |
| `FORGE_MOD_METADATA_MISSING_FIELD` | 2 | convert/forge/ForgeConverter.java:327 |
| `CLIENT_DUPLICATE_HOOK` | 1 | adapt/client/ClientBinder.java:87 |
| `EVENT_DUPLICATE_SUBSCRIPTION` | 1 | adapt/event/EventBinder.java:81 |
| `RUN_COMMAND` | 1 | boot/BootMain.java:118 |
| `MOD_METADATA_UNREADABLE` | 1 | convert/FabricConverter.java:208 |
| `ENTRYPOINT_CLASS_ABSENT` | 1 | convert/FabricConverter.java:807 |
| `NEOFORGE_MOD_VERSION_PLACEHOLDER_UNSUPPORTED` | 1 | convert/NeoForgeConverter.java:505 |
| `NEOFORGE_ENTRYPOINT_AMBIGUOUS` | 1 | convert/NeoForgeConverter.java:602 |
| `NEOFORGE_ENTRYPOINT_MOD_ID_MISMATCH` | 1 | convert/NeoForgeConverter.java:613 |
| `NEOFORGE_ENTRYPOINT_CONSTRUCTOR_NOT_UNIQUE` | 1 | convert/NeoForgeConverter.java:621 |
| `NEOFORGE_MANIFEST_INVALID` | 1 | convert/NeoForgeConverter.java:691 |
| `NOT_A_FORGE_MOD_ARTIFACT` | 1 | convert/forge/ForgeConverter.java:283 |
| `FORGE_MOD_VERSION_PLACEHOLDER_UNSUPPORTED` | 1 | convert/forge/ForgeConverter.java:506 |
| `FORGE_MANIFEST_MIXIN_CONFIGS_INVALID` | 1 | convert/forge/ForgeConverter.java:668 |
| `FORGE_MOD_CLASS_UNREADABLE` | 1 | convert/forge/ForgeConverter.java:690 |
| `FORGE_ENTRYPOINT_AMBIGUOUS` | 1 | convert/forge/ForgeConverter.java:708 |
| `FORGE_ENTRYPOINT_MOD_ID_MISMATCH` | 1 | convert/forge/ForgeConverter.java:719 |
| `FORGE_ENTRYPOINT_CONSTRUCTOR_NOT_UNIQUE` | 1 | convert/forge/ForgeConverter.java:778 |
| `REGISTRY_NAMESPACE_RESERVED` | 1 | host/HostRegistry.java:91 |
| `REGISTRY_VALUE_ABSENT` | 1 | host/HostRegistry.java:99 |
| `STAGE_OUTCOME_UNKNOWN` | 1 | host/LoaderPipeline.java:819 |
| `MIXIN_SLOT_EXCLUSIVE_CONFLICT` | 1 | preflight/MixinPreflight.java:401 |

其中 `MOD_METADATA_INVALID` / `MIXIN_CONFIG_*` / `TARGET_VERSION_MISMATCH` 三类是**结构性**的：它们不是漏登记的
个别码，而是转换层自己长出来的一整套诊断词汇，与 `Refusals` 表互不相认。登记它们之前，转换层的拒绝在报表里
永远是「未登记码」。

## D. 登记了、但没有任何引用点（18 个）

判定方法：对每个码名全文搜索（排除 12 张码表、`AttributionTable` 与注释行），零命中。逐条用 `grep` 核过两遍。

**能力缺口表（9）**：`INJECT_TARGET_AMBIGUOUS`、`LAUNCH_PLUGIN_UNSUPPORTED`、`MIXIN_DECLARATION_MISSING`、
`MIXIN_REQUIRE_COUNT_UNSUPPORTED`、`MIXIN_TARGET_NOT_ACCESSIBLE`、`MIXIN_TARGET_SCOPE_UNSUPPORTED`、
`REFMAP_DECLARED_BUT_ABSENT`、`SOURCE_LOADER_UNSUPPORTED`、`UNIQUE_CLASS_LEVEL_UNSUPPORTED`。

**拒绝码（6）**：`MIXIN_WILDCARD_NOT_EXPANDED`、`MOD_ARCHIVE_UNREADABLE`、`REGISTRY_DUPLICATE_ENTRY`、
`REGISTRY_IDENTIFIER_DUPLICATE`、`REGISTRY_IDENTIFIER_REDECLARED`、`TRACE_INVALID`。

**宿主与台账（3）**：`UI_MODS_DETAIL_OVERFLOW`、`ARG_SELECTOR_UNIMPLEMENTED`、`ORDINAL_NEGATIVE_UNSUPPORTED`。

按 AGENTS.md「登记一个码就要有产出点，新增产出点就要登记」：这 18 条**只有一边**，等于注释。
要么补产出点并在真实输入上验一次，要么删掉——留着会让「这条能力缺口有没有发生过」永远答不出来
（统计里恒为 0，看起来像「没发生过」）。

其中 6 条拒绝码（模组 id 重名、注册项重名、归档读不出、通配未展开、trace 不自洽）尤其值得注意：
它们是「冲突类一律显式拒绝」这条口径的**条款载体**，今天却在产品里一次都没被产出过——
要么是入口还没接上，要么是接上了却走了别的码。两种都要在验收里说清。
---

## 这份文档不做什么

- 不改 `src/**`、不改 `contracts/**`；上面所有「改法」都只是给主导者派的活，落地由对应层做。
- 不评价措辞好坏。四段是否齐全、归属是否一致，都是可以从代码里机械判定的；措辞是补齐之后的事。
- 不把「我们没做到」写进不做清单——那是债，见 `handoffs/non-goals.md` 的边界一节。
