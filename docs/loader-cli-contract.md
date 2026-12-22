# 宿主 CLI 接入契约（`dev.unimute.host.LoaderMain`）

给 IDE / 启动器侧的实现契约。读完之后应当能**不看代码**就把命令行拼对、把退出码读对、把输出解对、把码表取对。

**这份文档的锚**（首屏与界面上要显示的就是这两个值）：

| 项 | 值 | 从哪来 |
| --- | --- | --- |
| 码表版本（`refusal-codes.json` 的 sha256） | `8415f5015520377b1e8ff05e245ce28f455230463d2e2a91c89c9436f7c3a382` | `docs/refusal-codes.json` 的字节；码表变了它就变 |
| `Implementation-Version` | 产物 MANIFEST 主节，形如 `unimute <版本号>` | release 打包时写入（`scripts/loader-dist.sh`）；运行期由 `boot/BuildStamp` 读回自报 |

只显示 jar 版本不够：**码表换了、界面还在用旧文案**，用户看到的是错的中文。两个值都要显示，码表 sha 取不到时明写「码表未知」，不要静默省略。

权威载体是代码，本文件与代码冲突时以代码为准并回改本文件：

- 命令行：`src/main/java/dev/unimute/host/LoaderMain.java` 的 `USAGE` 常量与各 `*_FLAG` 常量的 javadoc；
- 码表：`src/main/java/dev/unimute/failure/CodeLabels.java`；
- 报告 JSON：`src/main/java/dev/unimute/failure/LoadReport.java` 的 `toJson()`。

---

## 1. 命令行

```
java -cp <按 classpath.txt 拼> dev.unimute.host.LoaderMain [选项...] <hostJar> [<modJar>...]
```

`classpath.txt` 在 dist 目录里，**每行一个路径、相对 `dist/` 目录、第一行是 loader 自己的 jar**。按行读、逐条接成绝对路径即可，不要自己展开 `lib/*`（同目录多版本共存是常态，`authlib` 实测有 4 个版本）。

位置参数：

| 参数 | 必填 | 默认 | 不给会怎样 |
| --- | --- | --- | --- |
| `<hostJar>` | **是** | — | 退出码 `2`，stderr 一行说明缺宿主 jar |
| `<modJar>...` | 否（0..N） | 零个 | 合法调用：只建索引与内置注入源，日志明写「本次没有任何模组」；按**文件名排序**依次转换 |

选项（**全部可选，逐个写清不给会怎样**）：

| 选项 | 默认 | 不给会怎样 | 语义 |
| --- | --- | --- | --- |
| `--run` | 关闭 | 只做转换 + 预检 + 打印静态计划：**不装载类、不跑入口点、不派发事件** | 打开后才会真执行，并多打印每条执行记录与「降级 N 个模组 / M 条声明未承载」 |
| `--mappings <tiny>` | 无 | `<hostJar>` 按**它自己的命名**使用（通常是 intermediary） | 给的是 official → intermediary 的 Tiny v2；给了就按「原版混淆 jar」用，装载时改写为 intermediary，宿主索引也建在改写后的名字上 |
| `--target-namespace <ns>` | `intermediary` | 按 intermediary 解释模组写的目标名 | 模组把目标名写在哪个命名空间。表头没有这一列时**退出码 2 + 码 `NAMESPACE_UNKNOWN`**，不退回原名 |
| `--mojmap <client.txt>` | 无 | 不给就只走 Tiny 表那一套 | Mojang 官方映射文本；给了宿主索引换成 mojmap 命名。内含目标空间固定 mojmap，因此**与 `--target-namespace` 二选一**，同时给 → 退出码 2 |
| `--libraries <dir>\|<jar>` | 无 | 只有宿主 jar 的结构可用，缺类归因会更粗 | 第三方库来源（目录含子目录，逐层取 `.jar`），可重复。与 `--version-json` 同时给时它只作「备用查找根」 |
| `--version-json <path>` | 无 | 按 `--libraries` 给的目录整棵树挑库 | 1.20.1 版本 json：库清单以它的 `libraries` 为准，不读共享清单文件（那份文件被多方并发重写过） |
| `--forge-interfaces <path>` | 无 | 接口注入表缺席，Forge 侧接口注入不规划 | 每行 `类内部名<TAB>接口1,接口2` |
| `--injection-surface <dir>` | 无 | 按默认路径查找，并打印一行 `reason`（「没给」与「没有这一层」在日志里必须分开） | 注入阶段目录：给了就写到这里，冲突仲裁读它判 `GLOBAL_IMPACT` |
| `--dump-unmapped [<path>]` | 不输出 | 不产生 dump；**判决与退出码不变** | 未承载声明清单，省略路径写 stdout，见 §3.3 |
| `--diff-trace <path>` | 无 | 不做对照 | 跑完把现场 trace 与这份比对，打一行 `trace-diff`：相同，或第一处分叉在哪一节第几条。读不出来 → 退出码 `2` |
| `--strict` | 宽松 | 任何「加载器自己没做到的部分」按默认口径**继续加载并把放弃的逐条说出来** | 严格模式：出现加载器自己没做到的部分就直接拒绝并停止（退出码 `1`） |
| `--restore-disabled` | 不做 | 不恢复 | 从启停清单把上次被移到 `.disabled` 的模组恢复，打印条数后**退出**（不与加载同时进行） |
| `--convert-only` | 关闭 | 不走这条路径 | 只转换、不启动，把 UMIR 与计划写到 `--out-dir`（缺省 `unimute-out`）；字段见 §7.1/§7.2 |
| `--plan-only` / `--dry-run` | 关闭 | 不走这条路径 | 只把「会发生什么」打成机器可读计划（§7.2），不写文件、不启动；两个写法等价 |
| `--gaps <jar>` | 无 | 不走这条路径 | 对单个模组文件回答「它缺什么」：`code/clause/subject/detail`（§7.3） |
| `--version` | 无 | 不走这条路径 | 五项版本身份 + 各自 sha256，取自 `contracts/compat.json`（§7.4）；读不到 → 退出码 `1` + `COMPAT_MANIFEST_ABSENT` |
| `--verify-tables <目录\|文件>` | 无 | 不走这条路径 | 派生表自检：一次列出哪张表、哪一维指纹、期望是什么、实际是什么（§7.5）；有不符 → 退出码 `1` + 该类表的码（索引 `HOST_INDEX_PROVENANCE_MISMATCH`、映射 `MAPPING_TABLE_SHA_MISMATCH`、补丁阶段 `PATCH_PROVENANCE_MISMATCH`） |
| `--forge-jar <path>` | 无 | 补丁阶段的来源指纹记 `unproven` | 与 `--verify-tables` 同用：给补丁阶段 `source.forge.jar.sha256` 的期望值 |
| `--out-dir <dir>` | `unimute-out` | 只影响 `--convert-only` 的落盘位置 | `--convert-only` 的产物根 |

行为约定：

- **重复给同一个选项**（除 `--libraries`）→ 退出码 `2`，报「重复指定了 …」。
- **路径不存在 / 不是普通文件** → 退出码 `2`（这是参数错，不是拒绝，也不是崩溃）。
- 未列在本表的开关**不属于本契约**：它们随时可能改，不要按它们写判据。

---

## 2. 退出码：四档，且**单看退出码分不清「拒绝」与「崩溃」**

| 码 | 含义 | 判据 |
| --- | --- | --- |
| `0` | 计划产出（或 `--run` 下正常结束） | stdout 首行 `PASS `，尾行有插槽/执行记录 |
| `1` | 拒绝（带码的判决） | stdout 首行 `REFUSED` 或 `REFUSED <artifact> …`，其下有 `refusal …` 行 |
| `2` | 参数错 | stderr 一行说明哪条参数不成立；**不是判决**，不要记成「模组被拒」 |
| `3` | 加载器自身崩溃（环境故障） | **stderr 首行 `ERROR 加载器自身崩溃` + `[INTERNAL_DEFECT]` + 模组文件与首三帧**；或 stdout/stderr 出现 `Exception in thread "main"` |

**为什么必须三项同看**：JVM 未捕获异常的默认退出码也是 `1`，与「带码拒绝」撞车。历史上真实发生过「加载器崩了、外部脚本记成『模组被拒绝』」，结论完全相反。所以判定一条结论要同时看：

1. **退出码**；
2. **stdout 的判决行**：首行 `PASS` / `REFUSED`，其下逐条 `refusal …`；
3. **有没有 `Exception in thread "main"`**：有就是崩了，无论退出码几。

**没有判决行 = 没跑起来**，不许记成「被拒绝」。实例：验收脚本 classpath 写成相对路径，13 件全部 `exit=1` 且零 `refusal` 行——那个分布与「13 件被拒」一模一样。

---

## 3. 三种输出形态

### 3.1 stdout 判决行

- 首行只有两个值：`PASS <artifact> mods=<id>,<id>` 或 `REFUSED <artifact> …`；多件模组文件时整体判决是「任一被拒 → `REFUSED`」。
- 逐条明细行以 `refusal ` 开头，**形态只有一套**：行头是「桶/码」，其后五个字段固定、固定顺序。

```
refusal <桶>/<码> code=<码名> clause=<CLS-0NN|-> subject=<类#成员 或 模组 id> reason=<一句话> detail=<证据原文>
```

- 行头 `<桶>/<码>`：桶是这条记录进哪个统计桶（`RefusalTally#bucketOf` 是唯一来源），**码与 `code=` 逐字相同**。行头回答「读的人该把它记到哪一栏」，`code=` 回答「这是哪个码」，两者是同一件事的两个视角，不是两份数据。
- 五个字段由 `failure/RefusalLine` 独占拼装：`code → clause → subject → reason → detail`（缺口码另带一格 `family=`，位置在 `subject` 之后、`reason` 之前）。
- `code`、`clause`、`subject`、`detail` **必有**；`clause` 取不到条款号时写 `-`（环境类与事件类本来就没有条款），不许省略。
- `reason` 是**码的属性**，只由 `failure/CodeLabels` 给出：码登记了文案就印，没登记就**整格不印**——不印成空值，也不编一句「未知」。这是唯一合法的缺席，它等于「有产出点却没有文案」，`CodeLabelCoverageTest` 会把这种码逐条点名。
- **空段不允许**：空段不是「这一段没有」，是登记错了。所以「取不到」的唯一合法形状是**整格不出现**；看到该有的段缺席（`reason` 那一格除外，它缺席即缺陷），按解析失败处理，不要当空串。
- `--strict` 与 `--plan-only` **只加行，不改行**：严格模式在逐件判决之后加自己的汇总行（`STRICT-REFUSED gaps=<N>`），计划面加 `plan outcome=REFUSED` 与 `plan refusal …` 汇总；**每条被拒的明细仍然是上面这套 `refusal` 行**，不许换一套更短的形态代替它。

稳定判据只有**行首 token**：`PASS `、`REFUSED`、`refusal `、`dump-unmapped `、`trace-diff `。行的其余措辞**不稳定**（见 §5）。

#### 3.1.1 逐件行有两种，前缀必须不同

同一个词「artifact」曾经有两种行，字段集不同、消费方也不同，前缀却相同（都写 `artifact mod=`）——
按行解析的工具只能先猜「这是哪条路打的」，猜错就是「把未实现项算成通过」那类错。契约写死两条：

| 前缀 | 产出点 | 字段 | 消费者 |
| --- | --- | --- | --- |
| `artifact-summary mod=<名字> gaps=<n> verdict=<VERDICT>` | `host/HostLauncher#reportAbandoned`（**启动摘要面**：这一次游戏会话对每件的判决） | 3 段，固定顺序 | `scripts/mod-matrix-judge.py`（`ARTIFACT_LINE_RE`） |
| `artifact mod=<id,id> gaps=<n> refused=<n> surface=<evaluated\|skipped> file=<路径> attrib=<桶> attrib_disagreements=<n>` | `host/LoaderMain` 的逐件行（**报告面**：批处理/CLI 的逐件账） | 7 段，固定顺序 | `docs/acceptance/check-true-pass.py`、跑批脚本 |
| `xref-artifact <文件名> class.refs=… member.refs=… …` | `preflight/host/XrefCoverageMain`（**覆盖率工具**的逐件行） | 该工具自己的列 | 无（人工核对） |

- **两条都是稳定判据的第四个 token 之后的部分吗？不是**：稳定判据只有行首 token（`artifact-summary ` 与 `artifact `），字段位置按上表钉死；要按字段取值就按表取值，不要用「`artifact` 之后第一个 `gaps=`」这种上下文无关的找法。
- 新增任何逐件行**必须**用上表之外的第三个前缀，并同时更新本表与它的消费者；两条行合并成一个格式的前提是两者的字段集与消费者都收敛成一个，任一不成立就不许合。
- 守卫：`ArtifactLinePrefixTest`（扫描 `src/main/java`：两个前缀各恰好一个产出点，且没有第三处写 `artifact ` 逐件行）。

### 3.2 落盘 `unimute-report.json`

写在游戏目录下（`<gameDir>/unimute-report.json`），由 `host/LoadReportWriter` 用 `LoadReport#toJson()` 唯一生成；启动界面与 Mods 屏读同一份（**报告里写什么就显示什么**，不许自己再数一遍）。

结构（`reportVersion: 1`）：

```
{
  "reportVersion": 1,
  "run": { "pid": <long>, "jvmStartedAtMillis": <long> },
  "nothingAssembled": { "code": "<码名>", "detail": "<证据>" },   // 可选：一份都没装配起来时才有
  "verdictCounts": { "FULLY_EFFECTIVE": <n>, "PARTIALLY_EFFECTIVE": <n>, "REFUSED": <n>, "UNKNOWN": <n> },
  "codeCounts": { "<码名>": <n>, ... },
  "artifacts": [
    {
      "name": "<模组文件名>",
      "loader": "FABRIC|FORGE|NEOFORGE|UNKNOWN",
      "verdict": "FULLY_EFFECTIVE|PARTIALLY_EFFECTIVE|REFUSED|UNKNOWN",
      "modId": "<id 或 unknown>",
      "modVersion": "<版本或 unknown>",
      "authors": ["<作者>"],
      "identityCode": "<码名或 null>",
      "details": [
        { "kind": "<Kind 枚举名>", "subject": "<类#成员或模组 id>", "status": "<StepStatus>", "code": "<码名或 null>", "detail": "<证据或 null>" }
      ]
    }
  ]
}
```

要点：

- `run` 用来判断这份报告是不是**本次**启动写的（`LoadReport#writtenByThisRun` 比对 `pid` 与 JVM 启动时刻）。盘上那份可能是上一次的，读到旧文件时不要当本次结果。
- **两条轴不要混**：`verdict` 讲「落地程度」；`PARTIALLY_EFFECTIVE` 是**进了运行期但有缺口**（加载器自己没做到的部分，不算通过），`REFUSED` 严格等于**没进运行期**。把 `PARTIALLY_EFFECTIVE` 算进「通过」是最容易犯的一次错。
- 这里给的是**结构样例**，值不是某次真实运行的字节。
- 字段名稳定，枚举**取值集合**可能增加；遇到不认识的枚举值请按「未知」显示，不要崩，也不要猜成另一个值。

### 3.3 `--dump-unmapped`

不改变判决与退出码，只多一条通道。表头一行：

```
dump-unmapped entries=<N> artifact=<模组文件> clauses=<CLS-006,CLS-005> [path=<写到哪>|(stdout)]
```

正文每行制表符分隔四列，按 `(code, location)` 排序：

```
<code>\t<declaration>\t<location>\t<reason>
```

`location` 是文件内指针；与被审对象同名时留空（空串表示「这就是模组文件本身，不是指针」），不要把它当缺失。

---

## 4. 码表：只有一套，IDE 侧**只翻译，不自造**

- **机器可读**：`docs/refusal-codes.json`（本仓内，release 打包收进发行包）。128 条：90 条缺口码 + 38 条拒绝码。字段 `code / kind / category / clause / zh_hint`：
  - `kind`：`refusal`（拒绝/缺陷/冲突/环境）或 `gap`（还没实现的功能，加载器自己没做到的部分）。判法是**这个码是不是 `CapabilityGapCodes.Code` 的枚举常量**；`category` 才是它的归属，两者不要互相推导。两边**不许**出现同一个字符串：同一条失败只能有一个名字，所以「加载器不会这种写法」记 `MIXIN_SLICE_UNSUPPORTED`（缺口，继续加载）、「模组把这段写坏了」记 `MIXIN_SLICE_MALFORMED`（拒绝，停）——两条判据不混；
  - `category`：`LOADER_DEBT / MOD_DEFECT / MOD_CONFLICT / ENVIRONMENT / LOADER_DEFECT / OBSERVATION`；
  - `zh_hint`：给玩家的那句话，**与日志里那句同源**（都出自 `CodeLabels`），所以界面文案与日志文案不会打架。
- **人读**：发行包的 `REFUSAL-CODES.md`。**注意：本仓目前没有这个文件**——它是 release 打包应当由 `refusal-codes.json` 渲染出来的那一份。在此之前，人读口径就是 `refusal-codes.json` 本身。
- 生成方式：`dev.unimute.contract.RefusalCodesExport#json()` 从 `CodeLabels` 生成，`RefusalCodesExportTest` 钉住三件事——表里每个码都在 JSON 里、JSON 里每个码都能在表里查到、仓内文件与重新生成的结果**逐字节相同**。所以「码表里有、JSON 里没有」这种分叉在构建上就不可能通过。
- **登记事件码不在本表**（`EventCodes`：加载器看见了、做了判断、但这不是拒绝）。它若混进拒绝码表，会把通过率的分母判死。IDE 侧不要把事件码当拒绝显示。
- 取不到某个码的中文时：显示码名本身 + 一句「文案未知（码表版本 <sha 前 8 位>）」，**不要**自己编一句话——编出来的文案会被当成加载器的说法。

---

## 5. 稳定性承诺

**稳定（可以写死判据）**

- 退出码四档的语义与取值：`0/1/2/3`；
- 码名（`code`）本身，以及 `refusal-codes.json` 里的 `code / kind / category / clause / zh_hint` 五个字段名；
- `unimute-report.json` 的字段名与 `reportVersion`（`1`）、以及 §3.2 列出的枚举名；
- stdout 的行首 token：`PASS `、`REFUSED`、`refusal `、`dump-unmapped `、`trace-diff `；
- `refusal` 行的行头 `<桶>/<码>` 与 `code=` 的取值（§3.1）：脚本取码只认这两处，别处的措辞不稳定；
- `--dump-unmapped` 的四列顺序（`code, declaration, location, reason`）与制表符分隔。

**`plan.*` 的键名是契约**：`--plan-only` 的字段名会变成 IDE 的对接接口，改名即破坏性变更（与本文件同一笔改，并在码表/契约版本上体现）。

**不稳定（不许拿来做判据）**

- stdout 的**措辞与行的顺序**（除上面那几个 token），以及日志里的中文句子；
- 宿主内部的类名、包名、方法名、异常类名（例如任何 `dev.unimute.*` 的具体类名）；
- 点的顺序、进度行、`reason=` 里那句话的写法；
- 任何未在 §1 列出的开关。

**判据写法建议**：退出码 + 行首 token + `code=` 的取值 + report JSON 字段。除此之外的任何匹配（尤其是整句中文）都会在下一次措辞调整时误报。

---

## 6. 变更纪律（加载器自身同样适用）

1. 本文件与代码不一致时，先改本文件再改代码，二者同一笔提交；
2. `refusal-codes.json` 只许从 `CodeLabels` 重新生成，不许手改（`RefusalCodesExportTest` 会红）。**怎么重出、由谁跑**：先在统一构建窗口里跑 `./gradlew freezeCodegen`（重出 `contracts/compat.json` 与 `docs/refusal-codes.json`，幂等、不含时间戳），再由 `主` 跑 `./gradlew freezeContract` 重算冻结清单与锚文件。两个产物都在冻结清单里，子 AI 只改码表并在提交正文写「待统一构建：freezeCodegen + freezeContract」，不自己动生成物、也不自己跑冻结重算；
3. 新增码的合法顺序是：先在 `CodeLabels` 登记（归属 / 人话 / 指路 / 条款），再加产出点；只登记不产出、或只产出不登记，同样算缺陷；
4. 退出码、码名、report 字段名这三样不许在同一笔里既改行为又改名字——分开改，让读的人能分辨。


---

## 7. IDE 四个开关（机器可读输出）

这四个开关共用一条规则：**每一行都是 `key=value`，字段名与顺序固定，不含时间戳与绝对路径**。
它们都**不启动游戏**；与 `--run` / `--mappings` 等启动期开关同时出现 → 退出码 `2`（互斥，混着给说明调用方不清楚要哪个）。

### 7.1 `--convert-only` 的产物

| 路径 | 内容 |
| --- | --- |
| `<outDir>/plan.txt` | 与 §7.2 同一份计划正文 |
| `<outDir>/umir/<modId>.json` | 每个放行模组文件一份：Jackson 直出 `UmIr.Mod` 的全部字段（含 `umirVersion` / `sourceLoader` / `side` / `artifact` / `mod` / `entrypoints` / `mixins` / `dependencies` / `unmappedDeclarations` / `carriedDeclarations`）。**这是投影，不是 schema 校验过的 UMIR 文档**——权威 schema 仍是 `schema/umir-v1.schema.json` |

stdout 只多出 `wrote <path>` 行；判决行仍是 §3.1 那套。

### 7.2 计划正文（`--plan-only` / `--dry-run` 直接打印，`--convert-only` 写进 `plan.txt`）

| 行 | 说明 |
| --- | --- |
| `plan contract=<N>` | CLI 契约版本（本文件与 `CliSurface.CONTRACT_VERSION` 同源） |
| `plan target.minecraft=<版本>` | 目标 MC 版本 |
| `plan target.namespace=<ns>` | 运行期命名空间（取自目标版本档案） |
| `plan mod.count=<N>` | 放行模组文件数 |
| `plan mod.<i>.id` / `.version` / `.loader` / `.side` / `.artifact` | 第 i 件的身份（i 从 0 起，顺序 = 转换顺序） |
| `plan mod.<i>.entrypoints` / `.mixins` / `.dependencies` / `.unmapped` | 四个计数 |
| `plan mod.<i>.entrypoint=<slot>:<class>#<method>` | 一个入口点一行，`<slot>` 取枚举名（如 `INIT`） |
| `plan mod.<i>.mixin=<configId>@<configEntry>` | 一份 mixin 配置一行 |
| `plan gap.count=<N>` | 转换期缺口条数（明细用 `--gaps` 取） |
| `plan outcome=PLANNED` | 末行；被拒时 **stdout 首行仍是 `REFUSED`**（三项同看的第一条），随后 `plan outcome=REFUSED`、逐条 `refusal …`（§3.1 那一套，不许换形态）与 `plan refusal code=… clause=… subject=…` 汇总行，退出码 `1` |

### 7.3 `--gaps <jar>` 的字段

每行 `gap code=<码> clause=<条款> subject=<模组 id> detail=<声明> :: <理由>`；被拒时改印逐条
`gap code=… clause=… subject=… detail=…` 加一行 `refusal <原样拒绝记录>`，退出码 `1`。
无缺口时末行 `PASS gaps=0 mods=<N>`。

### 7.4 `--version` 的字段

| 行 | 说明 |
| --- | --- |
| `version contract=<N> ids=<逗号分隔的五个 id>` | 首行，说明下面会有哪五项 |
| `version id=<id> version=<值> sha256=<hex\|absent>` | 五项各一行，**首字段必须是 `id`**，顺序固定：`loader`、`umir`、`cli`、`exitCodes`、`tsvColumns` |

`id` 取自 `contracts/compat.json` 里的 `id`（UNIM-158 定义），每项形如 `{id, version, sources[], sha256}`；
本文件与 `CliSurface.COMPAT_FIELDS` 同一笔改，显示名不许另造一套。
某一项缺失时该行照打、写 `version=absent sha256=absent`，**不许省略整行**。
清单整体读不到 → `REFUSED` + `code=COMPAT_MANIFEST_ABSENT`，退出码 `1`，**不许退化成只输出加载器版本**。

### 7.5 `--verify-tables` 的字段

首行**判决**：`PASS`（全部 ok/unproven）或 `REFUSED`（至少一张表不符）。其后逐表：

| 行 | 说明 |
| --- | --- |
| `table kind=<index\|mapping\|patch> path=<路径> verdict=<ok\|unproven\|mismatch>` | 一张表一行；`unproven` 是「产品会收下，但至少一维没写、或这一维没有期望值可比」（不许读成通过） |
| `fingerprint table=<路径> dimension=<维度> state=<match\|mismatch\|absent> expected=<期望> actual=<实际>` | 索引表三条轴（`format` / `generator.class.sha256` / `source.minecraft.version`）；映射表一条（`content.sha256`）；补丁阶段只列它记了什么 |
| `refusal <原样拒绝记录>` | 只在有 mismatch 时出现，码取该类表登记的那个（索引 `HOST_INDEX_PROVENANCE_MISMATCH`，映射 `MAPPING_TABLE_SHA_MISMATCH`） |
| `verify-tables tables=<N> ok=<N> unproven=<N> mismatch=<N>` | 末行汇总；三栏分开印，不许合成一个「通过数」 |

路径不存在 → 退出码 `2`，**不印汇总行**（零张表的汇总和「全部通过」长得一模一样）。

`--forge-jar <path>` 与 `--verify-tables` 同时用：补丁阶段的 `source.forge.jar.sha256` 只有拿到那只 jar 才有
期望值可比；不给时那一维印 `state=absent`、该表记 `unproven`。
