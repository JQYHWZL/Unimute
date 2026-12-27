# 改动需求单：老版本线（1.13.1–1.19.2）的 version-identity / profiles / host-jars

日期：2026-12-27　提给：主导者 / `主`（`contracts/**` 与 `schema/**` 只有 `主` 能改）

本轮已在仓库里把 1.13.1–1.19 的代表版本与剩余版本按同一口径补完（见
`docs/version-line-1.19.2.md`、`version-line-1.16.5.md`、`version-line-1.14.4.md`、
`version-line-1.13.1-1.18.md`）。下表三块是**不在本线程权限内**的配套改动，请 `主` 按 `CLS-016`
口径（新增/变更/移除条数 + 至少一个真实路径）落。

本轮随仓的版本表共 48 张（`libs/version-tables/manifest.json`，96 条登记里 48 条无 `absent`），
覆盖的版本（22 个）：1.13.1 1.13.2 1.14 1.14.1 1.14.2 1.14.3 1.14.4 1.15 1.15.1 1.15.2 1.16
1.16.1 1.16.2 1.16.3 1.16.4 1.16.5 1.17 1.17.1 1.18 1.18.1 1.18.2 1.19.2。

---

## 1　`contracts/version-identity.json`

### 1.1 `identities[id=minecraft].knownVersions`

现为 `["1.20.1","1.21.1","26.1","26.3-snapshot-2"]`。

**新增 22 个号**（均随仓了符号表，与 `libs/version-tables/manifest.json` 一一对应）：

```
1.13.1 1.13.2 1.14 1.14.1 1.14.2 1.14.3 1.14.4 1.15 1.15.1 1.15.2 1.16 1.16.1 1.16.2
1.16.3 1.16.4 1.16.5 1.17 1.17.1 1.18 1.18.1 1.18.2 1.19.2
```

**注意**：`knownVersionsNote` 里那句「与磁盘上真实存在的符号表一一对应」的举例也要同步改写
（现在不止 1.20.1 / 1.21.1 / 26.3-snapshot-2 三张）。
**不要**把它们当成「可服务版本」：可服务版本仍只有 1.20.1（`profiles/index.json`）。

### 1.2 `minecraftVersions.rows`

现 4 行（1.20.1 / 1.21.1 / 26.1 / 26.3-snapshot-2）。**新增 22 行**，每行建议值：

| 字段 | 取值（按版本） |
| --- | --- |
| `version` | 版本号 |
| `versionSyntax` | `1.<minor>.<patch> 三段式（1.13–1.19 均为旧编号）` |
| `clientNamespace` | `intermediary 类名 class_NNNN（1.13.1–1.13.2 无 Fabric intermediary；<1.17 的 Forge 制品用 MCP 类名）` |
| `memberNamespace` | `intermediary 成员名 method_NNNNN/field_NNNNN（未登记成员保持混淆名；<1.17 的 Forge 成员名是 legacy SRG func_/field_）` |
| `identitySource` | `Mojang version_manifest 的 id 与 client.jar 内 version.json 的 id 必须一致` |
| `remap` | 有 intermediary 表的 20 版 `required`；1.13.1 / 1.13.2 `identity`（无 intermediary 可投，待后续补 Fabric 映射后改回） |
| `clientMappings` | 1.14.4+ `present`（Mojang 官方 mappings）；1.13.1–1.14.3 `absent`（只有 obf） |
| `entrypointContracts` | 同 1.20.1 行（fabric.mod.json / mods.toml / neoforge.mods.toml） |
| `shimSurface` | `未实现：只有版本表与面数据（AT/补丁/注入点/事件/注册/垫片基线），没有该版宿主索引或垫片实现` |
| `basis` | `unverified` |
| `basisDetail` | `符号表已随仓（libs/version-tables/<版本>-{mojmap|intermediary|srg}-*.tsv.gz）；面数据在 libs/version-tables/<版本>/ 与 libs/injection-point-surface/forge/<版本>.tsv；没有任何该版制品实测` |

### 1.3 `versionLines.rows`

现 2 行（1.21.1、26.3-snapshot-2）。**新增 22 行**：每行 `identities` 五条
（`minecraft` / `forge` / `neoforge` / `fabricloader` / `fabric`）。
`neoforge` 在 1.13–1.19.2 一代没有（1.20.1 起才有），统一给空串 + 依据写「该 MC 版本不存在 NeoForge」。
`minecraft` 行：`version` = 版本号，`basis` 写「符号表随仓 `libs/version-tables/<...>.tsv.gz`；无实测」。

`forge` 行按有发行版的版本填（来源：`maven.minecraftforge.net` 的 `maven-metadata.xml` 最新号）：

| 版本 | forge.version | versionLine |
| --- | --- | --- |
| 1.13.1 | （空） | — （Forge 无此 MC 版本的发行） |
| 1.13.2 | 25.0.223 | 25.0.x |
| 1.14 / 1.14.1 | （空） | — |
| 1.14.2 | 26.0.63 | 26.0.x |
| 1.14.3 | 27.0.60 | 27.0.x |
| 1.14.4 | 28.2.26 | 28.2.x |
| 1.15 | 29.0.4 | 29.0.x |
| 1.15.1 | 30.0.51 | 30.0.x |
| 1.15.2 | 31.2.62 | 31.2.x |
| 1.16 / 1.17 | （空） | — |
| 1.16.1 | 32.0.108 | 32.0.x |
| 1.16.2 | 33.0.61 | 33.0.x |
| 1.16.3 | 34.1.42 | 34.1.x |
| 1.16.4 | 35.1.37 | 35.1.x |
| 1.16.5 | 36.2.42 | 36.2.x |
| 1.17.1 | 37.1.1 | 37.1.x |
| 1.18 | 38.0.17 | 38.0.x |
| 1.18.1 | 39.1.2 | 39.1.x |
| 1.18.2 | 40.3.12 | 40.3.x |
| 1.19.2 | 43.5.2 | 43.5.x |

`fabricloader` / `fabric`：本轮**没有**核对各版本的 fabric-loader / Fabric API 版本线，`version` 与
`versionLine` 都给空串并在 `basis` 写「未验：没有核对该版 fabric-loader / Fabric API 的版本号」；
需要的话由主导者另派（或至少别把 1.20.1 的 0.15.x / 0.92.x 直接抄到老版本上）。

---

## 2　`libs/version-tables/profiles/<版本>.json`（22 个文件）

现只有 `1.21.1.json`（数据完整）与 `26.4.json`（占位）。按 `profiles/README.md` 的「写这里 → 补缺口 →
挪进 `resources/.../profiles/` 并加 index 行」顺序，**先写数据档案**（不进 classpath、不进索引）。

模板（以 1.14.4 为例；其余版本同形，只换版本号与有没有官方映射）：

```json
{
  "profile": "1.14.4",
  "minecraftVersion": "1.14.4",
  "artifactNamespaces": { "forge": "mojmap" },
  "runtimeNamespace": "mojmap",
  "runtimeRemap": "required",
  "clientMappings": "present",
  "sources": {
    "official->mojmap": { "kind": "version-table", "path": "libs/version-tables/1.14.4-mojmap-09699e04.tsv.gz" },
    "mojmap->intermediary": { "kind": "tiny", "path": "libs/version-tables/1.14.4/maps/mojmap-intermediary-60bf9398.tiny" },
    "mojmap->srg": { "kind": "tiny", "path": "libs/version-tables/1.14.4/maps/mojmap-srg-145dfc87.tiny" },
    "srg->intermediary": { "kind": "tiny", "path": "libs/version-tables/1.14.4/maps/srg-intermediary-81778db5.tiny" }
  },
  "identityAliases": ["mojmap"],
  "namespaceTiers": ["artifact-refmap", "format"],
  "loaderVersionLines": [
    { "loader": "forge", "identityKey": "forge", "knownLines": [ { "line": "28.2", "minecraftVersion": "1.14.4" } ] },
    { "loader": "minecraft", "identityKey": "minecraft", "knownLines": [ { "line": "1.14.4", "minecraftVersion": "1.14.4" } ] }
  ],
  "formats": {}
}
```

需要按版本改的：
- **1.14.4–1.16.5**（`<1.17`）：`artifactNamespaces` 的类名是 **MCP 名**不是 mojmap 名；
  `sources` 里应引 `maps/mcp-srg-*.tiny` / `maps/srg-intermediary-*.tiny`；`identityAliases` 可能要用
  `["mcp"]` 而不是 `["mojmap"]`（按 `MappingProfile` 的字段约束取）。
- **1.17–1.19.2**：同 1.21.1 的 1.21.1 档案（mojmap 类 + `mojmap-*`/`srg-intermediary` 表）。
- **1.13.1–1.14.3**：`clientMappings: "absent"`，没有 `official->mojmap` 源；`sources` 只放
  `srg-intermediary-*.tiny`（1.13.1/1.13.2 连它也没有，只有 `maps/obf-mcp-srg-*.tiny`）。
- `loaderVersionLines` 的 forge line 取 §1.3 表；无 Forge 的 5 版只留 minecraft 一行。

**这 22 个 profile 文件本身不是契约**，可由本线程写；但 `profiles/README.md` 的「谁在读」一节要求
「写这里 → 补缺口 → 挪进 resources 才算服务」，所以本轮没有往 `resources/.../profiles/index.json` 加行。

---

## 3　`libs/version-tables/host-jars.json`

现只有 1.21.1 的两条（intermediary + mojmap，`index.kind=SKELETON`）。
要给 22 个版本加条目，**前提是先有对应版本的宿主索引 jar**——那需要跑 Java 侧的
`HostIndexJarBuilder`（本线程按口径不起 JVM）。本轮**没有**生成任何老版本的索引 jar，
`host-jars.json` 因此**一条都没加**。建议由 `主` 在统一构建窗口里按下面清单决定优先级：

| 版本组 | 需要两条还是一条 | 输入（都已在仓里） |
| --- | --- | --- |
| 1.14.4–1.19.2（有官方映射 + Fabric） | intermediary + mojmap 各一条 | 客户端 jar（按 `sources.json` 的 `client.url` 取）+ `libs/version-tables/<v>/maps/*.tiny` |
| 1.13.1–1.14.3（无 mojmap；1.14–1.14.3 有 Fabric） | 只有 intermediary（1.13.x 无） | 同上 |
| 无 Forge 的 5 版 | 同组规则，不因 Forge 缺失而少 | 同上 |

每条要带 `version`、`jar`、`sha256`、`bytes`、`source.jar.sha256`、`source.classes`、
`source.interfaces`、`source.classes.with.fields`、`index.kind`、`generator`、`generator.class.sha256`、
`namespace`、`mapping.table`(+`.sha256`/`.path`)——与 1.21.1 那两条同形（见 `libs/version-tables/host-jars.json`）。

---

## 4　按 CLS-016 的落法建议（给 `主`）

- `contracts/version-identity.json`：新增 22 个 `knownVersions` 项、22 行 `minecraftVersions.rows`、
  22 行 `versionLines.rows`；变更 `knownVersionsNote` 的文字；移除 0。
  真实路径示例：`libs/version-tables/1.19.2-mojmap-35a2c13d.tsv.gz`、
  `libs/version-tables/1.16.5/maps/mojmap-srg-2b224aa7.tiny`。
- 改完跑 `./gradlew freezeContract` 重算冻结清单。
- 上述任何一项落地前，产品的「可服务版本」仍是 1.20.1——不要因为 `knownVersions` 变长就改
  `resources/.../profiles/index.json`。
