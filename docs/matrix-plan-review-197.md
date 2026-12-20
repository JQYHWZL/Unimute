# 1000 件矩阵开跑方案 · 评审之一（197）

写的人：L4（UNIM-197）· 2026-12-18 · **只出评审，不实现**；未读 194 的产出，本文件是独立一版。
评审范围：**我最懂的那一半**——清单核对的现状、报表分栏与分母口径、两条报表路径的取舍。

---

## 1 现状：矩阵数现在怎么核对，真实跑到哪一步

### 1.1 已有的那一套（我建的这条链）

| 环节 | 位置 | 现在的真实状态 |
| --- | --- | --- |
| 补丁阶段「AT 打不到」的记录 | `libs/version-tables/patched-member/patched-ledger-1.21.1.tsv`（1603 行 = 表头 + **1602**）+ 同名 `.properties`（`rows.total=1602`、`patched.client.jar.sha256=e3e35f69…`） | **数据已入库**；1602 = 11 类 + 1591 成员（我本地实数过一遍：`PATCHED_ONLY_CLASS` 11 / `PATCHED_ONLY_MEMBER` 1591） |
| 装配通道的认领 | `src/main/java/dev/unimute/host/patch/PatchedMemberClaimLedger.java:142`（`claimsFromLedger`） | 只读入库清单、不重算；`kind→channel` 不成对 / `code` 为空 / 未知 `kind` 一律抛 |
| 两侧条数比对 | `scripts/patched-member-claim.sh:50-58` | `mine != theirs` → `kind=count-diverged`（`:54`）退出；相等 → `aligned=yes`（`:58`） |
| CI 执行 | `.github/workflows/ci.yml:335` 的 `patched-member claim count` step | 已改成 `if: always()`，`ci.yml:350` 先打 `ledger-rows=<n> rows.total=<m>`（**不依赖编译产物**）；产物缺失时 `ci.yml:352` 打 `waiting-for=classes(compile not green)` 并 `exit 0` |
| 原版侧半边 | 同 step 内的自比对 + `at-lines` | `at-lines=0` 即红（防止「原版侧整片解析失败」被静默） |

### 1.2 判据 ①（三行原文）——**尚未取到**

`ledger-rows=` / `rows.total=` / `aligned claim=… expected=…` 这三行**一次都没有在 CI 日志里出现过**。原因不是逻辑没写，而是**前面先红了**：
最近一次能查到的证据是 run `50354904889` 的 `build` job step 列表 `19 | patched-member claim count | skipped`（当时 step 还是 `if: always() && steps.build.outcome == 'success'`）。`#1037` 之后它变成 `always()` 且第一件事就是纯 shell 数清单，所以**下一发只要 `build` job 起来，前两个数就会出现**——但这仍是**待证**，不是我已有的结论。

### 1.3 判据 ②（删一行必红）——**未验证，且我明确拒绝把它记成「验证过」**

做过的唯一一次尝试：临时分支删掉清单最后一行 → run `50354904889` 的 step **`skipped`**（同上那行），也就是说**闸门根本没被执行**。按「过滤后的日志不能证明某步没跑；看 step 列表」的口径，这一发既不能证明会响、也不能证明不响，只能记 **未验证**。重做条件：`build` job 能跑到这一步（等 161 的冻结四件把那批红清掉）。

---

## 2 缺口：1000 件的报表分栏与分母口径

### 2.1 现在缺的是什么

1. **「件」的定义没有写死**：1000 件是按**文件**数，还是按 (模组文件 × 目标版本) 数？后者会让同一件 1.20.1/1.21.1 两个版本各占一行，分母翻倍而「通过率」的含义跟着变。**必须先写死**，否则任何百分比都不可比。
2. **「没跑起来」与「被拒绝」在同一张表里长得一样**：`exit=1` 既是带码拒绝、也是 JVM 未捕获崩溃的默认码。CRew 反复要求三项同看（退出码 / stdout 判决行 / 有没有 `Exception in thread "main"`），但**报表模板里现在没有这三列**。
3. **`gaps>0` 的登记轴与判决轴没有同表出现**：`LoadReport.verdict`（落地程度）与「通过率判决」是两条轴，报表若只印一个，就必须在表头写清印的是哪条轴。
4. **`claim.count` 这一族核对只有「相等/不等」两个值**，没有「哪一侧多了哪一条」的差额清单——1000 件的规模下，`mine=1602 theirs=1601` 这种一行输出无法派活。

### 2.2 分母口径（我的提案，三条互斥）

| 桶 | 进分子？ | 判定依据 | 报表列 |
| --- | --- | --- | --- |
| `PASS(clean)` | **是** | `gaps=0` 且判决行 `PASS`，且 `main_exceptions=0` | `verdict=PASS` |
| `REFUSED(ours)` | 否 | `gaps>0` 或 `attribution ∈ {LOADER_DEFECT, ATTRIBUTION_UNPROVEN}` | `verdict=REFUSED_OURS` + `code=` |
| `NON_OURS` | **是** | 仅四类：模组冲突 / 重名 / 重复 / 依赖不满足，且每条带完整 id 证据 | `verdict=NON_OURS` + `evidence=` |
| `DID_NOT_RUN` | 否（且**分母里单列**） | 无判决行 / `Exception in thread "main"` / `exit` 与判决行矛盾 | `verdict=DID_NOT_RUN` + `exit=` + `first_line=` |

两个必须写进表头的约束：

- **`DID_NOT_RUN` 绝不并进 `REFUSED`**：一个是「我们没跑起来」，一个是「我们拒了它」，混起来会让通过率凭空变好。
- **`gaps>0` 不进分子**（「缺口是还没实现的部分，不是通过」）；同时 `PARTIALLY_EFFECTIVE` 也不许写成 `PASS`。

---

## 3 两条报表路径

### A. 逐件一行 + 组摘要（我推荐）

```
artifact | group | verdict | code | gaps | exit | first_line_kind | attribution
（1000 行）+ 每组一行汇总（组名 / 总件数 / PASS / REFUSED_OURS / NON_OURS / DID_NOT_RUN / gaps 合计）
```

- **代价**：报表体积（1000 行 × 8 列，约 150–250 KB），以及「组摘要」必须**从同一份逐件行折出来**，不能另算一遍。
- **出错模式**：①汇总与逐件行各算一次 → 两处数字不一致（对策：汇总只做 `group by`，不重跑判决）；②`DID_NOT_RUN` 被并进 `REFUSED` → 通过率虚高（对策：四桶互斥、相加等于总件数，作为一条断言）。

### B. 按组出一行结论（每组只给通过率与两个计数）

```
group | artifacts | pass | refused_ours | non_ours | did_not_run | pass_rate
```

- **代价**：小、易读，适合给玩家看。
- **出错模式**：①**无法派活**——一条红只知道组、不知道件，1000 件规模下每次都要重跑定位；②组内 `gaps>0` 的件会被组的 `pass_rate` 掩盖（「组通过率 62%」里看不出 11 件带着未实现项）；③「组」的划分一旦变（例如渲染类单独成组），历史趋势不可比。

### 为什么否 B

B 的唯一优势是体积，而体积可以用「A 的逐件行 + 一个 `--group-only` 渲染开关」拿到——**一个数据源、两种视图**，不是两份判据。B 单独成路径会导致「给玩家的数」与「派活用的数」分叉，而分叉后没人能证明两者一致。

---

## 4 推荐

采用 **A 的逐件行作为唯一数据源**，组摘要由它 `group by` 折出；给玩家看时用同一份数据的视图开关（不新增第二条判据）。三条硬断言写进生成器：

1. 四桶相加 == 总件数（任何一件都必须落在一个桶里）；
2. 组摘要的每个数都能在逐件行里重算出来（生成时自检，不一致直接失败）；
3. 每行都带 `exit` 与 `first_line_kind` 两列，**没有判决行的行不许记成 `REFUSED`**。

---

## 5 我能立刻接的实现（等评审结论）

- 认领清单那一侧：给 `scripts/patched-member-claim.sh` 加**差额清单**（哪几条只在 183 侧、哪几条只在我侧），替代现在的一行 `count-diverged`；
- 判决行那一侧：把「三项同看」落成报表列（`exit` / `first_line_kind` / `has_main_exception`），数据源是各件的 stdout 首行与 stderr。

两件都在 `host/patch/**` 与 `scripts/**`，不碰别人的路径。
