# 两面读数 · main @ e4fe5c49（2026-12-15）

同一 head 派两发，**互不替代**；产物、脚本、head 三者同源。

| 面 | run | 结论 | 产物 |
| --- | --- | --- | --- |
| 装载面 + 落地面（45 件真实制品） | `49551657526` | completed/success | `load-side-acceptance-e4fe5c49…` |
| 沙箱面（`mods=none`） | `49551685264` | completed/success | `unimute-report-49551685264`、`sandbox-logs-49551685264` |

## 同源凭据

- `head` = `e4fe5c493c68a8413a63b65ea0730cbdf8768991`
- `evidence.corpus` = `67d2c5442334b185c3467f45eba09992054fc1dc5eb628e0d6bf3ad088bf5f73`（artifacts=45）
- `evidence.dist` = `a8b091ba37b4787b46c14d7f9370d394cbb5e5554d04a0f53372747c40bb566a`
- **本表由哪个脚本生成**：`scripts/two-face-report.sh` @ `e4fe5c49`，blob `b0a707ace5f7bfdddad35b4e6d871321e62e7d2d`，文件 sha256 `01b1ca9356a4d954403977ab10509a224e80acba47e6d18bc6580a567ab24fe0`，末次改动 commit `cae712b89`
- 输入 sha256：
  - `summary-load.tsv` = `ece0efc49ecaa88b9536bb022369bc99358174cba65954c43af3351fdc55da36`
  - 逐件明细目录 `load-side/logs` = `c9ed33bc37e88bfa98723dbbe198df8e2ac225486fe581986d64d6996181eeac`
  - 逐件报表目录 `load-side/runs` = `23071fffc02487e156b9ed9421d411139565653bbbbc5fef633d8cd6d1dfe059`
  - 沙箱 `unimute-report.json` = `9dccb432637422f976c8f05e0c32d94e8bb431b44504895763127cd60c7b44dd`
  - `two-face/per-artifact.tsv` = `fd527108647179548dccec6529b8d63eb9d0232dedde68d3b5ef791f1218b327`
- 生成命令原文：

```bash
bash scripts/two-face-report.sh --summary <load-side>/summary-load.tsv --details <load-side>/logs --report <load-side>/runs --run-id 49551657526 --head e4fe5c493c68a8413a63b65ea0730cbdf8768991 --out handoffs/two-face-reading-e4fe5c49.tsv
```

## 表 A：计划面 vs 装载面（45 件，每行带 run 与 head 供逐行引用）

| 件 | 计划面 | 装载面 | partial-report-artifacts | gap-detail-lines | 首条缺口码 | namespace | run | head |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `BadOptimizations-3.0.1-1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 2 | LOADER_FAMILY_AMBIGUOUS | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `Botania-1.20.1-456-FABRIC.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `FarmersDelight-1.20.1-1.3.4.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 131 | EVENT_UNMAPPED | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `Jade-1.20.1-Forge-11.13.3.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 0 | - | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `Patchouli-1.20.1-85-FABRIC.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 4 | EVENT_UNMAPPED | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `Patchouli-1.20.1-85-FORGE.jar` | PLAN_OK | **PARTIAL_LOAD** | 1 | 12 | EVENT_UNMAPPED | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `Placebo-1.20.1-8.6.3.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 18 | EVENT_UNMAPPED | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `PuzzlesLib-v8.1.36-1.20.1-Forge.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 2 | 13 | EVENT_UNMAPPED | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `Steam_Rails-1.7.3+forge-mc1.20.1.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `True_POWER_of_Maid-1.20.1-1.2.3.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `appleskin-fabric-mc1.20.1-2.5.2.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 2 | 3 | NESTED_JAR_UNSUPPORTED | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `architectury-9.2.14-fabric.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `architectury-9.2.14-forge.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 124 | EVENT_UNMAPPED | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `balm-forge-1.20.1-7.3.44.jar` | PLAN_OK | **PARTIAL_LOAD** | 2 | 15 | EVENT_UNMAPPED | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `c2me-fabric-mc1.20.1-0.2.0+alpha.11.18.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 11 | 0 | - | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `cloth-config-11.1.136-forge.jar` | PLAN_OK | **PARTIAL_LOAD** | 1 | 0 | - | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `continuity-3.0.0+1.20.1.forge.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `create-1.20.1-6.0.8.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 3 | 259 | EVENT_UNMAPPED | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `create-fabric-6.0.8.1+build.1744-mc1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 20 | 89 | ARG_TRANSFORM_UNIMPLEMENTED | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `createaddition-fabric+1.20.1-1.3.4.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `curios-forge-5.14.1+1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 20 | EVENT_UNMAPPED | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `embeddium-0.3.31+mc1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 2 | 17 | EVENT_UNMAPPED | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `entityculling-forge-1.12.2-mc1.20.1.jar` | PLAN_PARTIAL | **REFUSED** | - | - | - | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `fabric-api-0.92.12+1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 44 | 74 | EVENT_UNMAPPED | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `fabric-language-kotlin-1.14.2+kotlin.2.4.21.jar` | PLAN_PARTIAL | **PASS** | 0 | 0 | - | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `geckolib-fabric-1.20.1-4.8.6.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `geckolib-forge-1.20.1-4.8.6.jar` | PLAN_OK | **PARTIAL_LOAD** | 1 | 8 | EVENT_UNMAPPED | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `indium-1.0.36+mc1.20.1.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `iris-1.7.6+mc1.20.1.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `jei-1.20.1-fabric-15.75.0.243.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `journeymap-forge-1.20.1-6.0.8.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 3 | 34 | EVENT_UNMAPPED | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `krypton-0.2.3.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 0 | - | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `lithium-fabric-mc1.20.1-0.11.4.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 0 | - | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `modernfix-forge-5.28.9+mc1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 11 | EVENT_UNMAPPED | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `modmenu-7.2.2.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 5 | 9 | EVENT_UNMAPPED | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `oculus-mc1.20.1-1.8.0.jar` | REFUSED_OURS | **PARTIAL_LOAD** | 1 | 1 | NESTED_LIBRARY_SKIPPED | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `sodium-extra-0.5.9+mc1.20.1.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `sodium-fabric-0.5.13+mc1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 4 | 2 | CLIENT_UNMAPPED | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `solmaid-1.1.1-1.20.1.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `supplementaries-1.20-3.1.45-fabric.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `touhoulittlemaid-1.5.3-forge+mc1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 211 | EVENT_UNMAPPED | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `trinkets-3.7.2.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 3 | 7 | EVENT_UNMAPPED | intermediary | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `waystones-forge-1.20.1-14.1.21.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `xaerominimap-forge-1.20.1-26.6.0.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 2 | 34 | EVENT_UNMAPPED | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `yet_another_config_lib_v3-3.6.6+1.20.1-fabric.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | mojmap | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |

## 表 B：装载面按码 + 落地面（完整表见 `handoffs/two-face-reading-e4fe5c49.tsv`）

- 按码前四：`EVENT_UNMAPPED 542` / `CLIENT_UNMAPPED 456`（CR002,CR003,CR005）/ `REGISTRY_UNMAPPED 65` / `NESTED_JAR_UNSUPPORTED 18`
- 自洽校验：`gap-lines(summary 第 4 列之和)=1098 == kind=GAP(detail 行数)=1098` → `OK`
- 落地面：`report-files=45 report-artifacts=183 report-jars=45`
- 客户端声明两列：`client-jars=45 client-mods=166 absent-jars=0 checked=166 unchecked=0 mismatched=0`（两列直接取自 `clientDeclarations.mods[]`，与逐件 stdout 的 `client declarations mod=…` 行 166 条逐字对上）

## 沙箱面（`mods=none`）

```
SANDBOX_VERDICT verdict=RAN_HANDOVER judgement=goal elapsed=74s stop=goal crash_source=none exit=6 child_exit=none progress_steps=12 main_exceptions=0 refusal=none atlas=12 spawn=35 tick_lines=0 brand_leaks=0 brand_surface=29
```

```json
{
  "reportVersion" : 1,
  "run" : {
    "pid" : 3921,
    "jvmStartedAtMillis" : 1797341555170
  },
  "verdictCounts" : {
    "FULLY_EFFECTIVE" : 0,
    "PARTIALLY_EFFECTIVE" : 0,
    "REFUSED" : 0,
    "UNKNOWN" : 0
  },
  "codeCounts" : { },
  "artifacts" : [ ],
  "phase" : "shutdown",
  "clientDeclarations" : {
    "mods" : [ ]
  },
  "clauseGaps" : [ ]
}```

## 读表须知（四句）

1. **本发是哪组语料**：表 A/B 是 45 件真实制品整体装载（`corpus=67d2c5…`，`dist=a8b091…`）；沙箱那发是 `mods=none`。两种表不许并成一张。
2. **逐件 ≠ 逐行**：`partial-report-artifacts`（件数）与 `gap-detail-lines`（行数）是两个分母；`EVENT_UNMAPPED 542` 是**行**，`fabric-api` 的 `partial-report-artifacts=44` 是**件**。
3. **哪些栏是 `N/A`／`-`**：计划面判 `REFUSED_MOD_*` 的件在装载面没有缺口读数，落地面两列记 `-`；本发 `absent-jars=0`（45 份报表全带 `clientDeclarations`）；沙箱发 `artifacts:[]`，落地面记「无行」。
4. **跨表只同 `digest` + 同 dist `sha256` 才算趋势**：本发 `dist=a8b091…`；上一份是 `00ca57a8` / `dist=340fd29…`，**不同 dist 只作形态对照、不许相减**。

## 历史（本页是这三份读数里唯一留在仓里的一份）

2026-12-20（UNIM-285）：同族的三份逐提交读数只留本页，其余移出源码树。移走的不是"没结论"，
是**同一结论的旧读数**——留着它们会让读者把三份不同 dist 的数字当成一个趋势。

| 旧读数 | run | head | dist | 去向 |
| --- | --- | --- | --- | --- |
| `two-face-reading-00ca57a8.md` / `.tsv` / `-per-artifact.tsv` | `49401038955` | `00ca57a8…` | `340fd292…` | 存档 `handoffs-archive/handoffs/`（sha256 `b1a335d8…` / `f760a94b…` / **已删**） |
| `two-face-reading-51d154cb.md` / `.tsv` / `-per-artifact.tsv` | `49350873969` | `51d154cb…` | `ced9129a…` | 存档 `handoffs-archive/handoffs/`（sha256 `c3d25bc2…` / `c97bccde…` / `1ee66457…`） |

**删掉的那一份**：`two-face-reading-00ca57a8-per-artifact.tsv`，sha256
`e6ca0f061b42c5e492d693cdfe637dc7a54639f1` 是 blob，文件 sha256 与
`two-face-reading-e4fe5c49-per-artifact.tsv` **逐字节相同**（`git ls-tree` 同 blob）。两份读数落在
逐件表上完全一致、只在汇总层不同，因此只留较新的一份，证据未丢。

三份的结论口径都一样，可以引用本页第 1–4 句「读表须知」；**跨 dist 不许相减**这条对三份同时成立。
