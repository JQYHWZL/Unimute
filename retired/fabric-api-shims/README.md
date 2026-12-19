# 退役的 Fabric API 垫片（迁移存档，不参与编译）

2026-12-13 用户裁决：**fabric-api 是独立模组，它自带 `net/fabricmc/fabric/**` 的类，我们不垫它的类。**
同一个 FQN 有两份定义比缺类更坏——模组可能链到我们这份桩，而 `instanceof` / 私有字段布局按我们的来，
症状最后都指向模组。

2026-12-19 把剩下的 110 个 `.java` 一并移出产品编译面（此前只撤了 36 个事件类）。本目录是**迁移存档**，
不参与 `compileJava`：`MANIFEST.csv` 逐文件记了相对路径与 sha256，并标了 fabric-api 0.92.2 是否有同名类。

## 数字

| 项 | 值 |
| --- | --- |
| 迁移文件 | 110 个 `.java`（`api/` 73、`impl/` 37） |
| fabric-api 0.92.2 里有同名类 | **110 / 110**（它整族在 52 个嵌套 jar 里，顶层 0 条） |
| 只有我们有的 **顶层** 类 | 0 |
| 只有我们有的 **嵌套** 类 | 2（见下，均是我们自己重实现里的私有细节，不需要） |
| 一并迁走的实现体 | `dev/unimute/host/shims/RendererAccessSupport.java`、`IndigoCapabilities.java`（它们是这些垫片接口的实现侧，没有别的消费者） |

### 那两个「只有我们有」的嵌套类

1. `net/fabricmc/fabric/impl/lookup/block/BlockApiLookupImpl$BlocksField`
   —— `class_2591.class.getDeclaredField("field_19315")` 的反射取值器（拿方块实体类型对应的方块集合）。
   它是我们那份重实现的私有细节；fabric-api 的 `BlockApiLookupImpl` 自己有自己的写法。
   **不需要**：撤掉之后流水线里没有任何人读它。
2. `net/fabricmc/fabric/impl/transfer/TransferApiImpl$EmptyStorage`
   —— 空存储的 null-object 实现（`supportsInsertion/Extraction = false`，`iterator()` 空）。
   同样是重实现的私有细节，fabric-api 的 `TransferApiImpl` 自带自己的空存储。

## 与门禁的关系

`src/test/java/dev/unimute/host/RetiredFabricApiEventShimsTest.java`（2026-12-13）仍然钉着那 36 个事件类；
本次另加一条**整族**门禁：产物里 `net/fabricmc/fabric/**` 的类数必须是 0。
两把锁并存是有意的——名单式只证明「这 36 个名字不在」，整族式证明「这一族有没有长回来」。

## 为什么是「迁移」不是「删除」

仓库纪律：永不删除，只移动，删不删由人决定。要恢复某个类，`git mv` 回 `src/main/java/` 即可，
`MANIFEST.csv` 里的 sha256 可以用来核对搬回来的字节是不是当初那一份。
