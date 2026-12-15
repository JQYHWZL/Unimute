# 装载面能力分布（45 件真实语料，供发布说明引用）

**用途**：发布说明要的「45 件里到底几件全生效、几件带债、几件被拒」，只按这一份表说话。
**来源是现成 artifact，本表没有跑任何东西**——所有数字都从下面这一个 artifact 复算，复算命令见 §4。

**口径版本**：本版（2026-12-13 晚）唯一来源是 run `49143079832` / head `31c846af9`。
上一版（`1 / 26 / 18`）出自另一棵树（`49114973489` / `118075d49`），**两树不同源，只能作形态对照，不许相减、不许当趋势**。

## 1. 出处（缺一样这条读数就不能进发布数字）

| 项 | 值 |
| --- | --- |
| run / head | `49143079832` / `31c846af9f22eb9bae7c2b4be8d31a833eab0a58`（run 结论 **success**） |
| 作业 | `load-side acceptance`（job `151176473245`，**success**） |
| artifact | `load-side-acceptance-31c846af9…`（id `16690841738`） |
| 被统计的文件 | `load-side/summary-load.tsv`（45 数据行 + 1 表头、11 列） |
| 明细 | `load-side/logs/<name>.detail.txt`，**29 个**（= `PASS 1 + PARTIAL_LOAD 28`；16 件 `REFUSED` 在装配前被拒、没有 `LoadReport` 明细） |
| 环境证据 | 同 run `report.md`：`corpus=45 件 manifest=corpus-1201.tsv`、`dist=unimute-loader.jar`、`namespace=target-namespace 标记 plan=45/45 load=45/45`（mappings 与 corpus 的 sha256 见该文件表头） |
| `fabric-api` 前提 | 同 run 作业日志原文 `LOAD_SIDE_FABRIC_API needed=yes present=yes corpus-has-jar=yes` |

列序（表头原文）：`artifact` `class` `partial-report-artifacts` `gap-detail-lines` `first-gap` `gap-codes` `namespace` `exit` `seconds` `env-first` `not-effective-lines`
（下文 **c3 = partial-report-artifacts**、**c4 = gap-detail-lines**、**c11 = not-effective-lines**）。

> **旧名对照（两个名字指两个不同的量，最容易读错）**：`gap-lines` 专指**第 4 列**（`gap-detail-lines`，行数），`gap-artifacts` 专指 **c3**（`partial-report-artifacts`，件数）。
> 判断自己有没有读错列：**看到 `gap-lines=118` 就是读错列**——118 是 Σ 件数，不是行数；行数是 2899。

## 2. 三档（互斥，合计 = 45）

| 档 | 判据（只看 tsv 的列） | 件数 | 占 45 | 逐件代表（c3/c4/c11） |
| --- | --- | --- | --- | --- |
| **`FULLY_EFFECTIVE`**（= `PASS(load)`） | `class=PASS` 且 `c3=0` 且 `c4=0` 且 `c11=0` | **1** | 2.2% | `fabric-language-kotlin-1.14.2+kotlin.2.4.21.jar`（0/0/0） |
| **`PARTIAL_LOAD` · A「含 GAP 明细」** | `class=PARTIAL_LOAD` 且 `c4>0` | **23** | 51.1% | `create-1.20.1-6.0.8.jar`（3/955/964）、`create-fabric-6.0.8.1+build.1744-mc1.20.1.jar`（20/810/1064）、`touhoulittlemaid-1.5.3-forge+mc1.20.1.jar`（1/568/569） |
| **`PARTIAL_LOAD` · B「无 GAP 明细」** | `class=PARTIAL_LOAD` 且 `c4=0` 且 `c11>0` | **5** | 11.1% | `c2me-fabric-mc1.20.1-0.2.0+alpha.11.18.jar`（11/0/79）、`krypton-0.2.3.jar`（1/0/20）、`Jade-1.20.1-Forge-11.13.3.jar`（1/0/5） |
| `PARTIAL_LOAD` 小计 | A + B | **28** | 62.2% | — |

**A / B 必须分开**，因为它们是两件不同的事：

- **A**：缺口成因能在 `Kind.GAP` 明细里看到（有行数），「债在明细里」；
- **B**：`gap-detail-lines=0` 却有 `not-effective-lines>0` —— 缺口成因**不在** `Kind.GAP` 明细里（事件没派发、入口点被跳过、注入点 `LOCATED` 未落地、任一 `UNKNOWN`），
  只能从 `LoadReport` 的其它明细看到。**这正是「`gap-detail-lines=0` 且件数>0 时 `not-effective-lines>0` 即合法」那条判据的实物**（`handoffs/load-side-reading-protocol.md` §3 判据 1）。
- B 档这 5 件（`c2me / krypton / Jade / cloth-config / lithium`）在发布说明里必须写「债不在 GAP 明细里」，**不许读成干净**。

## 3. 按 `class` 列分列（不与上面三档混）

| `class` 列 | 件数 | 占 45 | 逐件代表 | 说明 |
| --- | --- | --- | --- | --- |
| `REFUSED` | **16** | 35.6% | `Steam_Rails-1.7.3+forge-mc1.20.1.jar`、`createaddition-fabric+1.20.1-1.3.4.jar`、`True_POWER_of_Maid-1.20.1-1.2.3.jar`（均 `exit=1`） | 没进运行期、**没有** `LoadReport` 明细（所以明细文件只有 29 个）；不是「带债运行」 |
| `DID_NOT_RUN` | **0** | 0% | — | class 列里没有这个值 |
| `NOT_MEASURED` | **0** | 0% | — | 定义是「判决 PASS 但注入面没评估」；本文件里没有这种行 |

**核对合计**：1（`FULLY_EFFECTIVE`）+ 28（`PARTIAL_LOAD`）+ 16（`REFUSED`）= **45**，与数据行数一致。

> **不许按符号猜**：`not-effective-lines` 列上的 16 个 `-` 全部落在 `REFUSED` 上（被拒所以没测），不是 `NOT_MEASURED`。
> 判法见 §4 的两条 `wc -l`（都是 0）。

## 4. 这张表怎么复算（可复制）

```bash
# 0) 取原件（用现成 artifact，不跑任何东西）
gh api repos/gongchanwangzilin/unimute/actions/artifacts/16690841738/zip > art.zip && unzip -o art.zip
A=load-side/summary-load.tsv
awk -F'\t' 'NR>1' $A | wc -l                        # 45

# 1) 三档 + 拒件（逐个给件名，便于抽查）
awk -F'\t' 'NR>1 && $2=="PASS"         && $3=="0" && $4=="0" && $11=="0"{print $1}' $A   # FULLY_EFFECTIVE → 1 件
awk -F'\t' 'NR>1 && $2=="PARTIAL_LOAD" && $4+0>0            {print $1}' $A               # A「含 GAP 明细」→ 23 件
awk -F'\t' 'NR>1 && $2=="PARTIAL_LOAD" && $4=="0" && $11+0>0 {print $1}' $A              # B「无 GAP 明细」→ 5 件
awk -F'\t' 'NR>1 && $2=="REFUSED"                            {print $1}' $A              # REFUSED → 16 件
# 合计自检
awk -F'\t' 'NR>1{
  if($2=="PASS" && $3=="0" && $4=="0" && $11=="0") f++;
  else if($2=="PARTIAL_LOAD" && $4+0>0) a++;
  else if($2=="PARTIAL_LOAD" && $4=="0" && $11+0>0) b++;
  else if($2=="REFUSED") r++;
  else other++
} END{printf "FULL=%d A=%d B=%d REFUSED=%d other=%d total=%d\n", f,a,b,r,other,f+a+b+r+other}' $A
# 期望：FULL=1 A=23 B=5 REFUSED=16 other=0 total=45

# 2) 聚合三数（v2 §2：从逐件表算，别信报表那一行的自述）
awk -F'\t' 'NR>1{
  if($3!="") a+=$3;
  if($4!="-" && $4!="") l+=$4;
  if($11!="-" && $11!="") n+=$11;
  if($4!="-" && $4!="") lr++;
} END{printf "sum c3=%d sum c4=%d sum c11=%d rows_c4=%d\n", a, l, n, lr}' $A
# 期望：sum c3=118 sum c4=2899 sum c11=4138 rows_c4=29

# 3) 明细与汇总对账（2899 == kind=GAP 行数；29 == PASS+PARTIAL 件数）
ls load-side/logs/*.detail.txt | wc -l                                   # 29
grep -h ' kind=GAP ' load-side/logs/*.detail.txt | wc -l                 # 2899
awk -F'\t' 'NR>1 && ($2=="PASS"||$2=="PARTIAL_LOAD"){print $1}' $A | sort > /tmp/m.txt
ls load-side/logs/*.detail.txt | sed 's#.*/##; s#\.detail\.txt$##' | sort > /tmp/d.txt
diff /tmp/m.txt /tmp/d.txt                                               # 空 = 集合完全相等

# 4) 家族 Top-3（行数 / 件数）
for c in CLIENT_UNMAPPED TARGET_MEMBER_UNRESOLVED EVENT_UNMAPPED; do
  printf '%s lines=%s artifacts=%s\n' "$c" \
    "$(grep -h "code=$c" load-side/logs/*.detail.txt | wc -l)" \
    "$(grep -l "code=$c" load-side/logs/*.detail.txt | wc -l)"
done
# 期望：CLIENT_UNMAPPED 2277/18、TARGET_MEMBER_UNRESOLVED 629/10、EVENT_UNMAPPED 522/14

# 5) 两条反证：`-` 不是 NOT_MEASURED
awk -F'\t' 'NR>1 && $2=="REFUSED" && $11!="-"' $A | wc -l   # 0
awk -F'\t' 'NR>1 && $2!="REFUSED" && $11=="-"' $A | wc -l   # 0
```

**聚合三数的读法**（`handoffs/load-side-reading-protocol.md` v2 §2 的现形现场）：

- `sum c3（件数）= 118`、`sum c4（行数）= 2899`、`sum c11（未生效行数）= 4138`，c4 覆盖 29 行（= 走完装配的件数）；
- 报表行里印的是 `partial-report-artifacts=28 件（债），gap-detail-lines=2899 行（GAP 明细）`——**件数与行数两个单位，不许互相顶替**；
- 旧名 `gap-lines` 专指 c4（行数），`gap-artifacts` 专指 c3（件数）。看到 `gap-lines=118` 这类值就是**读错了列**。

## 5. 家族 Top-3（第一次有逐条明细支撑）

| 家族（码） | 行数 | 件数 | 出处（同一 artifact 的 `logs/*.detail.txt`） |
| --- | --- | --- | --- |
| `CLIENT_UNMAPPED` | **2277** | **18** | artifact `16690841738` / `run 49143079832` / head `31c846af9`，`code=CLIENT_UNMAPPED` 行 |
| `TARGET_MEMBER_UNRESOLVED` | **629** | **10** | 同上 |
| `EVENT_UNMAPPED` | **522** | **14** | 同上 |

- 这三个数**只有读 `*.detail.txt` 才拿得到**：汇总行的 `gap-codes=` 只给「出现了哪些码」，不给行数，而且那个记号是 `codes=`（不含 `code=`），
  按 `code=` 抽码的聚合表看不见它（现场：`code-by-rule.tsv` 只有 4 行拒绝码，`CLIENT_UNMAPPED` / `EVENT_UNMAPPED` 0 命中）。
  **0 命中是输入集合差异，不是丢账**——把 `*.detail.txt` 读进来重算，同一份日志得 `coded-lines=4200`，两族分别为 2277 / 522。
- 件数与 `gap-codes` 列逐件对得上：含 `CLIENT_UNMAPPED` 的件 18、含 `EVENT_UNMAPPED` 的件 14。

## 6. 发布说明可直接引用的句子（供 UNIM-167 抄写；定稿措辞由 167 统一）

**用法**：只从这一节挑句子。每条都挂了 `run id + head + artifact`，写不出证据的句子本节不收。
句子一律是「观察到什么 / 在什么前提下」，**没有「已支持」「已修复」这类完成时**——判据是装载面的观测，不是能力承诺。

证据前缀（下文简写 E1）：**run `49143079832` / head `31c846af9f22eb9bae7c2b4be8d31a833eab0a58` / artifact `16690841738`**。

| # | 可引用的句子 | 证据 |
| --- | --- | --- |
| 1 | 45 件真实制品的装载面读数：**1 件全生效**（`PASS(load)`）、**28 件进入了运行期但仍有未生效明细**（`PARTIAL_LOAD`）、**16 件在装配阶段被拒绝**（`REFUSED`）；分母固定为 45。 | E1；复算见 §4 |
| 2 | 进入运行期的 28 件里，**23 件的未生效明细出现在 GAP 明细中**（`gap-detail-lines>0`），**另有 5 件的债不在 GAP 明细里**（`gap-detail-lines=0` 而 `not-effective-lines>0`，只能从 `LoadReport` 的其它明细看到）。 | E1；名单见 §2 B 栏 |
| 3 | 装载面这 45 件的 **`NOT_MEASURED` 为 0**。`not-effective-lines` 列上的 **16 个 `-` 全部落在被拒的制品上**——它表示「装配阶段就被拒、没有进入运行期」，**不是**「判决 PASS 但注入面没评估」。 | E1；两条反证见 §4 第 5 步 |
| 4 | 本组读数的前提是语料里**放了 `fabric-api`**（`LOAD_SIDE_FABRIC_API needed=yes present=yes corpus-has-jar=yes`）。按四态口径这是 `yes`（需要且已放入）；只有 `no` 或 `UNKNOWN` 会让该组读数不进发布数字。 | E1 的作业日志原文；45 件里声明 `depends.fabric-api` 的 9 件见 `handoffs/corpus-fabric-api-pairing.md` |
| 5 | 上列数字的口径是**装载面**（`HostLauncher.assemble` 真装配、不启动游戏）。它与**计划面**（转换 + 预检，不装载）**两栏并列**给出，**不合并成一个通过率**。 | E1 与同 run 的 `ACCEPTANCE_BATCH group=all …` 原文 |
| 6 | 逐条明细里排前三的缺口家族是 `CLIENT_UNMAPPED` **2277 行 / 18 件**、`TARGET_MEMBER_UNRESOLVED` **629 行 / 10 件**、`EVENT_UNMAPPED` **522 行 / 14 件**。 | E1 的 `load-side/logs/*.detail.txt`；算法见 §4 第 4 步 |

**不要写进发布说明**（本节不放，抄写时也别补）：

1. 任何单一「通过率 / 可用率」——两栏并列，且 `PASS(load)` 只有 1 件，折成一个百分比会被读成「我们只能跑 2%」。
2. 「28 件部分可用」这类合并写法：A（23，债在明细里）与 B（5，债不在明细里）是两件事。
3. 把 16 件被拒写成「16 件没生效」——被拒是没进运行期，与「进了但带债」不同屏比较。
4. 「已支持 / 已修复 / 已兼容」这类完成时；本节只写观测与前提。
5. 把本版与上一版（`1 / 26 / 18`）相减——两棵树不同源。
## 7. 报数时不许做的事

1. **分母写死 45**（全部制品），不按「排除 `-` 之后」另算一个分母；`NOT_MEASURED` 既不进分子也不进任何比率。
2. **不合成一个总通过率**：`FULLY_EFFECTIVE` 只有 1 件（2.2%）；把 A/B 折进「部分通过」再报「约 60% 可用」就是把债算成通过。
3. **A / B 不许合并**（理由见 §2）。
4. **`REFUSED` 与「带债运行」不同屏比较**：前者没进运行期，后者进了。
5. **不与上一版相减**：`1 / 26 / 18`（`49114973489` / `118075d49`）与 `1 / 28 / 16`（本版 `49143079832`）出自**两棵不同的树**——上一版那棵树**没有逐条明细**（`*.detail.txt` 是今天才落进 artifact 的），B 档的判据在那一版上只能靠汇总列近似，两版的差额里既有真实变化也有口径变化，**相减会把口径差读成进展**。
6. 引本表任何数字时带 `run 49143079832 / head 31c846af9`；换树/换语料后这些数会变。

## 8. 对账判据：已核（`#603` 落地后）

- **正**：报表行里的 `gap-detail-lines`（旧名 `gap-lines`）印 **`2899`**，且等于明细里 `kind=GAP` 的行数 **2899**（本版已核，同一 artifact）。
- **反**：若印 **`118`** ⇒ 它读的是 c3（件数之和），不是 c4；修正没落地，这一栏不许引用。
- 同一行的 `partial-report-artifacts=`（件数与 Σ 件数）不参与这条比较：`118` 是 Σ 件数的合法值，错的是它出现在行数栏。

**核的结果（本版）**：run `49143079832` / head `31c846af9f22eb9bae7c2b4be8d31a833eab0a58`，作业日志原文
`装载面分码分布：total=45 | LOAD_OK=1 PARTIAL_LOAD=28 REFUSED=16 DID_NOT_RUN=0 NOT_MEASURED=0 other=0；partial-report-artifacts=28 件（债），gap-detail-lines=2899 行（GAP 明细），not-effective-lines=4138(16 件未测到)` ——
三处与 §2/§4 一致（28 件 / 2899 行 / 4138）。
