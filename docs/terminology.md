# 术语：一次把「算账腔」换成技术圈的话

这份文件记录 2026-12-21 那次全仓术语替换：**换了哪些词、为什么换、每份文件改了多少处、哪些地方故意没换**。
它不是规则，是一份可复核的变更记录——读它的人应该能自己跑第三节的命令验证结论。

## 一、为什么换

用户原话：「术语全跟算账似的（记债/待偿/台账/语料/制品），外人看不出来是什么；以后少用比喻，直接用技术术语与圈内语言。」

三个具体问题：

1. **记账词把技术概念包了一层隐喻**：「债」「待偿」「台账」说的是「没实现的功能 + 记录这些功能的那张表」，读的人得先会翻译。
2. **语言学词混进工程文档**：「语料」在圈内指训练数据，这里的实际含义是「用来跑读数的那批真实模组 jar」。
3. **判案词描述的是统计动作**：「判决」「判决行」指的是「一件模组最后归到哪一类」与「打在 stdout 的那几行」，它们既不是判决也不是判案。

## 二、替换表

### 2.1 任务书给的（照此执行）

| 原词 | 新词 | 为什么 |
| --- | --- | --- |
| 制品 | **模组文件（jar）** | 「制品」是构建流水线的词；这里就是玩家放进 `mods/` 的那个 jar。首次写全，后文写「这个 jar」 |
| 语料 | **测试用的一组模组** | 「语料」是语言学的词；这里是 45 个真实模组 jar（清单 `scripts/corpus-1201.tsv`） |
| 能力缺口 | **未实现的功能** | 「能力缺口」听起来像组织能力评估；实际含义是「某个注解/声明/配置键我们还没做」 |
| 债 / 记债 / 待偿 / 待偿清单 | **待办 / 未完成项** | 「债」是会计隐喻；这里是「没做到、但选择带着它继续加载的一条记录」 |
| 台账 | **清单 / 记录表** | 「台账」是账本；这里是一张逐条记录的表（注入记录表、缺口记录表） |
| 闸门 / 闸 | **检查规则（CI 里跑的那条）** | 「闸门」是水闸；这里是一条跑在 CI 或本机的检查（`staticCheck`、`Modifier parity`、`tools/lint/*`） |
| 判决行 / 判决 | **结果行 / 判定结果** | 「判决」是司法词；「结果行」是一次加载打在 stdout 的 `PASS`/`REFUSED` 行，「判定结果」是一件模组最后归到哪一类 |
| 拒绝行 | **错误信息** | 「行」在读者眼里是文本行，与「拒绝的理由」是两件事；这里指给人看的那行错误说明 |
| 我方债 | **加载器自己的问题** | 「我方」在对读者说话时没有指代；换成「加载器自己的问题」直接说出归因 |
| 三分法 | **三类失败原因** | 「三分法」是形式名；实际内容是 `LOADER_DEFECT` / `MOD_DEFECT` / `MOD_CONFLICT` 三类 |
| 冻结链 | **校验用的历史哈希链** | 「冻结」说的是「不许重算」；真正的机制是 `previousEntrySha256` 串起来的历史哈希链 |
| 装配点 | **装载完成点** | 「装配」在这个仓里另有含义（`assemble` 装配整批）；这里是「某个只发生一次的装载时机」 |
| 兜底 / 捞全量 | **跑完全部、不中途停止** | 「兜底」是「兜住最坏情况」的隐喻；实际说的是「单件出问题也继续处理其余件」 |

### 2.2 同一原则推出的（表里没有，我定的）

| 原词（实际出现的形态） | 新词 | 为什么 |
| --- | --- | --- |
| 已知债 / 债表 / 今天的债 | **已知未完成项 / 未完成项表 / 今天的未完成项** | 「债」的复合词，逐个落成同一个词根，避免半换 |
| 签名债 / 能力债 | **签名缺失 / appender 子系统还没实现**（按句取） | 这两处「债」指的是不同的缺法，合成一个词会丢信息 |
| 全量欠账 | **未完成项** | 原文意思是「还有一批没算过」，不是「欠钱」 |
| 缺口台账 / 注入台账 / 台账码 / 台账行 | **缺口记录表 / 注入记录表 / 记录码 / 记录条** | 「台账」的复合词逐个落成「记录表」；不带「表」的语境用「记录」 |
| 判绿 / 判读 | **不改**（保留） | 这两个是「判断」的动名词，不是判案隐喻，也没有更好的说法 |
| 兜底（各语境） | **回退路径 / 回退 / 继续加载的循环 / 没有顶层 catch**（按句取） | 「兜底」在这个仓里有四种意思：入口点回退、缺省值回退、空码归桶、顶层异常捕获。合成一个词会错，所以逐句落 |
| 三道闸 / 这道闸 / 版本闸 / 反向闸门 / 打包闸门 / 整合树闸门 | **检查 / 这条检查规则 / 版本检查 / 反向检查 / 打包检查 / 整合树检查** | 单字「闸」与复合「闸门」分别落；「闸门」是通用词，前面那一段说清是哪条检查 |
| 把账记在自己头上 / 关账 | **把问题算在自己头上 / 记录表收尾** | 仍是记账隐喻，一并换掉 |
| 缺口（单用） | **保留** | 它是 `gaps=N` / `DEBT` 行的字段名在人话里的读法，且圈内「gap」是常用词；术语表里明确写「『未实现的功能』的简称」 |

## 三、每份文件改了多少处

数法：对 `HEAD` 版本的同一份文件，数上表全部原词的出现次数（含复合词里被顺带数到的「债」）。
命令可复算：

```bash
for f in README.md AGENTS.md docs/current-state-sources.md docs/known-gaps.md docs/handbook/*.md; do
  printf '%s\t%s\n' "$(git show HEAD:$f | grep -o '记债\|待偿\|台账\|语料\|制品\|能力缺口\|我方债\|债\|闸门\|判决\|拒绝行\|三分法\|冻结链\|装配点\|兜底\|全量欠账' | wc -l)" "$f"
done
```

| 文件 | 改掉的处数 |
| --- | --- |
| `README.md` | 64 |
| `AGENTS.md` | 13 |
| `docs/current-state-sources.md` | 29 |
| `docs/known-gaps.md` | 51 |
| `docs/handbook/01-arguments.md` | 4 |
| `docs/handbook/02-artifact-discovery.md` | 7 |
| `docs/handbook/03-convert.md` | 32 |
| `docs/handbook/04-preflight.md` | 20 |
| `docs/handbook/05-patch-layer.md` | 15 |
| `docs/handbook/06-injection.md` | 7 |
| `docs/handbook/07-host-load.md` | 5 |
| `docs/handbook/08-entrypoints-registry-events.md` | 4 |
| `docs/handbook/09-landing-and-launch.md` | 8 |
| `docs/handbook/10-why-layered.md` | 22 |
| `docs/handbook/11-format-flattening.md` | 18 |
| `docs/handbook/12-change-index.md` | 17 |
| `docs/handbook/13-self-test.md` | 18 |
| `docs/handbook/14-order-matters.md` | 5 |
| `docs/handbook/99-inconsistencies.md` | 13 |
| `docs/handbook/README.md` | 29 |
| **合计** | **381** |

另有两处不在仓库里：

| 文件 | 改动 |
| --- | --- |
| `~/.capy/drive/project-unimute/CREW.md`（规则文本） | 47 行、64 处：制品 15 / 语料 7 / 债 13（其中「我方债」7）/ 台账 7 / 判决 6 / 闸门 5 / 能力缺口 2 / 兜底 2 |
| `src/main/java/dev/unimute/**` 的**注释与 javadoc** | 210 个文件、789 行，只改注释行（见第五节的边界） |

数法用的是合并后的 `main`（`428f3397b`）：`79e948843` 新加的第 5 条「两类缺口，两种结局」原本写的是旧词，按同一张表一起改了，所以 `AGENTS.md` 是 13 处而不是最初那一版的 7 处。

`README.md` 与 `docs/handbook/README.md` 的术语表已换成同一张表（handbook 多一列「在哪里定义」），仓库根与手册正文里的 `#术语表` 链都指向它。

## 四、故意没换的（逐条理由）

| 位置 | 原文 | 为什么保留 |
| --- | --- | --- |
| `docs/current-state-sources.md` §三之二 | `装载面分码分布：… partial-report-artifacts=27 件（债）…` | **引用的原样行**：这是 CI 作业里打出来的产品输出，一字不改才能当证据。改动它就等于伪造读数 |
| `docs/known-gaps.md` G-14 | `sandbox: 判决行优先，退出码不再当拒绝` | **引用的历史提交信息**（`cd725b1c6`）。提交信息不可改写，引用它必须逐字 |
| `docs/handbook/99-inconsistencies.md` D 段 | 「能力缺口的正确结局按既定口径：判决 `REFUSED（我方债）`…」 | **引用 `~/.capy/drive/project-unimute/AGENTS.md` 的原文**。那份文件归主导者，不在本次改动范围；改引用会让「三份说法对不上」这一节的比对失效 |
| 代码里的**字符串字面量**（日志、拒绝理由、报表栏名） | `能力缺口`、`我方债`、`债`、`记录行` 等 | 它们是产品输出，`report/Buckets#zoneOfHostAttribution` 直接按这些片段匹配字符串。改字面量会改行为，属于「改语义」，不在本次范围 |
| 代码里的**标识符** | `UmIr.Artifact`、`LoaderPipeline.Debt`、`HostRunner.Gap`、`GapLedger`、`LedgerCodes`、`AccountedCodes`、`gaps=N` | 任务书明令：不改标识符、枚举名、契约、schema |
| 代码注释里的 `制品`（约 2565 处 / 290 个文件）、`台账` 以外的 `判决`（约 400 处）、`闸门`（约 121 处）、`兜底`（约 186 处） | 同左 | 代码注释不是本次的主要读者面；按任务书「只改措辞明显是会计腔的地方、不许批量 sed 到代码里」，代码侧只动了**记账隐喻**那一族（见第五节）。全仓改名级别的注释替换等于 444 个文件、近 5000 行的纯噪声 diff，审不出来 |

## 五、代码注释改了什么、没改什么

只改「注释行」（以 `//`、`*`、`/*` 开头的行），且只改记账隐喻那一族：

| 原词 | 新词 | 处数（同一行的多处分别计） |
| --- | --- | --- |
| 台账 / 缺口台账 / 注入台账 / 台账码 / 台账行 | 记录表 / 缺口记录表 / 注入记录表 / 记录码 / 记录行 | 776 → 0 |
| 我方债 | 加载器自己的问题 | 223 → 0 |
| 记债 | 记待办 | 19 → 0 |
| 待偿 / 待偿清单 | 未完成项 / 未完成项清单 | 2 → 0 |
| 把账记在自己头上 / 关账 | 把问题算在自己头上 / 记录表收尾 | 2 → 0 |

边界与验证：

1. **只动注释行**：`git diff -U0 -- src | grep '^+' | grep -v '^+ *\*' | grep -v '^+ *//'` 输出为空，即没有任何非注释行被改。
2. **字符串字面量自动跳过**：脚本先扫全文件的双引号字面量，某个词只要在字面量里出现过，该文件就整个跳过这个词——所以 `Buckets#zoneOfHostAttribution` 按 `"债"`/`"能力缺口"` 匹配的那几行没被改，注释里对它们的引用也保持原话。
3. **`{@code …}` / `{@link …}` / 反引号里的内容不替换**（标识符不改）。
4. **编译校验**：`./gradlew --no-daemon --max-workers=1 compileJava compileTestJava` 跑了两次——全部替换后 `BUILD SUCCESSFUL in 4m 25s`，合并 `origin/main` 并对新加的第 5 条 / `UmIr` javadoc 再改一次后 `BUILD SUCCESSFUL in 2m 10s`（26 个既有的 deprecation 警告，没有新错）。

## 六、复验（结果照抄）

要求的判据是每份改过的文档 `grep -c '记债\|待偿\|台账\|语料\|制品'` 降到 0：

```bash
for f in README.md AGENTS.md docs/current-state-sources.md docs/known-gaps.md docs/handbook/*.md; do
  printf '%s\t%s\n' "$(grep -c '记债\|待偿\|台账\|语料\|制品' "$f")" "$f"
done
```

输出（20 份文件全部 0，2026-12-21 本机实跑）：

```
0	README.md
0	AGENTS.md
0	docs/current-state-sources.md
0	docs/known-gaps.md
0	docs/handbook/01-arguments.md
0	docs/handbook/02-artifact-discovery.md
0	docs/handbook/03-convert.md
0	docs/handbook/04-preflight.md
0	docs/handbook/05-patch-layer.md
0	docs/handbook/06-injection.md
0	docs/handbook/07-host-load.md
0	docs/handbook/08-entrypoints-registry-events.md
0	docs/handbook/09-landing-and-launch.md
0	docs/handbook/10-why-layered.md
0	docs/handbook/11-format-flattening.md
0	docs/handbook/12-change-index.md
0	docs/handbook/13-self-test.md
0	docs/handbook/14-order-matters.md
0	docs/handbook/99-inconsistencies.md
0	docs/handbook/README.md
```

`docs/terminology.md`（本文件）**故意**不满足这条：它要逐条写出「原词 → 新词」，原词必须出现。它不在这份清单里。
`~/.capy/drive/project-unimute/CREW.md` 同样复验到 0：

```bash
grep -c '记债\|待偿\|台账\|语料\|制品\|判决\|闸门\|债\|兜底\|装配点\|冻结链\|能力缺口\|三分法' \
  ~/.capy/drive/project-unimute/CREW.md   # → 0
```

## 七、没动的东西

- `src/**` 的逻辑、`contracts/**`、`schema/**`、测试断言、标识符、枚举名、文件名（`contracts/frozen-chain.json`、`tools/lint/varargs-signature-debt.py` 都还是原名）。
- 任何数字、判据、结论：替换只换词。凡一句话里既有比喻又有数字（例如 `declared=1858 applied=0`、`52 条修饰符差异`），数字原样保留。
- 仓库历史：没有 rebase、没有 force-push、没有改写字面量所在的既有提交。

## 八、第二批（2026-12-21）：把「账」也换掉

第一批只清了「债 / 台账 / 语料 / 制品」这几个词；「记账 / 对账 / 轧账 / 欠账 / 账本 / 藏账」还在。第二批按用户原话「把所有账的措辞改为清单」清完这一族。

### 8.1 替换表

| 原词 | 新词 | 为什么 |
| --- | --- | --- |
| 账 / 记账 | **记录 / 清单** | 「记账」= 把这件事写进记录；它不是会计动作，就是"记一条" |
| 账本 | **记录表** | 一个逐条累积表的俗称 |
| 账单 | **清单** | |
| 对账 / 轧账 | **核对** | 两份数对不对得上，行话就是 reconcile/核对 |
| 欠账 / 全量欠账 / 注入面欠账 | **未完成项** | 「欠账」指还有一批没算/没做，与第一批的「债」同义 |
| 藏账 | **藏记录** | 「有计数没明细」= 把记录藏了 |
| 丢账 | **丢记录** | |
| 账面 | **记录上的数** | 「账面比事实好看」= 记录上的数比事实好看 |
| 账可信 | **统计可信** | |
| 一条账 / 两条账 / 这笔账 | **一条记录 / 两条记录 / 这条记录** | |
| 账目 | **记录** | |
| 台账（主干新加文档里又出现） | **记录表** | 与第一批同一规则；新文档是在第一批之后写的，所以又冒出来 |
| 算账 | **统计** | |
| 分母 / 分子 | **保留** | 统计词，不是比喻（用户点名保留） |

### 8.2 每份文件改了多少处

数法同第三节（`git show HEAD:<path> | grep -o '账' | wc -l`）：

| 文件 | 处 | 文件 | 处 |
| --- | --- | --- | --- |
| `docs/test-audit-2026-12-21.md` | 48 | `docs/acceptance-runbook.md` | 18 |
| `docs/current-state-sources.md` | 7 | `README.md` | 6 |
| `docs/dependency-supply.md` | 5 | `docs/pr-archive.md` | 5 |
| `docs/gaps/remaining.md` | 4 | `docs/load-side-reading-protocol.md` | 4 |
| `docs/anchors/event-semantics-cross-loader.md` | 3 | `docs/corpus/puzzle-verdict.md` | 3 |
| `docs/gaps/unmapped-inventory.md` | 3 | `docs/handbook/08-entrypoints-registry-events.md` | 3 |
| `docs/anchors/c-bucket-evidence.md` | 2 | `docs/handbook/06-injection.md` | 2 |
| `docs/handbook/12-change-index.md` | 2 | `docs/handbook/flows/F4-injection.md` | 2 |
| `docs/verdict-words.md` | 2 | `docs/gaps/INDEX.md` | 1 |
| `docs/handbook/10-why-layered.md` | 1 | `docs/handbook/13-self-test.md` | 1 |
| `docs/internal-api-face-wont-do.md` | 1 | `docs/acceptance-definition.md` | 6 |
| `docs/acceptance/work-orders-round1.md` | 3 | | |
| **合计** | **132**（其中 127 处换掉、5 处按下面 8.3 保留） | | |

合并主干时新出现、也一并清掉的还有三份：`docs/gaps/audit-2026-12-21.md` 2 处、`docs/gaps/fragility-registry.md` 2 处、`docs/local-build-remote-test.md` 1 处。

另有：

| 位置 | 改动 |
| --- | --- |
| `~/.capy/drive/project-unimute/CREW.md` | 7 处（链记录脚本 / 被记录代码 / 记录事件码 / 正常记录 / 有记录 / 把问题记在明处 / 如实记录） |
| `src/main/java/dev/unimute/**` 注释与 javadoc | 135 个文件、329 行，只改注释行 |

`docs/test-audit-2026-12-21.md` 的用例表在代码围栏里、按列对齐，替换只动最右那列描述，左侧列宽一列没动，所以对齐保持原样（`git diff` 41 行，不是整表 950 行）。

### 8.3 保留的 5 处：CI 原样输出与产品消息引用

| 位置 | 原文 | 为什么保留 |
| --- | --- | --- |
| `docs/acceptance-runbook.md` ×3 | `对账：分组 measured 合计=45，… -> RECONCILED` | **CI 打印的原样行**，由 `scripts/acceptance-ci-report.sh:284` 的 `printf "对账：…"` 生成。改文档不改脚本 = 伪造读数；改脚本要连这条打印一起改 |
| `docs/current-state-sources.md` ×1 | `对账：分组 measured 合计=43，… -> RECONCILE_FAILED` | 同上，同一发作业的原样行 |
| `docs/handbook/flows/F4-injection.md` ×1 | `而两条账都会记成已生效` | 引用的是**产品消息串**（`inject/InjectionEngine` 里那句），改引用会与产品输出对不上 |

### 8.4 后续可清项（改脚本时一起动）

要真正把这 5 处也换成「核对」，必须**同一批**改这几处，否则文档与产品输出会分叉：

1. `scripts/acceptance-ci-report.sh:284` 的 `printf "对账：分组 measured 合计=%d，…"` → 改成「核对：…」；
2. `docs/acceptance-runbook.md` 里三处原样行（614 / 666 / 675 附近）跟着改；
3. `docs/current-state-sources.md` 里那一处原样行（§三之二）跟着改；
4. 若有脚本或作业按 `对账：` 这个前缀解析输出，一并改（`grep -rn '对账：' scripts/ tools/`）。

`inject/InjectionEngine` 的那句产品消息（「两条账都会记成已生效」）属字符串字面量，改它要按「改产品文案」走：连 `src/test` 里断言这条文案的用例一起改。

### 8.5 复验

```bash
for f in README.md AGENTS.md docs/*.md docs/**/*.md; do
  printf '%s\t%s\n' "$(grep -c '账' "$f")" "$f"
done
```

除下表 3 份（就是 8.3 那 5 处原样行）外，全部为 0：

```
3 docs/acceptance-runbook.md
1 docs/current-state-sources.md
1 docs/handbook/flows/F4-injection.md
```

`~/.capy/drive/project-unimute/CREW.md` → `grep -c '账'` = 0。
代码侧：`git diff HEAD -U0 -- src | grep '^+' | grep -v '^+ *\*' | grep -v '^+ *//' | grep -v '^+ */\*'` 输出为空（没有任何非注释行变更），`compileJava compileTestJava` → `BUILD SUCCESSFUL in 4m 41s`。

### 8.6 已知会反复出现：主干上的新文档会写回旧词

这一批只保证「**我改过的文件**为 0」。合并 `origin/main` 时看到的事实是：主干上仍有新写的文档在用「制品 / 语料 / 台账 / 判决 / 记账 / 对账」——例如 `docs/gaps/wave-*.md`、`docs/corpus/manifest-20x50.md`、`docs/artifacts-45.md` 这些在第一批之后才落地的文件，两族词都还在里面。

两条做法，二选一（没有第三条）：

1. **在 `AGENTS.md` 里加一条写作规矩**：新写的文档与注释用术语表里的词（`docs/terminology.md` 第二节），review 时按 `grep -c '记债\|待偿\|台账\|语料\|制品\|账'` 抽查；
2. 或者认下「术语只在发布前统一刷一遍」，那就把这份文件当刷新脚本的输入，每次刷完更新第八节的表。

不改这条，下一轮还是会有人照着旧文档的用词写新文档。
