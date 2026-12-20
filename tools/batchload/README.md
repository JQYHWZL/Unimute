# `tools/batchload` — 不启动游戏的整组装载

用我们自己的装载入口（`dev.unimute.host.LoaderMain`，**不带 `--run`**）把一组制品一次性过一遍
转换 + 预检 + 补丁/垫片计划，输出每件一行判决。**不装载类、不跑入口点、不派发事件、不建 world**——
这是它与真机探针的分界。真机只用来验「进世界」那一跳。

## 跑法

```bash
python tools/batchload/batchload.py --group A --out build/batchload   # 3 件（maid 组）
python tools/batchload/batchload.py --group B --out build/batchload   # 45 件（全语料）
```

产出 `build/batchload/batchload-<group>.txt`：

```
# batchload group=B (LoaderMain, no --run: no game, no world, no entrypoint)
# artifacts=45 loader.jar=… build.sha=4647b884
# host.jar=1.20.1-47.4.28.jar
# mappings=official-mojmap-intermediary-d725f882.tiny sha256=…
# corpus=corpus-scan (extracted trees, repacked per entry; jar sha256 != published artifact sha256)
# host-index coverage=… libs=… indexed=…
artifact=<名> verdict=<PASS|REFUSED|PARTIAL> refusal=<码|-> unmapped=<n> gaps=<n> attrib=<加载器债|模组缺陷|冲突|none>
batch group=B artifacts=45 pass=… refused=… partial=… topcodes=<码:次数 …>
batch-attrib artifacts=44 clean=… our_debt=… mod_defect=… conflict=… missing=… unjudged=… our_debt_ratio=…
```

- `PASS`：计划产出、零缺口；`PARTIAL`：计划产出但 `gaps>0`（我们的债，照项目口径不算通过）；
  `REFUSED`：带码拒绝；`NO-VERDICT`：没跑起来（先查命令行，不许记成拒绝）。
- 每行的 `refusal=` 取产品自己打的 `REFUSED <file> code=…` 行，`topcodes` 只做计数，不产生新码。
- `unmapped=` 来自 `--dump-unmapped` 的台账行按件计数。

## 为什么语料要重打包

本机语料是解包目录（原始 jar 已解压），而 `LoaderMain` 收的是 jar。工具把目录按条目原样压回
`~/.capy/work/refm-jars/<名>.jar`（条目字节不变，时间戳固定 1980-01-01 以便复跑一致）。
因此**重打包 jar 的 sha256 与发布制品的 sha256 不同**，输出头部已写明；判决内容不受影响。

## 它不做什么

- 不启动游戏、不带 GL、不建 world、不跑入口点（没有 `--run`）。
- 不跑 gradle，不重打包我们的产物：用现成的 `~/.capy/work/dist-out/4647b884/unimute-loader.jar`。
- 不改变码表：拒绝码全部来自产品 stdout 的 `code=` 字段。

## B'（发布组合）

```bash
python tools/batchload/dedup_corpus.py                      # 生成 build/batchload/batchload-B-dedup.txt + libs/corpus/batch-Bprime.list
python tools/batchload/batchload.py --group Bprime --list libs/corpus/batch-Bprime.list --out build/batchload
```

规则：同一个 mod id 有 fabric 与 forge 两件时留 forge（补丁面按 Forge 47.4.28 建），只有 fabric 版就留它；
每一条丢弃都带「id 与归属制品」写进 dedup 文件，不静默。

## 三桶归因（主仪表）

`attrib=` 由**产品**算好（`dev.unimute.failure.DashboardBucket`，判定口径只在那一处写一次），本工具只搬字段。
四档里 `none` 表示这件干净通过；`PARTIAL`（带缺口）一律记「加载器债」——缺口是债，不许因为「加载了」就算过。

产物上直接算件数与占比：

```bash
python tools/batchload/buckets.py build/batchload/batchload-B.txt          # 三桶件数 + 占比
python tools/batchload/buckets.py --json build/batchload/batchload-B.txt   # 给别的报表
```

它**只计件、不重判归属**，并且三种情形拒绝出数而不是猜一个 0：

| 情形 | 退出码 | 为什么 |
| --- | --- | --- |
| 有判决行但缺 `attrib=` | 3 | 老产物不带归属 → 记「未取到」，当 0 会把「没量」说成「没有债」 |
| `verdict=REFUSED/PARTIAL` 却 `attrib=none` | 4 | 被拒或带缺口的件必有债；两者矛盾说明字段与判决不同步 |
| 产物自述（`batch-attrib` / `attrib-summary`）与实算不一致 | 5 | 产物被手改过，或产品与统计口径分叉 |

`NO-VERDICT` 的件**不进分母**（没跑起来不是被拒绝），单列 `unjudged=`。
加载器债率的分母是**全部已判决件**（含干净通过）：换成「非通过件」会让「拒得越多比率越好看」。

自检：`python tools/batchload/test_buckets.py`（三件分别落在三桶 + 三种拒绝出数）。
