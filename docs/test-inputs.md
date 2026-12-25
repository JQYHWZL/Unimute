# 两条被跳过的测试输入怎么摆到位

2026-12-26 记。两条用例的门票是仓库外的输入，缺了它们只是跳过，不会红：

| 用例 | 缺的输入 | 从哪来 |
| --- | --- | --- |
| `EntrypointArgumentPreflightTest#singleSideModClassIsNotAnEntrypointAmbiguity` | `balm-neoforge-1.21.1-21.0.67.jar` | 1.21.1 测试族语料（见下），放进 `UNIMUTE_MC_CORPUS_1_21_1` 指向的目录 |
| `FetchedTablesStayOutOfTheShippedDirectoryTest#generatedTableIsReadableThroughItsExplicitPath` | `build/fetched-tables/manifest.json`（及同目录的 `1.20.1-mojmap-fbf042a3.tsv.gz`） | 本仓 `scripts/fetch-mojang-inputs.sh` 按钉住的 Mojang 源现场重算，或复用本机已算好的缓存 |

两条都**不需要** `D:/Minecraft/**` 的任何文件。

## 一、`build/fetched-tables/`（Mojang 派生表）

- **来源**：不是可下载文件，是本仓 `tools/version-table/gen.py` 按 `tools/version-table/sources.json` 里钉住的
  URL / sha1 现场算出来的派生表；sha256 与字节数登记在 `scripts/mojang-inputs.tsv`。
  输出目录固定为 `build/fetched-tables/`（不是 `libs/version-tables/`，那里只放随仓表与「声明 absent」的清单）。
- **现场重算**（仓库根，需要网络）：

  ```bash
  bash scripts/fetch-mojang-inputs.sh --require 1.20.1/mojmap
  ```

  末行 `MOJANG_INPUTS ok … out-dir=build/fetched-tables manifest=scripts/mojang-inputs.tsv`；
  每张表打印 `MOJANG_INPUT path=… state=built sha256=… bytes=…`。`--check` 只核盘上已有文件，不联网。
- **本机已有可复用的缓存**：`~/.capy/work/fetched-tables-bak/`（2026-12-18 生成）。
  其中 `1.20.1-mojmap-fbf042a3.tsv.gz` 的 sha256 为
  `cdb5265cc2f520f82d5137d249a45e101ece9d0ffa14af7b1fe1eae160258c33`，与 `scripts/mojang-inputs.tsv` 第 54 行登记值一致，
  所以直接复制即可，无需联网：

  ```bash
  mkdir -p build/fetched-tables && cp -r ~/.capy/work/fetched-tables-bak/. build/fetched-tables/
  ```

- **注意**：`build/` 是临时物（按组织规则构建完会清），`clean` 之后这两条命令要重新跑一次；
  用例里读的是 `build/fetched-tables/manifest.json`，manifest 不在就跳过。

## 二、1.21.1 测试族语料：`UNIMUTE_MC_CORPUS_1_21_1`

- **读取口径**：`src/test/java/dev/unimute/corpus/RealCorpus.java` 的 `has1211()` 只认环境变量
  `UNIMUTE_MC_CORPUS_1_21_1` 指向的目录（目录不在等于整族带 `CORPUS_ABSENT` 痕迹跳过）。
  用它之前把环境变量指到装有 jar 的目录：

  ```bash
  export UNIMUTE_MC_CORPUS_1_21_1="$HOME/.capy/work/corpus1211"
  ```

- **清单**：`scripts/corpus-1211-tests.tsv`，13 件，每件钉了 Modrinth 版本 URL、sha512、sha256、字节数。
  前 8 件是 `RealArtifactTest#orderedArtifacts` 钉住 sha256 的（`RealArtifactTest` / `RealArtifactTraceTest`
  逐件核 sha256）；后 5 件是 `ForgeRealArtifactTest#s2MetadataTargetArtifactsNoLongerRefusedForMetadata`
  按文件名点名的。文件**平铺**在语料目录里（`RealArtifactTest#realArtifacts` 用 `corpus.resolve(name)` 直接查）。
  它**不是** `scripts/corpus-1211.tsv`：那张是 `scripts/mod-matrix.sh` 的 1.21.1 随机抽样清单（37 件、按 group
  分子目录），里面没有 `balm-neoforge-1.21.1-21.0.67.jar`（只有 `balm-fabric-1.21.1-21.0.68.jar`）。
- **取件脚本**（默认落 `~/.capy/work/corpus1211`，逐件核 sha512 + sha256 + 字节数）：

  ```bash
  bash scripts/fetch-1211-test-corpus.sh               # 下载缺的，已在且哈希对就 cached
  bash scripts/fetch-1211-test-corpus.sh --check       # 只核盘上已有文件，不联网；缺件逐件点名，退出 3
  bash scripts/fetch-1211-test-corpus.sh --into <目录> # 换落点
  ```

  输出末行 `MC_CORPUS_1211 ok count=13 path=… export=UNIMUTE_MC_CORPUS_1_21_1=…`；
  缺件/坏件为 `MC_CORPUS_1211_FAILED kind=missing|hash missing=<文件名列表> …`（退出 3）。
- **只做单条验证时**（`UNIMUTE_MC_CORPUS_1_21_1` 指向只有 balm 的目录也可以，但整族测试会报缺件）：

  ```bash
  UNIMUTE_MC_CORPUS_1_21_1="$HOME/.capy/work/corpus1211" ./gradlew test \
    --tests "dev.unimute.preflight.EntrypointArgumentPreflightTest.singleSideModClassIsNotAnEntrypointAmbiguity"
  ```

- **陷阱**：把 `UNIMUTE_MC_CORPUS_1_21_1` 指向**只有一部分件**的目录，整族 1.21.1 用例会从「带痕迹跳过」变成
  「缺件失败」——`RealArtifactTest#realArtifacts` 会直接把 `missing=[…]` 抛出来。想跑整族就先用取件脚本
  把 13 件凑齐；只想验一条就只跑那一条。
- **实测读数（2026-12-26）**：13 件的 sha256 与 `RealArtifactTest` 钉的 8 个值逐个一致（含
  `balm-neoforge-1.21.1-21.0.67.jar` = `eaae887582a67a02f55a970ec2d7353f1886a99924ed6144aa4d898266606c34`）；
  定向跑 `singleSideModClassIsNotAnEntrypointAmbiguity` 与 `FetchedTablesStayOutOfTheShippedDirectoryTest`
  全部 PASSED。
