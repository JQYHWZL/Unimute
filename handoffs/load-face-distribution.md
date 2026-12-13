# 装载面能力分布（45 件真实语料，供发布说明引用）

**用途**：发布说明要的「45 件里到底几件全生效、几件带债、几件被拒」，只按这一份表说话。
**来源是现成 artifact，本表没有跑任何东西**——所有数字都从下面这一个文件复算，复算命令见 §4。

## 1. 出处（缺一样这条读数就不能进发布数字）

| 项 | 值 |
| --- | --- |
| run / head | `49114973489` / `118075d49ecb0385eb09edb049195954dcfa66cb`（`workflow_dispatch`，run 结论 **success**） |
| 作业 | `load-side acceptance`（job `151086832678`，**success**） |
| artifact | `load-side-acceptance-118075d49ecb…`（id `16678422025`，35 572 B；zip sha256 `9eaf390f3071db7925b53cc82bd4277249dd2bb0b893538d4968fa67a47fc708`） |
| 被统计的文件 | `load-side/summary-load.tsv`，**45 数据行 + 1 表头行、11 列**，sha256 `c093773cccfbb9774c1a77273f1b779a933b3f91f7dbd898c84da261633aea0a` |
| 环境证据（同 run 的 `two-face/report.md` 原文） | `corpus=45 件 manifest=corpus-1201.tsv sha256=65a19912…` / `dist=unimute-loader.jar sha256=dcdf8076…` / `namespace=target-namespace 标记 plan=45/45 load=45/45` / `mappings=…d725f882.tiny sha256=d725f882…` |
| `fabric-api-staged`（**artifact 内原文，不在步骤日志里**） | `load-side/report.md` 第 96 行：`fabric-api-staged=yes`；`load-side-batch.log` 第 1 行：`LOAD_SIDE_FABRIC_API needed=yes present=yes fabric-api-staged=yes` ⇒ **四态里的 `yes`**（需要且已放入）。两行都在上面那个 zip 里，解压即可 grep，不依赖 `actions/jobs/<id>/logs` 端点 |

列序（表头原文）：`artifact` `class` `gap-artifacts` `gap-lines` `first-gap` `gap-codes` `namespace` `exit` `seconds` `env-first` `not-effective-lines`
（下文 **c3 = gap-artifacts**、**c4 = gap-lines**、**c11 = not-effective-lines**）。

## 2. 三档（互斥，合计 = 45）

| 档 | 判据（只看 tsv 的列） | 件数 | 占 45 | 逐件代表（c3/c4/c11） |
| --- | --- | --- | --- | --- |
| **`FULLY_EFFECTIVE`**（= `PASS(load)`） | `class=PASS` 且 `c3=0` 且 `c4=0` 且 `c11=0` | **1** | 2.2% | `fabric-language-kotlin-1.14.2+kotlin.2.4.21.jar`（0/0/0） |
| **`PARTIAL_LOAD` · A「含 GAP 明细」** | `class=PARTIAL_LOAD` 且 `c4>0` | **21** | 46.7% | `create-1.20.1-6.0.8.jar`（3/967/976）、`touhoulittlemaid-1.5.3-forge+mc1.20.1.jar`（1/600/601）、`FarmersDelight-1.20.1-1.3.4.jar`（1/195/210） |
| **`PARTIAL_LOAD` · B「无 GAP 明细」** | `class=PARTIAL_LOAD` 且 `c4=0` 且 `c11>0` | **5** | 11.1% | `c2me-fabric-mc1.20.1-0.2.0+alpha.11.18.jar`（11/0/77）、`krypton-0.2.3.jar`（1/0/20）、`Jade-1.20.1-Forge-11.13.3.jar`（1/0/5） |
| `PARTIAL_LOAD` 小计 | A + B | **26** | 57.8% | — |

**A / B 必须分开**，因为它们是两件不同的事：

- **A**：缺口成因能在 `Kind.GAP` 明细里看到（有行数），「债在明细里」；
- **B**：`gap-lines=0` 却有 `not-effective-lines>0` —— 缺口的成因**不在** `Kind.GAP` 明细里（事件没派发、入口点被跳过、注入点 `LOCATED` 未落地、任一 `UNKNOWN`），
  只能从 `LoadReport` 的其它明细看到。**这正是「`gap-lines=0` 且件数>0 时 `not-effective-lines>0` 即合法」那条判据的实物**（见 `handoffs/load-side-reading-protocol.md` §3 判据 1）。
  把 B 并进 A，会把「我们连哪一行丢了都说不清」的形态藏进「已知缺口」里。

> 顺带一个会被误读的对照：`cloth-config-11.1.136-forge.jar` 在旧判据（`PASS=2` 那批）里算通过，**新判据下它是 B 档**（1/0/1）——
> `PASS(load)` 现在的定义是 `LoadReport.summary().gaps==0`，`c3` 不为 0 就不是。**这不是回归**：旧判据把 `gap-lines=0` 当成了零缺口，
> 而它本来就有 1 条未生效明细。发布说明里必须写「B 档 5 件的债不在 `Kind.GAP` 明细里」，否则读者会以为这 5 件是干净的。

## 3. 不与上面三档混的两列（按 `class` 列分列）

| `class` 列 | 件数 | 占 45 | 逐件代表 | 说明 |
| --- | --- | --- | --- | --- |
| `REFUSED` | **18** | 40.0% | `Steam_Rails-1.7.3+forge-mc1.20.1.jar`、`create-fabric-6.0.8.1+build.1744-mc1.20.1.jar`、`createaddition-fabric+1.20.1-1.3.4.jar` | 全部 `exit=1`、`c3` 空、`c4` 与 `c11` 为 `-`；**没进运行期**，不是「带债运行」 |
| `DID_NOT_RUN` | **0** | 0% | — | class 列里没有这个值 |
| `NOT_MEASURED` | **0** | 0% | — | 定义是「判决 PASS 但注入面没评估」；本文件里没有这种行 |

**核对合计**：1（`FULLY_EFFECTIVE`）+ 26（`PARTIAL_LOAD`）+ 18（`REFUSED`）= **45**，与数据行数一致。

> **一处必须纠正的说法**：「`-` 的行有 18 件，所以 `NOT_MEASURED=18`」——**不成立**。本文件里 18 个 `-` **全部落在 `class=REFUSED` 上**，
> 它们是「被拒所以没测」，不是「判了 PASS 但没测」。两个数碰巧都是 18，但含义相反：前者不进任何比率也不算缺口，后者不进分子但必须单列。
> 判法见 §4 的两条 `wc -l`（都是 0）。

## 4. 这张表怎么从 tsv 复算（可复制）

```bash
# 0) 取原件（用现成 artifact，不跑任何东西）
gh api repos/gongchanwangzilin/unimute/actions/artifacts/16678422025/zip > art.zip && unzip -o art.zip
sha256sum art.zip load-side/summary-load.tsv        # 应与 §1 两个 sha 逐字相同
A=load-side/summary-load.tsv
awk -F'\t' 'NR>1' $A | wc -l                        # 45

# 1) 三档 + 拒件（逐个给件名，便于抽查）
awk -F'\t' 'NR>1 && $2=="PASS"         && $3=="0" && $4=="0" && $11=="0"{print $1}' $A   # FULLY_EFFECTIVE → 1 件
awk -F'\t' 'NR>1 && $2=="PARTIAL_LOAD" && $4+0>0            {print $1}' $A               # A「含 GAP 明细」→ 21 件
awk -F'\t' 'NR>1 && $2=="PARTIAL_LOAD" && $4=="0" && $11+0>0 {print $1}' $A              # B「无 GAP 明细」→ 5 件
awk -F'\t' 'NR>1 && $2=="REFUSED"                            {print $1}' $A              # REFUSED → 18 件
# 合计自检：上面四个数相加必须等于 45
awk -F'\t' 'NR>1{
  if($2=="PASS" && $3=="0" && $4=="0" && $11=="0") f++;
  else if($2=="PARTIAL_LOAD" && $4+0>0) a++;
  else if($2=="PARTIAL_LOAD" && $4=="0" && $11+0>0) b++;
  else if($2=="REFUSED") r++;
  else other++
} END{printf "FULL=%d A=%d B=%d REFUSED=%d other=%d total=%d\n", f,a,b,r,other,f+a+b+r+other}' $A
# 期望：FULL=1 A=21 B=5 REFUSED=18 other=0 total=45

# 2) 聚合：Σ 件数 / Σ 行数 / Σ 未生效行数（v2 §2：从逐件表算，别信报表那一行）
awk -F'\t' 'NR>1{
  if($3!="") a+=$3;
  if($4!="-" && $4!="") l+=$4;
  if($11!="-" && $11!="") n+=$11;
  if($3!="" ) ra++;
} END{printf "sum c3=%d (rows=%d) sum c4=%d sum c11=%d\n", a,ra,l,n}' $A
# 期望：sum c3=94 (rows=27) sum c4=2162 sum c11=3106

# 3) 两条反证：`-` 不是 NOT_MEASURED
awk -F'\t' 'NR>1 && $2=="REFUSED"   && $11!="-"' $A | wc -l   # 0 —— 没有「被拒却给了未生效行数」的行
awk -F'\t' 'NR>1 && $2!="REFUSED"   && $11=="-"'  $A | wc -l   # 0 —— 所有 `-` 都在 REFUSED 上
```

**三个聚合数的读法**（这条是 `handoffs/load-side-reading-protocol.md` v2 §2 的现形现场）：

- `Σ c3（件数）= 94`、`Σ c4（行数）= 2162`、`Σ c11（未生效行数）= 3106`，各覆盖 27 行；
- 报表行里曾印 `gap-artifacts=26 件（债），gap-lines=94 行（对照）`——那个 **`94` 是把 Σ件数 印进了行数栏**，真行数是 **2162**。
  聚合件数 ≠ 聚合行数，两个栏位不许互相顶替（v2 §2；读数器修正见 `#603`）。

## 5. 报数时不许做的事

1. **分母写死 45**（全部制品），不按「排除 `-` 之后」另算一个分母；`NOT_MEASURED` 既不进分子也不进任何比率。
2. **不合成一个总通过率**：`FULLY_EFFECTIVE` 只有 1 件（2.2%）；把 A/B 折进「部分通过」再报一个「约 60% 可用」就是把债算成通过。
3. **A / B 不许合并**（理由见 §2）。
4. **`REFUSED` 与「带债运行」不同屏比较**：前者没进运行期，后者进了。
5. 引本表任何数字时带 `run 49114973489 / head 118075d49`；换树/换语料后这些数会变，只作形态对照。

## 6. 发布说明可直接引用的句子（供 UNIM-167 抄写；定稿措辞由 167 统一）

**用法**：只从这一节挑句子。每条都挂了 `run id + head + artifact sha256`，写不出证据的句子本节不收。
句子一律是「观察到什么 / 在什么前提下」，**没有「已支持」「已修复」这类完成时**——判据是装载面的观测，不是能力承诺。

证据前缀（下文简写 E1）：
**run `49114973489` / head `118075d49ecb0385eb09edb049195954dcfa66cb` / artifact `16678422025` / `load-side/summary-load.tsv` sha256 `c093773cccfbb9774c1a77273f1b779a933b3f91f7dbd898c84da261633aea0a`**。

| # | 可引用的句子 | 证据 |
| --- | --- | --- |
| 1 | 45 件真实制品的装载面读数：**1 件全生效**（`PASS(load)`）、**26 件进入了运行期但仍有未生效明细**（`PARTIAL_LOAD`）、**18 件在装配阶段被拒绝**（`REFUSED`）；分母固定为 45。 | E1；复算见 §4 |
| 2 | 进入运行期的 26 件里，**21 件的未生效明细出现在 GAP 明细中**（`gap-lines>0`），**另有 5 件的债不在 GAP 明细里**（`gap-lines=0` 而 `not-effective-lines>0`，只能从 `LoadReport` 的其它明细看到）。 | E1；名单见 §2 B 栏 |
| 3 | 装载面这 45 件的 **`NOT_MEASURED` 为 0**。`not-effective-lines` 列上的 **18 个 `-` 全部落在被拒的制品上**——它表示「装配阶段就被拒、没有进入运行期」，**不是**「判决 PASS 但注入面没评估」。 | E1；两条反证见 §4 第 3 步 |
| 4 | 本组读数的前提是语料里**放了 `fabric-api`**：`fabric-api-staged=yes`。按四态口径这是 `yes`（**需要且已放入**）；只有 `no` 或 `UNKNOWN` 会让该组读数不进发布数字。 | **artifact 内**：`load-side/report.md` 第 96 行 `fabric-api-staged=yes`；`load-side-batch.log` 第 1 行 `LOAD_SIDE_FABRIC_API needed=yes present=yes fabric-api-staged=yes`（zip sha256 `9eaf390f…`）。45 件里声明 `depends.fabric-api` 的 9 件见 `handoffs/corpus-fabric-api-pairing.md` |
| 5 | 上列数字的口径是**装载面**（`HostLauncher.assemble` 真装配、不启动游戏）。它与**计划面**（转换 + 预检，不装载）**两栏并列**给出，**不合并成一个通过率**；同一批的计划面读数另见「计划面」一栏。 | E1 与同 run 的 `ACCEPTANCE_BATCH group=all …` 原文 |

**不要写进发布说明**（本节不放，抄写时也别补）：

1. 任何单一「通过率 / 可用率」——两栏并列，且 `PASS(load)` 只有 1 件，折成一个百分比会被读成「我们只能跑 2%」。
2. 「26 件部分可用」这类合并写法：A（21，债在明细里）与 B（5，债不在明细里）是两件事。
3. 把 18 件被拒写成「18 件没生效」——被拒是没进运行期，与「进了但带债」不同屏比较。
4. 「已支持 / 已修复 / 已兼容」这类完成时；本节只写观测与前提。

## 7. 对账判据：已核（`#603` 落地后）

- **正**：报表行里的 `gap-lines` 印 **`2162`**（= Σ 逐件行数，与 §4 第 2 步的 `sum c4` 一致）⇒ 读数器读的是第 4 列。
- **反**：若仍印 **`94`** ⇒ 它读的还是**第 3 列（件数）**，修正没落地，这一栏继续不许引用。
- 同一行的 `gap-artifacts=`（件数与 Σ 件数）在这个判据里不参与比较：`94` 本身是 Σ 件数的合法值，错的是它出现在行数栏。

**核的结果：修对了。** run `49119626179` / head `9987f95da7442e643e3b6fdc18e65725e767e491`（run 结论 **success**，`load-side acceptance` job `151100953890` success，14:20:04Z→14:59:45Z），作业日志原文：

```
装载面分码分布：total=45 | LOAD_OK=1 PARTIAL_LOAD=26 REFUSED=18 DID_NOT_RUN=0 NOT_MEASURED=0 other=0；gap-artifacts=26 件（债），gap-lines=2162 行（GAP 明细），not-effective-lines=3106(18 件未测到)（全部没生效明细；`-` 的件不计入和）
LOAD_SIDE group=load total=45 PASS(load)=1 PARTIAL_LOAD=26 REFUSED=18 DID_NOT_RUN=0 load_rate=0.0222
```

三处对上：`gap-lines=2162`（= 本文件 §4 第 2 步的 `sum c4`）、`not-effective-lines=3106`（= `sum c11`）、`gap-artifacts=26`（= 件数）。
同一 run 还印 `LOAD_SIDE_FABRIC_API needed=yes present=yes corpus-has-jar=yes`——`needed/present` 两项仍有，`staged` 那栏换了名字（四态改造的一部分，归 UNIM-159）。
本 run 的 `LOAD_SIDE` 读数与本文件 §2 的三档分布逐件一致（1 / 26 / 18），所以 §2 的表**不需要随这次修正重算**。
