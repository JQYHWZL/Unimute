# 45 件真实制品的验收工具（`docs/acceptance/`）

判据正文在 [`docs/acceptance-definition.md`](../acceptance-definition.md)。这里只有可执行的东西。

## 两行复跑

```bash
# 1) 出日志（需要 Java —— 只在主导者的统一窗口里跑）
bash docs/acceptance/run-45.sh --mode single --closure closure.tsv --dist build/loader-dist \
  --libraries ~/.capy/work/mcver/libraries --host ~/.capy/work/acceptance-inputs/vanilla-1.20.1-client.jar \
  --mappings build/loader-dist/official-mojmap-intermediary-<sha8>.tiny \
  --version-json ~/.capy/work/mcver/versions/1.20.1/1.20.1.json \
  --corpus ~/.capy/work/corpus1201 --out ~/.capy/work/run45-next
# 2) 出结论（纯 Python，不出 JVM）
python docs/acceptance/measure-45.py --spec ~/.capy/work/run45-next/spec.tsv \
  --manifest scripts/corpus-1201.tsv --mode single \
  --out docs/acceptance/summary-next.tsv --causes docs/acceptance/causes-next.tsv
```

`measure-45.py` 打一行 `MEASURE artifacts=N true_pass=M`；`M == N` 才是「45 件全通过」。

## 判据自证（谁改判据谁自证）

```bash
python docs/acceptance/check-true-pass.py --self-test     # 必须 SELFTEST_OK
```

CI 里同名步骤 `acceptance-criterion-self-test` 会跑这一条（纯 Python，不占 JVM、不占构建锁）。
**改判据而不改自检 = 改靶子**：`--self-test` 的夹具就是九条「禁止的假通过」的反例。

## 文件

| 文件 | 用途 |
| --- | --- |
| `check-true-pass.py` | 五判据的**唯一实现**；`--self-test` 两代行形 + 反例夹具 |
| `check-true-pass.sh` | 薄包装（`exec python …`），给只用 shell 的调用方 |
| `verdict-of.py` | 从一份日志抽判决（A 代 `PASS <jar>` / B 代 `verdict artifact=… state=…`），**唯一实现**，被 `run-45.sh` 转调 |
| `run-45.sh` | 逐件 / 分组跑 `LoaderMain --run`，只读驱动；`--verdict-only` 可对已有日志自证抽取 |
| `closure.py` | 按 modId 声明求依赖闭包（`<artifact>\t<jar…>`） |
| `measure-45.py` | 一次算完逐件判决 + 根因码 × 件数 × 条数 |
| `blockers.py` | 45 件「阻断点 + 归口线」表 |
| `work-orders-round1.md` | 工单 `T-01…T-16`（**与垫片线 `W1–W7` 是两套编号**） |
| `baseline-45.tsv`、`causes-baseline.tsv`、`blockers-45-baseline.tsv` | 2026-12-23 基线（真通过 1 / 45） |

## 口径三条（写在最前面，免得读表的人再猜）

1. `state=LOADED_WITH_GAPS` **不算通过**：装上了但有缺口，按既定口径记我方债，不进分子。
2. 终态行（`verdict FULLY_EFFECTIVE …`）只用来证明「跑到了装载完成点」，**不用它的值下判断**——
   实测它能与逐件行的 `gaps=6`、注入面的 `refused=56` 并存。
3. 没有判决行 = **没跑起来**，既不记拒绝也不记通过。
