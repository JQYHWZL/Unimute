# 装载面列名改名：旧 → 新对照表 + 过渡兼容（交接给 UNIM-159）

**背景**：`gap-artifacts` / `gap-lines` 这两个名字把**三件不同的事**压成了一词，导致「有缺口件数 11、GAP 明细 0」
被两处读成自相矛盾（`cloth-config` 1/0、`c2me-fabric` 11/0）。核查见 `docs`/runbook §4.8：模型里明细确实存在，
只是不是 `Kind.GAP`，**两数不必相等**。本文件只定义改名与过渡，**改名本身由 UNIM-159 统一落**。

## 1. 对照表（旧 → 新）

| 旧列名 | 新列名 | 定义 | 单位 | 产出点 |
| --- | --- | --- | --- | --- |
| `gap-artifacts` | **`partial-report-artifacts`** | `LoadReport.summary().gaps` = `PARTIALLY_EFFECTIVE` 的**报告件数** | 件（**报告件**；jarjar 子模组各算一件，≠ 输入 jar 数） | `HostAssembleProbe` → `LOAD …` 行 |
| `gap-lines` | **`gap-detail-lines`** | `Kind.GAP` 明细行条数 | 行 | 同上 |
| （无旧名） | **`not-effective-lines`** | 全部「没生效」明细：`StepStatus.notEffective()`（REFUSED / NOT_REGISTERED / NOT_DISPATCHED / GAP / SKIPPED / SUPERSEDED）+ `LOCATED` | 行 | 同上 |

**判据不变**：判 `PASS(load)` 只认 `partial-report-artifacts = 0`（= `Summary.gaps == 0`）。三个数都不是通过率。

## 2. 过渡兼容（当前状态）

- **产出侧（本线程，`HostAssembleProbe`）**：`LOAD …` 行**同时**打新名与旧名（同值）：
  `partial-report-artifacts=` / `gap-detail-lines=` / `not-effective-lines=` + 过渡别名 `gap-artifacts=` / `gap-lines=`。
- **读侧（UNIM-159）**：请把四个消费方改成**两套都认**（新名优先，旧名回退）：
  1. `scripts/load-side-acceptance.sh`（解析 `LOAD …` 行、写 `summary-load.tsv` 列）；
  2. `scripts/two-face-table.sh`（按表头名取列，需同时接受新旧表头）；
  3. `scripts/acceptance-ci-report.sh`（表头文案与 `l[3]` 位置读取——**它按位置读第 3 列**，改名时位置不变才安全）；
  4. `handoffs/acceptance-runbook.md` §4.8（定义表就按新名写）。

## 3. 删别名的条件（不许提前删）

全部满足后才删产出侧的旧名与大表头旧列：
1. 上述四个读侧都在**同一棵树**上接受新名（CI 的 `load-side-acceptance` 作业绿一次，且 `judge-reports` 与两面对照无缺列）；
2. `summary-load.tsv` 的表头已只剩新名；
3. 没有别的线程在按旧列名解析（`rg 'gap-artifacts|gap-lines' scripts tools .github` 只剩注释）。

删别名是**下一步**，不属本笔。

## 4. 谁动哪些文件（互斥写死）

| 文件 | 归属 |
| --- | --- |
| `scripts/load-side/HostAssembleProbe.java` | 本线程（UNIM-156） |
| `scripts/load-side-acceptance.sh` | UNIM-159 |
| `scripts/two-face-table.sh` | UNIM-159 |
| `scripts/acceptance-ci-report.sh` | UNIM-159 |
| `handoffs/acceptance-runbook.md` §4.8 | 本线程（已写好定义与判据） |
