# 1.21.1 的映射表（数据，不进 `libs/maps`）

这里放的是 1.21.1 这一版**自己**的映射产物。**为什么不放 `libs/maps`**：那一层有一条冻结不变量
（`libs/maps` 顶层只允许一张 `official-mojmap-intermediary-*.tiny`，由 `OfficialMojmapIntermediaryTableTest` 守着），
而且 `MappingManifestTest` 要求该层每张 `.tiny` 都登记——把 1.21.1 的表塞进去会让 1.20.1 时代的不变量失效。
按版本分目录是这条约束下的正确落点：表跟它服务的版本档案放在一起，`*.properties` 自述输入与行数。

## 现有三张

| 表 | 方向 | 输入（sha256 见同名 `.properties`） | 行数 |
| --- | --- | --- | --- |
| `official-mojmap-intermediary-33d365d0.tiny` | official → mojmap → intermediary | 官方 `client-mappings.txt` + `mojmap-intermediary-d858585c.tiny` | 8254 类 / 76989 成员 |
| `mojmap-srg-4273cfaa.tiny` | mojmap → srg | 官方 `client-mappings.txt` + Forge `config/joined.tsrg`（`mcp_config-1.21.1-20240808.132146.zip`） | 8269 类 / 111338 成员 |
| `srg-intermediary-a4bc5988.tiny` | srg → intermediary | 上面那张 `joined.tsrg` + Fabric `1.21.1-mappings.tiny` | 8254 类 / 78922 成员 |

生成器：`tools/version-table/{compose-official-intermediary.py}`（第一张）、
`dev.unimute.preflight.host.MojmapSrgTableMain`／`SrgIntermediaryTableMain`（后两张，仓库既有的两个入口）。

## AT 承载面（`tools/version-table/at-surface.py`）

输入：Forge `1.21.1-52.1.20-universal.jar` 里的 `META-INF/accesstransformer.cfg`
（sha256 `ca17680a38ebd750…`，395 条规则：57 条类、338 条成员）。

| 口径 | 结果 |
| --- | --- |
| **没有** srg→intermediary 两张表（只有 mojmap→intermediary） | 188 / 395；207 条 SRG 名成员里 **0** 条翻得到 |
| **有**这两张表 | **386 / 395**；207 条 SRG 名成员里 **198** 条翻得到 |

翻不过去的按三档（**没有「其它」这一档**）：

| 档 | 条数 | 含义 |
| --- | --- | --- |
| `our-table-missing` | 0 | 我们的表里没有这个类/成员 |
| `upstream-table-missing` | 8 | 名字在 mojmap↔srg 里存在，但 Fabric intermediary 没给这个成员起名（多为 Forge 二进制补丁加到原版类上的成员） |
| `ambiguous-name` | 1 | `PotionBrewing$Mix f_43533_` 同名多条，按名字定不了（需要描述符或按 AT 语义取全部） |

重跑命令见 PR 正文；`at-surface.py` 的第一跳是 `mojmap→srg`（拿描述符与 srg 类名），第二跳是 `srg→intermediary`。
构造器/静态初始化块按 identity 处理（与 `AccessTransformerResolver` 一致），否则会被误记成「表缺行」。

## 退役产物（不进 `host-jars.json`，但账不洗掉）

`client-intermediary-4c74a547.jar`（sha256 `4c74a547…`）是 1.21.1 最早的 intermediary 索引，
**今天用仓里的输入重建不出来**：客户端 jar 是混淆名，而库里的 `mojmap-intermediary-d858585c.tiny` 第一列是 mojmap，
同一条命令重建得到 `d5438898…`（`mapped.classes=2 / ratio=0.0000`）。它出自上一版生成器
（`generator.class.sha256=2618bdb9…`）与一份已不在库里的三列表，**不能当基准**。

`host-jars.json` 里因此只留当前可复现的两只（`…-intermediary-40f892d0.jar`、`…-mojmap-c5f39228.jar`）——
那份清单的不变量是「同一版本 + 同一命名空间只允许**一条当前**声明」，退役品留在这一节里，
不塞进清单去让不变量失效。
