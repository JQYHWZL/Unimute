# `libs/yarn/` —— yarn ↔ intermediary 对照表（类级 + 成员级）

## 这是什么

`yarn-intermediary-<sha8>.tiny` 是 Fabric 官方 **yarn** 发布物里的 `mappings/mappings.tiny` **原样**落盘，一行不改。
表头 `tiny 2 0 intermediary named`：类行带两个名字，成员行带 `intermediary 名 / yarn 名` 与一份
intermediary 描述符。所以它一张表同时回答两件事：

- 类级：`net/minecraft/world/chunk/UpgradeData` ↔ `net/minecraft/class_2843`；
- 成员级：`UpgradeData#centerIndicesToUpgrade([[I)` ↔ `field_12955`。

读法只有一个：`dev.unimute.preflight.selector.YarnMemberTable`（`-Dunimute.yarnMappings=<path>` 或
`-Dunimute.repoRoot=<repo>` 之下唯一一份 `libs/yarn/*.tiny`）。

## 来源与版本（可复算）

| 项 | 值 |
| --- | --- |
| 发布物 | `net.fabricmc:yarn:1.20.1+build.10:v2` |
| 源 jar | `yarn-1.20.1+build.10-v2.jar` |
| 源 jar sha256 | `5444b470f35b892862908bb27314c0b5b325369fd60896d8d809e635d5371bea` |
| 表内条目 | `mappings/mappings.tiny` |
| 表 sha256 | `3d0722089deb99c32c9942a3d9f9f7a74e17e744477814b0f0b06194d8e4a2f0` |
| 行数 | 类 6955 / 成员 67771 / yarn 未命名 0 |

复现（一条命令，零派生）：

```bash
unzip -p yarn-1.20.1+build.10-v2.jar mappings/mappings.tiny > yarn-intermediary-<sha8>.tiny
sha256sum yarn-intermediary-<sha8>.tiny   # 文件名里的 sha8 必须是它的前 8 位
```

## 为什么不是「从 mojmap 反推」

yarn 与 mojmap 是两份独立的人工命名。反推会造出**第三种名字**，而那种名字在任何一张表里都不存在，
最终会以「成员不存在」的形态记到模组头上。所以这份表只从 yarn 自己的 tiny 来，方向写死在表头里。

## 人工核对用的导出（不参与消费）

仓库里既有的两个生成器可以从同一份 yarn jar 导出两列/四列的 tsv，供人肉 diff；
消费方读的仍是上面那份 tiny：

```bash
java -cp <loader-classes:deps> dev.unimute.preflight.host.YarnAliasTableMain \
     yarn-1.20.1+build.10-v2.jar yarn-1.20.1+build.10-v2.jar <out-dir>
java -cp <loader-classes:deps> dev.unimute.preflight.host.YarnMemberAliasTableMain \
     yarn-1.20.1+build.10-v2.jar yarn-1.20.1+build.10-v2.jar <out-dir>
```

## 边界

- 这张表**不随发行物打包**：`build.gradle` 的 `libs/maps/**` 归索引线，本目录不在那条线上。
  发行物要带这张表，由索引线决定（加进 `libs/maps` + `manifest.json` 后 `MappingTables.find` 即可读到）。
- 表缺席是合法状态：`YarnMemberTable.shared()` 返回空，调用方按「这一处我不翻」继续。
