# 评审：1000 件模组矩阵（50 组 × 20 件）开跑方案

> 阶段：四步制第 1 步（评审）。**本文件不含实现**，只给现状、缺口、两条可行路径与推荐。
> 作者：UNIM-194。基线：`batch/next`（含 #1022 千件测试模组集合、#1030 分桶汇总与清单校验、#1044 判决即收工）。

## 1. 现状（逐条带 `文件:行`）

### 1.1 workflow 的三个 job

| job | 作用 | 关键行 |
| --- | --- | --- |
| `plan` | 展开 `groups` 表达式（`0-4` / `0,7,49` / `0-49`）→ 矩阵；**解析并校验清单** | `.github/workflows/mod-matrix.yml:72-75`（outputs）、`:96-105`（展开组号）、`:109-121`（清单解析/校验）、`:120`（`MATRIX_PLAN manifest=… count=… mc=…`） |
| `matrix` | 每组一个 job：取产物 → 备沙箱 → 抽样取件 → 启动 → 判定 → 上传结论 | 同文件 `:128-131`（`strategy` / `max-parallel: fromJSON(inputs.max_parallel)` / `matrix: fromJSON(needs.plan.outputs.groups)`）、`:235`（`MATRIX_MANIFEST path=… count=…` 自证行）、`:242-243`（`--mc-version` / `--manifest` 透传）、`:270-278`（上传 `matrix/<组>.json` + `logs/<组>.*`） |
| `summarize` | 收集本 run 的 `mod-matrix-*` artifact，汇总成 `reports/mod-matrix-<head>.md` | 同文件 `:281`（`needs: [matrix, plan]`）、`:289-293`（`download-artifact` + `merge-multiple`）、`:305-312`（上传 `mod-matrix-report`） |

### 1.2 输入

`groups`（`:19`）、`seed`、`ci_branch`、`mc_version`（`:31`）、**`manifest`（`:35`，默认空 = 按 `mc_version` 推导）**、`mods_per_group`、`timeout_seconds`（`:43`）、`max_parallel`（`:47`）、`same_mod_id_twice`（`:52`）。

### 1.3 每组的执行体

`scripts/mod-matrix.sh`：抽样取件（`mod-matrix-fetch.py`）→ 放进 `<sandbox>/run/mods` → `scripts/sandbox-run.sh` 拉起真客户端 → `mod-matrix-judge.py` 读日志出结论。`#1044` 之后**判决行一出现就收工**（60 秒宽限）——拒绝后失败页空转不再烧满超时。

### 1.4 报表口径（`scripts/mod-matrix-summary.py`）

四档结局（`RAN_HANDOVER / REFUSED / CRASHED / UNVERIFIED`）+ 按首帧码聚合 + **按归属分桶**（我方没实现的部分 / 非我方冲突 / 非我方模组缺陷 / 未取到 / 进世界 / 崩溃 / 未分类）+ 逐组明细（版本、首帧码、先炸模组文件、atlas、spawn、注入四数、耗时）。**不合成总通过率**。

### 1.5 测试模组集合

`scripts/corpus-1201-1000.tsv`：1000 件、959 个项目、URL + 校验和全钉住（45 件 sha256、955 件 sha512），合计 4.1 GiB。取件按「清单登记哪一栏就核哪一栏」，报告写 `verified_with`。

### 1.6 已实测的耗时基线

| 批次 | 配置 | 实测 |
| --- | --- | --- |
| run 50280817252 | 5 组、900s | 每 job ~13–18 分钟（含 prepare） |
| run 50333481436 | 10 组、1800s | 每 job ~34 分钟，**10/10 撞上限**（全是拒绝后失败页空转） |
| run 50342556372 / 50342513847 | 各 2 组、900s | 每 job ~15 分钟 |

## 2. 缺口（要跑 1000 件还差什么）

1. **`summarize` 只合并「本 run」的 artifact**（`:289`）。一旦要补跑个别组（大概率会），补跑是一个新 run，**现有汇总取不到它** → 缺口：跨 run 合并。
2. **报表里没有「用的是哪份清单」**：`provenance.json` 现在没有 `manifest` / `manifest_count` 字段（只有 ci run / 产物 sha）。`MATRIX_MANIFEST` 只在 job 日志里，**报表读不到**。判据要求「起跑贴清单路径与件数」，这一栏必须进 `provenance.json` 才对得起「同源自证」。
3. **冲突类的「哪两件」没进结论**：`REFUSED/DEPENDENCY_CONFLICT` 的最小见证（flywheel × embeddium）只在日志正文里，judge 的 `culprit` 只解析 `at mod:` 与包前缀 → 汇总表这一栏对冲突恒为空。
4. **`--distinct-mods` 的跳过量不可见**：一组要「同 id 只收一件」，1000 件里同 id 的兄弟件会被跳过；跳过了几件只写在 `logs/<组>.fetch.json`，**报表没有**。
5. **早停未在真 runner 上验过**（#1044 只在语法层验证）：需要一次真实 `MATRIX_LAUNCH_END … stop=early-stop` 行作证，否则「被拒组提前结束」只是推测。
6. **并发上限未知**：`max_parallel` 能给到多少，取决于本仓库私有并发额度；50 个 job 一次派，**排队时长不可预估**（也没有可靠的测量手段，只能记「未取到」）。

## 3. 两条可行路径

### 路径 A：一次派 50 个 job（现行设计直接用满）

```bash
gh workflow run mod-matrix.yml --ref matrix/mod-matrix \
  -f groups=0-49 -f seed=20261218 -f mc_version=1.20.1 \
  -f manifest=scripts/corpus-1201-1000.tsv \
  -f mods_per_group=20 -f timeout_seconds=1200 -f max_parallel=10 -f ci_branch=main
```

- **分片**：`plan` 把 `0-49` 展开成 50 个矩阵 job，无需改代码。
- **上限**：`timeout_seconds=1200`（早停后多数组 3–10 分钟结束；真正在装载的组曾有 >900 秒的记录，留 1200 余量）；`max_parallel=10`（5 波）。
- **归因**：判据不变（四档 + 首帧码 + 归属分桶）；冲突类的两件模组文件要另补（见缺口 3）。
- **报表**：单 run 单 artifact，现有 `summarize` 直接可用；缺「清单」与「补跑合并」两栏。
- **代价**：wall clock ≈ 5 波 × 10–15 分钟 ≈ **50–75 分钟**；runner 分钟 ≈ 50 × 10–15 = **500–750 分钟**（早停生效时）；若早停失效退化为 50 × 20 = **1000 分钟**。
- **出错模式**：某个 job 挂 → 只是少一组结论（`fail-fast: false`，`:128`）；补跑要另派一次，**且现有汇总不收**。

### 路径 B：分 5 片、每片 10 组，逐片派

每片 `-f groups=<10n>-<10n+9>`，`max_parallel=10`，跑完再派下一片。

- **分片**：5 次 dispatch，每片一波。
- **上限**：同上；`max_parallel=10` 正好一片一波。
- **归因**：同上，但**每片单独一张表**，天然隔离「某一批坏掉」。
- **报表**：需要**跨 5 个 run 合并**（现有 `summarize` 只合并单 run）→ 必须写合并步骤（本地 `--dir` 拼装或新 job 拉 5 个 artifact）。这是**新增实现量**。
- **代价**：setup 成本 ×5（每片每个 job 都要 checkout / 取 CI 产物 / 准备沙箱；meta 有 `actions/cache` 兜住，但产物下载与 mods 取件不免）；wall clock ≈ 5 × 15 = **75 分钟起，且要人守着派下一片**；runner 分钟与 A 同量级（多出的是每片的固定开销）。
- **出错模式**：坏了只重跑那一片（10 组），blast radius 小；但**多出 4 次人工/脚本派发点**，每次都可能是「忘了派」或「派错参数」。

### 路径 C（不推荐但不该假装不存在）：按版本拆三个独立 run

1.20.1 50 组 + 1.21.1 1 组 + 1.19.2 1 组各派一次，报表天然分栏。

- 优点：版本栏天然隔离，1.21.1/1.19.2 的小样本不会被 50 组的 artifact 混进去。
- **代价**：跨 run 合并（同 B）；而 `provenance.json` 里已带 `ci_run` 与 `entry_jar_sha256`，**同一个 run 里混版本也不会串**——所以这条只是把 B 的缺点又抄一遍而没换来新东西。

## 4. 推荐：A，并把 B 的两个优点以最小代价补进 A

**推荐 A（一次派 50 个 job）**，理由按代价排序：

1. **不需要新实现就能出表**：单 run 单 artifact，现有 `summarize` 直接吃（B/C 都要写跨 run 合并）。
2. **失败隔离已经由设计提供**：`fail-fast: false` + 每组独立 artifact，某组挂只丢一组；补跑是「再派一次、只点缺的组号」。
3. **人工派发点只有一个**：B 有 5 个，每个都是一次「参数抄错/忘了派」的机会——今天已经因为参数（清单路径）踩过一次「跑 45 件却写着 1000」。

**为什么否掉 B**（不是「次优」，是具体理由）：它用 5 倍固定开销 + 5 个人工派发点，换来的是「坏片只重跑 10 组」；而 A 里补跑同样能只点 10 个组号（`-f groups=3,7,11`），**代价一样、派发点更少**。B 唯一的真优点是「不用等 50 个 job 同时排队」，这在并发额度未知（缺口 6）时确实有价值——但那是「额度问题」，应当用一次实跑测出额度后再决定是否分片，而不是先按 5 片定死。

**否掉 C**：`provenance.json` 已有 `ci_run` + `entry_jar_sha256`，同一 run 内按 `mc_version` 分栏不会串；C 只重复了 B 的跨 run 合并成本。

**采用 A 的前提（三条，缺一条就退回 B 的分片）**：
- 起跑前把缺口 1/2/3 补上（清单入 provenance、跨 run 合并脚本、冲突两件模组文件入结论）；
- 实跑一次 10 组确认早停生效（`stop=early-stop` 行出现），否则 50 组的成本按 1000 分钟算；
- 若首波排队 >10 分钟，则改为 2 片 × 25 组（比 B 的 5 片轻，仍能限制 blast radius）。

## 5. 未验证清单（照实留在这里，不在报告里当已证）

- 早停在真 runner 上是否生效、以及是否会让 judge 少读到必要的日志行；
- 本仓库 50 个 job 的排队时长与并发额度；
- `timeout_seconds=1200` 下「真正在装载」的组能否跑到判决（历史只有 >900 秒仍未判决的一例，没有成功样本）。
