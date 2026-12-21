# 装载面读数规范（发布用）

**版本**：**v3**（2026-12-13）。v2 补了跨件聚合、四态、作废窗口端点；v3 补了「**端点取不到 ≠ 数据不存在**」「引用写清落在哪一行」（§4）以及「**码栏只装码**」「**没看清 ≠ 确实没有**」「**按码聚合必须写清输入集合**」（§5）。

**用途**：任何要写进发布说明、报告头条、或对外的「装载面通过率」，都按这份规范出数。
每条判据后面都挂了**今天的真实出处**（错在哪、怎么发现的），别把它当装饰——它们是每次犯错的现场。

---

## 1. 必带四行环境证据（缺一行，该批读数不得进入发布数字）

```
evidence.corpus      = <语料 digest>（artifacts=N）
evidence.dist        = <loader jar sha256>
evidence.namespace   = fed=N（每件 target-namespace 已喂，判据 scripts/lib/artifact-namespace.sh）
evidence.fabric-api  = fabric-api-staged=yes|no|not-needed|UNKNOWN(未传入)
```

- **这四行不全在同一处产出，但必须同 run**：前三行（corpus digest / dist sha256 / namespace fed=N）由
  `scripts/two-face-table.sh` 在**同一次调用里**一并打印；第四行（`fabric-api-staged`）由装载面驱动在**别处**打印。
  可以分处，但**必须来自同一个 run**——拿 A 发的 digest 配 B 发的 staged 状态，那是在拼一个没发生过的批次。
- **四态，不许折三态**：`yes`（需要且已放入）/ `no`（需要但没放入）/ `not-needed`（本组压根没有制品声明
  `fabric-api`，因此不需要）/ `UNKNOWN(未传入)`（没测）。折成三态会让「不需要」被印成「不可比」。
- **`fabric-api-staged` 为 `no` 或 `UNKNOWN` 时，该组读数不得进入任何发布数字**（`not-needed` 可以）：`no` 表示组内缺
  `fabric-api-0.92.12+1.20.1.jar`，声明 `REQUIRED fabric-api` 的制品会被按依赖缺失拒——那是语料缺件，不是产品变差。
  `UNKNOWN(未传入)` 是**没测**，不是「没放」（见 §5）。

**真实出处（`#591` 假阴性 + `#595` 作废窗口）**：`#591` 的配对规则在 2026-12-13 约 13:00–13:1x 恒输出
`fabric-api-staged=no`——`depends` 提取处 `sed` 的反引用被写成控制字符 `0x01`，解析结果恒为单个 `0x01` 字符，
命中不到任何制品。**窗口内所有带该栏的组读数作废**，修正见 `#594`。错在「一条恒假判据被当成真读数用了十分钟」。

---

## 2. 两栏并列：件数与能力，且 `NOT_MEASURED` 单列

| 栏 | 内容 |
| --- | --- |
| **件数栏** | `partial-report-artifacts`（旧名 `gap-artifacts`）= `LoadReport.summary().gaps`，即 `PARTIALLY_EFFECTIVE` 的**报告件数**（jarjar 子模组各算一件，**不等于输入 jar 数**） |
| **能力栏** | `PASS(load)` 件数 / `PARTIAL_LOAD` / `REFUSED` / `DID_NOT_RUN` / `NOT_MEASURED` |

- 两栏**同时给**，不许只给一个；`NOT_MEASURED`（判决 PASS 但注入面没评估）**单列，不进任何比率**。
- `PASS(load)` 的判据只有一个：**`partial-report-artifacts = 0`**（= `Summary.gaps == 0`）。
- `DID_NOT_RUN>0` 时**不出通过率**（分母不成立），只出「没跑起来」的具名清单与命令行原文。
- **跨件聚合的算法写死在这里**：聚合件数 = **Σ 逐件件数**（**不是**「有缺口的 jar 数」——jarjar 子模组各算一件，
  一件输入可以出多个报告件），聚合行数 = **Σ 逐件行数**。聚合**必须从逐件表算**，不许由报表自己再推一遍：
  两个读数器各算各的，其中一处把「件数之和」印进了「行数」栏——**两栏同时出现，却谁也证不了谁**。

**真实出处**：`load_rate=0.0000` 单独出现时曾被读成「一件都装不上」，实际是
`PASS(load)=0 / PARTIAL_LOAD=27 / REFUSED=18`——**27 件装上了但有债**。所以 `load_rate` 必须与这三列同屏（runbook §4.4）。

---

## 3. 三条判据的原话

1. **「`gap-lines=0` 且件数 > 0 时，`not-effective-lines>0` 即合法」**
   ——缺口的成因不在 `Kind.GAP` 明细里（事件没派发 `SUBSCRIPTION/NOT_DISPATCHED`、入口点被跳过、
   注入点 `LOCATED` 未落地、任一 `UNKNOWN`），而在 `LoadReport` 的其它明细里。
2. **「`0/0/0` 才是 `PASS(load)`」**（件数 0 / `gap-lines` 0 / `not-effective-lines` 0）。
3. **「`DID_NOT_RUN>0` 不出通过率」**。

**真实出处（c2me 11/0/77 与 cloth-config 1/0/1）**：`run 49108483199 / head 23d63984d`，45 件：

```
c2me-fabric-mc1.20.1-0.2.0+alpha.11.18.jar      PARTIAL_LOAD   partial-report-artifacts=11  gap-detail-lines=0  not-effective-lines=77
cloth-config-11.1.136-forge.jar                  PARTIAL_LOAD   partial-report-artifacts=1   gap-detail-lines=0  not-effective-lines=1
fabric-language-kotlin-1.14.2+kotlin.2.4.21.jar  PASS           partial-report-artifacts=0   gap-detail-lines=0  not-effective-lines=0
```

当年（今天上午）「有缺口件数 11、GAP 明细 0」被**两个独立判断**同时读成藏记录：
一处是我按旧口径（`gap-artifacts>0 && gap-lines=0` 即视为有债没明细）判的，
一处是审计师的**静态基线**按同一对字段判的。**两个来源、同一形态，所以不能当成一句话被抄了两遍。**
核查结论：**不是藏记录**——
`c2me` 一件 jar 展开出 27 个报告件，其中 11 件 `PARTIALLY_EFFECTIVE`，其债全在非 GAP 明细里（77 条）。
**只有当件数 > 0 且 `not-effective-lines` 也是 0 时才是缺陷**（有计数没明细）。

---

## 4. 可复算要求

任何进入发布稿的数字，必须带三样**可复算凭据**：

```
run id + head sha + artifact 名
```

- 取不到就写「**未取到**」，**不许用本机读数补**（本机按恢复令不许跑测试与验收脚本）。
- 引用历史数字时带当时的 head：例 `PLAN_OK=2` 出自 `run 49048523056 / head 982ccd0d3`，
  换树后这个数会变，**只作形态对照，不当趋势**。
- 同一批必须**两面同源**：同一语料 digest、同一 dist sha256、同一命名空间判据。
- **作废窗口必须给闭区间或 run id 列表**：窗口端点写 **UTC 精确时刻**（如 `2026-12-13T05:00:00Z`–`05:10:00Z`），
  或直接列作废的 run id。写成「约 13:00–13:1x」这种**形不成闭区间**，哪一发作废不可判定，等于没给窗口——
  本篇 §1 引的 `#595` 自己就是这个反例。
- **端点取不到 ≠ 数据不存在**（v3，2026-12-13）：`gh api actions/jobs/<id>/logs` 返回 **0 字节**时，**还不许写「未取到」**——
  必须再试两处：① `gh run view --job <id> --log`（走的是另一条取日志路径，实测能拿到同一份）；② **artifact zip**
  （batch 驱动的整份输出常常一起上传，如 `load-side-batch.log`）。三处都试过仍没有，才记「未取到」。
- **引用时写清落在哪一行的哪一处**：给 `<artifact 名> / <文件> 第 N 行`，或 `run <id> 的 <job> 日志原文`——
  「作业日志原文」这种说法指不到位置，读者无从复核。正例：`load-side/summary-load.tsv`（sha256 `c093773c…`）、
  `load-side-batch.log` 第 1 行、`load-side/report.md` 第 96 行。

---

## 5. 「不许」清单（每条都有今天的现场）

| 不许 | 现场 |
| --- | --- |
| **跨环境相减** | `#512` 那版“两面可比”不成立：装载面跑的是还没接命名空间喂入的脚本，`load/logs/` 里零个 `target-namespace=`——两栏相减得出的“差异”是环境差，不是产品差 |
| **跨树相减当趋势** | `modernfix` 的 `DID_NOT_RUN / MEMBER_NAMESPACE_DECLARATION_ABSENT` 是旧树读数（`#480` 修后不存在）；`PLAN_OK` 1→2 也是换树（`a83073c4f` → `982ccd0d3`）。跨树数只做形态对照 |
| **用 `build` 绿代替规则生效** | `Roll the two-face table` 在 `build` 绿的情况下把 `PLAN_OK` 全落进 `other`（消费方没跟上改名）；装载面列数错位也是同一形态：`build` 绿、读数错 |
| **把四个取值折成三个** | `fabric-api-staged` 有四个取值 `yes` / `no` / `not-needed`（本组压根没有制品声明 `fabric-api`）/ `UNKNOWN(未传入)`；折成三态会把「不需要」印成「不可比」，而 `UNKNOWN` 也不是「没放」——没测 ≠ 没放 |
| **同名字段不许指两个量** | `fabric-api-staged` 在两处分别指「需要且已放入」与「语料里有这个 jar」——同一个名字挂了两个量，读到 `yes` 时判不出是哪一个。同名字段只许指一个量 |
| **分母为零时下结论** | `classes=0` 说明宿主类没载入、注入没有机会跑：此时「注入没生效」记**不可观测**，不记「没发生」——**零的语义取决于分母** |
| **拿 `gap-lines` 冒充逐族行数** | `gap-lines` 只数 `Kind.GAP` 行；逐族行数要从 `LoadReport` 明细按码聚合（例：`CLIENT_UNMAPPED` 3790 行是那样算出来的，不是 `gap-lines`） |
| **码栏里装观测标签** | 2026-12-13：`PARTIAL_LOAD` 25 件里有 **9 件**的首条码是 `INSTANCE_NONE`——那是个**观测标签**（`HostLauncher:757` 自己写着「观测标签不算码」），却被塞进了 `first-gap` 栏，按码聚合会读成「这 9 件各有一条缺口码」。**`first-gap` / `code` / `gap-codes` 只许装拒绝码或缺口码**，观测标签另起一栏或干脆不进表；判据可机械核：`first-gap` 的取值集合 ∩ 观测标签集合 = ∅ |
| **拿错输入把「表里没有」读成「0 命中」** | 2026-12-13：`code-by-rule.tsv` 只有 4 行（拒绝码），于是 `CLIENT_UNMAPPED` / `EVENT_UNMAPPED` 被读成「0 命中 = 丢记录」。真相是这个 head 上的聚合脚本输入只有 `*.stdout`，而汇总行写的是 `gap-codes=`（记作 `codes=`，**不含 `code=`**），缺口码根本进不了表；把 `*.detail.txt` 也读进来重算，同一份日志得 `coded-lines=4200`、`CLIENT_UNMAPPED 2277`、`EVENT_UNMAPPED 522`、`TARGET_MEMBER_UNRESOLVED 629`。**「按码聚合」必须写清三件事：读的哪份日志（`*.stdout` / `*.detail.txt`）、抽码的记号形态（`code=` 还是 `[CODE]`）、表由哪个版本生成**；判据：**该表读过包含它的那份输入，才允许把 0 读成 0** |
| **把「没看清」与「确实没有」写成一个码** | 2026-12-13（157 新码）：`TARGET_MEMBER_UNRESOLVED`（输入在手、里面确实没这个成员）与 `TARGET_MEMBER_NOT_INDEXED`（输入里压根没有该类的字节，**没有资格下结论**）必须是两个码。前者的结论可以指向模组，后者只能指向我们自己的视野。记录码不进拒绝登记表、不进 `gaps`、不进分母 |
| **把「端点 0 字节」写成「数据不存在」** | 2026-12-13：`gh api actions/jobs/<id>/logs` 对该 job 返回 0 字节，据此判定 `needed=/present=` 不在 artifact 里——实际就在 `load-side-batch.log` 第 1 行。**端点取不到只说明这条路径取不到**，见 §4 的三处试法 |
| **只给一面** | 计划面 `PLAN_OK` 与装载面 `PASS(load)` 是两件事：`cloth-config` 计划面 `PLAN_OK`、装载面 `PARTIAL_LOAD`——只给一面时标题必须写明是哪一面 |

---

## 6. 一页速查

```
四行证据（缺一不进发布数字）
  corpus digest / dist sha256 / namespace fed=N / fabric-api-staged=yes|no|not-needed|UNKNOWN
两栏（同时给，NOT_MEASURED 单列）
  件数：partial-report-artifacts
  能力：PASS(load) / PARTIAL_LOAD / REFUSED / DID_NOT_RUN / NOT_MEASURED
三判据
  件数>0 且 gap-detail-lines=0 → 需 not-effective-lines>0 才合法
  0/0/0 → PASS(load)
  DID_NOT_RUN>0 → 不出通过率
三凭据
  run id + head sha + artifact 名（取不到写「未取到」）
```
