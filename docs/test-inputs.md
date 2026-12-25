# 两条被跳过的测试输入怎么摆到位

2026-12-26 记。两条用例的门票是仓库外的输入，缺了它们只是跳过，不会红：

| 用例 | 缺的输入 | 从哪来 |
| --- | --- | --- |
| `EntrypointArgumentPreflightTest#singleSideModClassIsNotAnEntrypointAmbiguity` | `balm-neoforge-1.21.1-21.0.67.jar` | Modrinth 官方 CDN（见下），放进 `UNIMUTE_MC_CORPUS_1_21_1` 指向的目录 |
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

## 二、1.21.1 语料：`UNIMUTE_MC_CORPUS_1_21_1`

- **读取口径**：`src/test/java/dev/unimute/corpus/RealCorpus.java` 的 `has1211()` 只认环境变量
  `UNIMUTE_MC_CORPUS_1_21_1` 指向的目录（目录不在等于整族带 `CORPUS_ABSENT` 痕迹跳过）。
  用它之前把环境变量指到装有 jar 的目录：

  ```bash
  export UNIMUTE_MC_CORPUS_1_21_1="$HOME/.capy/work/corpus1211"
  ```

- **`scripts/corpus-1211.tsv` 不是 1.21.1 用例的取件清单。** 那张 tsv 是 `scripts/mod-matrix.sh`
  的 1.21.1 抽样集，37 件里只有 `balm-fabric-1.21.1-21.0.68.jar`，**没有** `balm-neoforge-1.21.1-21.0.67.jar`；
  所以 `bash scripts/fetch-mc-corpus.sh --into ~/.capy/work/corpus1211 --manifest scripts/corpus-1211.tsv`
  取完以后这条用例仍然缺件（`RealCorpus.requireArtifact` 会红）。
  用例真正钉住的是下面这 8 件（`RealArtifactTest#orderedArtifacts`，文件名→sha256）：

  | 文件名 | sha256 | 来源 |
  | --- | --- | --- |
  | `appleskin-neoforge-mc1.21-3.0.9.jar` | `38b48dd6231341c9f964ce6e42c57ec866c6cc8f72bec938390a59bafb3922df` | Modrinth `EsAfCjCV` |
  | `Jade-1.21.1-NeoForge-15.10.6.jar` | `276f1f65a20d04f536989c4f311949d770b52c440c23c2b904a08860f3c93810` | Modrinth |
  | `jei-1.21.1-neoforge-19.76.1.483.jar` | `84d497eb971c0cc27421dfa98cd4f64a6b8a5d2d9de958efc12b56ce36449762` | Modrinth `u6dRKJwZ` |
  | `balm-neoforge-1.21.1-21.0.67.jar` | `eaae887582a67a02f55a970ec2d7353f1886a99924ed6144aa4d898266606c34` | Modrinth `MBAkmtvl` / version `gMedgtzL` |
  | `cloth-config-15.0.140-neoforge.jar` | `65e722e0d98431a07c45f8bdd8d529a217cc8c175fde1740248bd5c1b4f3c0d4` | Modrinth `9s6osm5g` |
  | `curios-neoforge-9.6.1%2B1.21.1.jar`（文件名里就是字面 `%2B`） | `84188457b9ef22e74113f1856fca7ffeb1195445627bfdf976f2e3006f0f3f5b` | Modrinth `vvuO3ImH` |
  | `ferritecore-7.0.3-fabric.jar` | `98c3ab1d5aab8f14b5d082d3f1a467727fd335f02d124555c94339761c4c18f2` | Modrinth `uXXizFIs` |
  | `ForgeConfigAPIPort-v21.1.6-1.21.1-Forge.jar` | `c83919bbb24e6aeb46df2c3fa79e1ef268b38571b11b20a510307ed58ff701e1` | Modrinth `ohNO6lps` |

  `ForgeRealArtifactTest#s2MetadataTargetArtifactsNoLongerRefusedForMetadata` 另外按文件名点名 5 件
  （不核 sha）：`ImmediatelyFast-Forge-1.6.15+1.21.1.jar`、`jei-1.21.1-forge-19.76.1.483.jar`、
  `xaerominimap-forge-1.21.1-26.6.0.jar`、`entity_model_features-3.3.12-1.21-forge.jar`、
  `entity_texture_features-7.2.7-1.21-forge.jar`，下载直链见 `docs/real-mod-corpus.md` 的 Forge 表。

- **balm 那一件的取法（2026-12-26 实测存在；本机 2026-12-26 前没有任何一份 1.21.1 balm）**：

  ```bash
  mkdir -p ~/.capy/work/corpus1211
  curl -fsSL -o ~/.capy/work/corpus1211/balm-neoforge-1.21.1-21.0.67.jar \
    "https://cdn.modrinth.com/data/MBAkmtvl/versions/gMedgtzL/balm-neoforge-1.21.1-21.0.67.jar"
  sha256sum ~/.capy/work/corpus1211/balm-neoforge-1.21.1-21.0.67.jar
  # 期望 eaae887582a67a02f55a970ec2d7353f1886a99924ed6144aa4d898266606c34
  ```

  Modrinth 该版本登记值（`/v2/project/MBAkmtvl/version?game_versions=["1.21.1"]` 实测）：
  sha1 `68c95ca8a6a87d26199d43ff6978bc94949329e3`、sha512 `ad4f4df829b1195446486df818c2c1f0bf6738cb1b30cfdbf9eae4855ce62a66b00f2dc5e0a87409f25ce4eba9bd5c94e1b10d1940af451d5ef7dd7f4b3d8ebd`、
  字节数 `786010`。

- **只做单条验证时**（`UNIMUTE_MC_CORPUS_1_21_1` 指向只有 balm 的目录）：

  ```bash
  UNIMUTE_MC_CORPUS_1_21_1="$HOME/.capy/work/corpus1211" ./gradlew test \
    --tests "dev.unimute.preflight.EntrypointArgumentPreflightTest.singleSideModClassIsNotAnEntrypointAmbiguity"
  ```

- **陷阱**：把 `UNIMUTE_MC_CORPUS_1_21_1` 指向**只有一部分件**的目录，整族 1.21.1 用例会从「带痕迹跳过」变成
  「缺件失败」——`RealArtifactTest#realArtifacts` 会直接把 `missing=[…]` 抛出来。想跑整族就把上面 8 件
  （及 Forge 那 5 件）都放进同一目录；只想验一条就只跑那一条。
