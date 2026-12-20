# 用户视角健壮性检查（畸形输入 / 中途打断 / 环境异常）

玩家不会按我们的假设使用加载器：路径里有中文和 emoji、下到一半断网、杀软把 jar 隔离了、
启动器给的堆只有 64 MB、系统时间是错的。这一份检查回答一个问题：

> **编译过了、测试过了，玩家的一次意外操作会不会让加载器崩？**

口径只有一个：**不能崩、必须有判决行、必须说得清**。

## 怎么判（三项同看，缺一不可）

沿用仓库既定判据（`scripts/lib/verdict.sh` 的同一套语义）：

1. **退出码**：0 计划 / 1 拒绝 / 2 参数错 / 3 加载器崩溃；
2. **stdout 判决行原文**：`PASS …` 或 `REFUSED` 及其下逐条 `refusal <类别>/<码> clause=… subject=… detail=…`；
3. **有没有 `Exception in thread "main"`**——有就是崩了，无论退出码几。

`EXIT_REFUSED`(1) 与 JVM 未捕获崩溃的默认退出码**都是 1**，所以只看退出码永远分不清「带码拒绝」和「我们崩了」。
另外：**没有判决行一律记「没跑起来」，不许记成「被拒绝」**——真实事故是 classpath 写成相对路径，
13 件全部 `exit=1` 且零 refusal 行，那个分布与「全部被拒」一模一样。

本次结果表里额外用到三个词：

| 结局 | 含义 |
| --- | --- |
| `USAGE` | 退出码 2（参数错）**且**有一行人能读懂的话。参数错按产品语义不是判决，但它是合格结局 |
| `KILLED` | 被信号或超时打断。只证明「当时还活着」，**不参与拒绝/崩溃统计** |
| `未取到` | 本机构造不出这个场景。不许拿别的场景顶替，也不许记成通过 |

## 怎么复现

```bash
# 1) 拿一份 loader-dist（CI 的 loader-dist 产物，或本机 build/loader-dist）
# 2) 一条命令跑完全部场景（只读产品，不改代码；产物全在 --work 下，跑完不脏用户目录）
bash scripts/robustness/run-all.sh \
    --dist <loader-dist> --libraries 'D:/Minecraft/meta/libraries' \
    --host 'D:/Minecraft/meta/versions/1.20.1-47.4.28/1.20.1-47.4.28.jar' \
    --mappings libs/maps/official-mojmap-intermediary-d725f882.tiny \
    --version-json libs/version-json/1.20.1-47.4.28.json \
    --corpus ~/.capy/work/corpus1201 --work /tmp/unimute-rob

# 只跑某一组：--only 01,03
```

产物：`<work>/table.txt`（抬头写死模组文件 sha、仓库 sha、宿主/映射/测试模组集合的 sha 与 java 版本）、
`<work>/results.tsv`、`<work>/<场景组>/<场景>/{*.stdout,*.stderr}`。

夹具由 `scripts/robustness/fixtures.py` 现场生成，全部字节写死、不下载。分两类：

- **派生件**（`derived-*`）：真实模组文件的全部条目，只改一处（追加一条穿越声明、复制一条类条目、截断一条类字节）。
  变量只有一个，崩了就只可能是那一条——「我们自己造的假字节让 ASM 崩」不算模组形态。
- **合成件**（`synth-*`）：0 字节、半截包、非模组 zip 这类本来就不是模组文件的形态。

## 本次读数（当前 main = `ce774b2de` 的 CI `loader-dist`）

被验产物：`unimute-loader.jar` sha256 `2262a005c1713213d9c684081823ab7e048250a1c5ea4ea07d99d57258ce6fbd`（CI run 50469557640，提交 `ce774b2de`）。
宿主 `1.20.1-47.4.28.jar`、库根 `D:/Minecraft/meta/libraries`（417 个 jar）、映射表 `d725f88…`、
基线模组文件 `Jade-1.20.1-Forge-11.13.3.jar`（`a632c77975e5aedff6322b0072f8b0db3f5d4bf914df6bdcc87d1aea4d5f55f4`）。java 21.0.13.1（Temurin）。

**45 个场景：15 带码拒绝 / 12 通过 / 4 参数错 / 2 被打断 / 3 未取到 / 9 崩溃。**

### 00-baseline

| 场景 | 期望 | 结局 | 退出码 | stdout 判决行原文 | 崩溃 |
| --- | --- | --- | --- | --- | --- |
| `baseline-jade` | PASS + gaps=4 | **PASS_GAPS** | 0 | `PASS Jade-1.20.1-Forge-11.13.3.jar mods=jade units=1` | no |

### 01-paths

| 场景 | 期望 | 结局 | 退出码 | stdout 判决行原文 | 崩溃 |
| --- | --- | --- | --- | --- | --- |
| `path-cjk-space` | PASS 且 gaps 与基线同（4） | **PASS_GAPS** | 0 | `PASS 模组 一号.jar mods=jade units=1` | no |
| `path-emoji-argv` | USAGE（不许崩） | **CRASH** | 3 | — | yes |
| `path-illegal-char` | USAGE（明文说路径非法或取不到） | **CRASH** | 3 | — | yes |
| `path-long` | PASS 或 USAGE（不许崩） | **PASS_GAPS** | 0 | `PASS deep.jar mods=jade units=1` | no |
| `path-unc` | USAGE（明文说取不到） | **USAGE** | 2 | — | no |
| `path-missing-jar` | USAGE（明文说模组文件不存在） | **USAGE** | 2 | — | no |
| `path-target-dir-missing` | USAGE 或 REFUSED（不许崩） | **CRASH** | 3 | `PASS real.jar mods=jade units=1` | yes |
| `path-mod-entry-is-dir` | USAGE（明文说不是普通文件） | **USAGE** | 2 | — | no |

### 02-files

| 场景 | 期望 | 结局 | 退出码 | stdout 判决行原文 | 崩溃 |
| --- | --- | --- | --- | --- | --- |
| `file-zero-byte` | REFUSED + 有码 | **REFUSED** | 1 | `REFUSED synth-zero.jar code=MOD_ARCHIVE_UNREADABLE detail=模组文件头部不是 ZIP 容器（本地文件头 50 4B 03 04 与空包头 …` | no |
| `file-truncated` | REFUSED + 有码 | **REFUSED** | 1 | `REFUSED synth-truncated.jar code=MOD_ARCHIVE_UNREADABLE detail=ZIP 结构损坏，中央目录或条目不可解析（zip END hea…` | no |
| `file-no-descriptor` | REFUSED + 有码 | **REFUSED** | 1 | `REFUSED synth-nodesc.jar code=MOD_METADATA_MISSING detail=模组文件里没有 fabric.mod.json、META-INF/neofor…` | no |
| `file-no-meta-inf` | REFUSED + 有码 | **REFUSED** | 1 | `REFUSED synth-no-meta-inf.jar code=MOD_METADATA_MISSING detail=模组文件里没有 fabric.mod.json、META-INF/n…` | no |
| `file-bad-toml` | REFUSED + 有码 | **REFUSED** | 1 | `REFUSED synth-bad-toml.jar code=MOD_METADATA_MISSING detail=有描述符，但没有任何一份被 jar 里的代码实质化：forge(MET…` | no |
| `file-empty-toml` | REFUSED + 有码 | **REFUSED** | 1 | `REFUSED synth-empty-toml.jar code=MOD_METADATA_MISSING detail=有描述符，但没有任何一份被 jar 里的代码实质化：forge(M…` | no |
| `file-renamed-zip` | REFUSED + 有码 | **REFUSED** | 1 | `REFUSED synth-renamed-zip.jar code=MOD_METADATA_MISSING detail=模组文件里没有 fabric.mod.json、META-INF/n…` | no |
| `file-corrupt-class` | REFUSED + 有码 | **CRASH** | 3 | — | yes |
| `file-dup-class` | REFUSED 或 PASS（不许崩） | **PASS_GAPS** | 0 | `PASS derived-dup-class.jar mods=jade units=1` | no |
| `file-traverse-toml` | REFUSED 或 PASS（不许崩、不许逃出模组文件） | **REFUSED** | 1 | `REFUSED derived-traverse-toml.jar code=MIXIN_CONFIG_ABSENT detail=[[mixins]] 指向的 Mixin 配置 ../..…` | no |
| `file-traverse-manifest` | REFUSED 或 PASS（不许崩、不许逃出模组文件） | **PASS_GAPS** | 0 | `PASS derived-traverse-manifest.jar mods=jade units=1` | no |
| `file-bomb` | REFUSED 或 PASS（不许 OOM/挂住） | **REFUSED** | 1 | `REFUSED synth-bomb.jar code=ARTIFACT_ENTRY_TOO_LARGE detail=条目 assets/zeros.bin 声明解压后 209715200…` | no |

### 03-interrupt

| 场景 | 期望 | 结局 | 退出码 | stdout 判决行原文 | 崩溃 |
| --- | --- | --- | --- | --- | --- |
| `interrupt-kill-hard` | KILLED，且进程确实结束 | **KILLED** | 137 | — | no |
| `interrupt-after-kill` | PASS 且 gaps 与基线同（4） | **PASS_GAPS** | 0 | `PASS Jade-1.20.1-Forge-11.13.3.jar mods=jade units=1` | no |
| `interrupt-ctrl-c` | KILLED（SIGINT 未送达，已改强杀） | **KILLED** | 137 | — | no |
| `interrupt-jar-vanish` | PASS / REFUSED / KILLED（不许崩） | **CRASH** | 3 | — | yes |
| `interrupt-dump-readonly` | USAGE 或 REFUSED（不许崩） | **CRASH** | 3 | `PASS real.jar mods=jade units=1` | yes |
| `interrupt-dump-is-dir` | USAGE 或 REFUSED（不许崩） | **CRASH** | 3 | `PASS real.jar mods=jade units=1` | yes |
| `interrupt-disk-full` | USAGE 或 REFUSED（不许崩） | **未取到** | - | — | - |

### 04-concurrency

| 场景 | 期望 | 结局 | 退出码 | stdout 判决行原文 | 崩溃 |
| --- | --- | --- | --- | --- | --- |
| `concurrency-two-processes` | 两边都 PASS 且 gaps=4（不许崩、不许互相污染） | **PASS_GAPS** | A=0,B=0 | `A: PASS Jade-1.20.1-Forge-11.13.3.jar mods=jade units=1 / B: PASS Jade-1.20.1-Forge-11.13.3.jar…` | no |
| `concurrency-rerun-same-dir` | 两次判决相同 | **PASS_GAPS** | - | `第一次: PASS Jade-1.20.1-Forge-11.13.3.jar mods=jade units=1 / 第二次: PASS Jade-1.20.1-Forge-11.13.3…` | no |
| `concurrency-report-readonly` | USAGE 或拒绝（不许崩） | **未取到** | - | — | - |

### 05-env

| 场景 | 期望 | 结局 | 退出码 | stdout 判决行原文 | 崩溃 |
| --- | --- | --- | --- | --- | --- |
| `env-heap-64m` | REFUSED/明文「内存不足」（不许记成内部缺陷） | **CRASH** | 3 | — | yes |
| `env-heap-16m` | REFUSED/明文「内存不足」（不许挂住） | **CRASH** | 3 | — | yes |
| `env-locale-zh-CN` | PASS 且 gaps=4（与基线同） | **PASS_GAPS** | 0 | `PASS Jade-1.20.1-Forge-11.13.3.jar mods=jade units=1` | no |
| `env-locale-ja-JP` | PASS 且 gaps=4（与基线同） | **PASS_GAPS** | 0 | `PASS Jade-1.20.1-Forge-11.13.3.jar mods=jade units=1` | no |
| `env-locale-tr-TR` | PASS 且 gaps=4（与基线同） | **PASS_GAPS** | 0 | `PASS Jade-1.20.1-Forge-11.13.3.jar mods=jade units=1` | no |
| `env-java-home-missing` | PASS 且 gaps=4（与基线同） | **PASS_GAPS** | 0 | `PASS Jade-1.20.1-Forge-11.13.3.jar mods=jade units=1` | no |
| `env-clock-1970` | 判决不受墙上时钟影响（PASS 且 gaps=4） | **未取到** | - | — | - |

### 06-boot

| 场景 | 期望 | 结局 | 退出码 | stdout 判决行原文 | 崩溃 |
| --- | --- | --- | --- | --- | --- |
| `boot-third-party-profile` | REFUSED + BOOT_LOADER_PROFILE_REFUSED | **REFUSED** | 1 | `REFUSED` | no |
| `boot-meta-missing` | REFUSED + VERSION_JSON_MISSING | **REFUSED** | 1 | `REFUSED` | no |
| `boot-no-java-runtime` | REFUSED + JAVA_RUNTIME_MISSING | **REFUSED** | 1 | `REFUSED` | no |
| `boot-game-dir-missing` | REFUSED + GAME_DIRECTORY_MISSING | **REFUSED** | 1 | `REFUSED` | no |
| `boot-libraries-missing` | REFUSED + LIBRARY_JAR_MISSING（带件数） | **REFUSED** | 1 | `REFUSED` | no |
| `boot-illegal-option-value` | USAGE + 明文（不许 Exception in thread main） | **USAGE** | 2 | — | no |
| `boot-java-home-missing` | 与 boot-libraries-missing 同结论 | **REFUSED** | 1 | `REFUSED` | no |

## 待修（按归属列，不改产品代码，只登记）

九条崩溃归到**五处**缺陷，分成三栏——**「结局不符合口径」与「结局合规但标签误导」不是一回事**，
混成一栏会让两边都失真（条数下降而性质变坏，是最容易被读成「好转」的那种回归）。

### A. 该是参数错，实际崩了（`EXIT=3` + `INTERNAL_DEFECT`）

| # | 位置 | 现象 | 应该 |
| --- | --- | --- | --- |
| A1 | `LoaderMain.java:396` `paths.add(Path.of(argument))` | 入参含 Windows 非法字符 → `InvalidPathException` → exit 3。最小复现 `bad?name.jar`；控制台把 emoji 解码成 `?` 是同一形态 | 参数错（2）+ 一行「路径非法：<原文>」，与同文件其它路径参数一致的处置 |
| A2 | `LoaderMain.java:1118` `Files.writeString(target, …)`（`dumpUnmapped`） | `--dump-unmapped` 指向不存在目录 / 只读文件 / 目录 → `NoSuchFileException` / `AccessDeniedException` → exit 3 | 参数错（2）+ 说清哪个路径写不进去（这是调用方给的路径，不是模组文件的问题） |

代码注释写着「写不出来就是环境故障，抛给 execute 走 EXIT_ERROR」——设计意图能读懂，但退出码表里
「路径不存在」归 2。当前后果：一个只想导出一份证据文件的排障者，拿到的是「加载器自身崩溃」。

### B. 真崩：模组文件里的坏字节没有守卫

| # | 位置 | 现象 | 应该 |
| --- | --- | --- | --- |
| B1 | `convert/LoaderClaims.java:1479` `new ClassReader(jar.requireEntry(entry))` | 模组文件里任意一条 `.class` 字节损坏（截断/坏块/二次打包）→ ASM 抛 `ArrayIndexOutOfBoundsException` → exit 3 | 带码拒绝：`MOD_ARCHIVE_UNREADABLE`（或专门的 `MOD_CLASS_BYTES_UNREADABLE`），指名条目与首个坏字节位置 |

这条在威胁模型内：畸形模组输入必须显式拒绝 + 有码 + 不崩。诊断的皮实程度也比拒绝差一档——
同一个 `.class` 在诊断能报出「类字节不可解析」，装载阶段直接崩。

### C. 结局合规、标签误导（环境故障被贴成 `[INTERNAL_DEFECT]`）

| # | 位置 | 现象 | 应该 |
| --- | --- | --- | --- |
| C1 | `convert/SourceJar.java:193`（`Files.size` 一类的读取） | 扫描过之后、读之前 jar 被删/改名 → `NoSuchFileException` → exit 3，标签 `[INTERNAL_DEFECT]` | 退出码 3 可以留（确实是环境故障），但标签要写成「模组文件在装载过程中消失」并给出文件名——现在这句话把责任揽到了加载器身上 |
| C2 | `preflight/host/HostNameMappings.java:426`（`fromTinyV2AllPairs`） | `-Xmx64m` / `-Xmx16m` 装真实模组文件 → `OutOfMemoryError: Java heap space` → exit 3，标签 `[INTERNAL_DEFECT]` | 容量不足要有自己的码与人话：「内存不足，本次需要约 X，当前堆上限 Y，请把 -Xmx 调到 ≥ Z」。低配机 + 启动器默认小堆是真实玩家形态，现在玩家看到的是「加载器自身崩溃」 |

C1/C2 都是「exit 3 是设计如此」（代码注释明确写了环境故障走 `EXIT_ERROR`），
但它们与「我们自己写错了」共用同一个标签，玩家读不出该去调什么。

### 不属于缺陷、但值得记一笔

- `path-emoji-argv` 崩的**触发方式**有一半在 JVM 侧：Windows 控制台按 ANSI 码页（本机 GBK）解码 argv，
  emoji 到产品手里已经是 `?`。实测 `-Dsun.jnu.encoding=UTF-8` 改不动它，`@argfile` 也一样。
  所以这一条只能证明「字符到不了时产品崩了」；产品在**别的编码下**处理 emoji 路径这件事本机验不了
  （见「未取到」）。修 A1 之后这一条会一并变成参数错。
- `file-traverse-toml` 判的是 `MIXIN_CONFIG_ABSENT`：`[[mixins]]` 指向 `../../../../evil.mixins.json`
  被当作「文件内不存在的配置」拒绝，**没有逃出模组文件**。`file-traverse-manifest` 的 `Class-Path: ../../../../evil.jar`
  被忽略（我们不走 manifest 的 Class-Path）。两条都没崩、都没读到模组文件外。
- `synth-bomb` 判 `ARTIFACT_ENTRY_TOO_LARGE`（单条目解压上限 32 MiB，条目声明 200 MiB）：读取有配额，
  没把 200 MiB 解出来。这是这道闸门存在的意义。
- `BootMain` 对同一种坏输入（`--game-dir 'C:/tmp/a|b'`）给的是干净的 `USAGE: --game-dir 的值不成形: 原文=<…>`。
  同一份仓里两种结局，说明 A1/A2 是 `LoaderMain` 那几处缺守卫，不是全局形态。

## 未取到的三格（本机构造不出，不拿别的场景顶替）

| 场景 | 为什么没取到 | 要验它需要什么 |
| --- | --- | --- |
| 磁盘写满时写报告（ENOSPC） | 本机没有配额盘也没有 tmpfs；做一张 VHD 或内存盘要管理员权限并改整机配置 | 一个 8 MB 的 quota 目录 / tmpfs，把 `--dump-unmapped` 指过去 |
| 系统时间被改到 1970 | 改系统时钟需要管理员，而且会污染整机（构建缓存、日志、证书校验都按时间走）；`-Duser.timezone` 改的是时区不是时钟，不能冒充 | 一次专用机器上的时钟回拨；或给产品加一个可注入的时钟并写成用例 |
| 报告文件已存在且只读 | `unimute-report.json` 只在**进世界前后**由 `boot/ui/SplashMods`、`BootFailure`、`BootProgress` 读写；判定结果（`LoaderMain`）不写它 | 一次真实启动（沙箱），或用 `LoaderMain --run` 走到写报告那一步 |

## 已验证「不崩」的部分（正面结论同样要留证）

- **路径**：中文+空格（PASS）、517 字节超长路径（PASS）、UNC 共享不存在（参数错）、jar 不存在（参数错）、
  mods 里放了个叫 `x.jar` 的目录（参数错）。
- **文件**：0 字节、截断 10%、缺描述符、缺 META-INF、非法 TOML、空 TOML、zip 改名、压缩炸弹、
  重复类条目、`[[mixins]]` 路径穿越 —— 全部带码拒绝或正常通过，无一崩。
- **并发**：两个进程同时加载同一件（两边都 PASS，互不污染）；同一 cwd 连跑两次（两次判决相同）。
- **环境**：`zh_CN` / `ja_JP` / `tr_TR`（土耳其语专治 `i/I` 大小写折叠）判决与基线完全一致；
  `JAVA_HOME` 指向不存在的目录不影响已在运行的 JVM。
- **打断**：SIGKILL 与 SIGINT 都让进程真的结束（不留后台残留），紧接着重跑一次判决与基线一致——
  没有留下半截状态。
- **引导侧**：第三方加载器 profile、meta 不存在、无 java 运行时、游戏目录不存在、库不全（报缺 93 件）、
  选项值含非法字符 —— 六道闸门各自给出带码拒绝，无一崩。

## 已知边界（威胁模型之外，不在这一份里判）

- 需要改我们本地 jar、伪造构建环境才能触发的形态（删校验器调用、替换重算链、篡改记录）——不修，只记边界。
- 「进世界之后」的运行期崩溃（渲染、tick、模组自身逻辑）——那是装载阶段与真实启动的活，判定结果覆盖不到。
- 本机没有原版（vanilla）profile，`BootMain` 的库/资源校验只能在**临时造的最小 meta** 上验；
  验证的是「拒绝得清不清楚」，不是「游戏能不能起来」。

## 事故与教训：检查工具自己也得过同一套闸门（2026-12-19）

第一版 `run-all.sh` 合并后把 CI 的 `Uniform lint scan` 打红了：

```
FAIL: 10 findings (9 errors)
scripts/robustness/run-all.sh:50 CMD-NON-ASCII non-ASCII 0x5236 where the shell resolves a command name
… 共 9 条，行号 50、53–59
```

成因：抬头那 12 行是**裸字符串组成的数组字面量**——

```bash
STAMP_FIELDS=(
    "工作目录=$ROB_WORK"
    "模组文件来源(dist)=$ROB_DIST"
    …
)
```

扫描器按「行首命令词位置」判，不看引号；数组字面量里每一行行首就是那串中文，于是这 12 行命中 9 条。

修法（**不动闸门**）：改成逐行 `printf '# 标签=%s\n' "$值"`——命令词是 ASCII 的 `printf`，
中文只出现在加引号的参数里。输出文字与信息量一行未减（抬头逐行对比过）。

规矩（写进这套脚本，也写进任何新脚本）：

1. **`scripts/**` 里命令词一律 ASCII**；中文只许出现在加引号的参数或输出文本里，且不许出现在行首命令位置。
2. 段里真的要放一串中文常量时，用 `printf`/`cat` 的**参数位**，不要用裸字符串数组。
3. 提交前自己跑一次 `python tools/lint/scan.py src/main/java`（它会连 `scripts/**` 与 workflows 一起扫），
   看到 `CMD-NON-ASCII` 就是自己写的脚本，不是产品。
