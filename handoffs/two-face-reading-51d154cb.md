# 两面读数 · main @ 51d154cb（2026-12-14）

同一 head 派两发，**互不替代**：

| 面 | run | 结论 | 产物 |
| --- | --- | --- | --- |
| 装载面 + 计划面（45 件真实制品） | `49350873969` | completed/success | `load-side-acceptance-51d154cb…`（含 `two-face/two-face.md`、`runs/*/unimute-report.json`、逐件 `logs/*.detail.txt`） |
| 沙箱面（`mods=none`，只验启动链路） | `49350882479` | completed/success | `unimute-report-49350882479` |

## 同源凭据（不是注释，是断言）

- `head` = `51d154cbd4735e60d1b8c48263d00da48349cb10`
- `evidence.corpus` = `67d2c5442334b185c3467f45eba09992054fc1dc5eb628e0d6bf3ad088bf5f73`（artifacts=45）
- `evidence.dist` = `ced9129a5aa622aba34603931a9a27f15406f48ec4b9fc808f4d4366701c7158`
- `evidence.namespace` = fed=45（判据 `scripts/lib/artifact-namespace.sh`）
- 输入 sha256（本表全部由此算出，无一栏手写）：
  - `summary-load.tsv` = `2b26af17fd0acc8fa8e953642ff5e638d1b73a943ddbb2edd8ad151b5b463dba`
  - 逐件明细目录 `load-side/logs`（45 份 `.detail.txt` + 各 `.stdout/.stderr`）= `1adebb716ef0d3816e51a844b2d61903c089cdda562d07aea912d2d2018489de`
  - 逐件报表目录 `load-side/runs`（45 份 `unimute-report.json`）= `9c3e0595ff6afebe984346911c8ea616a23c737820088fdf6cdda6e10af0eac9`
  - 沙箱 `unimute-report.json`（351 字节）= `a0fff44cbe4750b21536ae8b1c5bfb8ee60b921c07e709a23c2c7673871680b7`
- 生成命令原文（复制即可复算；目录摘要用相对名，换机器不变）：

```bash
# 计划面 × 装载面（CI 当场产出，45 件）
bash scripts/two-face-table.sh --plan <judge-summary.tsv> --load build/load-side/summary-load.tsv --dist <loader-dist> --out build/two-face

# 装载面逐件 + 按码 + 落地面（本文件表 B 与同名 .tsv 的来源；两次运行逐字节相同）
bash scripts/two-face-report.sh --summary <load-side>/summary-load.tsv --details <load-side>/logs --report <load-side>/runs --run-id 49350873969 --head 51d154cbd4735e60d1b8c48263d00da48349cb10 --out handoffs/two-face-reading-51d154cb.tsv
```

## 表 A：计划面 vs 装载面（45 件）

逐行从 run 产物 `two-face/per-artifact.tsv`（sha256 `1ee66457a5212efd550ddcc215fdb12a17780c4e89f60b3f9e54174ad9ee5f4e`）搬运，未手改、未重排；原表另存 `handoffs/two-face-reading-51d154cb-per-artifact.tsv`。

| 件 | 计划面 | 装载面 | partial-report-artifacts | gap-detail-lines | 首条缺口码 | namespace |
| --- | --- | --- | --- | --- | --- | --- |
| `BadOptimizations-3.0.1-1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 2 | LOADER_FAMILY_AMBIGUOUS | mojmap |
| `Botania-1.20.1-456-FABRIC.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary |
| `FarmersDelight-1.20.1-1.3.4.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 131 | EVENT_UNMAPPED | mojmap |
| `Jade-1.20.1-Forge-11.13.3.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 0 | - | mojmap |
| `Patchouli-1.20.1-85-FABRIC.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 3 | CLIENT_UNMAPPED | intermediary |
| `Patchouli-1.20.1-85-FORGE.jar` | PLAN_OK | **PARTIAL_LOAD** | 1 | 12 | EVENT_UNMAPPED | mojmap |
| `Placebo-1.20.1-8.6.3.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 18 | EVENT_UNMAPPED | mojmap |
| `PuzzlesLib-v8.1.36-1.20.1-Forge.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 2 | 13 | EVENT_UNMAPPED | mojmap |
| `Steam_Rails-1.7.3+forge-mc1.20.1.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | mojmap |
| `True_POWER_of_Maid-1.20.1-1.2.3.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | mojmap |
| `appleskin-fabric-mc1.20.1-2.5.2.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 2 | 3 | NESTED_JAR_UNSUPPORTED | intermediary |
| `architectury-9.2.14-fabric.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary |
| `architectury-9.2.14-forge.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 124 | EVENT_UNMAPPED | mojmap |
| `balm-forge-1.20.1-7.3.44.jar` | PLAN_OK | **PARTIAL_LOAD** | 2 | 15 | EVENT_UNMAPPED | mojmap |
| `c2me-fabric-mc1.20.1-0.2.0+alpha.11.18.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 11 | 0 | - | intermediary |
| `cloth-config-11.1.136-forge.jar` | PLAN_OK | **PARTIAL_LOAD** | 1 | 0 | - | mojmap |
| `continuity-3.0.0+1.20.1.forge.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | mojmap |
| `create-1.20.1-6.0.8.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 3 | 259 | EVENT_UNMAPPED | mojmap |
| `create-fabric-6.0.8.1+build.1744-mc1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 20 | 89 | ARG_TRANSFORM_UNIMPLEMENTED | intermediary |
| `createaddition-fabric+1.20.1-1.3.4.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | intermediary |
| `curios-forge-5.14.1+1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 20 | EVENT_UNMAPPED | mojmap |
| `embeddium-0.3.31+mc1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 2 | 17 | EVENT_UNMAPPED | mojmap |
| `entityculling-forge-1.12.2-mc1.20.1.jar` | PLAN_PARTIAL | **REFUSED** | - | - | - | mojmap |
| `fabric-api-0.92.12+1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 44 | 64 | CLIENT_UNMAPPED | intermediary |
| `fabric-language-kotlin-1.14.2+kotlin.2.4.21.jar` | PLAN_PARTIAL | **PASS** | 0 | 0 | - | intermediary |
| `geckolib-fabric-1.20.1-4.8.6.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary |
| `geckolib-forge-1.20.1-4.8.6.jar` | PLAN_OK | **PARTIAL_LOAD** | 1 | 8 | EVENT_UNMAPPED | mojmap |
| `indium-1.0.36+mc1.20.1.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary |
| `iris-1.7.6+mc1.20.1.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | intermediary |
| `jei-1.20.1-fabric-15.75.0.243.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary |
| `journeymap-forge-1.20.1-6.0.8.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 3 | 34 | EVENT_UNMAPPED | mojmap |
| `krypton-0.2.3.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 0 | - | intermediary |
| `lithium-fabric-mc1.20.1-0.11.4.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 0 | - | intermediary |
| `modernfix-forge-5.28.9+mc1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 11 | EVENT_UNMAPPED | mojmap |
| `modmenu-7.2.2.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 5 | 1 | CLIENT_UNMAPPED | intermediary |
| `oculus-mc1.20.1-1.8.0.jar` | REFUSED_OURS | **PARTIAL_LOAD** | 1 | 1 | NESTED_LIBRARY_SKIPPED | mojmap |
| `sodium-extra-0.5.9+mc1.20.1.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary |
| `sodium-fabric-0.5.13+mc1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 4 | 2 | CLIENT_UNMAPPED | intermediary |
| `solmaid-1.1.1-1.20.1.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | mojmap |
| `supplementaries-1.20-3.1.45-fabric.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | intermediary |
| `touhoulittlemaid-1.5.3-forge+mc1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 211 | EVENT_UNMAPPED | mojmap |
| `trinkets-3.7.2.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 3 | 6 | NESTED_JAR_UNSUPPORTED | intermediary |
| `waystones-forge-1.20.1-14.1.21.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | mojmap |
| `xaerominimap-forge-1.20.1-26.6.0.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 2 | 34 | EVENT_UNMAPPED | mojmap |
| `yet_another_config_lib_v3-3.6.6+1.20.1-fabric.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | mojmap |

### 分组（原样）

- 计划面：`measured=45 PLAN_OK=4 PLAN_PARTIAL=25 REFUSED_OURS=1 REFUSED_MOD=15 NOT_RUN=0 NOT_MEASURED=0`
- 装载面：`measured=45 PASS(load)=1 PARTIAL_LOAD=28 REFUSED=16 DID_NOT_RUN=0`

头条四行（原样）：`PASS(load)=1` / `PLAN_OK=4` / `DID_NOT_RUN=0（分母成立）load_rate=0.0222` / `DIVERGENT=4`。

### 两面分歧（原样）

- 计划面 `PLAN_OK` 而装载面不是 `PASS` 的 = 4 件，全是「其它」一类（首条码 `EVENT_UNMAPPED` 三件 + `cloth-config` 一件首条 `-`）：`Patchouli-1.20.1-85-FORGE` / `balm-forge-1.20.1-7.3.44` / `cloth-config-11.1.136-forge` / `geckolib-forge-1.20.1-4.8.6`。
- 装载面比计划面更坏的 = 1 件：`entityculling-forge-1.12.2-mc1.20.1` `PLAN_PARTIAL` → `REFUSED`。
- 归属翻向 `attribution-flips`：两发都没有基线，记**未验证**，不记 0。

## 表 B：装载面按码 + 落地面（本脚本算出）

完整表见 `handoffs/two-face-reading-51d154cb.tsv`（118 行，两次运行 `cmp` 逐字节相同）。要点：

| code | lines | bucket |
| --- | --- | --- |
| `EVENT_UNMAPPED` | 522 | unclassified |
| `CLIENT_UNMAPPED` | 456 | CR002,CR003,CR005 |
| `REGISTRY_UNMAPPED` | 65 | unclassified |
| `NESTED_JAR_UNSUPPORTED` | 18 | unclassified |
| `NESTED_LIBRARY_SKIPPED` | 10 | unclassified |
| `CLIENT_GUI_CUSTOMIZE_UNDISPATCHED` | 4 | unclassified |
| `LOADER_FAMILY_AMBIGUOUS` | 2 | unclassified |
| `ARG_TRANSFORM_UNIMPLEMENTED` | 1 | unclassified |

- 自洽校验：`gap-lines(summary 第 4 列之和)=1078` == `kind=GAP(detail 行数)=1078` → `OK`（有计数没明细=藏账，有明细没计数=丢账，这一发两边相等）。
- 落地面（LoadReport）：`report-files=45 report-artifacts=183 report-jars=45` —— 45 份报表里共有 183 条 `artifacts[]`（同一个 jar 的随包库/次要制品是分开记的），按制品名归并后仍是 45 行，`verdicts` 一列给出该 jar 出现过的判决去重集（例 `BadOptimizations` = `PARTIALLY_EFFECTIVE|UNKNOWN`）。

## 沙箱面（`mods=none`，只证启动链路，不当装载面通过）

```
SANDBOX_RUN sandbox=… gameDir=… version=1.20.1 timeout=900s probe=0 quickplay=unimute-probe heap=2G game_args=0
SANDBOX_VERDICT verdict=RAN_HANDOVER judgement=none elapsed=900s stop=deadline crash_source=none exit=4 child_exit=none progress_steps=12 main_exceptions=0 refusal=none atlas=12 spawn=41 tick_lines=0 brand_leaks=0 brand_surface=32
SANDBOX_EVIDENCE verdict=pass machine=cloud ok=4/4 other-exception=3
UNIMUTE_REPORT present=yes path=…/.sandbox/run/unimute-report.json bytes=351
```

报表原文（`artifacts` 是空数组，因为这一发没装模组）：

```json
{
  "reportVersion" : 1,
  "run" : {
    "pid" : 3961,
    "jvmStartedAtMillis" : 1797270223200
  },
  "verdictCounts" : {
    "FULLY_EFFECTIVE" : 0,
    "PARTIALLY_EFFECTIVE" : 0,
    "REFUSED" : 0,
    "UNKNOWN" : 0
  },
  "codeCounts" : { },
  "artifacts" : [ ],
  "phase" : "loaded",
  "clauseGaps" : [ ],
  "path" : "game",
  "landing" : "done"
}
```

两条必须一起读的事实：`stop=deadline` 是**脚本到点杀了子进程**，只证明它当时还活着，不是通过；`progress_steps` 从上一次的 14 降到本发 **12**（`step=行 7`），`target-source=` 与 `model-bakery-hook invoked` 两行**仍未出现**——沙箱还没走到模型装载阶段，这是下一件的活。

## 读表须知（四句，缺一不可）

1. **本发是哪组语料**：表 A/B 是 45 件真实制品整体装载（`corpus=67d2c5…`，`dist=ced912…`）；沙箱那一发是 `mods=none`（`artifacts:[]`）。两种表**不许**并成一张，也不许拿沙箱的 `verdict=pass` 去替 45 件的装载面。
2. **逐件 ≠ 逐行**：`partial-report-artifacts`（件数）与 `gap-detail-lines`（行数）是两个分母；`CLIENT_UNMAPPED 456` 是**行**，`fabric-api` 那件 `partial-report-artifacts=44` 是**件**。两列不许互算，也不许相加。
3. **哪些栏是 `N/A`／`-` 及原因**：计划面判 `REFUSED_MOD_*` 的 15 件在装载面没有缺口读数（装载那一步根本没走到），故两列记 `-`；本发没有 `N/A(unscanned)` 栏；沙箱发没有 `artifacts[]`，故落地面 `report-artifacts=0`（是「没有制品」，不是「零缺口」）。
4. **跨表只同 `digest` + 同 dist `sha256` 才算趋势**：本表 head=`51d154cb`；当前 main 已到 `2be35477`（#700/#701 冻结批撤掉了 `processResources` 里的映射表拷贝），两棵树的数只能作形态对照，**不许相减**、不许当趋势。

## 这一轮修掉的读数缺陷（同 PR）

`scripts/two-face-report.sh` 的计划面（现改名**落地面**）在解析器跑不成时**会静默输出空表且 `rc=0`**——即「作业绿但没有读数」。三种形态现在都是 `MISS` + `exit≠0`：解析器 `rc≠0`、报表没有 `artifacts` 键、有 `artifacts` 却解析不出行。唯一合法的空落地面是 `artifacts:[]`（本发无模组），且必须显式打一行。证伪三条都跑过：桩 `python3`（`rc=49`）→ `MISS 落地面 evaluator-failed rc=49` 且 `rc=1`；沙箱报表 `artifacts:[]` → `# 落地面无行（本发 artifacts 为空 = 无模组…）` 且 `rc=0`；删掉 `artifacts` 键 → `MISS` 且 `rc=1`。
