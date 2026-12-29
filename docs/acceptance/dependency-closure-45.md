# 45 件里首码 `DEPENDENCY_MISSING` 的 9 件：逐件归因与闭包补全（2026-12-29）

读数来源：`docs/acceptance/run45-r7.md` 的逐件日志（`~/.capy/work/run45-r7/logs/*.stdout`，基线 `e21d99c12`）。

## 一、结论

9 件全部是**装载集合里确实没有任何制品提供所声明的必需依赖**（`ENVIRONMENT/DEPENDENCY_MISSING` 判得对），
不是依赖声明、版本区间或 `provides` 的判定错。三件（`True_POWER_of_Maid`、`jei`、`supplementaries`）所缺的依赖
**不在 45 件语料里**，是从 Modrinth 补进 `~/.capy/work/corpus1201` 的真实制品；其余六件所需的同伴**本来就在语料里**，
只是 `companions-45.tsv` 没把传递依赖列全。补全后的闭包见 `docs/acceptance/companions-45.tsv`。

## 二、逐件（r7 首码 `DEPENDENCY_MISSING`）

| 件 | 缺的依赖（r7 原文） | 归因 | 补法 |
| --- | --- | --- | --- |
| `True_POWER_of_Maid-1.20.1-1.2.3.jar` | `slashblade [1.9.63,)`、`sbr_core [1.4.1,)`、`truepower [1.1.2,)` | 真缺依赖（不在 45 件里） | 补 `SlashBladeResharped-1.20.1-1.9.68`、`mrqxs_Slashblade_Core-1.20.1-1.4.1-hotfix1`、`True_POWER-1.20.1-1.2.1-hotfix1` |
| `createaddition-fabric+1.20.1-1.3.4.jar` | `registrate-fabric *` | 闭包把 `create` 取成了 Forge 版；Fabric 侧 `create-fabric` 的 `META-INF/jars/` 里就带着 `registrate-fabric`/`flywheel`/`ponder` | 同伴改为 `create-fabric-6.0.8.1+build.1744-mc1.20.1` + `fabric-api` |
| `indium-1.0.36+mc1.20.1.jar` | `sodium ~0.5.11` | 闭包漏了 `sodium`（只列了 `sodium-extra`） | 补 `sodium-fabric-0.5.13+mc1.20.1` |
| `iris-1.7.6+mc1.20.1.jar` | `sodium 0.5.x` | 闭包只有 `sodium-extra`，漏了 `sodium` 与 `fabric-api` | 补 `sodium` + `fabric-api` |
| `jei-1.20.1-fabric-15.75.0.243.jar` | `mezz_config >=0.6.10 <1.0.0` | 真缺依赖（不在 45 件里） | 补 `mezz_config-1.20.1-fabric-0.7.6` |
| `sodium-extra-0.5.9+mc1.20.1.jar` | `fabric-api *`、`sodium >=0.5.6` | 闭包整条缺失 | 补 `fabric-api` + `sodium` |
| `supplementaries-1.20-3.1.45-fabric.jar` | `moonlight >=1.20-2.16.26` | 真缺依赖（不在 45 件里） | 补 `moonlight-1.20-2.16.41-fabric` |
| `waystones-forge-1.20.1-14.1.21.jar` | `balm [7.3.28,)` | 同伴 `balm-forge-1.20.1-7.3.44` 本就在语料里，闭包漏列 | 补 `balm-forge-1.20.1-7.3.44` |
| `yet_another_config_lib_v3-3.6.6+1.20.1-fabric.jar` | `fabric-api >=0.92.0+1.20.1` | 闭包整条缺失 | 补 `fabric-api-0.92.12+1.20.1` |

## 三、补进语料目录的 5 件真实制品（Modrinth，下载 2026-12-29）

校验和与下载 URL 同一次取（Modrinth `/v2/project/<slug>/version` 的 `files[]`，sha512 与接口给出的哈希一致）。
落点 `C:/Users/Administrator/.capy/work/corpus1201/<文件名>`；因 `run-45.sh` 只按文件存在与否取同伴，加入后不影响 45 件清单与 ledger 核对。

| 文件 | 字节 | sha256 | sha512 | 来源 |
| --- | --- | --- | --- | --- |
| `mezz_config-1.20.1-fabric-0.7.6.jar` | 389181 | `f6c84b0b9bc98cb27be1a0d64f6ecd84b5d4cf991340c6368cb60c502162bd8b` | `ab2abe6db005be0ba82ad784a19b786386fef2119b0588ffd952b6ce1b94eb20333970755017ffadaff93cb0e1d9d6fa9fb92287f74cafec3779b72f280d4653` | Modrinth `mezzconfig` 0.7.6 fabric（`cdn.modrinth.com/data/7tEfOcA7/versions/u7YbT4Xy/…`） |
| `moonlight-1.20-2.16.41-fabric.jar` | 1398448 | `b37a92f52fc61ed830e0c209cb992a6059d7baace01b9a51bf2a2253a9940c37` | `72e0c3e8f0262bdd84aadcea133811cc9f2cc25c50496d8f7765851f5a6c3ee861a6b859efa271ebbfca51aa628b2a85df8403594ff1a42d05481eff2663869a` | Modrinth `moonlight` 1.20-2.16.41 fabric |
| `SlashBladeResharped-1.20.1-1.9.68.jar` | 3986076 | `942abf7aaf1fbfb37fe9fee720d2850ec3fd8a7ed3f37c7e2fb8cd822b7c0afa` | `6240636cd0a5f58f3c0939f36a1ac273c525f1e9f92523a0e38249bcda87d32f69509c5458625289af8911c499e0cc1073f914f39746d70c19c91b60adb407eb` | Modrinth `slashblade-resharped` 1.9.68 forge（modId `slashblade`） |
| `mrqxs_Slashblade_Core-1.20.1-1.4.1-hotfix1.jar` | 734656 | `80a6d1e95994baa03edfb1090ed3c27a6f4dbe2207cd8fa5cff7e268d2c65078` | `0ddb9a0d9a41089d4123f6c1a33fe403731924879af883195ac473f996e4dbc4c32f2bad6707d04b58217e1501e0b8848af4d7edf2a7d984b915941d4077762e` | Modrinth `mrqxs-slashblade-core` 1.4.1-hotfix1 forge（modId `sbr_core`） |
| `True_POWER-1.20.1-1.2.1-hotfix1.jar` | 863394 | `4876dcea2d9c81e4e3dd9359c9c75f0c8feb61a354c6810327ee1d3f3b073118` | `cfe7ee75df07a00972da62a9a682a890a2f3fabfef257ecc4ec564bff62867c1831d7d4628744ae11ecbcef1f0c86a4bfcba4b286cab1ad02ad5cabaccee50b3` | Modrinth `true-power` 1.2.1-hotfix1 forge（modId `truepower`） |

## 四、实测读数

- **改动前（run45-r7）**：9 件首码 `DEPENDENCY_MISSING`（逐件见上表）。
- **闭包补全后（`run45-r8-yacl`，dist 仍是 `e21d99c12` 那份、无代码改动）**：
  `yet_another_config_lib_v3-3.6.6+1.20.1-fabric` 与 `fabric-api-0.92.12+1.20.1` 同组运行（`jars=2`，exit=1，`verdict=refused`），
  日志里 `DEPENDENCY_MISSING` 出现次数 **0**（改动前该件 1 条，指向 `fabric-api`）。
  剩余首码 `ENTRYPOINT_UNEXPECTED_FAILURE`（subject=`fabric-containers-v0`，来自同伴 `fabric-api`），
  另有同伴的 `MOD_CLASS_LINK_FAILED`/`MOD_CLASS_INIT_FAILED`/`SHIM_MEMBER_UNIMPLEMENTED`（`fabric-api` 侧）与本件入口点的
  `SHIM_MEMBER_UNIMPLEMENTED`（`FabricModIndex.gameDir`）——这些是 `SHIM_MEMBER_UNIMPLEMENTED`/`MOD_CLASS_*` 那几组的活，不是依赖判定。
- **静态闭包核对（无 JVM）**：对 9 件按 `META-INF/jars` 与 `META-INF/jarjar` 展开全部内嵌模块，再按 `docs/acceptance/companions-45.tsv` 合并，
  每条 `REQUIRED` 依赖都有提供者，版本区间逐条可满足（`~0.5.11`→0.5.13、`0.5.x`→0.5.13、`>=1.20-2.16.26`→1.20-2.16.41、
  `[7.3.28,)`→7.3.44、`>=6.0.7.0`→6.0.8.1+build.1744、`>=0.6.10 <1.0.0`→0.7.6 等）。
- 其余 8 件的「真通过」还依赖 `fabric-api`、`sodium`、`balm`、`create-fabric` 以及 5 件新同伴自身跑完装载面——
  这些同伴在 r7 的失败码归 `SHIM_MEMBER_UNIMPLEMENTED` / `MOD_CLASS_LINK_FAILED` / `MOD_CLASS_INIT_FAILED` / `MIXIN` 等条目，
  由对应线程修，**本件不再改任何依赖判据**。

## 五、复跑用的命令要点

`--closure` 指向 `docs/acceptance/companions-45.tsv`（或已同步的 `~/.capy/work/patches/companions-45.tsv`，两份内容一致）；
`--corpus` 需包含上表 5 件新制品（已在 `C:/Users/Administrator/.capy/work/corpus1201`）。
