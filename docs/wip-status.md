# 手上未收口的四处（工作状态，不当作完成）

**这一页只写状态，不写结论。** 下面每一条都**没有**跑过一次完整的 `--clean` 全量，所以都不算完成；
每条最后一句是「下一人接手第一件事」。

- **D13（缺 `--gameDir` 只有一处判据）** — 半完成 — 已改并编译过（`OK: 0 findings — 规则 SC001…SC011`），未跑全量；下一人接手：喂输入跑 `--clean` 全量，确认 exit 码与判决行。
- **D10 / D11 / D12（缺映射表表述、引用扫描线程、投影缺席）** — 半完成 — 已改并编译过，未跑全量；下一人接手：同上，并核日志里出现 `projection=absent reason=source-namespace-column-missing` 那一行。
- **⑦（报告取不到不许抛）** — 半完成 — 已改并编译过，新增用例 `LoaderMainExitCodeIntegrityTest#aMissingReportIsRecordedAndDoesNotRefuseTheLaunch` 随树；下一人接手：单独跑这个用例，再跑全量。
- **收尾 flush / 逐件 `state=` / `NATIVE-TOOL-PATH` 11 条** — 半完成 — `staticCheck` 与 `tools/lint/scan.py` 均 `OK: 0 findings`，全量未过（本地 39 红，其中 28 条是缺外部输入）；下一人接手：喂输入再跑全量。

## 喂输入要用的两个环境变量（已在本机确认可用）

```bash
export UNIMUTE_MC_CORPUS_1_20_1="$HOME/.capy/work/corpus1201"      # 45 件真实制品
export UNIMUTE_MC_LIBRARIES="$HOME/.capy/work/mcver/libraries"     # 库根
bash ~/.capy/work/unimute-build.sh --priority --clean <worktree>
```

原版 jar 已在仓内 `libs/minecraft-1.20.1-intermediary.jar`。变量名取自 `src/test/java/dev/unimute/corpus/RealCorpus.java:42`
与 `src/test/java/dev/unimute/host/HostNamespaceOwnershipTest.java:240`，没有另造一套。

## 还没开始的

- **冻结面 7 条 + 一次 `freezeContract` + 边界条目**：等 `boot/**` 那条线（UNIM-349）交完再加，否则刚重算完又被新文件撞红。
  边界条目要写清：`195`、`196` 两条锚定提交因 2026-12-21 的历史改写不在 `HEAD` 的祖先链上，边界之后每条必须可解析，旧条目一条不删、不重算。
