# 上游 AW 清单（编译视图放宽通道用）

这里放的是**上游模组 jar 自带的 access widener 原文**，不是我们手写的。用途是给编译视图
（`build/at-view/…-for…-widened.jar`）放宽那些上游自己放宽过的私有/受保护成员——否则我们的垫片
编译不过，而运行期上游是能调到的。

## 来源与命名空间

| 文件 | 出处 | 命名空间 |
| --- | --- | --- |
| `fabric-renderer-indigo.accesswidener` | `fabric-api-0.92.12+1.20.1.jar` → 嵌套 `META-INF/jars/fabric-renderer-indigo-0.92.12.jar`（模块真版本 `1.5.3+85287f9f77`） | **`intermediary`**（首行 `accessWidener v2 intermediary`） |

原文 sha256 见同目录 `.sha256`。**不改一字**：改了就与上游可调面不一致，放宽范围会失真。

## 已知依赖条

`aocalc/VanillaAoHelper:36` 调 `class_778.method_3364(...)`，索引 jar 里是 `private`；上游正是靠这份清单里的
`accessible method net/minecraft/class_778 method_3364 (...)` 放宽。
