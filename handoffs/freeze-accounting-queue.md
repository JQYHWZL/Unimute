# 冻结记账队列（两条记账红，交「主」按序重算）

2026-12-13 由 UNIM-167 只读 CI 判定，**本机没有跑任何测试或脚本**；下面每个数字都来自 CI 日志原文。

两条都是**记账红**（`src/test` 新增文件还没进链条目），不是能力红、也不是夹具红：失败用例只有重算链那两条，产品用例全绿。

| PR | head | run id | 新增的 `src/test`（链条目未声明） | 红用例 |
| --- | --- | --- | --- | --- |
| #570 | `5edbaa3840553a4ef6b5421db609c62623bdefea` | 49087551198 | `src/test/java/dev/unimute/convert/RefMapClassFromMemberEntriesTest.java` | `ChainRewriteBoundaryTest#realChainHasNoProblemsLeftAfterTheBoundary` 与 `ContractIntegrityTest#chainIsAnchoredToGitHistory` |
| #569 | `7f8b18080bd26250925b1cac90646d6165aa8e4a` | 49088493380 | `src/test/java/dev/unimute/preflight/host/LibraryMergeableArtifactTest.java` | 同上两条 |

两条报的是同一句（原文）：

```
链条目第 313 条之后改动过的文件没有被任何链条目声明: <上表路径>
```

读数：

- #570：`2743 tests completed, 2 failed, 33 skipped`
- #569：`2745 tests completed, 2 failed, 33 skipped`
- `staticCheck`：#569 的日志里有 `OK: 0 findings — 规则 SC001,SC002,SC003,SC004,SC005,SC006,SC007,SC008,SC009 全部通过，检查范围 [src/main/java]`；#570 的失败日志没截到这一行，记**未取到**（不拿 #569 的数字代替它）。

处置（给主）：合并该笔后跑一次 `./gradlew freezeContract`，理由栏写「**新增 1 / 变更 0 / 移除 0**」+ 上表那条真实路径；红了回退该笔。不许为过红删测试、改断言、挪文件。

## 附：docs 件的「可合」判据有两种（以后还会用到）

- **纯文档件**（只改 `docs/**`、`handoffs/**` 这类）在 CI 里 `build` 是 **skipped**，判据是 `doc-only gate (paths)=success`。例：#568（head `cec99d39c6c6b9c0c205472934bdfac3dc641497`，run 49087013757）就是这一形态——当时我报「可合」，依据是 doc-only gate + `commit-trailer=success`，**不是** build 绿。
- **含任何 `src/**` 改动的件**，判据才是 `build` completed / conclusion=success。
- 两种判据都要求同一个 head sha；`skipped` 的 `build` 不许当绿写进交付报告。
