# 「真通过」的可机检定义

本文件回答一个问题：45 件真实 1.20.1 制品里，**哪一件算通过**。答案是唯一的、可机检的，不靠人读日志下判断。
判据的唯一实现是 [`docs/acceptance/check-true-pass.sh`](acceptance/check-true-pass.sh)（`--self-test` 自带 1 正例 + 9 反例）。

**唯一合并判据：`main` 上 `ci` 工作流的 `build` 作业全量绿（`compileJava compileTestJava staticCheck` + `test --continue`）。**
本文件定义的是「真通过」的判分口径，**不是**合并判据；`at-surface`、`slim-classpath` 等其它 workflow 只提供附加读数，
同一个 sha 上它们成功而 `ci` 失败时，这个 sha 不可合。

## 0. 为什么需要这份定义

仓库里已经有两个词在当「通过」用，而它们都不是通过：

| 现有词 | 出处 | 它实际说的是 |
| --- | --- | --- |
| `PLAN_OK` | `scripts/judge-corpus.sh` | 转换 + 预检 + 静态计划算得出来、零未完成项。**未装载类、未跑入口点、未派发事件**（脚本抬头自述「只判不装载」） |
| `PASS(load)` | `scripts/load-side-acceptance.sh` | 走到注入装配面（`--assemble-only`），注入面为零缺口。**入口点没执行、注册没落地** |

`LoaderMain` 只有 `--run` 会走完整条流水线到**装载完成点**：装载模组类 → 跑入口点 → 落注册表 → 派发事件与 tick 钩子。
所以本定义只认 `--run` 的日志；`--assemble-only`、默认判决路径、任何「只转换不装载」的产物一律不算。

## 1. 三档

### 1.1 真通过（唯一算通过的）

一件制品满足**全部**下列条件，才算真通过：

| # | 条件 | 日志证据（机检取法） |
| --- | --- | --- |
| A | 用 `--run` 跑，且日志里没有装配面停点 | 无 `^assemble-only reached=` 行 |
| B | 进程正常结束 | 退出码 `0` |
| C | 没崩 | stdout 与 stderr 都无 `Exception in thread "main"` |
| D | 本件判决行是 `PASS` | `^PASS <artifact> mods=<非空>` |
| E | `mods=` 非空 | 空跑（`mods=` 或 `mods=-`）不算通过 |
| F | 本件零缺口且整面已评估 | 精确 `file=<artifact>` 行上 `gaps=0`、`refused=0`、`surface=evaluated` 三者同时成立；字段缺失、`file=` 子串撞名、`surface=skipped` 都不算 |
| G | 缺口计数与明细不矛盾 | 本件 modId 命中的 `^DEBT ` 行数为 0（单件模式任何 `^DEBT ` 都算本件；组模式按 `模组=<id>` 归属，不把他件 DEBT 记到本件） |
| H | 本件未被拒绝 | 无 `^REFUSED <artifact>`；单件模式下无任何 `^refusal ` |
| I | 装载面跑到了（终态行存在） | `^verdict (FULLY_EFFECTIVE\|PARTIALLY_EFFECTIVE) gaps=N`。**只证明到了装载完成点，不用它的值下判断**（见 §1.4） |
| K | 逐模组记录表零缺口 | `mods=` 里每个 modId 都必须存在对应的 `^mod <id> … gaps=0` 行；缺行按 `MOD_ROW_MISSING` 判不通过，不能因循环没命中而跳过 |
| L | 单件模式下注入面零拒绝 | `^injection applied=… located=… refused=0 …`（组模式下该行是全体的数，不能按件归因，故不判） |
| J | **本件自己的证据行** | 命中任一：`^executed <modId>@`、`^registered … @<modId>`、`^subscribed … @<modId>`、`^clientHook … @<modId>`、`^APPLIED … <modId>`、`… modId=<modId>` |

J 是这一轮新加的那条，也是最容易被含糊掉的一条：**「跑过」不等于「跑到」。** 一件制品即使 `gaps=0`，
若日志里没有任何一条与它 modId 绑定的执行/注册/订阅/注入记录，说明它进了集合却没产生任何可观测效果——
那不是通过，是「没跑起来」的另一种长相。

### 1.2 不算通过（三档，各自有码）

| 档 | 机检码 | 含义 |
| --- | --- | --- |
| `PARTIAL_LOAD` | `GAPS_POSITIVE` / `NO_LOAD_VERDICT` | 有缺口（`gaps>0` 或终态 `PARTIALLY_EFFECTIVE`）。按既定规矩记 `REFUSED（我方债）`，**不进分子** |
| `REFUSED` | `REFUSED_THIS_ARTIFACT` | 带码拒绝。**无论归因是哪一档都不算通过**；只有「模组冲突 / 模组重名 / 重复模组 / 不正常依赖」四类可以单独记为「非我方问题」，但也**不写成通过** |
| `NOT_MEASURED` | `NO_LOAD_VERDICT` | 判决 PASS 但注入面没评估过，未完成项没算过 |
| 没跑起来 | `DID_NOT_RUN_TAG` / `NOT_RUN` | 退出码非 0 且没有判决行。**记「没跑起来」，绝不许记「被拒绝」** |

### 1.3 禁止的「假通过」

每一条都配一个反例夹具（`check-true-pass.sh --self-test` 里各占一个），并说明它为什么会被判住：

| 假通过手法 | 会被什么判住 | 反例夹具 |
| --- | --- | --- |
| 放宽判据（把 `gaps>0` 当通过） | 条件 F：`artifact … gaps=N` 里的 N 必须是 0 | `gaps.log` → `GAPS_POSITIVE` |
| 只盯制品行、放过逐模组行 | 条件 K：`mod <id> … gaps=N` 也必须为 0 | `modgap.log` → `MOD_GAPS_POSITIVE` |
| 注入全被拒但判据只读判决行 | 条件 L：单件下 `injection … refused=` 必须为 0 | `injref.log` → `INJECTION_REFUSED` |
| 把 `PARTIAL` 记成 `PASS` | 条件 I：单件下终态必须是 `FULLY_EFFECTIVE gaps=0` | `partial.log` → `NO_LOAD_VERDICT` |
| 把 `unmapped` 过滤掉（计数写 0、明细还在） | 条件 G：`DEBT` 行与本件 `gaps=0` 矛盾 | `debt.log` → `GAPS_CONTRADICT_DEBT` |
| 把拒绝件从分母里删 | 表检查：`--table` 的行集必须与语料清单逐件相等，少一件即 `TABLE_FAIL` | 表少一件 → `TABLE_FAIL missing` |
| `mods=0` 的空跑 | 条件 E | `empty.log` → `MODS_EMPTY` |
| 只跑 `--assemble-only` | 条件 A | `asm.log` → `ASSEMBLE_ONLY` |
| 把「没跑起来」记成「通过」 | 条件 D + `DID_NOT_RUN_TAG` | `blank.log` → `NOT_TRUE_PASS` |
| 有判决、无证据行 | 条件 J | `noev.log` → `NO_EVIDENCE` |
| 崩溃了但退出码读成正常 | 条件 C（崩溃优先于一切） | `crash.log` → `CRASH` |

**判据本身不许为了某一件通过而改。** 发现为了过而改判据、改阈值、改语料、删用例的修法，一律标「拒绝此修法」并点名。

## 2. 怎么量

### 2.1 逐件（回答「这一件自己卡在哪」）

每件单独一个 JVM，且**必须带依赖闭包**：

```bash
# 闭包 = 按 modId 声明（fabric.mod.json depends / mods.toml [[dependencies]] mandatory=true）
# 从 45 件语料里求出的传递闭包，不含 minecraft/java/fabricloader/forge/neoforge（这些由我们作答）。
python docs/acceptance/closure.py <corpus> scripts/corpus-1201.tsv closure.tsv
bash docs/acceptance/run-45.sh --mode single --closure closure.tsv ...
```

不带闭包的单件跑法会制造出「必需依赖缺失」这一类结构性拒绝（12-16 记录表里 28 条 / 15 件就是这个成因），
那不是模组被拒，是量法本身在造缺件。`check-true-pass.sh --mode single` 只用于逐件档案，**不进对外通过率**。

### 2.2 分组（回答「这一批一起装能不能全绿」）

四组各跑一次 `--run`，组内互为闭包，**每组一个结论，不许合成一个总数**：

| 组 | 件数 | 内容 |
| --- | --- | --- |
| `maid` | 3 | 车万女仆 + 附属 |
| `create` | 4 | Create 6.0.8 + 附属（Forge / Fabric 两条线） |
| `render` | 4 | Sodium / Iris / Oculus / Embeddium（单独成组：最先崩） |
| `overall` | 34 | 其余真实制品 |

组内判据用 `check-true-pass.sh --mode group`：终态可以是 `PARTIALLY_EFFECTIVE`（别的件有缺口），
但**本件必须自己 `gaps=0`、逐模组行 `gaps=0`、自己不是 `REFUSED`、自己有条证据行**。

**同一 modId 的两条加载器线不许放进同一组。** 语料里 `create` 同时有 Forge 与 Fabric 两份，
一起装就是 `mod-id-scope-duplicate`（模组重名，真冲突）——那是量法自造的冲突，不是产品的结论。
所以 `create` 组必须拆成 `create-forge` 与 `create-fabric` 两个子组各自下结论。

并行纪律：同一时刻只允许一个 `LoaderMain --run` 进程；每件之间串行，日志逐件落盘。

### 2.3 读数必须带输入指纹

任何一次读数，抬头必须写清：`git rev-parse HEAD`、loader jar sha256、host jar sha256、mappings sha256、
版本 json sha256、库根里 jar 的件数、语料清单 sha256。没有指纹的读数不算证据（换一棵树、换一套库，数字不能比）。

## 3. 归因：不算通过的四类里，哪一类不是我们的错

只有这四类可以记为「非我方问题」，且**必须写明制品、对手、冲突的 id 或依赖原文**：

1. 模组冲突（两件对同一目标写入相反的终态）；
2. 模组重名（两个制品声明同一个 modId）；
3. 重复模组（同一件的两份拷贝）；
4. 不正常依赖（声明的必需依赖在语料里没有任何制品提供，或版本区间与我们的作答不相容）。

除此之外的一切拒绝与缺口都记**我方债**。特别地：`DEPENDENCY_MISSING` 如果是「量法没带闭包」造成的，记量法缺陷，
不记模组缺陷——这一点在 `judge-corpus.sh` 里已有 `structural` 一列，本定义沿用同一口径。

### 1.4 终态行不可信（2026-12-21 实测，必须知道）

`verdict FULLY_EFFECTIVE gaps=0` 这一行**会在同一份日志里**与下面这些事实并存：

```
artifact mod=badoptimizations,… gaps=6 refused=0 surface=evaluated file=BadOptimizations-3.0.1-1.20.1.jar
mod badoptimizations [加载器能力缺口] registeredMixins=81 carriedMixins=76 gaps=5
injection applied=0 located=0 refused=56 classes=30
verdict FULLY_EFFECTIVE gaps=0
```

三处记录各不相同（6 / 5 / 56 / 0）。成因：终态行只读 `HostRunner.Report.gaps()`，而计划期未完成项与注入期拒绝
不在这张表里；`ledger <modId> … injection …` 那一行印的是**全体**三态计数（每个模组行都印同一组数），
所以按模组无法归因。

**判据因此只认逐件行（F）、逐模组行（K）、注入自证行（L）与证据行（J）。** 终态行只用于证明「跑到了装载完成点」。
这条同时是给修复线的工单：终态行与逐件行必须同源，否则报表侧永远能用一行字把缺口洗掉。

## 4. 与「判定面」的关系

判定面（`PLAN_OK`）与装载面（真通过）是两条轴，**不许互相换算**：

- 判定面在装载之前停下，它的 `PASS` 只说明「计划算得出来」；
- 装载面在计划之后继续跑，它的 `TRUE_PASS` 要求「计划算得出来 **且** 真的执行了、真的零缺口」。

一件在黑板上算得通、上机就掉功能的制品，判定面是 `PLAN_OK`，装载面是 `PARTIAL_LOAD`。这不算矛盾，算两条轴的正常分工。

## 5. 当前的读数与它出自哪一次运行

读数在 [`docs/artifacts-45.md`](artifacts-45.md)。每张表的抬头必须带 §2.3 的六项指纹，
否则该表只作过程记录，不作证据。

## 6. 唯一执行入口（2026-12-23）

五判据只有一份实现：`docs/acceptance/check-true-pass.py`（`--self-test` 覆盖两代日志行形、18 个反例/正例夹具 + 2 个表检查）。
复跑时两步：

```bash
bash docs/acceptance/run-45.sh ... --mode single        # 出日志（需要 Java，只在统一窗口里跑）
python docs/acceptance/measure-45.py --spec spec.tsv        --manifest scripts/corpus-1201.tsv --mode single  # 出结论（纯 Python，不出 JVM）
```

判决行有两代，抽取只留一处（`docs/acceptance/verdict-of.py`）：

| 代 | 行形 | 判据 |
| --- | --- | --- |
| A | `PASS <jar> mods=… units=N` / `REFUSED …` | 行首 token |
| B | `verdict artifact=<jar> mods=… units=N state=PASS\|LOADED_WITH_GAPS\|REFUSED`，另有裸 `PASS` / `REFUSED` | `state=` |

**B 代是可机检的那一代**：`state=LOADED_WITH_GAPS` 明确表示「装上了但有缺口」，与 `PASS` 在数据里分开了。
上一版跑批脚本只看 A 代行首，把 6 件有判决的记成 `did_not_run`——这条已修，自证见
`docs/acceptance/baseline-45.tsv`（真通过 1 / 45）与 `handoffs/UNIM-340/README.md`。
