# 读数出处需求单（2026-12-13 数字出处审计的落地件）

口径依据：`handoffs/load-side-reading-protocol.md` v2（四行环境证据 / 两栏并列 / 四态 / 可复算凭据）。本文件不另立规范，只把「哪些数不能引、谁去补什么证据」写成可判真伪的条目。

审计范围：`origin/main`（`d99b20f31`）上的 `docs/**`、`handoffs/**`、`records/**`；核对方式是对着 `gh run view --log` 的原文 grep。本机没有跑任何测试或脚本。

---

## 一、不许再引用的数

每条给「为什么」与「**当前该怎么说**」——只禁不给替代说法，等于让人没法说话。

### 1. `CLIENT_UNMAPPED 16 件 / 3790 行`

- **为什么**：`3790` 在本仓只命中 `handoffs/refmatrix*.tsv` 的 `method_37908`（与事件无关）；`CLIENT_UNMAPPED` 带数字的行 0 条。CI 也产不出来：run 49087081800 与基线 run 49026343428 的计划面日志和 `codes.tsv` / `codes-batch.tsv` 里该码**都是 0 行**。它既不是本仓文档写的，也不是任何一次 CI 能产出的。
- **当前该怎么说**：「当前 CI 产物里 `CLIENT_UNMAPPED` 是 0 行（run 49087081800 / head `f7a60560a19b`）」；要谈 16 / 3790 必须先给出产出它的一次 run（run id + head）或一份带 sha 的文件。

### 2. `plan_rate 0.0222` / 「1 件 `gaps==0`、25 件我方债、17 件模组侧」

- **为什么**：这是本机 single 模式、旧判据的单次产物（`docs/known-gaps.md:14-21`，原文自注「只算产线验证，不进发布说明」），没有 run id。现行 CI 的同一组读数是 `PLAN_OK=4 / PLAN_PARTIAL=22 / REFUSED_OURS=1 / REFUSED_MOD=18 / plan_ok_rate=0.0889`（run 49087081800 / head `f7a60560a19b`）。两组数并排会被读成趋势，而它们是**不同判据下的两个世界**。
- **当前该怎么说**：引 CI 那一组，并带 run id + head；要引旧数就写「旧判据、本机单次（`known-gaps.md` f31409d88 那段）」，不许与 CI 数同屏。

### 3. `PASS(load)=0 / PARTIAL_LOAD=27 / REFUSED=18` 与 `PARTIAL_LOAD=24 / REFUSED=19` 两个互斥读数

- **为什么**：`handoffs/acceptance-runbook.md:232` 与同文件 `:486` 都称「45 件实测」，装载面件数却一个 27/18、一个 24/19，两处都没有 run id。同一句「实测」下两个互斥结论，读者无法判断哪个是现状。
- **当前该怎么说**：任选其一并写清「哪一次 run、哪条判据」；没有 run id 时只能写「两次不同时间的本机实测，数不同」（并说明差异原因是语料补库/判据变更），不许当成同一批的两个切片。

### 4. `total=34 PASS=2 … pass_rate=0.0588` / `total=31 … 0.0645`

- **为什么**：`acceptance-runbook.md:368-369`，文档自己标了「判据改之前的历史范例」，但依然没有 run id；而 `PASS` 的定义在 2026-12-12 已经改过（现在 `PASS` 由 `artifact … gaps=0` 决定）。
- **当前该怎么说**：只作为「判据演进史」引，并且必须同段写出「当时 `gaps=` 不含注入面欠账」；现状数一律引 CI 的 `ACCEPTANCE_BATCH` 行 + run id。

### 5. `docs/host-index.md` 的 `135 / 16 / 3 / 2`、`135/135`、`8090 / 6201 / 0 / 5`、`27946`、`14362`

- **为什么**：这些是「本机一条命令重算」的读数，**输入**（客户端 jar、两套映射）都带 sha256，**输出**却没有文件哈希、也没有 run id。`HostIndexCoverageMain` 的结果没有留可核产物，别人复算不出同一组数。
- **当前该怎么说**：要么写「本机一次重算，产物未留（未取到 sha）」，要么等 L3 落盘后引「产物文件 + 其 sha256 + 复算命令」。

### 6. `run 47655692250` 的读数（`missing=1557 extra=247 absent-class=2931 own-class=76`、红 26 条）

- **为什么**：数是对的（我在该 run 的 `build` 日志里 grep 到了原文），但 `handoffs/unim119-surface-handoff.md:3-5` 没写两个前提：**该 run 结论是 failure**，且 head `deaa0dc3` 是 **PR #384 的树**、不是 main。当现状引用会误导。
- **当前该怎么说**：「run 47655692250 / head `deaa0dc3`（PR #384 树，run 结论 failure）的垫片面读数是 …」。

---

## 二、给四条线程的需求

每条都写到「补什么证据、改哪一处」，并给出**证伪形态**——判真伪只认这一条。

### R1 · `handoffs/acceptance-runbook.md` 的维护线程

- **补什么**：§4 起每条 `ACCEPTANCE_BATCH` / `LOAD_SIDE` 读数补 `（run <id> / head <sha>）`；第 3 条那两个互斥读数分别标注「哪次 run、哪条判据」。
- **证伪形态**：`grep -nE "ACCEPTANCE_BATCH|LOAD_SIDE" handoffs/acceptance-runbook.md` 的每一行，都能在同一行或上方三行内找到 `run <id> / head <sha>`；拿该 run id 去 `gh run view <id> --log` 能 grep 到同一行数字。**做不到就是没做**（只补了 run id 但数对不上的，按「出处与数不符」退回）。

### R2 · L3（`docs/host-index.md` 与 `HostIndexCoverageMain`）

- **补什么**：`HostIndexCoverageMain` 的输出落一份 `*.txt`，把它的 sha256 与复算命令写进文档表头；第 5 条里那几组数全部改成引这份产物。
- **证伪形态**：文档里每个数都能在该产物文件里 grep 到；产物 sha256 与文档写的一致；**扰动输入**（换一份客户端 jar 或映射）后产物 sha 与数都变——若换了输入数不变，说明判据没读输入。

### R3 · L6（`handoffs/aw-gate-sandbox.md`）

- **补什么**：§6 实测表加一列「读数来源」，明确区分「CI `loader-dist` jar @ `<sha>`」只锚定**输入**、`declared/applied/missed` 与 `atlas` 来自「本机沙箱、无 run」。
- **证伪形态**：表里每一行都能回答「这个数是哪来的」——要么有 run id，要么写「本机沙箱（无 run）」，二者必居其一；抽查任一行，按它写的来源能找到对应证据。

### R4 · UNIM-160（`handoffs/unim119-surface-handoff.md` 持有者）

- **补什么**：第 6 条那行补「run 结论 failure、head 是 PR #384 树」。
- **证伪形态**：`grep -n "47655692250" handoffs/unim119-surface-handoff.md` 命中的行同时含 `failure` 与 `PR #384`（或等价表述）；缺一即未做。

---

## 三、引用前的最小自查（任何线程都适用）

写下一个数之前问三句，答不全就别写：

1. 它有 **run id** 吗？没有 → 它来自哪份带 sha 的产物？
2. 它的 **head sha** 是哪一个？和 run 能对上吗？
3. 它和 `handoffs/load-side-reading-protocol.md` v2 的哪一栏对得上（件数栏 / 能力栏 / 四态之一）？

三句都答不出来时，写「**未取到**」，不写估计值。
