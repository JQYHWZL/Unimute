# 老版本线 · 1.19.2（代表版本）

日期：2026-12-27　范围：1.13.1–1.19 的第一个代表版本；只做数据与只读扫面，不改 `contracts/**`、`schema/**`。

## 1. 先看现状（开工时的读数）

| 位置 | 现状 |
| --- | --- |
| `libs/version-tables/manifest.json` | lineage 53 版（1.13 → 26.4）；**每版只有一条主命名空间条目**（1.13–1.14.3 = `obf`，1.14.4+ = `mojmap`；1.20.1 另有 `srg`）。其中 50 张标 `absent: not-shipped`，随仓的只有 3 张：1.20.1-mojmap、1.21.1-mojmap、26.3-snapshot-2-mojmap |
| 磁盘上的表 | 上述 3 张；`sources.json` 里每版的 version/ client jar/ mappings 的 URL 与 sha1 都有，`recompute.py` 能复算（本轮实测 1.19.2 mojmap 的 sha 与 manifest 一致） |
| 映射表（tiny） | `libs/maps/` 6 张（全是 1.20.1）；`libs/version-tables/1.21.1/maps/` 3 张（1.21.1）——1.13.1–1.19 一张没有 |
| `libs/version-tables/host-jars.json` | 只有 1.21.1 的两条（intermediary + mojmap）；1.20.1 宿主索引在 `libs/minecraft-1.20.1-intermediary.jar`（清单不含它） |
| `contracts/version-identity.json` | `knownVersions` = 1.20.1 / 1.21.1 / 26.1 / 26.3-snapshot-2；`versionLines` 有 1.21.1 行；1.19.2 连一行都没有 |
| 产品能服务的版本 | 只有 1.20.1（`src/main/resources/dev/unimute/version/profiles/index.json`）；`libs/version-tables/profiles/` 里 1.21.1 是「数据候补」，26.4 占位 |
| 其它面（1.20.1 全套） | 补丁面 `libs/forge-47.4.28-surface-42b42b9a.tsv` + `src/main/resources/patched-members/`；注入点面 `libs/injection-point-surface/{forge,neoforge}/1.20.1.tsv`；垫片面 `libs/shim-upstream-surface-c852bd8c.tsv.gz` + `libs/shim-surface/`；事件面 `docs/anchors/` + `libs/surface-family-sweep-20261227/upstream-events-1.20.1-forge.tsv`；注册面同目录 `upstream-registries-1.20.1-forge.tsv`；AT 面 `src/main/resources/dev/unimute/host/at/forge-47.4.28.cfg` |
| 1.21.1 的「一半」 | maps 3 张 + mojmap 版本表 + host index jar（两条）+ AT cfg（`forge-52.1.20-ca17680a.cfg`）+ 注入点面（forge/neoforge）+ patched-members 索引；没有 profiles 进索引、没有可跑制品 |

**结论**：1.13.1–1.19 在「版本表」这一层只有清单里的 `absent` 占位（能按 `fetch-mojang-inputs.sh` 复算 mojmap），
在映射表、AT、补丁面、注入点面、垫片面、事件/注册面六个面上都是空白。

## 2. 代表版本为什么选 1.19.2

- 上游映射齐全：Mojang 官方 `client-mappings`（1.14.4 起有）+ Fabric intermediary + MCP joined.tsrg；
- 三个加载器族都真实存在：Forge（43.5.2）+ Fabric（loader/API）；
- 1.19.2 是 `loader-versions.json` 里的一个稳定锚点（Forge 43.x，`version-identity.json` 的 `versionLines` 同行里已经点名 1.19.2 ↔ Forge 43）；
- `libs/version-tables/manifest.json` 已经有 1.19.2 的 mojmap 条目，sha 可复算。

## 3. 1.19.2 这一版支持了哪些面

| 面 | 产物 | 状态 | 依据 |
| --- | --- | --- | --- |
| 版本表 mojmap | `libs/version-tables/1.19.2-mojmap-35a2c13d.tsv.gz` | 已落 + sha 与 manifest 原登记逐字节一致 | `recompute.py --versions 1.19.2`：`match=same`，32080 类 / 88604 成员 / 库 25221 / absent 0 |
| 版本表 intermediary | `libs/version-tables/1.19.2-intermediary-4565a8a6.tsv.gz` | 已落 | `gen.py --namespace intermediary --tiny Fabric mappings.tiny`；6836 类改名 / 62597 成员命中 |
| 版本表 srg | `libs/version-tables/1.19.2-srg-8416bbe0.tsv.gz` | 已落 | `gen.py --namespace srg --tiny official-srg-7f9fc5a9.tiny`（类 mojmap、成员 srg，同 1.20.1 口径） |
| 映射表 | `libs/version-tables/1.19.2/maps/` 5 张 tiny + manifest + README | 已落 | official-mojmap-intermediary / mojmap-intermediary / mojmap-srg / srg-intermediary / official-srg，全部带 `.properties` 自述与输入 sha256 |
| AT 面 | `libs/version-tables/1.19.2/at/forge-43.5.2-832250d9.cfg` + props | 已落 | 从 Forge 43.5.2 universal jar 的 `META-INF/accesstransformer.cfg` 原字节抽出（511 条规则：39 类 + 471 成员 + 1 malformed）；`at-surface.py`：397 条翻到 intermediary，113 条 `upstream-table-missing` |
| 补丁面 | `libs/version-tables/1.19.2/patch/patched-members-forge-1.19.2-from-patches.tsv` | **源码声明级下界**（不是字节差集） | `from_patches.py` 扫 Forge 1.19.2 源码树 637 个 `.java.patch`：声明级 273 条（owner 全部解析）、unresolved 131、nested/body 85、type_decls 69 |
| 注入点面 | `libs/injection-point-surface/forge/1.19.2.tsv` + `.properties` + `.unresolved.tsv` | **源码补丁归因**（`byte_offset` 为空） | `extract-from-patches.py`：560 行、280 未归因（`missing` 226 / `arity-mismatch` 54）；238 个不同目标类、88 个不同钩子 owner |
| 垫片面基线 | `libs/version-tables/1.19.2/shim/upstream-api-classes.tsv` | 上游类级基线（1133 类） | universal jar 全部类 + sha256 自述 |
| 事件面 | `libs/version-tables/1.19.2/shim/upstream-events-1.19.2-forge.tsv` + `event-families.tsv` + `event-missing-classes.tsv` | 上游 402 个事件类；我们 src 里有 179 个，缺 223 | 判据：`net/minecraftforge/**` 且（路径含 `/event/`、`/events/` 或最内层类名以 `Event` 结尾） |
| 注册面 | `libs/version-tables/1.19.2/shim/upstream-registries-1.19.2-forge.tsv` + `registry-families.tsv` + `registry-missing-classes.tsv` | 上游 70 个类（`net/minecraftforge/registries/**`）；我们 src 里有 37 个，缺 33 | 2 个族满分（`holdersets` 7/7、`tags` 3/3），`registries` 27/60 |

### 这个版本还没做到 / 缺的面

1. **字节级补丁面与注入点面没有**：Forge Maven 只发 `-universal.jar` 与 `-installer.jar`，没有
   1.19.2 的 `-client.jar`（`client-libs-flat` 里那两份 1.20.1/1.21.1 的 patched client 不在 Maven）。
   要拿必须用 Forge installer 的 binpatch + JDK 打出 patched client jar（本机不许起 JVM，本轮跳过）。
   现有补丁面是「看源码补丁文本」的声明级下界（不含编译器合成物，不是字节差集），注入点面是
   「补丁新增的装载器调用 → 原版 LineNumberTable 归属」的源码归因（没有 `byte_offset`，也没有
   `anchor`/`anchor_ordinal`）。
2. **垫片面的成员级基线没有**：1.20.1 的基线是「所有上游 jar（libraries + FML + Forge）的
   public/protected 成员」；1.19.2 这一轮只下载了 Forge universal jar（1133 类）。FML 拆开的
   jar（`fmlcore`、`fmlloader`、eventbus…）与 1.19.2 的库清单（版本 json 里 88 个库）没下，
   所以 `net/minecraftforge/fml/**` 与库类型不在基线里。补法：按 1.19.2 的 installer profile
   下载对应 jar，挂进 `libs/version-tables/1.19.2/shim/` 后重跑 `legacy.py`（或接 `shim-surface.py`）。
3. **1.19.2 的 profile 与宿主索引都没有**：`host-jars.json` 里 1.19.2 没有条目，也没有
   `libs/version-tables/profiles/1.19.2.json`，`contracts/version-identity.json` 里也没有 1.19.2 行。
   按 `profiles/README.md` 的「加一版顺序」：写档案 → 补缺口 → 挪进 `resources/.../profiles/`。
   本线程不许改 `contracts/**`；`version-identity.json` 的 `knownVersions`/`versionLines`
   要加 1.19.2 这一行（含 basis 原文），是需要主导者拍板的契约变更。
4. **事件/注册面的「我们已有」对照是 1.20.1 的垫片**：`src/main/java` 现在是 1.20.1 的词表，
   1.19.2 的 223 个事件类与 33 个注册类「缺」是如实读数（1.20.1 里没有这些类），不代表 1.20.1
   的垫片做错了；1.19.2 要让模组跑起来，需要按 `event-missing-classes.tsv` / `registry-missing-classes.tsv`
   补垫片。
5. **AT 面没有接进产品**：`forge-43.5.2-832250d9.cfg` 放在 `libs/version-tables/1.19.2/at/`，
   未加进 `src/main/resources/dev/unimute/host/at/index.txt`（索引按「当前版本」选组，1.19.2
   现在还不在可服务版本里；要加就同时加一块 `1.19.2-forge-43.5.2` 组和对应 props）。
6. **没跑过任何 1.19.2 模组**：没有任何 1.19.2 真实制品的运行/判决数据。

### 拿不到的上游输入（不许编）

| 输入 | 状态 | 怎么取 |
| --- | --- | --- |
| Forge 1.19.2 patched client jar | **拿不到**：Maven 404 | `forge-1.19.2-43.5.2-installer.jar` 的 `data/client.lzma` 经 Forge binpatch 处理（需 JDK） |
| Forge 1.19.2 FML 拆包 jar（`fmlcore`/`fmlloader`/`eventbus`） | 未下载 | Maven `net.minecraftforge:fmlcore:1.19.2-43.5.2` 等坐标 |
| 1.19.2 库 jar（88 个） | 已缓存在 `vt-cache/1.19.2/libraries`（生成版本表时下载） | 版本 json 的 `libraries[].downloads.artifact` |
| 1.19.2 的 `version-identity` 行 / profile / host index | 未做（需契约变更与主导者决定） | 见上 |

## 4. 复算

```bash
# 三张映射表
python tools/version-table/compose-version-maps.py --version 1.19.2 \
  --proguard <client-mappings.txt> --intermediary-tiny <mappings.tiny> \
  --srg-tsrg <joined.tsrg> --out-dir libs/version-tables/1.19.2/maps
python tools/version-table/compose-official-intermediary.py --proguard <client-mappings.txt> \
  --mojmap-intermediary libs/version-tables/1.19.2/maps/mojmap-intermediary-1add090c.tiny \
  --version 1.19.2 --out-dir libs/version-tables/1.19.2/maps
python tools/version-table/compose-mapping.py --proguard <client-mappings.txt> \
  --member-names libs/version-tables/1.19.2/maps/mojmap-srg-4ded6c83.tiny \
  --version 1.19.2 --out-dir libs/version-tables/1.19.2/maps

# 版本表（intermediary / srg）
python tools/version-table/gen.py --version 1.19.2 --namespace intermediary --jar <client.jar> \
  --version-json <1.19.2.json> --libraries-root <libs> --tiny <mappings.tiny> --out-dir libs/version-tables
python tools/version-table/gen.py --version 1.19.2 --namespace srg --jar <client.jar> \
  --version-json <1.19.2.json> --libraries-root <libs> --tiny <official-srg-7f9fc5a9.tiny> --out-dir libs/version-tables

# intermediary 命名的客户端 jar（注入点面要它）
python tools/version-table/remap-jar.py --jar <client.jar> --mapping <mappings.tiny> --out client-intermediary.jar

# AT 面
bash docs/at-assets/extract-forge-at.sh extract <forge-1.19.2-43.5.2-universal.jar> 1.19.2 43.5.2 libs/version-tables/1.19.2/at

# 补丁面 / 注入点面 / 事件注册面
python tools/patched-members/from_patches.py --patches <MinecraftForge-1.19.2/patches> \
  --mapping libs/version-tables/1.19.2/maps/mojmap-intermediary-1add090c.tiny \
  --mc-version 1.19.2 --loader forge --loader-version 43.5.2 \
  --out libs/version-tables/1.19.2/patch/patched-members-forge-1.19.2-from-patches.tsv
python tools/injection-point-surface/extract-from-patches.py --patches <MinecraftForge-1.19.2/patches> \
  --vanilla-jar <client-intermediary.jar> --mojmap-srg ... --srg-intermediary ... --mojmap-intermediary ... \
  --loader-universal <forge-1.19.2-43.5.2-universal.jar> --loader forge --mc-version 1.19.2 \
  --loader-version 43.5.2 --out libs/injection-point-surface/forge/1.19.2.tsv
python tools/surface-family-sweep/legacy.py --version 1.19.2 --loader forge \
  --universal-jar <forge-1.19.2-43.5.2-universal.jar> --out-dir libs/version-tables/1.19.2/shim
```

上游输入与 sha256（可复核）：

| 输入 | 来源 | sha256 |
| --- | --- | --- |
| 1.19.2 client.jar | `https://piston-data.mojang.com/v1/objects/055b30d8…/client.jar`（官方 sha1 `055b30d8…`） | `e1ac65de…` |
| 1.19.2 client-mappings.txt | `https://piston-data.mojang.com/v1/objects/8e8c9be5…/client.txt` | `c5db94c4…` |
| Fabric intermediary 1.19.2 | `https://maven.fabricmc.net/net/fabricmc/intermediary/1.19.2/intermediary-1.19.2-v2.jar` | jar `0f5dc71d…` / mappings.tiny `159792e0…` |
| MCP config 1.19.2 | `https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_config/1.19.2-20220805.130853/mcp_config-1.19.2-20220805.130853.zip` | zip `fd4cf084…` / joined.tsrg `b476a816…` |
| Forge 43.5.2 universal | `https://maven.minecraftforge.net/net/minecraftforge/forge/1.19.2-43.5.2/forge-1.19.2-43.5.2-universal.jar` | `c3c92daf…` |
| Forge 1.19.2 源码树 | `MinecraftForge/MinecraftForge` 分支 `1.19.2` @ `66e4ae51423e2dde5edd5ffea4a13dfab4621192` | tar.gz `cef46cdd…` |

## 5. 下一版建议

- 第二个代表版本选 **1.16.5** 或 **1.14.4**：1.16.5 走同一条 `compose-version-maps.py` + `legacy.py` 路径即可
  （MCP config 版本可用 maven-metadata 查到），且是 Forge-only 的 1.16 线；1.14.4 是官方映射的第一版、Fabric 起点。
- 先把 1.19.2 的 FML 拆包 jar 与 88 个库补进垫片面基线，再接 `profiles/1.19.2.json` 与 `host-jars.json`；
  但这两件事都要改 `contracts/version-identity.json`（`knownVersions` / `versionLines`），属于 `主` 的权限。

## 6. 本轮新增/改动的工具

| 文件 | 作用 |
| --- | --- |
| `tools/version-table/compose-version-maps.py` | 纯 Python 合成三张 tiny（mojmap→intermediary / mojmap→srg / srg→intermediary），与 Java 三个 Main 同口径 |
| `tools/version-table/remap-jar.py` | 把客户端 jar 按映射表改成 intermediary 命名（注入点面输入） |
| `tools/injection-point-surface/extract-from-patches.py` | 老版本线注入点面：只走源码补丁归因（无 patched client jar 时用） |
| `tools/surface-family-sweep/legacy.py` | 老版本线的事件面 / 注册面 / 上游类级基线 |
