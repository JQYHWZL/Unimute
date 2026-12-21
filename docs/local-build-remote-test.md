# 本机构建 → 云端沙箱测试：钉死 JDK、sha 可复现、校验闸门

这条路的目的是把两件事分开：**构建在本机做**（增量构建比云端快），**验证在云端做**（干净、可重复、不占本机内存）。
它曾经失败过一次，失败原因不是脚本写错，而是一个没人钉住的变量。

## 为什么曾经不通

实测过一次：本机 JDK 25 与云端 Temurin 21 编出的 class 字节不同 → 同一份源码两台机器 sha256 不一致 →
云端一比就红，于是结论是「本机包不可复现、不能当测试输入」。

另外两处不钉住也必然不同：`jar` 的条目顺序取自目录遍历顺序（NTFS 与 ext4 给的不是同一个序），
条目时间戳默认取打包时刻、`jar --date` 读的是**本地时区**。

所以这条路的成立条件只有三条，缺一条都不算成立：

1. **JDK 同一版**：唯一来源 [`scripts/dist-jdk-pin.txt`](../scripts/dist-jdk-pin.txt)，比对的是完整版本串
   （`javac 21.0.13.1`），不是「大版本是 21」——补丁版本也是变量。
2. **打包规范化**：[`scripts/dist-canonical/CanonicalJar.java`](../scripts/dist-canonical/CanonicalJar.java)
   把条目排序、时间戳统一成 UTC 的 `SOURCE_DATE_EPOCH`、一律 STORED（不压缩，避免 zlib 实现差异）。
   「同内容」因此才等于「同字节」。
3. **进测试之前先比字节**：云端 `repro` 作业用同一 commit 从源码编一次，与本机包逐字节比；
   **红了就不许跑测试**（不是「跑完再看一眼」）。

## 一次完整流程（四条命令）

```bash
# 0. 工作树必须干净：脏树上打出来的包说不了「对应哪个 sha」
git status --short

# 1. 本机出包（只编主源集，不跑测试；走 ~/.capy/work/unimute-build.sh 的串行锁）
UNIMUTE_DIST_JAVA_HOME=C:/unimute-tools/jdk21/current bash scripts/dist-local.sh
# 成功行：DIST_LOCAL_OK head=<sha> javac=javac 21.0.13.1 jar_sha256=<sha256> jar_bytes=<n> out=build/release

# 2. 上传到 CI 专用 pre-release（tag 只许 ci-dist*，不占用户可见版本号）
bash scripts/dist-upload.sh --manifest build/release/build-manifest.json --dir build/release
# 打印两行给人复制：
#   DIST_UPLOAD_OK tag=ci-dist asset=… sha256=… url=…
#   DIST_UPLOAD_ARGS dist_url=release:ci-dist/… dist_sha256=…

# 3. 云端只测不编（先取包校验、再 repro 闸门、再跑 45 件装载面）
gh workflow run dist-remote-test.yml --ref main \
  -f dist_url=release:ci-dist/<asset> -f dist_sha256=<tarball sha256>

# 4. 看判决
gh run watch --exit-status
gh run view --log | grep -E 'DIST_FETCH_OK|DIST_PAYLOAD|DIST_REPRO|LOAD_SIDE '
```

## 云端四个作业，依赖是闸门不是顺序

| 作业 | 做什么 | 红了的含义 |
| --- | --- | --- |
| `fetch-dist` | 取包、**自己重算 sha256** 比对、核形态（是 jar、有 `LoaderMain`）、核载荷三处一致（清单声明的 jar sha / release 里的 jar / dist 里的 jar） | 这份包不可信，下面**根本不会启动** |
| `repro` | 同一 commit 从源码编一次，与包逐字节比 | **本机包不能用于测试**；`load-surface` 不跑 |
| `load-surface` | 只用包里的 dist 跑 45 件装载面，**本作业里没有一条 gradle 命令** | 读数（按件判决） |
| `load-surface` 的 batch 步 | 45 件一个 JVM、一次装配（`-f load_batch=true`） | 另一面读数，不与逐件面合成一个数 |

## 失败路径都带码，且不留旧包

「不许静默跑旧包」是结构保证，不是纪律要求：

- `dist-fetch.sh` 在下载**之前**先删掉同名旧文件，失败时把刚下的文件也删掉；
  没有文件就没有输入，下游拿不到「上一轮那份」。
- `DIST_ASSET_MISSING`：release 在、资产不在（上传那一步没落地）。
- `DIST_DIGEST_MISMATCH`：字节不对（传输坏了，或这份不是那次打的那份）。
- `DIST_SHAPE_INVALID`：字节对得上声明，但不是能跑的东西（不是 jar / 没有 `LoaderMain`）。
- `DIST_PAYLOAD_INCONSISTENT`：外层 tar.gz 对、里面那份 jar 与清单不符。
- `DIST_JDK_MISMATCH`：云端 runner 的 `javac` 不再是钉住那一版。**这条红了先决定跟不跟**，
  不能让比对结果自己漂。
- 上传侧：`DIST_UPLOAD_FAILED kind=tag-refused|head-mismatch|checksums|upload|readback`。
  `readback` 是传完之后把资产重新下载回来比字节——「推上去了」与「远端是这份字节」是两件事。

## 判据（缺一不可）

1. 一次真实贯通：本机出包 → 上传 → 云端下载校验 → 45 件装载面 → 判决行；
2. 本机包与云端源码构建的 **sha256 相同**（`DIST_REPRO identical=yes`，两边 sha 都贴出来）；
3. 失败路径各一条：上传失败、资产缺失、sha 不符，各自带码拒。

## 已知边界

- 载荷用的 `tar.gz` **不要求逐字节可复现**：它是传输信封，证据是里面的 `unimute-loader.jar` 与清单。
  同一个 commit 重传一次会得到不同的信封 sha，两次都能用。
- `dist-local.sh` 不跑测试是分工，不是省略：测试在 `dist-remote-test.yml` 的 `load-surface`。
  本机要跑测试仍然走 `bash ~/.capy/work/unimute-build.sh <worktree> --clean`。
- 规范化把压缩关掉了（STORED），所以 CI 通道里的 jar 比正式发行件大。它**不是**给玩家下载的包：
  真正的发行件走 `v<version>` tag 与 `dist-release` 作业。

## 一次只允许一个 JVM（2026-12-21 主导者定）

这台设备 16 GB，实测过同时 10+ 个 java 就把整机打到 OOM，用户手动结束进程时「JVM 被外部杀掉」
在日志里会伪装成一句产品失败——本通道实测过一次：表格打包那一步的 JVM 被杀，`loader-dist.sh` 报
`LOADER_DIST_FAILED kind=tables-build`，而「原因见上面那一行」那一行根本不存在（进程没有机会说话）。

所以 `dist-local.sh` 在构建前会数一遍 `java` 进程，`>0` 就拒（`DIST_LOCAL_FAILED kind=java-busy`），
除非显式 `UNIMUTE_ALLOW_CONCURRENT_JAVA=1`。判据是「数到才拒」：`ps -W` 拿不到进程表时记 0 并继续，
把「查不到」当成「忙」会把正常构建一起挡掉。

失败时脚本会把日志的最后 15 行直接打在判决行下面（`DIST_LOCAL_FAILED_TAIL`）——
「完整输出在某文件」这种话在本仓骗过人一次，那次那个文件已经被 `--clean` 连根拔掉了。

## 本机验证到哪一步（2026-12-21，诚实记账）

已经实测过的：

| 判据 | 证据 |
| --- | --- |
| 规范化 jar 真的把「同内容」压成「同字节」 | `CANONICAL_PACK entries=3561 bytes=41606136 method=stored sha256=35a413c1…`；自测 `DIST_REPRO_SELFTEST ok same_rc=0 diff_rc=3`（两份时间戳不同的同内容包判同，改一个字节判不同） |
| 脏树不许打「对应某个 sha」的包 | `DIST_RELEASE_FAILED kind=dirty-tree`（改脚本后第一次打包被测出来） |
| 取包不带声明 sha 不许取 | `DIST_FETCH_FAILED kind=digest-missing` / `kind=digest-invalid` |
| 资产不在时带码拒，且不留旧包 | `DIST_FETCH_FAILED kind=asset-missing`；同目录预置的旧 `x.tar.gz` 先被删（`cleared_previous=yes`），失败后目录为空 |
| 本机 JDK 与钉死值一致才允许构建 | `DIST_JDK pinned=yes home=… javac=javac 21.0.13.1` |

**还没验证的（待统一构建那一发）**：本机出包 → 上传 `ci-dist` → 云端 `fetch-dist` 校验 →
`repro` 逐字节比 → 45 件装载面读数。卡点不是脚本，是机器：全量 `classes` 构建被单 JVM 政策暂停。
起跑命令就是上面「一次完整流程」那四条，不需要额外准备。
| 取包成功路径（真 sha、真 jar） | `DIST_FETCH_OK sha256=7019e597… bytes=13499585`（对着 13.5 MB 的真实 loader jar，形态判据也过了） |
| sha 不符时删文件、不留给下游 | `DIST_FETCH_FAILED kind=digest-mismatch expected=000… actual=7019e597…`（同目录里上一轮那份先被 `cleared_previous=yes` 删掉，失败后目录为空） |
