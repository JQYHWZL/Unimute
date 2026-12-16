# `ConsoleCommandCompleter` 卡在 jline 没进编译期 classpath

> **债主：构建配置（`build.gradle`）。** 与 `handoffs/l3-index-blaze3d-gap.md` **不是同一条债**，见文末。

## 卡点

垫片 `net/minecraftforge/server/console/ConsoleCommandCompleter` 的上游签名要两个 jline 类型：

```
org.jline.reader.LineReader
org.jline.reader.ParsedLine
```

而编译期 classpath 上没有它们：

```
$ grep -n "jline" build.gradle
（无输出）
```

实测判据（从上游字节取字段与方法描述符，类型走 `mojmap→intermediary` 映射后逐个查宿主 jar）：

```
ConsoleCommandCompleter   仍未解析=2 ['org/jline/reader/LineReader', 'org/jline/reader/ParsedLine']
```

## 已有的材料

`~/.capy/work/libs1201/jline-reader-3.12.1.jar` 在，MC 1.20.1 自带的就是 3.12.1 这一代；
`libs1201` 里另有 `jline-terminal-3.12.1.jar`。所以不是「拿不到」，是**没接进编译面**。

## 修法

`build.gradle` 里加 `compileOnly`（**不是** `implementation`——jline 运行期由游戏侧的 libraries 提供，
打进产物就是同一个 FQN 两份定义，与仓库对 `brigadier`/`netty`/`joml` 的既有做法一致）：

```groovy
compileOnly 'org.jline:jline-reader:3.12.1'
```

接上之后 `ConsoleCommandCompleter` 就可按上游签名写；源码目前没写（不写一个编不过的类），
写完前不需要给它留 `blocked/` 副本。

## 为什么必须与 blaze3d 那条分开写

| | blaze3d 少收 | jline 没进编译面 |
| --- | --- | --- |
| 缺的是 | **我们自己的索引产物**少收了真实 jar 里的类（26 vs 142） | **第三方库**没被声明进编译期 classpath |
| 性质 | 我们的债（中间产物不可信） | 构建配置的债（依赖清单不全） |
| 错修法 | 给 `build.gradle` 加 `compileOnly blaze3d` —— 那会让「索引少收」被外部 jar 遮住，产出「假缺口转假绿」 | 去改索引 —— 索引里本来就不该有 jline |
| 债主 | L3（`HostIndexJarBuilder`，UNIM-187） | 构建配置 |

**两条债别混着写**，否则以后有人会用「加一行依赖」去盖索引缺陷。
