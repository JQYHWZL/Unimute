# 第四步 · 第一轮审计（197 审 194 的实现）

被审：PR #1059，head `f257b4d22`（同 PR 的 `891dcf508` 是它的互驳文档，**未当作实现核**）。
审计依据：`docs/matrix-audit-checklist-197.md`（20 条）。**只读复核**，未改它的分支。
行号均指 head `f257b4d22` 的文件。

---

## A 漏报（需求有、实现没做到）

### A1 `R3.1` 四桶断言只跑一次（合并后），「本 run 一次」缺失

- 证据：`.github/workflows/mod-matrix.yml`（diff 段落「Summarize」）只有**一次** `mod-matrix-summary.py --dir matrix`，而 `matrix/` 是 `mod-matrix-merge.py` 的输出（`scripts/mod-matrix-merge.py:main()` 把各组最新一份 copy 进 `--out`）。断言在 `scripts/mod-matrix-summary.py:262-283`（`MATRIX_ASSERT buckets-sum=… ok=0/1`）。
- 失效形态：`merge_runs` 非空时，**本 run 自身**的一致性从未被断言过——例如本 run 里某组因 artifact 重名被解成两份，合并器按 `ci_run` 取一份就抹平了，断言在合并后依然 `ok=1`。
- 清单原话（R3.1）：*「本 run 一次；跨 run 合并后再一次」*。实现只满足后半。
- 修法方向（不指定实现）：summary 在 `--dir` 为「本 run staging」时也跑一次断言并打 `MATRIX_ASSERT scope=this-run`，与 `scope=merged` 分开两行。

### A2 `R2.5` 四桶派生不看 `gaps`：`verdict=PASS` 且 `gaps>0` 会落进 `PASS(clean)`

- 证据：`scripts/mod-matrix-summary.py:75-76` —— `if verdict in ("PASS", "FULLY_EFFECTIVE"): return "PASS(clean)"`；同一函数 `:62-80` **没有任何 `gaps` 判断**（`gaps` 在 `:50` 已被取到行上）。
- 失效形态：`HostLauncher` 的逐件行是 `artifact mod=… gaps=<n> verdict=<VERDICT>`（judge 正则 `scripts/mod-matrix-judge.py:35` 两栏都抓）。只要某件 `gaps=3` 而 `verdict` 恰好是 `PASS`/`FULLY_EFFECTIVE`，报表就把它记成 `PASS(clean)`——**把未实现项算成通过**（项目最贵的一类错）。
- 注：`PARTIALLY_EFFECTIVE ⇒ REFUSED_OURS`（`:77-78`）覆盖了通常路径，所以这不是「每次都会错」，而是**判据按字符串走、不按 gaps 走**：一旦上游 verdict 词表变一次，这一档就静默错。

---

## B 误报（清单的核法失效，或实现做了清单没覆盖）

### B1 我自己的清单核法写错了：`stage` 不是「执行结局四值」

- 我的清单 R2.2 假定 `stage ∈ {RAN_HANDOVER, REFUSED, CRASHED, UNVERIFIED}`、`verdict` 是四桶。**实现的取法相反**：
  - `stage ∈ {RUN, INJECTION, ASSEMBLY, STARTUP}`（`scripts/mod-matrix-judge.py:116-122`）——是**失败发生在哪一段**；
  - `verdict ∈ {RAN_HANDOVER, REFUSED, CRASHED, UNVERIFIED}`（`:205-224`）——是**执行结局**；
  - 我的四桶（`PASS(clean)/REFUSED_OURS/NON_OURS/DID_NOT_RUN`）是**派生列**：`artifact_bucket()`（`summary.py:62-80`），不写进 json。
- 结论：清单 R2.2/R2.3 的「两列全函数映射」在实现里**不存在那两列**，我不能按原样核。**记误报（列在我方：清单核法失效）**，并改为：核 `artifact` 行的 `verdict` 与**派生桶**的映射是否全函数（见 C1）。

### B2 清单没覆盖「`未分类` 这一档」

- 证据：`bucket_of()`（`summary.py:83-99`）的兜底是 `return "未分类"`；而 `artifact_bucket()` 对非组级行同样落到 `bucket_of`（`:72`、`:78`）。也就是说**四桶之外还有一个可达值**：一条既不在加载器未实现项、也不在冲突/模组缺陷前缀里的码，会被算成 `NON_OURS` 还是 `REFUSED_OURS` 取决于 `owner.startswith("非我方")`——`未分类` 不满足该前缀，于是落 `REFUSED_OURS`。
- 清单没写这一档该怎么记（我原来的四桶表里没有「未分类」）。**建议补一条 R2.7**：`未分类` 必须显式计数并单独列出码，不许被折进 `REFUSED_OURS` 的子集里而不出现在表上。

---

## C 重点四条（Captain 点名，我独立判）

| # | 判 | 证据 | 失效形态 |
| --- | --- | --- | --- |
| ① 四桶断言是否「本 run + 合并后各一次」 | **否**（只有合并后一次） | 见 A1 | 见 A1 |
| ② `merge_runs` 是按组替换还是叠加 | **按组替换，正确** | `scripts/mod-matrix-merge.py:69-80`：同一组取 `run_id` 最大一份 `shutil.copyfile`，旧的写进 `superseded.json`；不会把两份都留在 `--out` | 若将来改成 `os.walk` 直拷或 `merge-multiple`，就会叠加、分母翻倍——现在的实现没有这个形态 |
| ③ `stage`×`verdict` 是否全函数 | **不适用**（两列语义不同，见 B1）；派生桶到 `verdict` 的映射**基本全函数但有 `未分类` 缺口** | `summary.py:62-80`、`:83-99` | `未分类` 被静默折进 `REFUSED_OURS`（B2） |
| ④ 非冲突失败是否误填 `culprit` | **未误填** | `scripts/mod-matrix-judge.py:152` 起 `culprit=None`；`:156` 只在 `at-mod-frame`、`:171-183` 只在 `DEPENDENCY_CONFLICT/MOD_ID_DUPLICATE/MOD_ID_DECLARED_TWICE` 三种码上填 | 若将来把「首帧码命中某模组文件」当成 culprit 的唯一依据，会把加载器缺陷的栈算到模组头上 |

---

## D 未验证（缺什么证据，逐条写）

| # | 项 | 缺的证据 |
| --- | --- | --- |
| D1 | `merge_runs` 在真 runner 上跑通 | 一次真实 run 的 `MATRIX_MERGE_DONE groups=… superseded=…` 行 + 该发的 `reports/mod-matrix-<head>.md` 里 `superseded` 一节 |
| D2 | 早停 `stop=early-stop` 行 | 一次真实 run 日志里出现 `MATRIX_LAUNCH_END … stop=early-stop`；194 自报只在语法层验过 |
| D3 | `manifest_sha256` 与 `manifest_count` 的**消费点** | 报表里能读到这两个字段的 `文件:行`（`provenance.json` 写入点已确认：`mod-matrix.yml` 的 `data = {…}` 段；读侧未见） |
| D4 | 核对 step 的三行原文 | `ledger-rows=` / `rows.total=` / `aligned claim=… expected=…`（我的清单 R4.4；至今没在 CI 日志里出现过，`build` 先红） |

---

## E 一句话结论

实现的骨架与我的清单同向（四桶、按组替换、冲突见证只给冲突、provenance 收输入身份），**但两处判据是「按字符串」而不是「按证据」**：四桶断言只跑合并后一次（A1）、四桶派生不看 `gaps`（A2）。这两条都不需要改设计，只需要把断言补成一式两份、把 `gaps` 接进派生判据；我建议**在第二轮审计前修掉**，因为它们直接决定「未实现项会不会被算成通过」。
