# handoffs/ —— 交接材料登记册（这个目录不是工作目录）

这个目录里**不放**交接文档。

一次性读表、日志摘要、缺口诊断、旧读数、临时清单（`gap-diagnosis-*.md`、`two-face-reading-<sha>.md`、
`batchload-*.txt`、`s1b-slot-*`…）已整体移出源码树，存档在 Capy Drive：

```
~/.capy/drive/project-unimute/handoffs-archive/
```

存档**保持原来的相对路径**，所以「原路径 → 存档路径」只是把仓根换成存档根：

```
handoffs/gap-diagnosis-injector.md  →  handoffs-archive/handoffs/gap-diagnosis-injector.md
reports/UNIM-182.md                 →  handoffs-archive/reports/UNIM-182.md
```

（这里刻意不用表格：本册下面那张登记表是**机器读的**，闸把「第一格是反引号路径」的行都当成登记行，
示例表格会被当成两条早已不存在的登记，直接判红。）

## 怎么检索存档

按名字：

```bash
find ~/.capy/drive/project-unimute/handoffs-archive -iname '*mixin*'
```

按内容（`-a` 必须带：存档里有 GBK 残留的表，不带会把整个匹配吞掉）：

```bash
grep -rnaI --include='*.md' --include='*.tsv' --include='*.txt' 'MIXIN_SLICE_UNSUPPORTED' \
    ~/.capy/drive/project-unimute/handoffs-archive
```

只有 Windows 时用 PowerShell：

```powershell
Get-ChildItem -Recurse "$HOME\.capy\drive\project-unimute\handoffs-archive" -Include *.md,*.tsv,*.txt |
  Select-String -Pattern 'MIXIN_SLICE_UNSUPPORTED' | Select-Object Path,LineNumber,Line
```

## 留在仓里的文件：每一条都必须能说出「谁在用」

判据是**可执行的消费者**，不是「有人说它有用」：CI 读、测试断言、脚本读、契约按内容哈希、
发布说明拿它当证据、产品代码 javadoc 指它。工具 README 里的一句「见 xxx.tsv」不算——
那类表由生成器重出，不该当仓内资产。

| 路径 | 谁在用 | 说明 |
| --- | --- | --- |
| `handoffs/README.md` | 本册（`scripts/guards/check-handoff-materials.sh`） | 登记册本体，闸按它判 |
| `handoffs/shim-surface-gaps.tsv` | `src/test/java/dev/unimute/host/ShimSurfaceGapTable.java:45`、`.github/workflows/shim-surface.yml:134` | 垫片差异与处置表，闸门本体；`tools/shim-surface` 与 `tools/classgate` 读写 |
| `handoffs/shim-surface-fill-baseline.txt` | `src/test/java/dev/unimute/host/ShimSurfaceGapTable.java:214`（`BASELINE_FILE`） | 垫片面棘轮基线；`ShimSurfaceCompletenessTest` 逐项比对 |
| `handoffs/shim-surface-marks.tsv` | `tools/shim-surface/shim-surface.py:511` | 人工裁定，重生成时叠加 |
| `handoffs/shim-surface-extra.tsv` | `tools/shim-surface/shim-surface.py:698` | 多出来的可见成员，生成器产物 |
| `handoffs/shim-surface-priority.tsv` | `tools/shim-surface/shim-surface.py:727` | 派活顺序，生成器产物 |
| `handoffs/refmatrix-report.md` | `contracts/compat.json`（条目 `tsvColumns` 的 `sources` 与 sha256） | 列定义契约源；**改内容必须由 `主` 重算契约哈希** |
| `handoffs/refmatrix.tsv` | `tools/refmatrix/refmatrix.py:807`、`handoffs/refmatrix-report.md` | 上面那份报告的原始表 |
| `handoffs/refmatrix-verdict.tsv` | `tools/refmatrix/refmatrix.py:807`、`handoffs/refmatrix-report.md` | 补丁面派活表（按件数降序） |
| `handoffs/refmatrix-meta.txt` | `tools/refmatrix/refmatrix.py:807`、`handoffs/refmatrix-report.md` | 那条读数的输入身份（树 sha、短语料件数、映射 sha） |
| `handoffs/p5-render-entry-list.md` | `src/test/java/dev/unimute/plan/RenderTierDocSourceTest.java:22` | `RenderTier` 的包前缀名单以本文件为唯一来源，用例逐条断言 |
| `handoffs/forge-vanilla-member-patches.tsv` | `tools/classgate/shims/forge/forge_patch_census.py:278`（`--in-place` 目标）、`src/test/java/dev/unimute/host/HandoffOutputStaysOutOfRepoTest.java` | 被跟踪的表；生成器只许用 `--in-place` 显式写回 |
| `handoffs/acceptance-runbook.md` | `.github/workflows/ci.yml:2206`、`scripts/load-side-acceptance.sh:94`、`scripts/acceptance-run.sh:136`、`contracts/version-identity.json:54` | 验收手册（§4.8 列定义、§4.9 fabric-api 配套、§7 码表）；契约拿它的第 625 行当 `mcp` 身份依据 |
| `handoffs/load-side-reading-protocol.md` | `docs/release-notes-v1.md:138`、`docs/RELEASE-NOTES-0.1.0-beta1.md:78` | 装载面读数协议 v2（四行环境证据、两栏、四态） |
| `handoffs/two-face-reading-e4fe5c49.md` | `docs/release-notes-v1.md:22,24,26,58` | v1 发布说明四个数的证据源（run `49551657526` / head `e4fe5c49…`） |
| `handoffs/two-face-reading-e4fe5c49.tsv` | `handoffs/two-face-reading-e4fe5c49.md` | 上一条汇总表（同一点击率的整表） |
| `handoffs/two-face-reading-e4fe5c49-per-artifact.tsv` | `docs/release-notes-v1.md:72` | 45 数据行、逐件对照表 |
| `handoffs/install-manual-unverified.md` | `docs/release-notes-v1.md:18` | 手装路径的逐步证据状态（说明书明确不提供手装步骤就是因为这份） |
| `handoffs/g28-g29-readjudication.md` | `docs/known-gaps.md:122` | G-28/G-29 改判的逐条依据 |
| `handoffs/wp7-access-widener-design.md` | `docs/known-gaps.md:414` | AW 应用路径工作包设计 |
| `handoffs/release-gate-launch-checklist.md` | `docs/known-gaps.md:676` | 发布闸门启动清单（第 2 项仍 open） |
| `handoffs/load-face-distribution.md` | `docs/known-gaps.md:770` | 装载面 2277 行的分布出处（§8） |
| `handoffs/attribution-gate-20261213.md` | `records/round19/decision-1901.json:23` | 归因三档判据表的决策依据（决策记录按内容冻结） |
| `handoffs/h12-dispatch-candidates.md` | `src/main/java/dev/unimute/host/builtin/PlayerChangedDimensionHook.java:19` | 投递点候选名单，产品 javadoc 指它 |
| `handoffs/jline-not-on-compile-classpath.md` | `src/main/java/net/minecraftforge/server/console/TerminalHandler.java:21` | 那条「债主是构建配置不是索引」的证据 |
| `handoffs/l3-index-blaze3d-gap.md` | `src/main/java/net/minecraftforge/client/event/ScreenshotEvent.java:23` | 一次错误「索引少收」结论的复盘 |
| `handoffs/refmap-direction-evidence.md` | `src/main/java/dev/unimute/convert/RefMap.java:165`、`src/test/java/dev/unimute/convert/RefMapClassFromMemberEntriesTest.java:11` | refmap 方向判据的真实制品锚 |
| `handoffs/load-side-column-rename.md` | `scripts/load-side/HostAssembleProbe.java:166` | 列改名的过渡别名约定 |
| `handoffs/corpus-fabric-api-pairing.md` | `handoffs/acceptance-runbook.md:255` | §4.9 fabric-api 配套的同源表 |
| `handoffs/refusal-message-contract.md` | `src/main/java/dev/unimute/failure/CodeLabels.java:18` | 四段式对外告知契约（UNIM-72）；产品 javadoc 引它当措辞依据 |
| `handoffs/version-table-consumer-contract.md` | `src/main/java/dev/unimute/preflight/version/SymbolTable.java:24`、`src/test/java/dev/unimute/preflight/version/XVersionJudgeTest.java:22` | 版本符号表 → 判定流水线的消费方契约（UNIM-94） |
| `handoffs/cross-version-architecture.md` | `src/main/java/dev/unimute/preflight/version/SymbolTable.java:99` | 跨版本「什么能跨、什么不能跨」，javadoc 指它的 §2 |
| `handoffs/l3-index-shapes.md` | `docs/host-index.md:31`、`libs/maps/official-mojmap-intermediary-d725f882.properties:30` | 索引形态说明。**这是找回的片段：只有形态 6，引用的「形态 8」不存在**，文件头写清了 |
| `handoffs/reading-provenance-requirements.md` | `.github/workflows/ci.yml:711` | 读数出处需求单；CI 注释按它的 R2 口径核文档里的数 |
| `handoffs/mapping-lookup-cli-contract.md` | `contracts/frozen-chain.json`（#785 记账）、`src/main/java/dev/unimute/preflight/host/MappingLookupMain.java` | 映射表查询 CLI 的调用契约（字段、退出码、什么算失败） |
| `handoffs/batch-Bprime.list` | `handoffs/refmatrix-report.md:81` | B′ 发布组合的清单（去重后 41 件） |
| `handoffs/batchload-B-dedup.txt` | `handoffs/refmatrix-report.md:64` | 上一条的出处：按制品自己声明的 mod id 去重 |
| `handoffs/aw-gate-sandbox.md` | `handoffs/reading-provenance-requirements.md:59` | AW 闸的沙箱证据（R3 一节引它） |
| `handoffs/unim119-surface-handoff.md` | `handoffs/reading-provenance-requirements.md:40` | 垫片面交接（R2 一节引它） |
| `handoffs/cross-version-spec.md` | `handoffs/version-table-consumer-contract.md:7` | 跨版本规格总纲 |
| `handoffs/non-goals.md` | `handoffs/refusal-message-contract.md:785` | 明确不做的那些事（被拒理由要按它归类） |
| `handoffs/invisible-forbidden-taxonomy.md` | `handoffs/non-goals.md:64` | 不兼容的八个维度 |

## 入库规矩（闸：`scripts/guards/check-handoff-materials.sh`）

1. **`handoffs/*-<sha>.md` 与 `reports/*.md` 默认不入库。** 按提交的读数、一次性报告属于存档，不属于源码树。
2. 确实需要入库的（测试要读、契约要哈希、发布说明要引），**在上表加一行，写明是哪个文件在读它**。
   消费者那一栏必须点名一个**仓内存在的文件**；只写「历史存档」「有用」不算。
3. 表里有、仓里没有（登记了不存在的文件）同样红——登记册过期和文件乱入一样会误导人。
4. 生成器（`tools/**`）的 `--out`/`--manifest` 缺省仍指向 `handoffs/`：那是**本地临时产物**，
   跑完就地删或 `--out` 指到仓外，**不要 commit**。闸看到未登记的文件会拦，`git add -A` 之前先看它。

## 引用必须指向真东西（闸：`scripts/guards/check-handoff-references.py`）

第二个闸管的是另一半：**反引号（或 javadoc 的 {@code}）里写的 handoffs/<名字>.<扩展>
必须指向仓里真实存在的文件**。

不算引用的两类（刻意的边界，把写路径当引用，闸会天天红在假阳性上）：

- **写路径**：生成器的 `--out` / `--manifest` 缺省，例如 `--out` 后面直接跟一个 `handoffs/` 下的名字；
- **合成名字**：`scripts/tests/**`、`scripts/guards/tests/**` 里为了造场景而写在引号里的名字
  （那些是夹具的输入，不是仓库承诺的文件）。

为什么单独立一条：`staticCheck` 扫代码形态、`ContractIntegrityTest` 比哈希，谁都不看
「javadoc 里那个文件名还在不在」。**这类错误不报错**——产品 javadoc 指向一份不存在的证据，
读起来和指向一份存在的证据一模一样。2026-12-20 第一次扫，154 个引用点里 13 个是断的。

还修不了的登记在 `scripts/guards/handoff-reference-debt.tsv`（**债**，不是通行证）：
每条写归属层与理由，且**必须仍然被引用**——文件收回来了（`debt-resolved`）或引用没了
（`debt-stale`），那一行就红，所以这张表只会变短。

**2026-12-20 收回仓的 13 份**就是这么来的：它们原本只存在于 Drive 或存档里，而产品代码
（`CodeLabels`、`SymbolTable`）、产品资源（`libs/maps/*.properties`）与 CI 在引它们。
按「判不出来的一律收回来、宁可多留」，文件名在仓外找到了就收回仓并登记，上面表里逐行写着谁在用。
