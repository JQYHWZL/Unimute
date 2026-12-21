# 验收线跑法（runner + 口径）

这份文档是**发布长杆**的执行手册：怎么把 45 件真实制品喂给我们的加载器、产物落在哪、按什么判、五组怎么分组。
可执行的入口只有一个：`scripts/acceptance-run.sh`（选择 + 固定产物路径 + 三项判决行），
**判定本身不在这里重写**——它委托给 `scripts/judge-corpus.sh`（产品路径：`LoaderMain` 转换 + 预检 + 静态计划）
与 `scripts/consecutive-starts.sh`（沙箱连续启动）。这是「单一入口、不留镜像实现」那条规矩的直接结果。

判据分两条轴，本文只谈第一轴：**判定面**（转换/预检/计划，未注入、未进世界、未启动 MC）。
第二轴（运行分：我们的 `boot/**`/`host/**` 真的把 1.20.1 拉起来、有 atlas/spawn 证据）由沙箱线单独出，两栏并列，不许合成一个数。

---

## 1. 命令

### 1.1 单件（链路自检 / 复现某一件）

```bash
bash scripts/acceptance-run.sh \
  --artifact ~/.capy/work/refm-jars/appleskin-fabric-mc1.20.1-2.5.2/appleskin-fabric-mc1.20.1-2.5.2.jar \
  --dist dist --libraries /d/Minecraft/meta/libraries \
  --host /d/Minecraft/meta/versions/1.20.1/1.20.1.jar \
  --mappings dist/official-mojmap-intermediary-<sha8>.tiny \
  --out build/acceptance
```

判据落在 `<out>/<时间戳>/single/`：`verdict-lines.txt` 就是这一件的三项证据。

### 1.2 分组（发布验收用）

```bash
bash scripts/acceptance-run.sh --group all \
  --corpus ~/.capy/work/corpus1201 \
  --dist dist --libraries /d/Minecraft/meta/libraries \
  --host /d/Minecraft/meta/versions/1.20.1/1.20.1.jar \
  --mappings dist/official-mojmap-intermediary-<sha8>.tiny \
  --out build/acceptance
```

`--group` 取 `all | overall | maid | create | render`，件清单来自 `scripts/corpus-1201.tsv` 的 `group` 列
（`overall` 34 + `render` 4 + `create` 4 + `maid` 3 = 45；`all` 是四组合并，`overall` 只取 34 那一组）。
**不读文件名猜分组。** 语料根可以是扁平目录（CI `mc-inputs` 落盘形态）或「一件一个子目录」（本机 `refm-jars` 形态），
两种都只按文件名定位；找不到的件记 `NOT STAGED`（输入缺），**不记判决**。

### 1.3 稳定性（连续 3 次启动）

```bash
bash scripts/acceptance-run.sh --group stability \
  --entry-jar dist/unimute-boot-<ver>.jar --sandbox ~/.capy/work/mc-sandbox --out build/acceptance
```

委托给 `scripts/consecutive-starts.sh`：3 次都必须 `verdict=RAN`、`atlas=12`、出生区 ≥ 阈值、零 `main_exceptions`。
**同一时刻只允许一个沙箱启动测试**（跨线程共用的 `~/.capy/work/mc-run.lock`）。

### 1.4 底层命令（调试时直接用）

```bash
bash scripts/judge-corpus.sh --corpus <dir> --dist dist --libraries <libs> \
  --host <client.jar> --mappings <tiny> --out <dir> --mode single|batch|both
```

`single` 逐件独立进程（回答「这一件单独装时判成什么」）；`batch` 全部一次装载（回答「整批装在一起判成什么」，
**通过率只认 batch**，因为必需依赖缺失在 single 下是结构性的）。

---

## 2. 环境

| 输入 | 是什么 | 从哪来 |
| --- | --- | --- |
| `--dist` | 加载器发行目录：`unimute-loader.jar` + `classpath.txt` + `lib/` | `bash scripts/loader-dist.sh`（CI 造；本地没有就**不要**自己拼 classpath） |
| `--libraries` | MC 库根 | `D:/Minecraft/meta/libraries`（只读） |
| `--host` | 1.20.1 客户端 jar | `D:/Minecraft/meta/versions/1.20.1/1.20.1.jar`（CI 从 mojang 拉；只读） |
| `--mappings` | official→intermediary Tiny v2 | `dist/official-mojmap-intermediary-<sha8>.tiny`（随 dist 产出，带 sha256 自证） |
| JAVA | Mojang 运行时 | `D:/Minecraft/meta/java_versions/mojang-java-runtime-epsilon-windows-x64-b374544c680d` |
| 语料 | 45 件真实 1.20.1 制品 | `~/.capy/work/corpus1201/`（CI 由 `.github/actions/mc-inputs` 落盘；清单与校验和见 `scripts/corpus-1201.tsv`） |
| 沙箱 | 启动测试隔离目录 | `~/.capy/work/mc-sandbox/`，自带 `run/` 作为 gameDir，**绝不指向用户的 `.minecraft`** |

并发限制（两条，都是硬约束）：

1. **同一时刻只允许一个沙箱启动测试**（`mc-run.lock`）；撞了就等，不许另起。
2. 判定面跑批可以并行多件进程（`judge-corpus.sh --mode single` 是串行逐件），但**不要与构建/启动测试抢同一台机器**：
   16 GB 机器上同时起 gradle 与沙箱 JVM 会把 JVM 打成 native OOM。

自证：`judge-corpus.sh` 起跑前会先 `java -cp <CP> dev.unimute.host.LoaderMain`（无参数），**必须 exit=2（参数错）**；
不是 2 就说明这条 classpath 根本找不到主类（实测形态：45 件全 `NOT_RUN`、stdout 0 行），直接
`ACCEPTANCE_FAILED kind=classpath-unresolved` 停，不许把它读成「全部被拒」。

### 2.1 `--libraries` 必须是**这一版**的库集，不是整个 `meta/libraries`

实测（2026-12-12，本机）：拿 `D:/Minecraft/meta/libraries` 整棵树当 `--libraries`，宿主索引里会同时出现
`com.llamalad7.mixinextras...` 的 forge 版与 fabric-loader 带的同名类，加载器按
`LOADER_DEFECT/HOST_CLASS_CONFLICT clause=CLS-022` 拒绝——**判据是对的，输入是错的**：
那棵树里躺着多个加载器、多个版本的库。验收一律用 CI `mc-inputs` 落盘的那套（单版本、单加载器族）。

### 2.2 Windows 上的两个必踩坑（都已在 `judge-corpus.sh` 里修掉，别再退回去）

1. **classpath 长度**：整棵库根拼出的 `-cp` 超过 Windows argv 上限（约 32 KB），报
   `Argument list too long`、自检 exit=126——**读起来像「主类找不到」**。修法：classpath 走 JVM 的
   `@argfile`（`<out>/logs/classpath.args`），Linux 上行为一致。
2. **路径形态**：`java` 是原生程序，`/c/...` 这种 MSYS 形态它认不出来，唯一的症状是
   「模组 jar 不存在或不是普通文件」——同样像制品坏了。修法：`abspath()` 与 argfile 路径一律经
   `cygpath -m`（**混合形态、正斜杠**）；`cygpath -w` 的反斜杠会被 JVM 在 argfile 里当转义符吃掉。

### 2.3 `single` 模式下「依赖找不到」是结构性结果，不是回归

单件跑法只看这一件，`depends` 里要求的其它模组（如 `fabric-api`）不在这一件的集合里，
判决会是 `MOD_DEFECT/DEPENDENCY_UNRESOLVABLE`（`CLS-006`）。**通过率只认 batch**；single 只用来定位
「哪一件单独就不行」。本条实测过一次（appleskin 单件 → `subject=appleskin -> fabric-api`）。

**由此得一段禁令（比"不能当证据"更严）**：single 模式下的**一切判决只用于验证产线**（分组、产物路径、
每批一行这三件事通不通），**不进任何对外数字，连内部趋势都不拿它比较**——single 与 batch 的分母、同伴集合、
模式全不同，两种读数放一起看只会得出反向结论（实测：同一批 34 件，本机 single 替身输入是
`REFUSED_OURS=12`，CI batch 是 `REFUSED_OURS=0 / PARTIAL=26`）。

**正式数只有一个来源**：CI 的 batch 读数（当次 `loader-dist` + `mc-inputs` 单版本库集）。其中
`PASS(clean)` 是唯一进分子的东西；`PARTIAL` 是债；`REFUSED_MOD_*` 只有在写明「哪个制品、和谁冲突」时才算非我方问题。

**码分布是判「瓶颈」的唯一依据**：拿 `codes-batch.tsv`（拒绝码）与每件日志里的 `DEBT <码> …`（缺口码）按
`码 → 件数` 聚合，看是不是集中在 2–3 类。**只报总数（如「12 件我方债」）不足以支撑「瓶颈在能力缺口」这种结论**——
总数既可能是某一类集中，也可能是十几类零散。

---

## 3. 产物路径

一次运行落在 `<out>/<YYYYmmdd-HHMMSS>/<group>/`（`<out>` 默认 `build/acceptance`）：

| 文件 | 内容 |
| --- | --- |
| `README.txt` | 输入指纹：loader jar / host jar / mappings 的 sha256、staged 件数、**实际执行的完整命令**、判据口径 |
| `corpus/` | 这一次真正喂进去的制品集合（硬链接；缺的件不在里面，缺名字写进 README 的 `NOT STAGED`） |
| `judge/summary.tsv` | 逐件一行：`artifact / class / bucket / code / gaps`（机读） |
| `judge/codes.tsv` | 逐件逐码：`artifact / code / count`（按码聚合，含「其它」桶） |
| `judge/table.txt` | 人读表（件数 + 性质两栏 + PASS 件名单） |
| `judge/logs/<制品>.stdout` | **每件的判决行原文**（`PASS`/`REFUSED`/`refusal 类别/码 clause= subject= detail=`、`DEBT`、`artifact … gaps=`） |
| `judge/logs/<制品>.stderr` | 每件的 stderr 原文（JVM 未捕获异常在这里） |
| `verdict-lines.txt` | 逐件三项证据块：`judgement=` / `crash=` / 各条 `refusal`，无判决行时 `note=DID_NOT_RUN` |
| `judge/README.txt` | judge 自己的口径抬头（与本文同源，防止两个入口各说一套） |

命名规则：`logs/<制品文件名去掉 .jar>.stdout`；表按**制品名**排序（不按遍历顺序），同一批输入重跑得到同一张表。

---

## 4. 判定口径（三项同看）

单看退出码永远分不清「带码拒绝」与「我们崩了」——`EXIT_REFUSED=1` 与 JVM 未捕获崩溃的默认码相同。
所以每件制品必须三项一起看：

1. **退出码**：`0` 计划 / `1` 拒绝 / `2` 参数错 / `3` 加载器崩溃；
2. **stdout 判决行**：`PASS` 或 `REFUSED` 首行，其下逐条 `refusal <类别>/<码> clause=… subject=… detail=…`；
3. **有没有 `Exception in thread "main"`**：有就是崩了，无论退出码几。

**没有判决行 = 没跑起来（`DID_NOT_RUN`），不是「被拒绝」。** 真实教训：classpath 写成相对路径时 13 件全部
`exit=1` 且零 `refusal` 行，那个分布与「13 件全部被拒」一模一样。任何报表见到 `exit=1` 必须先找判决行。

判定分类（`judge-corpus.sh` 的 `classify()`，本节只复述，不另立一套）。

> **同词两义（2026-12-12 起分开写）**：`judge-corpus.sh` **只判不装载**（转换 + 预检 + 静态计划），
> 它给的 `PLAN_OK` 说的是「计划算得出来且零未完成项」，**不是**「装上了」。验收侧（真装载）的 `PASS` 是另一件事，
> 两个词不许互相比较、也不许合成一个通过率。脚本自身有一条封闭词表断言：判定面出现 `PASS` / `PARTIAL`
> 直接 `JUDGE_CORPUS_FAILED kind=class-vocabulary`。

| 分类（判定面） | 含义 | 通过率 |
| --- | --- | --- |
| `PLAN_OK` | 判决 PASS 且未完成项 `gaps=0` | 进分子 |
| `PLAN_PARTIAL` | 判决 PASS 但 `gaps>0`：计划算得出来、却缺东西 | **记 REFUSED（我方债），不进分子** |
| `REFUSED_OURS` | 拒绝，归因在我方（能力缺口 / 加载器缺陷） | 不进分子 |
| `REFUSED_MOD_DEFECT` / `REFUSED_MOD_DEPENDENCY` / `REFUSED_MOD_CONFLICT` | 四类非我方问题（模组缺陷 / 不正常依赖 / 冲突 / 重名） | 进分子，但必须写明「哪个制品、和谁冲突、冲突的 id 或依赖」 |
| `NOT_RUN` | stdout 里没有判决行 | 既不进分子也不是拒绝：**记「没跑起来」并查命令行** |
| `NOT_MEASURED` | 判决 PASS 但注入面没评估（批内更早阶段被拒） | 未完成项没算过：**不进分子，也不并进 `NOT_RUN`** |

报表必须**数量与性质两栏并列**：条数下降但性质变坏（我方债 → 制品级误拒）一律记回归。

### 4.8 装载面三个计数列：新名、旧名，与「第 3 列仍是件数」的位置约定（2026-12-13）

旧名 `gap-artifacts` / `gap-lines` 把三件不同的事压成了一词，于是「有缺口件数 11 / GAP 明细 0」被读成自相矛盾。
改名（旧名 → 新名见本节表；产出侧由 UNIM-156 改，读侧由本线程改）：

| 旧名 | 新名 | 定义 | 单位 |
| --- | --- | --- | --- |
| `gap-artifacts` | **`partial-report-artifacts`** | `LoadReport.summary().gaps` = `PARTIALLY_EFFECTIVE` 的**报告件数** | 件（jarjar 子模组各算一件，≠ 输入 jar 数） |
| `gap-lines` | **`gap-detail-lines`** | `Kind.GAP` 明细行数 | 行 |
| （无） | **`not-effective-lines`** | 全部「没生效」明细（`StepStatus.notEffective()` + `LOCATED`） | 行 |

三条规矩：

1. **过渡期两套都认**：`load-side-acceptance.sh` 解析 `LOAD …` 行时**新名优先、旧名回退**；
   `two-face-table.sh` 取列同理。旧名在产出侧删掉之前一直可用（删的条件由 UNIM-156 判）。
2. **加列只许往后加；读侧一律按表头名取列**（runbook「下游读表」）。位置只在表头缺名字时兜底，
   且兜底必须打一行自证（`load-columns=position-fallback(<名字>)`）——静默按位置读，改名/加列时就会静默读错列。
   `summary-load.tsv` 第 3 列永远是件数、第 4 列永远是行数，这条位置约定是为了让还没改成按名字读的消费方不至于读错，
   **不是**「按位置读合法」。
3. **判据不变**：`PASS(load)` 只认 `partial-report-artifacts = 0`；
   `partial-report-artifacts>0 && gap-detail-lines=0` 仍合法（前提 `not-effective-lines>0`，见 8.15）；
   后两者都为 0 而件数 > 0 才是**藏记录**。三个数都不是通过率。

**为什么件数会大于 GAP 明细数**：`LoadReport.Artifact.deriveDelivered` 只要有一条负例或一条 `UNKNOWN`，整件就是
`PARTIALLY_EFFECTIVE`；所以件数的来源远不止 GAP 明细——事件没派发（`SUBSCRIPTION/NOT_DISPATCHED`）、入口点被跳过、
注入点 `LOCATED` 未落地、乃至任一 `UNKNOWN` 都计入，此时 `gap-detail-lines` 仍是 0。**三个数不必相等。**

实据（CI `run 49087081800 / head f7a60560a`，45 件；旧列名）：
```
cloth-config-11.1.136-forge.jar              gap-artifacts=1   gap-lines=0
c2me-fabric-mc1.20.1-0.2.0+alpha.11.18.jar   gap-artifacts=11  gap-lines=0   (该 jar 展开出 27 个模组行，其中 11 行 PARTIALLY_EFFECTIVE)
```

**判据（哪种合法、哪种是缺陷）**：
1. `gap-artifacts > 0 且 gap-lines = 0` **合法**，前提是 `not-effective-lines > 0`——说明缺口的成因在非 GAP 明细里（事件/入口点/注入未落地），要看得再细就去读 `LoadReport` 的逐条明细。
2. `gap-artifacts > 0 且 gap-lines = 0 且 not-effective-lines = 0` **是缺陷**（有计数没明细 = 藏记录），产出侧必须补明细。
3. 三个数**都不是通过率**：判 `PASS(load)` 只认 `gap-artifacts = 0`（`Summary.gaps == 0`），这是唯一判据。

**落地状态（2026-12-13）**：两处都落地了。探针在 `LOAD …` 行打 `not-effective-lines=`；
`summary-load.tsv` 的第 **11** 列同名（UNIM-159 补的，列只往后加，前 9 列位置不动，第 3 列永远是件数）。
表里这一栏的 **`-` 表示「没测到」，`0` 表示「测到且确实是零」**——DID_NOT_RUN 的件、整批组的逐件行、
以及探针没打这个字段的老构建，一律写 `-`，不许折成 0，否则上面第 2 条判据（藏记录）就失效了。
「表头列数 = 每行字段数」的自检在脚本末尾（`kind=column-count`），加列必须表头与四行 printf 同改。

**改名对照与过渡**：见下表（旧 → 新：`gap-artifacts` → `partial-report-artifacts`、`gap-lines` → `gap-detail-lines`、新增 `not-effective-lines`；产出侧已同时打新旧两套，读侧由 UNIM-159 统一改）。

**跟进**：列名把三件事压成一词，读的人会当成同一件。真正的修法是重命名（`partial-report-artifacts` / `gap-detail-lines` / `not-effective-lines`），
但那条要同时改 `HostAssembleProbe`、`load-side-acceptance.sh`、`two-face-table.sh` 与 `acceptance-ci-report.sh`
（跨两条线程），**本笔先加第三个数 + 写死定义**，重命名另开一件。

### 4.7 注入面读数必须带 `classes=`（零的语义取决于分母）

2026-12-13（UNIM-163 实测）：`LoaderMain --run` 那条路径上 `injection applied=0 located=0 refused=0 **classes=0**`——
宿主类根本没被载入，注入没有机会对任何类跑。所以「`applied=0`」既可能是「没生成计划」，也可能是「没有类可改」。

规矩：

1. 任何「注入没生效 / 拒口不可达 / 0 次」的结论**必须附 `classes=`**；`classes=0` 时该结论一律记「**不可观测**」，
   不许记「没发生」。
2. 要观测注入面用 `scripts/load-side/HostAssembleProbe.java`（它真的 `define` 类并跑注入）：`LOAD …` 行上带
   `classes=<injection-class-table 的值>`；缺这一行时写 `classes=unknown`，**不写 0**。
3. 与「`grep -c` 零命中 ≠ 不存在」「查不到 ≠ 不存在」同族：**零的语义取决于分母**。

实据（本机 1.20.1 客户端 jar + 单版本库集）：`LOAD artifact=cloth-config-11.1.136-forge.jar … classes=38260`——
分母在，才轮得到讨论 `applied`。

### 4.9 语料配套：声明 `REQUIRED fabric-api` 的组必须放入 `fabric-api`

`fabric-api` 已**不再是平台身份**（`DependencyGraph.java:184` 从 `PLATFORM_IDENTITIES` 撤掉）：Fabric API 由
`fabric-api` 那个独立模组提供，我们不再垫它的类。因此**声明 `REQUIRED fabric-api` 而集合里没有它的制品会被按依赖缺失拒绝**——
这是正确行为，但验收语料必须配套，否则那一组读数会把「语料缺件」报成「产品变差」。

规矩：
1. 组内任一制品在 `fabric.mod.json` 的 `depends` 里声明 `fabric-api` → 该组**必须**同时放入 `fabric-api-0.92.12+1.20.1.jar`；
2. 报表单列 `fabric-api-staged=`，四个值**不许折成一个二值**（审计 B）：
   `yes`=需要且已放入；`no`=需要但语料缺件（该组读点不可比）；`not-needed`=本组没有制品声明它、这一栏不适用；
   `unset`=配套状态没被算过（脚本路径问题，不是读数）。
3. `no` 时，该组任何通过率/缺口读数**必须同屏**写「**语料未含 fabric-api，该组读点不可比**」；
   `not-needed` 与 `unset` 都不带那句（前者不涉及、后者要当故障看）。

45 件里需要配套的 9 件、逐条声明区间与落点（`acceptance-run.sh` 的 stage、`acceptance-ci-report.sh` 的栏、
`load-side-acceptance.sh` 的两面同源）见下表（45 件里声明 `REQUIRED fabric-api` 的 9 件，声明原文区间逐条列出；另有 6 件提到 `fabric` 但不在 `depends` 的 `fabric-api` 键上——`Patchouli-FABRIC`、`iris`、`sodium-fabric`、`supplementaries-fabric`、`trinkets`、`fabric-language-kotlin`，它们不触发本规则）。

| 制品 | 声明 |
| --- | --- |
| `Botania-1.20.1-456-FABRIC.jar` | `fabric-api` `>=0.92` |
| `appleskin-fabric-mc1.20.1-2.5.2.jar` | `fabric-api` `*` |
| `architectury-9.2.14-fabric.jar` | `fabric-api` `>=0.66.0` |
| `continuity-3.0.0+1.20.1.forge.jar` | `fabric-api` `>=0.89.0`（Forge 制品，但带 fabric 面描述符） |
| `create-fabric-6.0.8.1+build.1744-mc1.20.1.jar` | `fabric-api` `>=0.92.6+1.20.1` |
| `geckolib-fabric-1.20.1-4.8.6.jar` | `fabric-api` `>=0.92.0+1.20.1` |
| `jei-1.20.1-fabric-15.75.0.243.jar` | `fabric-api` `>=0.92.11+1.20.1` |
| `sodium-extra-0.5.9+mc1.20.1.jar` | `fabric-api` `*` |
| `yet_another_config_lib_v3-3.6.6+1.20.1-fabric.jar` | `fabric-api` `>=0.92.0+1.20.1` |


**作废窗口（2026-12-13，端点未取到精确时刻）**：`#591` 的 fabric-api 配对规则在这段时间内**恒输出 `fabric-api-staged=no`**
——`depends` 提取处的 `sed` 反引用被写成控制字符 `0x01`，解析结果恒为单个 `0x01` 字符，命中不到任何制品。
**该窗口内所有带 `fabric-api-staged` 的组读数一律作废**（不得引用、不得当趋势、不得与窗口外数字并排）；修正见 **`#594`**。

> 本行原写「约 13:00–13:1x，闭区间」——那不是闭区间：形不成端点的窗口**判不出哪一发作废**，等于没给窗口。
> 按 `docs/load-side-reading-protocol.md` §4，作废窗口只认两种写法：**UTC 精确端点**（`…T05:00:00Z`–`…T05:10:00Z`）
> 或**作废 run id 列表**。本窗口的精确端点**未取到**，所以当前口径是：**该时段（`#591` 合入到 `#594` 合入之间）的任何
> `fabric-api-staged` 读数都不引用**，待有人给出 run id 列表后收紧。

**四个值必须分清**（与 `docs/load-side-reading-protocol.md` v2 §1/§5 同口径）：`yes`（需要且已放入）、`no`（需要但没放入）、
`not-needed`（组内没有制品声明 `fabric-api`，因此不需要——**这个值可以进发布数字**）、`unset`（配套状态没被算过：脚本路径问题，按故障看）。
**`unset` 不许读成 `no`，`not-needed` 也不许**：前者是没测到，后者是天然不适用——与「`classes=0` 记不可观测」同族；
折进 `no` 会让「不需要」被印成「不可比」。`#603` 落地前现役脚本只印 `yes|no`，读到时必须自己去核
`LOAD_SIDE_FABRIC_API needed=` 那一行（run `49113890198` / head `ef77b1daf0a55424c10a059774e12ca3ca2804f4` 实际印了 `needed=no present=yes`，即 `not-needed`），别按字面读。

**同名字段不同义（已改）**：装载面的那一行 `LOAD_SIDE_FABRIC_API` 原来把「语料里有没有这件 jar」也印成
`fabric-api-staged=`，与计划面「需要且已放入」同名字不同义。现在装载面只印
`needed=` / `present=` / `corpus-has-jar=`，`fabric-api-staged=` 只由计划面产出（两面不共享这个名字）。

### 4.6 归属翻向（`attribution-flips`）：接新通道必须回答「把哪些债推给了模组」

每接一条新通道（新的映射/投影/归因规则），必须回答：**它把哪些原本记在我方视野（我方债）的条目推到了模组头上。**

- 产出：`scripts/two-face-attribution-flips.sh`（`--current` 与 `--baseline` 两份 `summary-load.tsv`），
  `two-face-table.sh` 用 `--baseline-load` / `--baseline-plan` 调用它，结果落在 `two-face.md` 的「归属翻向」一节，
  头条行 `attribution-flips=<n>`。
- **翻向判定**：某个 `(制品, 码)` 在新版出现、旧版没有（0→N）。计划面不逐码记录，只能按 `first-code` 比——
  这是它的边界，写在输出里，不许当成「计划面没有翻向」。
- **硬口径**：翻向 > 0 时，**净 gaps 下降不得单独报**；卖点口径是「净降 X、翻向 Y」。
- 这一栏与环境行/结构性行同性质：**不进任何比率，但必须可见**——它比比率更重要。
- 未给 baseline 时输出「未测（未验证）」，**不记 0**：0 与「没测」是两件事。

实据（2026-12-13，`982ccd0d3` → `ceb3b118e`）：装载面与计划面 `attribution-flips=0`，且逐件状态变化 0 件——
那六笔判据修复既没推动装载面，也没有把债记到模组头上。

### 4.5 「计划面永不可见」与「计划面漏了」要分开

两面分歧分三档（`scripts/two-face-table.sh` 的「两面分歧清单」按此分节）：

| 档 | 含义 | 权重 |
| --- | --- | --- |
| `only-environment` | 分歧只来自环境/结构性行（`INSTANCE_*` 等） | **0**：不是制品缺口 |
| `client-mapping` | 首条码是 `CLIENT_*` 一族：客户端侧映射只在**装载**那一步落地 | 功能性：**计划面结构上永不可见** |
| 其它 | 计划面本该看得见却没看见 | 按缺陷处理 |

实据（2026-12-13，45 件）：`geckolib-forge-1.20.1-4.8.6.jar` 计划面 `PLAN_OK`、装载面 `PARTIAL_LOAD`，首条码
`CLIENT_UNMAPPED`。它不是「计划面漏了」——客户端侧映射在静态计划里根本没有对应的那一维；
把它并进「其它」会让我们去修一个不存在的判据缺口。

**判据**：三档必须分开计数；把三档合成一个「分歧件数」往外报，等于把结构性不可见与缺陷混成一个数。

**首因次序（UNIM-158 定）**：一件同时带 `CLIENT_*` 与真正的制品缺陷时，**先模组/我方其它、后客户端映射、最后环境行**——
不许让一条客户端缺口把制品缺陷盖掉；两栏也不许并成一个数。
`CLIENT_UNMAPPED` 属**我方债**（客户端侧还没接上），但它**不该在计划面补逐件判据**：计划面输入里没有
「客户端映射是否落地」这一维，补判据等于让计划面替装载面下结论（同一判据的第二份实现）。
要标注就标在**维度**上（这次计划答不了客户端那一维），不标在某一件制品上。

### 4.4 `load_rate` 的口径：它是「装载且零缺口」的比率，不是「能不能装」

`load_rate = PASS(load) / total`，其中 `PASS(load)` 只给 `LoadReport.summary().gaps == 0` 的件。
所以 `load_rate=0.0000` 与「一件都装不上」完全是两件事——45 件装上的读数是
`PASS(load)=1 / PARTIAL_LOAD=26 / REFUSED=18 / DID_NOT_RUN=0`（run `49113890198` / head `ef77b1daf0a55424c10a059774e12ca3ca2804f4`，`load-side acceptance` 作业 success；
原文 `LOAD_SIDE group=load total=45 PASS(load)=1 PARTIAL_LOAD=26 REFUSED=18 DID_NOT_RUN=0 load_rate=0.0222`）：
**26 件装上了、但有债**，18 件被拒。

> 本段此前写的 `PASS(load)=0 / PARTIAL_LOAD=27 / REFUSED=18 / DID_NOT_RUN=0` 是**本机某次实测，未取到 run id，不许引用**。
> 2026-12-12 晚 CI 同一批的读数是 `0 / 26 / 18 / DID_NOT_RUN=1`（run `49042942017` / head `4180143f331e5ffd348e3379c10c78cd7bce6234`，job `150856081634`），
> 与本机那两个数（27 / 0）都不同，说明它们不是同一判据下的同一批。

> **另一份本机表（2026-12-13 07:15，`~/.capy/work/summary-load-codes.tsv`，45 行）读的是 `PARTIAL_LOAD=25 / REFUSED=19 / DID_NOT_RUN=1`**，
> 唯一那件 `DID_NOT_RUN` 是 `sodium-fabric-0.5.13+mc1.20.1.jar exit=3`（该表自带退出码分布 `exit=0` 25 / `exit=1` 19 / `exit=3` 1）。
> 它同时**没有** `env-first` 那一栏、且 `first-gap` 里混着 9 件 `INSTANCE_NONE`（环境观测标签）——说明它是**旧树 / 旧脚本**的产物，**无 run id，不许引用**。
> 当前可引用的仍是 `26 / 18 / 0`（run `49113890198`）；2026-12-13 14:0x 的三次 CI 跑（`49114973489`、`49116695255`、run `49113713636`）在同一批语料上也都是 `26 / 18 / 0`，
> 且 `sodium-fabric` 是 `PARTIAL_LOAD exit=0`——**旧表里那次 `exit=3` 在当前树上不复现**，两树数字只做形态对照，不许相减。

规矩：**报 `load_rate` 必须与这三列同屏**（`PASS(load) / PARTIAL_LOAD / REFUSED`），
单独给一个 `0.0000` 一定会被读成「我们的加载器一件都起不来」。

### 4.3 加列的改动必须同时改表头与行格式，并带「列数 = 表头数」自检

真实事故（2026-12-13）：`summary-load.tsv` 加了 `gap-codes` 列（表头 9 列），**行 printf 只补了表头、
没补第 9 个 `%s`**。`printf` 把最后一个实参按格式重放，于是每一件写成「一行 8 字段 + 一行只有秒数」；
滚轮按制品取名时读到的是 `12`、`13` 这类秒数，报出来是「两面制品集合不相等」。

规矩：

1. 加列时**表头与行格式一起改**，改完立刻跑一次两件的小样，肉眼确认「行数 = 件数、每行列数 = 表头列数」；
2. 脚本里带**列数自检**（`awk -F'	' 'NF != want'` 与表头比对），不等即 `LOAD_SIDE_FAILED kind=column-count`（码名，不是读数；本节读数锚 = run `49113890198` / head `ef77b1daf0a55424c10a059774e12ca3ca2804f4`
   并给出行号与实际列数——这类「表头对、行错位」在报表里最难看出来，**每个数看上去都还是数字**；
3. 下游读表一律**按表头名取列**，不按位置：列还会长，写死列号迟早错一位（同一轮就撞过一次：
   表头解析若放在「跳过第一行」之后，索引永远为空，`$0` 会把整行当成列值）。

### 4.2 更正：不带 `target-namespace` 证据的两面比较**无效**（2026-12-13）

PR #512 当时声称「两面可比」，**这条不成立**：那一版装载面跑的是还没接命名空间喂入的脚本版本，
`load/logs/` 里一个 `target-namespace=` 都没有。数字保留，但只能当**方向**读（「装载面整体比计划面更坏」），
不能当两面差异的结论。此前 `reports/UNIM-156.md` 里同一句也据此改注。

规矩（从今往后）：

1. **`target-namespace` 是证据，不是选项**：任何两面比较，必须能贴出「逐件 `target-namespace=<ns> artifact=<name>`」
   的行；贴不出来就写「未喂命名空间，只看方向」。
2. **「可比」要断言化**，由 `scripts/two-face-table.sh` 执行，三条任一不成立即 exit 3：
   ①两面制品集合相等；②给了 `--load-log` 时，`target-namespace=` 的行数不少于件数；
   ③给了 `--corpus` 时，按 `scripts/lib/artifact-namespace.sh` 重算的 namespace 与装载面记录逐件一致。
3. 命名空间判据**只有一处实现**（`scripts/lib/artifact-namespace.sh`），计划面（`judge-corpus.sh`）与装载面
   （`load-side-acceptance.sh`）source 同一份——两面各写一份判断，分叉的表现是「两面数字不同」，而那时没人分得清
   是判据不同还是制品不同。

### 4.1 计划面与装载面：两列永远同时出现

**同一个制品在两个面上的判决可以不同，而且不同才是常态。** 实据：`cloth-config-11.1.136-forge.jar`
在计划面是 `PLAN_OK gaps=0`（转换 + 预检 + 静态计划算得出来），在装载面是 `PARTIAL_LOAD`
（`LoadReport` 里带一条 `INSTANCE_NONE`——进了宿主但有一项没生效）。

规矩：

1. 报任何一批读数时，**计划面与装载面两列同时给**（各有自己的判据与类别词表，见上表与
   `scripts/load-side-acceptance.sh`）；
2. 只给一面时，**表格标题必须写明是哪一面**（例：「计划面读数（judge-corpus，只判不装载）」）；
3. 两个面的数**不许相减、不许合成一个通过率**：它们回答的是「算得出来吗」与「进了宿主且零缺口吗」；
4. 装载面的 `PASS(load)` 判 `LoadReport.summary().gaps == 0`（有缺口的**件数**），明细条数是另一个数，
   两个名字分开写（`gap-artifacts` / `gap-lines`）；
5. 装配走的路与游戏走的路必须是同一段（`HostLauncher.assemble` = `launch` 起游戏之前那一段）；
   结构上不许分叉由 `scripts/tests/load-side-assembly-single-path.sh` 钉住。

---

## 5. 五组（每组独立结论表头，禁止合成一个总通过率）

每组一张表，表头固定，不得把五组加成一个数：

### 放批节奏与「每批一行」

一次只跑一组，顺序固定：`maid` → `render` → `create` → `overall`（→ 需要时 `all`）。每批只出一行（下面是**格式模板，不是读数**；现役实例见 §7，run `49113890198` / head `ef77b1daf0a55424c10a059774e12ca3ca2804f4`）：

```
ACCEPTANCE_BATCH group=<组> total=<N> PASS=<n> PARTIAL=<n> REFUSED_OURS=<n> REFUSED_MOD=<n> DID_NOT_RUN=<n> pass_rate=<x|NOT_APPLICABLE>
```

两条硬规则：

1. **`DID_NOT_RUN` 永远单独一栏**（judge 的 `NOT_RUN`）：没跑起来既不是通过也不是拒绝，不许并进任何桶。
2. **`DID_NOT_RUN > 0` 时不出通过率**——连分母都不成立。此时那一栏必须是
   `pass_rate=NOT_APPLICABLE(denominator-invalid: DID_NOT_RUN=n)`，并去查命令行/classpath（§2 的三个已知坑）。
   `PARTIAL`（gaps>0）按既定口径记「我方债」，不进分子。

### 组 1 · 45 件真实制品整体
```
group=all artifacts=45 staged=<n> missing=<n>
PASS=<n> PARTIAL=<n> REFUSED_OURS=<n> REFUSED_MOD_DEFECT=<n> REFUSED_MOD_DEPENDENCY=<n> REFUSED_MOD_CONFLICT=<n> NOT_RUN=<n>
pass_rate = PASS / (PASS + PARTIAL + REFUSED_OURS + REFUSED_MOD_*)   # PARTIAL 不进分子
pass_names = <逐件列出，不许只给数>
```

### 组 2 · 车万女仆 + 附属 ≤ 2
```
group=maid artifacts=<n>
逐件：artifact / class / code / gaps / 一句人话（哪条声明没承载）
结论：这一组能不能进世界（组内结论，不与其它组加权）
```

### 组 3 · 机械动力 Create 6.0.8 + 附属 ≤ 2
```
group=create artifacts=<n>
逐件：artifact / class / code / gaps / 一句人话
结论：组内结论（Create 单独 + 附属 ≤ 2 件）
```

### 组 4 · 渲染类（Sodium / Iris）单独成组
```
group=render artifacts=<n>
逐件：artifact / class / code / gaps
结论：**最容易崩的一组**，只报这一组的结论；任何崩溃（`Exception in thread "main"`）单列，不许并进其它组
```

### 组 5 · 稳定性（连续 3 次启动）
```
group=stability runs=3
run=1 verdict=RAN|CRASHED|TIMED_OUT|... atlas=<n> spawn_last=<n>% main_exceptions=<n>
run=2 ...
run=3 ...
结论：3/3 必须 RAN 且 atlas=12、spawn 达标；任何一次非 RAN 即判本组不通过
```

距离表仍然两栏并列：判定分取组 1-4，运行分取组 5 与沙箱线（atlas/spawn/入口点 token 的真实日志）。

---

## 6. 已知坑（跑批前先看这三条，全都被实测踩过）

| 坑 | 症状（看起来像什么） | 真因 | 修法 |
| --- | --- | --- | --- |
| classpath 超 Windows argv 上限 | 自检 `exit=126`、`Argument list too long`，**像「主类找不到」** | 整棵库根几千个 jar 拼进 `-cp` | 走 JVM `@argfile`（已在 `judge-corpus.sh` 内） |
| MSYS 路径形态 | 「模组 jar 不存在或不是普通文件」、`Error: could not open ...args`，**像制品坏了** | `java` 是原生程序，不认 `/c/...`；`cygpath -w` 的反斜杠在 `@argfile` 里被当转义 | 一律 `cygpath -m`（正斜杠混合形态） |
| `--libraries` 给了整棵树 | `LOADER_DEFECT/HOST_CLASS_CONFLICT clause=CLS-022`，**最容易被当成产品缺陷** | 树里躺着多个加载器族的同名类（如 mixinextras 的 forge 版与 fabric-loader 自带版） | 用 CI `mc-inputs` 的单版本库集；**判据对、输入错** |

**本机 `:classInitProbe` 缺省跳过**（缺 `PacketByteBufs` / `ForgeMod` / `LootTableIdCondition` 依赖）；云端的 `probe` job 是 skipping、`build` 不受它影响——**本机这三条红不是环境坏了，也不是产品红。**

## 7. 最近一次正式读数（CI batch，作范例；不是本机替身输入）

来源（**出处不成立，未取到**）：本节两行原注为「main 的 `build` 作业产物 `judge-reports`（run `48958299930` / head `1ece6617`）」，
但拿该 run 的 `build` 日志（`gh run view --job 150581351549 --log`，814 KB）grep `ACCEPTANCE_BATCH` **零命中**——34 / 31 两个分母复算不出来。
按「做不到就是没做」，这两个数只作**判据演进史**保留，**不许引用**；现役读数见本节末的 `group=all` 行。

> **这两行是 2026-12-12 判据改之前的读数，只作历史范例**：当时的 `gaps=` 不含注入面未完成项，`PASS=2` 里有一件
> （`balm-forge-1.20.1-7.3.44.jar`）按现在的定义是 `gaps=27/32`、不成立。新判据下的读法见 `docs/known-gaps.md` 顶部。

**两版分母各自一栏，不许合并**（原注「同一次 CI batch，同一份 `summary-batch.tsv`」——但该出处已核否，见上）：

> 下面两行：**未取到可复算的 run id / head**（run `48958299930` 的日志里 grep 不到这两个分母），只作判据演进史，**不许引用**。
> 现役同形状读数见下方：run `49113890198` / head `ef77b1daf0a55424c10a059774e12ca3ca2804f4`。

```
# 未取到 run id / head（只作判据演进史，不许引用）；现役同形状读数 run `49113890198` / head `ef77b1daf0a55424c10a059774e12ca3ca2804f4`
ACCEPTANCE_BATCH group=overall              total=34 PASS=2 PARTIAL=26 REFUSED_OURS=0 REFUSED_MOD=6 DID_NOT_RUN=0 pass_rate=0.0588
ACCEPTANCE_BATCH group=overall-family-dedup total=31 PASS=2 PARTIAL=26 REFUSED_OURS=0 REFUSED_MOD=3 DID_NOT_RUN=0 pass_rate=0.0645
```

**现役读数（可复算；计划面）**：run `49113890198` / head `ef77b1daf0a55424c10a059774e12ca3ca2804f4`，`batch acceptance` 作业 success，日志原文：

```
ACCEPTANCE_BATCH group=all fabric-api-staged=no total=45 PLAN_OK=4 PLAN_PARTIAL=22 REFUSED_OURS=1 REFUSED_MOD=18 DID_NOT_RUN=0 NOT_MEASURED=0 plan_ok_rate=0.0889(仅计划阶段，不是装载通过率)
```

现役 CI **没有** `overall` / `overall-family-dedup` 这两栏（当前脚本只出 `group=all`），要按制品族去重得另起一次 run。

- **① `overall`（原样 34 件，含同族两份）**：玩家的真实形态——forge 与 fabric 两份变体同时装进去。
- **② `overall-family-dedup`（31 件）**：**按制品族去重**，用来回答「我们的能力缺口在哪」。
  去重规则写死：**族 = 文件名去扩展名、截到第一个 `-<数字>` 之前的词、再剥掉尾部 `-fabric/-forge/-neoforge`**
  （例：`Patchouli-1.20.1-85-FABRIC` → `Patchouli`；`create-fabric-6.0.8.1+build.1744` → `create`）；
  **代表按加载器优先级取 forge > neoforge > fabric > 无加载器标记**，同优先级取清单里的先出现者。
  **只改分母的组成，不改任何判决。** 选了谁逐件落在 `<group>/family-keepers.tsv`。
- **残留冲突是已知限制，不是 bug**：family-dedup 后仍有 **3 件** `MOD_ID_DUPLICATE`
  （`Patchouli-1.20.1-85-FORGE`、`architectury-9.2.14-forge`、`geckolib-forge-1.20.1-4.8.6`）——
  说明与它们同 modId 的另一份**不叫同一个文件名族**（另一件把同族 jar 夹带进来，或命名不成族）。
  **文件名族 ≠ modId 族**；要真正按 modId 去重必须读描述符里的 id（后续工作），当前口径以本节写死的文件名为准。

- 6 件 `REFUSED_MOD_CONFLICT` 全部是 `MOD_ID_DUPLICATE`：语料里同一模组的 forge 与 fabric 两个变体被**同时**装进一批，
  id 撞车是**批的组成**造成的（属于「重复模组」那一类非我方问题），不是单个制品写坏。
- 26 件 `PARTIAL` 的缺口码分布（`码 → 件数`，同一件可命中多码）：

| 码 | 件数 | 出现条数 |
| --- | --- | --- |
| `UNIQUE_MEMBER_UNSUPPORTED` | 20 | 386 |
| `METADATA_KEY_UNSUPPORTED` | 19 | 170 |
| `MIXIN_INJECTOR_UNSUPPORTED` | 16 | 193 |
| `MIXIN_PLUGIN_UNSUPPORTED` | 13 | 40 |
| `MIXIN_TARGET_MEMBER_UNRESOLVED` | 11 | 52 |
| `MIXIN_REQUIRE_COUNT_UNSUPPORTED` | 8 | 51 |
| `MIXIN_TARGET_WILDCARD_UNSUPPORTED` | 5 | 59 |
| `MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT` | 4 | 130 |
| `MIXIN_TARGET_SELECTOR_NAMESPACE_UNKNOWN` | 3 | 14 |
| `ACCESS_WIDENER_UNSUPPORTED` | 2 | 828 |
| 其余 5 个码各 1 件 | 1 each | — |

读法（**两个数判据不同，别合并**）：

- `PASS=2`（判据：判决 PASS 且汇总行 `artifact … gaps=0`）：`balm-forge-1.20.1-7.3.44.jar`、`cloth-config-11.1.136-forge.jar`。
- **日志零 `DEBT` 行的只有 1 件**（`cloth-config-11.1.136-forge.jar`）：`balm-forge` 汇总写 `gaps=0`，日志里却有 32 条
  `DEBT 放弃：…`。**这是汇总 `gaps` 只计转换期缺口、没把注入面未完成项并进去的判据缺陷**（待修），不是同一批次的转述混用，
  也不是模组的问题。修好之前对外只并列这两个数、各带定义。
- 上表的**码分布来自 single 逐件日志（诊断用途，不进对外数字）**：batch 只给逐件拒绝码（`codes-batch.tsv`）与逐件转换缺口数，
  注入面未完成项在 batch 的汇总列里没有归属。要用它支撑「瓶颈在能力缺口」，必须把这条数据来源写清。

### 7.6 读数出处总表（数 → run id / head → 该 run 里的原文行）

任何要写进报告、PR 或发布说明的读数，先在这张表里找到它，否则不许引用。核法：`gh run view --job <job> --log` 里 grep 到同一行原文。

| 读数 | 判据 | run / head | 原文行（grep 得到） | 状态 |
| --- | --- | --- | --- | --- |
| 装载面 `PASS(load)=1 / PARTIAL_LOAD=26 / REFUSED=18 / DID_NOT_RUN=0`、`load_rate=0.0222`（**可引用**）、`gap-artifacts=26 件`、~~`gap-lines=94 行`~~（**作废，真值 2162**，见下表后三句） | `LoadReport.summary().gaps==0` | run `49113890198` / head `ef77b1daf0a55424c10a059774e12ca3ca2804f4` | `LOAD_SIDE group=load total=45 PASS(load)=1 PARTIAL_LOAD=26 REFUSED=18 DID_NOT_RUN=0 load_rate=0.0222`（`load-side acceptance` 作业，success） | **可复算** |
| 计划面 `PLAN_OK=4 / PLAN_PARTIAL=22 / REFUSED_OURS=1 / REFUSED_MOD=18`、`plan_ok_rate=0.0889` | 计划面 `gaps==0` | run `49113890198` / head `ef77b1daf0a55424c10a059774e12ca3ca2804f4` | `ACCEPTANCE_BATCH group=all fabric-api-staged=no total=45 PLAN_OK=4 …`（`batch acceptance` 作业，success） | **可复算** |
| `fabric-api-staged`：计划面 `no`、装载面 `yes` | 两处不同量（见 §4.9） | run `49113890198` / head `ef77b1daf0a55424c10a059774e12ca3ca2804f4` | `LOAD_SIDE_FABRIC_API needed=no present=yes fabric-api-staged=yes` | **可复算**（字段同名不同义，待 159 改名） |
| 计划面 `PLAN_OK=1 / PLAN_PARTIAL=24 / REFUSED_OURS=2 / REFUSED_MOD=18`、`plan_ok_rate=0.0222` | 计划面 `gaps==0` | run `49042942017` / head `4180143f331e5ffd348e3379c10c78cd7bce6234` | `ACCEPTANCE_BATCH group=all total=45 PLAN_OK=1 PLAN_PARTIAL=24 REFUSED_OURS=2 REFUSED_MOD=18 DID_NOT_RUN=0 NOT_MEASURED=0 plan_ok_rate=0.0222` | **可复算**（旧树，只作形态对照） |
| 装载面 `0 / 26 / 18 / DID_NOT_RUN=1`、~~`gap-lines=91 行`~~（同版报表印出，**未复核**） | 同上 | run `49042942017` / head `4180143f331e5ffd348e3379c10c78cd7bce6234` | `LOAD_SIDE group=load total=45 PASS(load)=0 PARTIAL_LOAD=26 REFUSED=18 DID_NOT_RUN=1 load_rate=NOT_APPLICABLE(denominator-invalid: DID_NOT_RUN=1)`（job `150856081634`） | **可复算**（旧树） |

**关于 `gap-lines` 的两个数（2026-12-13 主导者复算，别再按旧报表读）**：

1. **`gap-lines=94` 作废**（旧报表把**件数**印进了行数栏）。同一份 `summary-load.tsv` 的复算结果是：第 3 列（件数）求和 = **94**、
   第 4 列（行数）求和 = **2162**（27 行有值 / 18 行 `-`）——**真行数是 2162**，不是 94。
2. **同一行里两个数的可信度不同，必须分开标注**：`load_rate=0.0222`（及其分母 `total=45`、`PASS(load)=1`）与本笔无关、**仍可引用**；
   它旁边的 `gap-lines` **不许引用**。别因为一行里出现过一个坏数就把整行一起丢，也别因为整行大体正确就把它带出去。
3. 口径与修正来源：**`docs/load-side-reading-protocol.md` v2 §2**（聚合行数 = Σ 逐件行数，聚合必须从逐件表算，不许报表自己再推一遍）
   与 **`#603`**（读数器修正）。上表 `49042942017` 那行的 `91` 同版报表印出，**未复核**，引用前按同一方法复算。

**未取到（保留原数作历史，紧邻处已标「不许引用」）**：

| 读数 | 为什么不能引 |
| --- | --- |
| `PASS(load)=0 / PARTIAL_LOAD=27 / REFUSED=18 / DID_NOT_RUN=0` | 本机单次实测，无 run id；CI 同批是 `0 / 26 / 18 / DID_NOT_RUN=1`（§4.4） |
| `PASS(load)=0 / PARTIAL_LOAD=24 / REFUSED=19 / DID_NOT_RUN=2`，`gap-artifacts=24`、`gap-lines=89`、`elapsed_s=883` | 本机「补库后」实测，无 run id；CI 上找不到同数（§7.5 记录块） |
| `ACCEPTANCE_BATCH group=overall total=34`、`overall-family-dedup total=31` | 原注 run `48958299930` 的日志 grep 零命中（现役同形状读数 run `49113890198` / head `ef77b1daf0a55424c10a059774e12ca3ca2804f4`）；CI 也不出这两栏（§7 开头） |
| 「25 件我方债、17 件模组侧」 | 无 run id；CI 能复算的分布只有 24/2/18 与 22/1/18（§7.1） |
| 「补库前 26 件 `DID_NOT_RUN`」「补库后 `DID_NOT_RUN=2`」 | 本机两次实测，无 run id；CI 观测为 1（12-12 晚）与 0（12-13）（§7.3） |

表里两条**互斥**的装载面读数（`27 / 18` 与 `24 / 19 / DID_NOT_RUN=2`）都出自本机、**判据同为** `LoadReport.summary().gaps==0`，
差别来自语料补库与判据变更——**它们不是同一批的两个切片**，谁也不许与另一个并排，也不许拿其中一个当另一批的对照。

---

## 8. 不碰的东西

- `D:/Minecraft/profiles/**`（用户 79 个 Forge 模组 + 存档）：**一字节不读写、不启动、不当语料**。
- `D:/Minecraft/meta/**`：只读引用（client jar、libraries、java、assets）。
- 用户的 `.minecraft`：从不作为 gameDir。启动测试只用 `~/.capy/work/mc-sandbox/run/`。
- 别人的 worktree / 分支：本脚本只读 `scripts/corpus-1201.tsv` 与 `--corpus` 指向的目录，不写仓库里的任何制品。

---

## 附：本文档的“未验证”边界

- 单件链路在本机用 `dist-*`（历史构建产物）+ `refm-jars` 里的一件真实制品验证过，**loader jar 的 sha256 记在产物 README**；
  CI 上要用当次 `scripts/loader-dist.sh` 的产物重跑一遍才算发布证据。
- 组 1-4 的全量跑批**必须在 CI**（本机 16 GB，跑批与沙箱/构建不能同机并行）；本机只做单件自检。

## 7. 两面读数与「比率不许单独出现」（2026-12-12 项目经理定）

**一面一个判据，两面不许合成一个通过率。**

| 面 | 由谁判 | 类别 | PASS 的判据 |
| --- | --- | --- | --- |
| 计划面（转换 + 预检，不装载） | `scripts/judge-corpus.sh`（`acceptance-run.sh` 是薄驱动） | `PLAN_OK` / `PLAN_PARTIAL` / `REFUSED_OURS` / `REFUSED_MOD_*` / `DID_NOT_RUN` / `NOT_MEASURED` | `gaps==0` 的干净件 |
| 装载面（真装配，不启动游戏） | `scripts/load-side-acceptance.sh`（`HostLauncher.assemble` + `LoadReport`） | `LOAD_OK` / `PARTIAL_LOAD` / `REFUSED` / `DID_NOT_RUN` / `NOT_MEASURED` | `LoadReport.summary().gaps==0` |

`scripts/acceptance-ci-report.sh --run <plan> --load <summary-load.tsv>` 把两面并进同一张表（逐件 `plan` /
`load` 两列 + 两个分组汇总），CI 作业 `load-side-acceptance` 跑它。

### 7.1 `plan_rate` / `load_rate` 不许单独出现

任何引用比率的行，**同屏必须给出该面的分码分布**（`PLAN_OK / PLAN_PARTIAL / REFUSED_* / DID_NOT_RUN / NOT_MEASURED`）。
理由：计划面 `plan_rate` 曾在 CI 上是 **0.0222**，单看会读成「我们只能跑 2%」；真实含义是 45 件里只有 1 件
`gaps==0`、24 件是**我方债**（`PLAN_PARTIAL`）、2 件我方拒绝、18 件模组侧拒绝——run `49042942017` / head `4180143f331e5ffd348e3379c10c78cd7bce6234` 的 batch 日志原文：
`ACCEPTANCE_BATCH group=all total=45 PLAN_OK=1 PLAN_PARTIAL=24 REFUSED_OURS=2 REFUSED_MOD=18 DID_NOT_RUN=0 NOT_MEASURED=0 plan_ok_rate=0.0222(仅计划阶段，不是装载通过率)`。
**现役**是 run `49113890198` / head `ef77b1daf0a55424c10a059774e12ca3ca2804f4`：`PLAN_OK=4 / PLAN_PARTIAL=22 / REFUSED_OURS=1 / REFUSED_MOD=18`、`plan_ok_rate=0.0889`。
两个数出自两棵树，只作形态对照，不许相减当趋势。**比率是结果，分布才是内容。**

> 本段旧文本的「25 件我方债、17 件模组侧」**未取到 run id**（CI 上能复算的分布只有 24/2/18 与 22/1/18 两种），不许引用。

### 7.2 `RECONCILE_FAILED`：这张表可信的唯一理由

每份报告都带一行核对：

```
对账：分组 measured 合计=45，整体 measured=45，清单件数=45 -> RECONCILED
```

等式是 **分组 measured 合计 = 整体 measured**，且 **整体 measured + NOT_MEASURED = 清单件数**。
对不上时打印 `RECONCILE_FAILED` 并让脚本 exit 3、**作业随之红**——与「表出不来就红」同一条原则：
**宁可红，不许给一份自相矛盾的读数。**

> 读表时注意：`overall` 是 `scripts/corpus-1201.tsv` 里的**分组名**（不属于 maid/create/render 的那批件，
> 34 件），不是「全部」；全部件数看「整体」那行。45 = 3(maid) + 4(create) + 4(render) + 34(overall)。

### 7.3 装载面的输入从哪来（2026-12-12 实测定论，别再按报错补库）

装载面探针要的是**客户端整套库**，不是 `scripts/fetch-mc-libraries.sh` 那 3 条 pin（后者是库类归属门禁的契约，不动它）。
作业里由 `scripts/fetch-mc-client-libraries.sh` 按版本 json 的 `libraries[]` 展开（按平台 `rules` 过滤、带 `features` 的规则视为不匹配）、
逐件核 sha1 与字节数、**扁平**落到一个目录，`declared != resolved` 即 `MC_CLIENT_LIBS_FAILED` + `CI_CLIENT_LIBS_FAILED`，作业红。
缓存键 = 版本 json 的内容 sha256 + 平台（换版本就是换一批，别拿「最新」当键）。

实测（run 49019862645，head `2628b0e24`，linux）：

```
MC_CLIENT_LIBS_OK declared=114 resolved=114 into=…/_temp/mc-client-libs version_json_sha256=a3bf0326…
client_libs_exit=0 jars=113
```

> `declared=114` 与 `jars=113` 的差是 **1 件 zip**（`de.oceanlabs.mcp:mcp_config:1.20.1-20230612.114412`，`…mcp_config-…zip`），
> 不是丢件。classpath 拼的是 `*.jar`，那件 zip 本来就不该进去。

补库前 45 件里有 **26 件** `DID_NOT_RUN`，具名原因统一是 `NoClassDefFoundError: joptsimple/OptionSpec`（输入缺件，不是产品缺陷）；
补库后同一批 **DID_NOT_RUN=2**，且两条都不再是缺件：

> **出处**：`26 件` 与 `DID_NOT_RUN=2` 都是**本机两次实测，未取到 run id，不许引用**。CI 上能复算的同形状读数：
> 2026-12-12 晚 run `49042942017` / head `4180143f331e5ffd348e3379c10c78cd7bce6234` 为 `DID_NOT_RUN=1`（job `150856081634`）；
> 2026-12-13 run `49113890198` / head `ef77b1daf0a55424c10a059774e12ca3ca2804f4` 为 `DID_NOT_RUN=0`。
> 两处的 `gap-lines` 读数是旧报表印出的（件数被印进行数栏），真行数按 §7.6 的三句复算，**不许引用旧值**。
> 两个数都不等于 2——「2」只能当本机观测记，不许与 CI 数并排当趋势。

| 制品 | 具名原因 | 性质 |
| --- | --- | --- |
| `modernfix-forge-5.28.9+mc1.20.1.jar` | `WrittenBytecodeInvalid: net.minecraft.class_2966 <member-namespace> MEMBER_NAMESPACE_DECLARATION_ABSENT`——计划要把 `class_2966#f_135868_Lorg/slf4j/Logger;` 改名为 `modernfix$f_135868_`，但改写后的类里没有这条声明 | 我方（改写目标与拿到字节不是同一份） |
| `sodium-fabric-0.5.13+mc1.20.1.jar` | `IllegalStateException: LOCAL 形态的处理器还没实现接收者形参：modifyThreadPoolSize(I)I` | 我方（处理器的接收者形参未实现） |

装载面本次读数（**补库后**这一版；同屏给分布，比率不单独出现）：

> **未取到 run id，整块不许引用**：下面是本机一次实测（`elapsed_s=883`）。CI 上找不到产出 `PARTIAL_LOAD=24 / REFUSED=19 / DID_NOT_RUN=2`
> 的 run——2026-12-12 晚同形状是 `0 / 26 / 18 / DID_NOT_RUN=1`（run `49042942017` / head `4180143f331e5ffd348e3379c10c78cd7bce6234`）。
> 只留作「补库后」这一形态的记录。

```
# 本机实测，未取到 run id；CI 同形状读数 run `49042942017` / head `4180143f331e5ffd348e3379c10c78cd7bce6234`（0/26/18/DID_NOT_RUN=1）
LOAD_SIDE group=load total=45 PASS(load)=0 PARTIAL_LOAD=24 REFUSED=19 DID_NOT_RUN=2
          load_rate=NOT_APPLICABLE(denominator-invalid: DID_NOT_RUN=2)
gap-artifacts=24 件（债），gap-lines=89 行（对照）   load_exit=0  elapsed_s=883
对账：分组 measured 合计=45，整体 measured=45，清单件数=45 -> RECONCILED
```

**现役读数（可复算）**：run `49113890198` / head `ef77b1daf0a55424c10a059774e12ca3ca2804f4`（`load-side acceptance` 作业 success）：

```
LOAD_SIDE group=load total=45 PASS(load)=1 PARTIAL_LOAD=26 REFUSED=18 DID_NOT_RUN=0 load_rate=0.0222
装载面分码分布：total=45 | LOAD_OK=1 PARTIAL_LOAD=26 REFUSED=18 DID_NOT_RUN=0 NOT_MEASURED=0 other=0；gap-artifacts=26 件（债），gap-lines=94 行（对照）
# ↑ 该行 gap-lines=94 是旧报表把件数印进行数栏；真行数 2162（summary-load.tsv 第 4 列求和，27 有值 / 18 个 -），见 §7.6 三句
对账：分组 measured 合计=45，整体 measured=45，清单件数=45 -> RECONCILED
```

同一 run（run `49113890198` / head `ef77b1daf0a55424c10a059774e12ca3ca2804f4`）的装载面还印了一行 `LOAD_SIDE_FABRIC_API needed=no present=yes fabric-api-staged=yes`，而计划面同一批印的是
`fabric-api-staged=no`——**同一个字段名在两个面上指两个量**（计划面问「有没有制品声明 fabric-api」，装载面问「放没放进语料」）。
按 `docs/load-side-reading-protocol.md` v2 §5，这里该记的其实是 `not-needed`（`needed=no`）；字段改名与四态输出归 UNIM-159。

耗时口径：`load-side` 这一**步** 883s（≈14.7 分钟，未过 20 分钟线）；整个作业从 checkout 到上传约 27 分钟（含计划面、诊断步、取库）。
作业只挂 `workflow_dispatch` + `push main`，不进必需检查集。

**为什么标成「慢作业，仅 main」**（2026-12-12 项目经理批）：45 件各起一个 JVM 真装配，再叠加取整套客户端库，
`elapsed_s` 从 883 涨到 **1182（≈19.7 分钟）**，已经贴住 20 分钟线；而它的产物是**发布读数**、不是每次提交都要的信号。
所以作业名里写死 `slow job ~20min, main+dispatch only`，且不进必需检查集——想跑就 dispatch，不想等就别挂。

### 7.5 `DID_NOT_RUN` 下降的两种来源必须分开（2026-12-12 项目经理定）

`DID_NOT_RUN` 变小有两种完全不同的原因，报表里不许并成一个「好转」：

| 来源 | 形态 | 算不算能力进展 |
| --- | --- | --- |
| **修了我们自己的缺陷** | 同一件从「没跑起来」变成「跑起来了但有缺口」（`DID_NOT_RUN` → `PARTIAL_LOAD`） | **算**——它证明产品多走了一段路 |
| **输入补齐了** | 同一批从「没跑起来」变成「跑起来了」（`DID_NOT_RUN` → 通过/有缺口），原因是库/manifest 补全 | **不算**——之前那批数根本不可比 |

实测两例，正好各是一种：

1. 26 件 → 2 件：**输入补齐**（`scripts/fetch-mc-client-libraries.sh` 补整套客户端库，缺 `joptsimple/OptionSpec`）。这一类**不记能力进展**。
2. 2 件 → 1 件：**修了我们自己的缺陷**（#512 按制品喂 `--target-namespace`，modernfix 的成员命名空间投影不再缺，
   `DID_NOT_RUN`→`PARTIAL_LOAD`，`PARTIAL_LOAD` 24→25）。这一类才是能力进展。

判法：看**同一件的类别迁移方向**。`DID_NOT_RUN → PARTIAL_LOAD` 是我们多走了一段；`DID_NOT_RUN → DID_NOT_RUN` 减一
但 `PARTIAL_LOAD` 没涨，那是输入问题，别写成修好了。

**分母无效时头条自己说清原因**：`DID_NOT_RUN > 0` 时，job summary 在 `PASS(load)=N` 头条下追加一行
「分母无效：DID_NOT_RUN=N/45 —— 这一面不出比率」并逐件列出 `verdict=LOAD_NOT_RUN` 的具名原因
（`Roll the two-face table` 步从 `build/load-side.log` 里取，`summary_did_not_run=N` 同时打进日志）。
理由：只写 `NOT_APPLICABLE` 会让读的人以为「数据缺了几件」，而不知道缺的是哪几件、为什么——
这两件事的处置完全不同（前者是等修复，后者是查输入）。

### 7.4 「可比」不是形容词，是必须附证据的断言（2026-12-12 项目经理定）

任何一次「两面比较」要能拿来下结论，至少三样证据同时成立：

| 证据 | 具体是什么 | 从哪来 |
| --- | --- | --- |
| ① 同一语料 digest | 件数 + 清单 sha256（`scripts/corpus-1201.tsv`） | roller 自己算 |
| ② 同一 dist sha256 | `build/loader-dist/unimute-loader.jar` 的 sha256 | `--dist` 传入 |
| ③ 每件真的按自己的命名空间跑 | `target-namespace=` 标记份数 `plan=<k1>/<n> load=<k2>/<n>` | 计划面 `<run>/<group>/judge/logs/namespace.log`、装载面 `--load-log` |

另有一行 `mappings=<tiny> sha256=…`，它只证明「两面用的是同一张映射表」，**不冒充 ③**。
两者是不同的东西：mappings 相同说明表一样，不说明每件按自己的命名空间跑过——
实测撞过的形态正是「一个 `target-namespace=` 都没有，而 mappings 一直是同一份」。

缺任何一样，就只能写「**方向参考**」，不许写「可比」。**标记份数 < 件数即降级**（那时我们已经证明不了每件都喂了）。
落法：roller 在两面表**上方**固定打四行

```
比较证据（三样齐才叫「可比」）：
- corpus=45 件 manifest=corpus-1201.tsv sha256=…
- dist=unimute-loader.jar sha256=…
- namespace=target-namespace 标记 plan=45/45 load=45/45
- mappings=official-mojmap-intermediary-<sha8>.tiny sha256=…
```

取不到的那一项写 `evidence-missing: <项>`，并把**表标题**降级成「… —— 方向参考（缺 dist,mappings,namespace(标记 0/0 of 45)）」；
roller 同时往 stderr 打一行 `COMPARABILITY corpus=… manifest_sha256=… dist=… mappings=… ns_plan=… ns_load=… missing=…` 供日志检索。
理由：不写这一节的话，读数是否可比只能靠「记得当时是怎么跑的」——而记忆不在这份文件里，也不在 CI 里。

## 8.5 环境观测码不许进缺口口径（2026-12-12 主导者定）

`INSTANCE_*` 这类码回答的是「**运行环境**长什么样」（例：这份制品所在目录能不能看出属于哪个游戏实例），
与制品声明的注册项、Mixin、依赖**无关**。唯一产出点是 `convert/classification/InstanceLocator#gameRootOf`：
往上找不到 `mods/` 或 `versions/` 祖先就记一行 `INSTANCE_NONE`。CI 语料是 `corpus1201/<分组>/<jar>`，
**没有 `mods/` 祖先**，所以按旧口径每一件都会带这行，读起来像「一堆制品有缺口」。

规矩（脚本里由 `scripts/lib/env-observation.sh` 的 `is_env_observation_code` 执行，两面共用一份）：

1. 环境码**不得**出现在 `first-code` / `first-gap` 里——它们挪到单独的 `env-first` 列（`summary.tsv` 第 9 列、`summary-load.tsv` 第 8 列）。
2. 环境码**不得**计入 `gap-lines`（产品侧本来就只数 `Kind.GAP`，验收侧不再引入第二种数法）。
3. 环境行是 **0 权重**：它的件数变化不许让 `plan_rate` / `load_rate` 动一点。判据 = 同一批件加上/去掉环境行，比率完全相同。
4. 报告里单列一节「环境行（0 权重，不计入任何比率）」，给出两面的件数与分码。

本机判据实测（fixture，45 件、其中 8 件带 `INSTANCE_NONE`）：有环境行与去掉环境行两发，
`计划面 plan_rate=1.0000` / `装载面 load_rate=1.0000` **逐字相同**，环境行件数从 `8/8` 变成 `0/0`。

> 产品侧**不改**：`INSTANCE_NONE` 是对观测的正确记录，错的是把它混进缺口口径。

### 8.6 结构性依赖也走同一机制（`corpus-structural`，2026-12-12 主导者定）

与 `INSTANCE_*` 同一套处理：**依赖声明指向的件不在同一批装载集合里，且该版本范围我们能解析**
（所以码只可能是 `DEPENDENCY_UNRESOLVABLE` / `DEPENDENCY_MISSING`；范围解析失败是另一个码 `DEPENDENCY_RANGE_UNPARSEABLE`）
→ 记「结构性行」，**0 权重**：不进 `first-code`、不计入 `gap-lines`、不影响任何比率。

规矩：

1. 走独立列 `structural`（`summary.tsv` 第 10 列）+ 报告里单独一节「结构性依赖（0 权重）」，**显示件数与件名**——
   不给件名，读表的人会以为这些件「判过了」。
2. 「依赖件在不在这一批」**只认各 jar 描述符里的 modId**（`scripts/lib/corpus-modids.sh` 读
   `fabric.mod.json` 的 `id`/`provides`、`mods.toml` 的 `modId`），**不按制品名猜**。
3. **平台自带与 Fabric API 子模块不归这一档**：`minecraft` / `forge` / `neoforge` / `fabricloader` / `fabric`
   以及 `fabric-*`（Fabric API 子模块命名空间）缺了是**我们的债**，不是语料结构。
4. 自检：同一批件加/去结构性行，`plan_rate` 与 `load_rate` 逐字相同。

2026-12-12 实测（45 件语料，head `6f7f3fd66` 的 `batch-acceptance` 逐件日志 + 本次 45 件描述符 modId 集）：

| 现象 | 条数 | 性质 |
| --- | --- | --- |
| 依赖件**在这一批里**、而加载器报 `MISSING/UNRESOLVABLE` | 37 | **我们的债**（解析没认出同一批里的件） |
| 平台 / `fabric-*` 子模块缺失 | 9 | **我们的债**（垫片与子模块 id 归 UNIM-163） |
| 依赖件不在这一批、范围可解析 | 3 | **结构性**（`createaddition→registrate-fabric`、`jei→mezz_config`、`supplementaries→moonlight`） |

> 那 37 条最值钱：它们说明依赖族的绝大多数不是语料结构问题，而是**同一批里的件我们没认出来**。

### 8.7 整批类失败先看 stderr 头几行（2026-12-12 实测，一次代价很高的误判）

整批面第一次跑出「41 件 1 秒内 exit=1」，当时只留了一句 `detail=<none>`，于是被读成产品缺陷
（「逐件绿、整批灭 = 能力在真实用法上为零」）。加上一行 `batch.stderr(head)` 之后真因立刻显形：

```
…/HostAssembleProbe.java:20: error: package dev.unimute.host does not exist
```

**是驱动脚本自己的 classpath 解析不到**——整批分支 `cd` 进了运行目录，而 `--dist build/loader-dist`
是相对路径。产品一行代码没参与。

规矩：

1. **整批/批量类失败先看 stderr 头几行**：`error: package … does not exist`、`Could not find or load main class`、
   `LOAD_SIDE_FAILED` 这类是**驱动**问题，不是判决（码名，不是读数；本节读数锚 = run `49113890198` / head `ef77b1daf0a55424c10a059774e12ca3ca2804f4`）。作业日志里必须有 `batch_driver_ok=1|0`，
   `0` 表示「整批面根本没跑起来」，这一发**不能**用来评价产品。
2. **任何「红」的第一份证据必须是可读的一行原因**：探针的 `LOAD_REFUSED`/`LOAD_NOT_RUN` 带 `code` 与
   `frames=<首三帧>`，`Throwable` 兜底 `LOAD_PROBE_THREW`；`detail=<none>` 这种形态本身就是 bug。
3. **相对路径不许进 classpath**：`build/loader-dist` 这类入参在使用前一律绝对化，否则任何 `cd` 都会让它失效，
   而失败的样子会伪装成「探针编译不过」。
4. **没有原因的失败比失败本身更贵**：一句话的 stderr 能省掉的，是整条结论方向上的误判与被误导的产品侧排查。

### 8.8 整批拒绝的口径分界：`REFUSED_BATCH` 只留给真冲突/真模组缺陷（2026-12-13 项目经理裁定）

`inventory=incomplete` 一出现，归因必定是**我方债**——「我们没把全场的提供方算全」不是模组写错。
`ENTRYPOINT_ARGUMENT_UNSUPPORTED` 同理：参数形态是我们没实现。**这两类都不许整批拒**；
验收侧的读数口径也必须把这件事说清：

| 整批结局 | 读数写法 | 含义 |
| --- | --- | --- |
| 真冲突 / 真模组缺陷（有可重算的最小见证，如 `MOD_ID_DUPLICATE`） | `REFUSED_BATCH=1 code=<码>` | 这一批真的不该装 |
| 我们没做到（`DEPENDENCY_UNRESOLVABLE` / `DEPENDENCY_RANGE_UNPARSEABLE` / `ENTRYPOINT_ARGUMENT_UNSUPPORTED` / `MIXIN_*_UNSUPPORTED` / `MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT`） | `BATCH_OUR_DEBT=1 code=<码>` | **整批降级为我方债**：不是模组的问题，产品应当继续加载并在启动摘要里逐条列 |

实现：`scripts/lib/env-observation.sh` 的 `is_our_debt_refusal_code`（码表与理由都在那里），
`load-side-acceptance.sh --batch` 据此在 `LOAD_BATCH_OUR_DEBT` / `REFUSED_BATCH` 之间选，聚合行给
`REFUSED_BATCH=<n> BATCH_OUR_DEBT=<n>`。这与「环境行 0 权重」是同一族规矩：**口径必须把「我们没做到」和「模组有问题」分开。**

实测（run 49042942017）：`fabric` 组 `code=DEPENDENCY_UNRESOLVABLE`（`jei` 依赖闭包不完整）、
`forge` 组 `code=ENTRYPOINT_ARGUMENT_UNSUPPORTED`（`entityculling`）——按本节口径，这两组都是**我方债**，
不是「这批模组不能装」。产品侧若仍整批拒，那是产品要改的地方（L5/L2），验收侧只负责把它记对。

### 8.9 「冲突」的两级判据：显式声明 + 范围命中，而范围命中依赖版本归一正确（2026-12-13 实测）

整批 fabric 组 20 件一次全被拒，码是 `DEPENDENCY_CONFLICT`。最小见证（UNIM-160 复核）：

```
sodium 的 breaks: "supplementaries": "<=1.20-2.7.32"
supplementaries 版本: 1.20-3.1.45
```

`1.20-3.1.45` **不**落在 `<=1.20-2.7.32` 里，按 bi 判定应当是 `DOES_NOT_MATCH`、只加边不拒。
被判成命中的原因是**版本归一器**：`isPlatformVersionTag` 把 `-3.1.45` 当作「编给哪个 MC 版本」的后缀整段丢弃，
两个版本都被归一成 `1.20`，比较于是恒等——「命中」凭空成立。

规矩：

1. **冲突（`DEPENDENCY_CONFLICT` / `MOD_ID_DUPLICATE` 这类）要有两级证据**：
   ① 声明是显式的（`breaks` / `conflicts` / 同名 id），② **范围真的命中**。缺 ①是误报，缺 ②是归一器的问题。
2. **「范围命中」不许只报结论，要能给出两个原始串**：声明的范围原文 + 对侧版本原文（上面那两行就是形制）。
   贴不出原文的「命中」只能记「未验证」。
3. **归一器的改动必须有「扰动输入后判定翻转」的用例**：`<=1.20-2.7.32` vs `1.20-3.1.45` → `DOES_NOT_MATCH`；
   边界 `1.20-2.7.32` / `1.20-2.7.31` → 仍 `MATCHES`；`journeymap 1.0.6-1.20.1` 按 `1.0.6` 归一。
   只测「该拒的拒了」等于单向偏置，测不出「把不该拒的拒了」这一类。
4. **整批面被拒时先问一句「这是我们判据的问题还是产品的问题」**：这一回的答案是判据（归一器），
   而它让 20 件整批全灭——**判据的误命中在整批面上的后果是整批归零**，比逐件面严重得多。

### 8.10 同族第五例：说明文字里的关键词被当成证据（2026-12-13 实测，UNIM-168 报）

`sandbox-evidence.sh` 的 E2 原本按关键词扫 `UNIMUTE_LAUNCH` 之后的段，判「有没有 `NoClassDefFoundError`」。
实测同一份成功启动的日志里 3 次命中**全是我们自己的记录说明文字**：

```
class-transform-rule … reason=原版 Ingredient 是 ACC_FINAL，不摘 final 的话 AbstractIngredient
在链接期 NoClassDefFoundError，而报错指向模组 …
```

于是「成功启动」被判成失败。改成**只认异常形态**（`Exception in thread "main"` 行首 / `Caused by:` /
行首带类名的 `…Error:` / `…Exception:`），关键词命中数只作 `NOTE` 对照，不进判据。

同一族的前四例，一并记在这里（它们是同一个错误的四次显形）：

| # | 形态 | 正确判据 |
| --- | --- | --- |
| 1 | `exit=1` 与「拒绝」同形 | 看判决行；没判决行 = 没跑起来 |
| 2 | 脚本死在路径上（相对 classpath）与「产品拒了」同形 | 看 stderr 头几行；`error: package … does not exist` 是驱动问题 |
| 3 | `grep -c` 零命中与「失败」同形（Actions 默认 `bash -e`） | 取数命令一律 `|| true`；判据只看语义行 |
| 4 | 整批类失败看不到 stderr（`detail=<none>`） | 探针必须打 `code` + `frames`，驱动必须落 stdout/stderr |
| 5 | 说明文字里的关键词被当成证据 | 只认结构化字段 / 行首形态；关键词命中只作 `NOTE` |

同类处置：**「不适用」用 `NOTE` 表达，不用 `MISS`**——E1 对自打 jar / classes 目录就是这样
（那次跑的不是发行物，指纹这一栏没有意义；记 `MISS` 会让「验安装树」与「引导链没起来」同形）。

### 8.11 判决词 `RAN_HANDOVER`：接缝成功不等于 `RAN`（2026-12-13 项目经理定）

`RAN` 的原义是「stdout `^PASS` + 退出码 0」。而接缝成功时的形态是
`UNIMUTE_PROGRESS … outcome=success … handover=title-screen`，客户端不会自己退出——**两者不是同一个事实**，
折进一个词就是同词两义。所以单列：

```
RAN_HANDOVER 判据（写死，`scripts/lib/verdict.sh` 的 unimute_handover_ok）：
  ① 有 `UNIMUTE_PROGRESS … outcome=success` 且 `handover=<screen>` 非空
  ② 无 `Exception in thread "main"`
  ③ main_exceptions=0（日志里有这一行时）
  ④ atlas >= 12
  ⑤ `Preparing spawn area` 单调递增
```

`RAN` 原义一字不动。`RAN_HANDOVER` 与 `UNKNOWN_STOP` 的差别只有一条：**控制权是否真的交出**（`handover=` 非空）。

### 8.12 归属翻向（`attribution-flips`）：净降不得单独报（2026-12-13 项目经理定）

每接一条新通道，必须回答一个问题：**它把哪些原本算「我方债」的条目推到了模组头上？**
`gaps` 净降本身不是卖点——下降可以来自「我们修好了」，也可以来自「我们把归因挪了位置」。

落地：`scripts/attribution-flips.sh --current <summary.tsv> [--baseline <上一发 summary.tsv>]`

| 项 | 判据 |
| --- | --- |
| 翻向① | 上一发 `bucket` 属我方（`CAPABILITY_GAP` / `LOADER_DEFECT`），这一发落到模组侧（`MOD_DEFECT` / `MOD_CONFLICT`） |
| 翻向② | 上一发 `gaps==0`，这一发 `>0`（新长出缺口） |
| 基线 | 上一发 `judge/summary.tsv`（CI 以固定名小 artifact `judge-summary-latest` 传递）；**不许用自己的这一发当基线**，否则翻向恒为 0 |
| 取不到基线 | 写 `attribution-flips=UNKNOWN(no-baseline)`，不写 0——`0` 是「比过了、没有翻向」，两者不是一回事 |

**报数口径**：翻向数 > 0 时，卖点必须写成「**净降 X、翻向 Y**」，不许只写「净降 X」。
这一栏与环境行、结构性行同族：**不进任何比率，但必须可见**（它比比率更重要——比率说「少了多少」，它说「少的是谁的」）。

实测样例（本机 fixture，形制即项目经理给的例子）：

```
| artifact | 翻向（bucket 前→后） | gaps 前→后 |
| --- | --- | --- |
| PuzzlesLib.jar | CAPABILITY_GAP→MOD_DEFECT | 0→3 |
attribution-flips=1
```

### 8.13 注入面读数必须带 `classes=`（2026-12-13 全队口径）

实测（UNIM-163）：`LoaderMain --run` 那条路径上 `injection applied=0 located=0 refused=0 **classes=0**`——
**宿主类根本没被载入，注入没有机会对任何类跑**。所以「`applied=0`」既可能是「没生成计划」，
也可能是「没有类可改」，**这条通道分不出来**。

规矩：

1. 任何「注入没生效 / 拒绝口不可达 / 0 次」的结论，**必须附 `classes=`**；
   `classes=0` 时该结论一律记「**不可观测**」，**不许记「没发生」**。
2. 要观测注入面，用 `scripts/load-side/HostAssembleProbe.java`（会真的 `define` 类并跑注入），**不要用 `--run`**。
3. 这条与「`grep -c` 零命中 ≠ 不存在」「查不到 ≠ 不存在」同族：**零的语义取决于分母**。
4. 本验收线的装载面当前**不报**注入计数（`LOAD artifact=…` 只有 gap/loaded/assembled 与 `LOAD_ARTIFACT` 的逐件判决），
   所以**不许**从装载面读数里推出任何「注入 0 次」的结论——那一栏要去看带 `classes=` 的注入摘要行。

### 8.14 「索引里没有这个名字」先排除「这个名字不属于这个命名空间」（2026-12-13 第二次踩到）

判读顺序必须是：

1. **这个名字属于哪个命名空间？** 模组 refmap 常是 `yarn → intermediary`，我们读时可能把**源侧的 yarn 类名**当成**目标类名**；
2. 若它压根不是宿主命名空间里的名字（例：`net.minecraft.client.render.WorldRenderer` 是 Yarn 给 `class_761` 的名字，
   1.20.1 的 mojmap 名是 `net.minecraft.client.renderer.LevelRenderer`，**两份映射表里 `grep -c WorldRenderer` 都是 0**），
   那这一条归**「yarn 名进了目标」那一族**（refmap 方向，UNIM-160），**不是索引缺口**；
3. 只有在「名字确实属于宿主命名空间、而索引里没有」时，才去查索引覆盖。

今天这条是第二次（前一次是 `class_4599#put` 那族）。判读写成「索引缺类」会让一整轮排查方向错到底——
`WorldRenderer` 那条的实证：索引遍历了 34275 个类，但那个名字**任何一个**都不叫它。

### 8.15 `gap-artifacts` 与 `gap-lines` 不同源：11/0 是合法形态，不是丢数（2026-12-13 实测）

两个数的定义（唯一合成点，别在报表侧重算）：

| 数 | 定义 | 产出点 |
| --- | --- | --- |
| `gap-artifacts` | **件数**：verdict 为 `PARTIALLY_EFFECTIVE` 的制品数 | `LoadReport.summary().gaps()`，只看 verdict，**不看明细** |
| `gap-lines` | **明细条数**：`Kind.GAP` 的明细行数 | 探针遍历 `report.artifacts()…details()`，只数 `Kind.GAP` |

所以 **`gap-artifacts>0` 且 `gap-lines=0` 可以同时为真**：某件的缺口落在 `INJECTION` / `ENTRYPOINT` /
`REGISTRATION` / `SUBSCRIPTION` 某一维的 status 上，而没有一条 `Kind.GAP` 汇总行。实测 5 件如此，
最刺眼是 `c2me-fabric-mc1.20.1-0.2.0+alpha.11.18.jar`：**`gap-artifacts=11 / gap-lines=0`**——
那 11 是它内嵌的 11 个 mod 各自 `PARTIALLY_EFFECTIVE`（judge 行 `artifact mod=c2me,c2me-base,c2me-client-uncapvd,…` 可核），
不是 11 条具体缺陷。

读表规矩：

1. **`gap-artifacts` 是件数，永远不许当条数读**；要条数只有 `gap-lines`。
2. 反过来，**`gap-lines` 只覆盖 `Kind.GAP`**，不代表「全部缺口明细」——维度 status 上的缺口不在里面。
3. 表上出现 `gap-artifacts>0 / gap-lines=0` 时，**不许记成「数据丢了」**，也不许记成「没有缺口」；
   正确读法是「这些件的缺口落在维度 status 上，没有 GAP 汇总行」。要逐维可见须由产品按维度出桶（未实现）。

## 9. 上线后从未触发过的判据（三条范式，2026-12-12 项目经理点名）
一条判据「写好了、在仓里、编译通过」，和它「在真实输入上真的判过一次」，是完全不同的两件事。
前者读起来比后者安全得多——这就是这一节存在的理由。每条形制固定五栏，缺一栏就不是证据。

### 9.1 AW 应用零调用

- **判据名**：Access Widener 的应用路径（定义期放宽）。引擎与解析都写好了，产品里没有调用点，`hasUnrecognized()` 那类形态：算得出来、没人看。
- **为什么恒不触发**：调用点不存在。判据只在测试里被调用，产品转换路径跳过它，于是「AW 没被应用」这件事在读数里从来不出现。
- **怎么发现的**：隐藏错误审计器的 `[test-only]` / `unconsumed` 桶（`tools/audit/run.sh`）+ 人工逐条判「产品里谁消费它」。
- **修复 sha**：`e41d4d1b9`（fix(aw): Access Widener 应用路径（定义期放宽）+ transitive 解析与 IR 传递维），经 PR #477 合入；设计文档 `8b29187e5`。
- **现在的触发证据**：#477 引入的定义期放宽用例在 CI `build` 上逐条跑。**未验证**：装载面读数里 AW 声明件的具体那一行我没有逐件核过，本线程不声称。

### 9.2 缺口表某列恒 `ABSENT`

- **判据名**：`scripts/load-side-acceptance.sh` 的 `--plan-summary` 并排块，把计划面与装载面按件并排。
- **为什么恒不触发**：`awk -v load=<file>` 传进来的变量叫 `load`，而块里 `BEGIN { while ((getline line < loadside) …) }` 读的是 `loadside`——空串，`getline` 立刻失败，那一栏永远是 `ABSENT`。变量名不一致，判据从上线起就没生效过。
- **怎么发现的**：我自己并排时发现该块全打 `ABSENT`，而 roller 用同一份 `summary-load.tsv` 能读出真实计数——两份读数互相打脸，才去读那几行 awk。
- **修复 sha**：**未修**（一行改动，归 UNIM-156 的 `judge-corpus.sh` 那条线，本线程不改别人脚本）。
- **现在的触发证据**：本线程的 `acceptance-ci-report.sh` **不依赖**这个块，两面合并在 roller 里做；所以「恒 `ABSENT`」没有污染过任何一张表。**未验证**：修好之后那栏能打出什么，要等 UNIM-156 改。

### 9.3 `RENDER_PIPELINE_REPLACING` 在 `provides` 里找

- **判据名**：渲染单元判定——某件是否「替换」了渲染管线（sodium / iris 类）。
- **为什么恒不触发**：判据去 `fabric.mod.json` 的 `provides` 键里找替换者。真实 sodium/iris 的 `fabric.mod.json` **没有 `provides` 键**，所以这条判据在真实制品上恒假：它永远回答「不是替换者」，而回答得悄无声息。
- **怎么发现的**：真实语料上该档计数恒 0，与人工看 jar 的结论相反；拆开 jar 读 `fabric.mod.json` 才发现键本身不存在。
- **修复 sha**：`11f8b95f3`（渲染单元判据补「自身就是替换者」一档），契约冻结 `88d56b855`（seq 280，#496）。
- **现在的触发证据**：#496 的用例在 CI `build` 上跑，包含「自身就是替换者」这一档的正例。**未验证**：真实 sodium/iris 在装载面上的档位归属我没有单独核过。

### 9.4 规则（项目经理原话，写死在这里）

> **判据上线时必须配一条「在真实输入上真的触发过」的证据，否则不许进闸门。**

推论（读这一段的人会用到）：

1. 「有产出点」不等于「触发过」——码算得出来但被上游降级掉，也是没触发（例：`ATTRIBUTION_UNPROVEN` 把两档判决路径吃干）。
2. 证据形态只能是**真实输入上的产物**：一行读数、一条带制品的日志、一张核对过的表。单元测试绿只能证明「它在该拒的形态上拒了」，还得有「在该放的形态上放了」那一条。
3. 单边用例等于单向偏置：只写正例的判据通常从没触发过反面，只写反例的判据可能是常量。
4. 恒假判据**不计入通过的记录**——它占着一个检查位却没检查任何东西，比没有更贵。

## 10. 发行件打包：可复现、可自证（2026-12-13 定）

一条命令产出可发布的 dist，产物必须能回答三个问题：**它对应哪个源码树**、**同样输入再打一次是否字节一致**、
**时间戳从哪来**。三问缺一个，这份发行件就只能靠嘴说明。

入口：`scripts/dist-release.sh`（只做「取已构建产物 → 规整 → 写清单 → 自检」，不编译、不跑测试）。
CI 接线：`dist-release` 作业（`workflow_dispatch` 才有，`needs: [build]`，下载 `loader-dist` artifact，不在 runner 上重编）。

### 10.1 产物形态

| 文件 | 内容 |
| --- | --- |
| `unimute-loader.jar` | 唯一可执行发行件（主类 `dev.unimute.host.LoaderMain`） |
| `unimute-libs-<version>.zip` | `lib/` 里的依赖 jar（**不进**主 jar：发行件只含一个 jar 才谈得上「一个 jar 可发布」） |
| `build-manifest.json` | 自证清单（字段见 10.3） |

### 10.2 可复现的三条前提（缺一条就必然红）

1. **`jar --create` 必须带 `--date`**：不带就用打包时刻当条目 mtime。`scripts/loader-dist.sh` 里 `--create` 与三处
   `--update` 现在统一用 `--date="$JAR_DATE"`；`dist-release.sh` 会读回 jar 内所有条目的时间，**distinct 必须 = 1**，
   否则 `DIST_RELEASE_FAILED kind=jar-mtime-drift`。
2. **构建戳里不许有墙钟**：`unimute-build.properties` 的 `time=` 由 `SOURCE_DATE_EPOCH` 派生（默认 head 提交时间）。
   读回与 `sourceEpochUtc` 不一致即 `kind=build-stamp-wallclock`。
3. **条目顺序固定**：写 zip 时按文件名排序后显式传入（不吃文件系统枚举顺序）。

`SOURCE_DATE_EPOCH` 取不到（非 git 树、`git log` 无输出）**不许回落到墙钟**，直接失败。

### 10.3 清单字段

`schemaVersion / product / version / sourceEpochUtc / git{headSha,branch,dirty} / java{target,buildJdk} /
artifacts[]{name,sha256,bytes} / inputs{mappings{name,sha256}, libraries{count,namesSha256}} /
determinism{policy,jarDate,rebuiltTwiceIdentical}`。

- `git.dirty` 必须是 `false`：**脏树拒绝打包**，并把 `git status --short` 原文贴出来（否则「this sha 的产物」是假的）。
- `rebuiltTwiceIdentical` **只能是量出来的**：CI 先打两轮（`--rebuilt-identical pending`）→ 逐文件比 `sha256sum` →
  再用 `--artifact-from` 写最终清单并把实测结果传进去。发布的那份清单因此不参与「被比较的那两轮」，记录是干净的。
- **墙钟不进产物、不进清单**：只出现在 CI 日志与 job summary 的 `DIST_PACKAGED_AT=<UTC>` 行。

### 10.4 验收判据（机械核，任一红即失败）

| 判据 | 形态 |
| --- | --- |
| 同树同产出 | 必须出现 `DIST_REPRO identical=yes files=N`（两条 run 的 `sha256sum` 逐行相同） |
| 条目时间归一 | `DIST_JAR_MTIME distinct=1 value=<时间>` |
| 构建戳一致 | `DIST_BUILD_STAMP time=<…> matches=sourceEpochUtc` |
| 可启动 | `DIST_SMOKE rc=2 stderr_first=…`，**且 stderr 首行是 usage 形**（只判码会踩「码相同、含义相反」的坑） |
| 清单齐 | 缺任一字段 → `DIST_RELEASE_FAILED kind=manifest-missing` 并列出缺的 key |

### 10.5 本机不跑构建

按恢复令，本机只允许 `compileJava compileTestJava`；打包与复现性验证一律在 CI 的 `dist-release` 作业里出。
本机能做的只有 `bash -n` 与「读回既有产物」（例如用 `jar -tvf` 看条目时间）。

### 10.6 控制字节的扫描面：扫哪些、为什么不扫别的

`SCRIPT-CONTROL-CHAR`（`tools/lint/scan.py`）扫的是「**会被当代码执行/解析的文本**」里的 C0 控制字节
（`0x00–0x08`、`0x0B`、`0x0C`、`0x0E–0x1F`；Tab/LF/CR 合法）。2026-12-13 一天里同一形态出现四次，
每次都是 `sed` 的反引用 `\1` 被写成字面 `0x01`——脚本照跑、日志照打「正常」，判据恒错。

| 扫描面 | 扫什么 | 为什么扫 |
| --- | --- | --- |
| `scripts/**` | `*.sh` / `*.ps1` / `*.bat` | 就是被执行的脚本本体 |
| `tools/**` | 同上 | 同上（含 `tools/audit/**`、`tools/lint/**`） |
| `.github/**` | `*.yml` / `*.yaml`（workflow 与 composite action） | `run: |` 块里是货真价实的 shell；**第四次事故就发生在这里，而当时这里是盲区** |

**明确不扫的，与理由**：

| 不扫 | 理由 |
| --- | --- |
| `gradlew` / `gradlew.bat` | Gradle 生成并维护的包装脚本；改它会在下次 `gradle wrapper` 时被覆盖，且它不属于我们的代码 |
| `docs/**`、本地存档 | 纯文档，没有执行面；控制字节在那里最多是显示问题，不会让判据恒错 |
| `libs/**`、`build/**` | 输入数据与构建产物；`build/` 本身不进版本控制 |
| `src/**`（Java） | 由 Java 侧规则与编译器管；一个 `0x01` 在源码里通常直接编译失败 |
| `contracts/**`、`schema/**` | JSON/规范文件，由各自的解析器与 `ContractIntegrityTest` 覆盖 |

判定口径写在扫描器自己的 docstring 里，判据一个字没改，这一轮**只扩扫描面**：
`scan_workflows()` 只跑 `YAML_SCRIPT_RULES = {SCRIPT-CONTROL-CHAR}`，不把脚本面的其它规则（如 `CMD-NON-ASCII`，
它按 shell 语法读行）套到 YAML 上——那会误报。

报告行固定写 `workflows scanned: N`，**N=0 也要写**：没扫不许读成「扫过且干净」。
反例（机械可核）：`python3 tools/lint/scan.py src/main/java --workflow-root <含 0x01 的 yml 的目录>` 必须红并指到该行号。

### 10.7 发布怎么发（操作序列，每一步都有成功判据行）

> **本页描述的是「发布会怎么做」；实际打 tag 与建 release 之前必须得到项目负责人明确同意**，演练（不传 `tag`）不受此限。
>
> 理由很实际：tag 一旦推上去，按我们自己的规矩「绝不移动」，错了只能追加新版本；release 页更是对外可见。
> **能一键做到的事不等于可以一键做**——`tag=true` 与 `gh release create` 都是对外动作（远端 tag、公开发布页），
> 不是「CI 能跑就跑」。

发布只有一条路：**在 `main` 上 dispatch**，不许拿分支上的绿当发布依据。打 tag 是不可逆动作，所以先演练、再发。

**第 0 步 · 前置**

```bash
gh workflow list --limit 5                 # 确认 ci.yml 在 main 上是启用状态
gh run list --branch main --limit 3        # 确认 main 最近一发不是红的（红着不发）
```

成功判据：`ci` 在最近一次 `main` 的 push 上 `completed/success`。红的就先别发——**发布不修红**。

**第 1 步 · 演练（不发布、不打 tag）**

```bash
gh workflow run ci.yml --ref main
# 等 dist release 作业结束，取回产物：
gh run list --branch main --limit 1                       # 记下 run id
gh run view <run-id> --json jobs -q '.jobs[]|select(.name|test("dist release"))|.conclusion'
gh api repos/<owner>/<repo>/actions/artifacts -q '.artifacts[]|"\(.name)"' | grep dist-release
```

成功判据（三行都要看到，缺一行就是没验）：
- `dist release (packaging + reproducibility, dispatch only)=success`
- artifact `dist-release-<head-sha>` 里同时有 `unimute-loader.jar`、`unimute-libs-<version>.zip`、`build-manifest.json`、`SHA256SUMS`、`RELEASE-NOTES-<version>.md`
- 生成说明那步的日志里有 `NOTES ok version=… placeholders_resolved=N remaining=0 evidence_absent=0 known_gaps_rows=M signing_disclaimer=present`
  ——若 `evidence_absent>0`，把每个 `NOTES_EVIDENCE_ABSENT key=…` 逐条抄进发布说明的「未验证项」，**不许删**。

**第 2 步 · 正式发布（打 tag）**

```bash
gh workflow run ci.yml --ref main -f tag=true
```

成功判据（在 `Tag the release` 步骤里，两行都要）：
- `RELEASE version_sources=1 gradle=<v> manifest=<v> artifact=<v>`
- `RELEASE tag=v<version> visible=yes head=<40 位 sha>` —— 这一行是**回读远端**之后才打印的
  （`git ls-remote --tags origin refs/tags/v<version>` 指向本次 head），「推送成功」不算。

**第 3 步 · 上传产物（人工，需要 release 权限）**

```bash
gh release create v<version> \
  --title "unimute <version>" \
  --notes-file RELEASE-NOTES-<version>.md \
  unimute-loader.jar unimute-libs-<version>.zip build-manifest.json SHA256SUMS
```

成功判据：`gh release view v<version> --json assets -q '.assets[].name'` 列出 **4 个**：两个产物 + 清单 + 校验和。

**失败时怎么办（写死，不许临场发挥）**

1. **不动 tag**：`v<version>` 已存在且指向别的 head → `RELEASE_FAILED kind=tag-exists`，停下并报给项目经理；
   **绝不移动已发布的 tag**（移动之后「这个 tag 对应什么代码」就再也说不清）。
2. **不重打同一个 tag**：重跑允许（同一个 head 上），因为产物是可复现的；但要重新核对 `DIST_REPRO identical=yes`。
3. **发不出去就记「未取到」**：网络/权限导致的上传失败，记「未取到」并把 `gh` 原始错误贴进报告，
   不许写「已发布」，也不许用「本地有文件」代替「远端可见」。
4. **`evidence_absent>0` 不是失败**，但必须逐条出现在发布说明里；**`remaining>0` 是失败**（有占位没解析）。
