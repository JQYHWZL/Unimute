# 编译视图的 access widener 输入（上游原文，不是我们手写的）

这里放的是**上游模组 jar 自带**的 access widener 原文。用途是给编译视图
（`build/at-view/minecraft-1.20.1-intermediary-forge-widened.jar`）放宽那些上游自己放宽过的
私有/受保护成员——否则我们的垫片编译不过，而运行期上游是能调到的。

## 来源

| 文件 | 出处 | 命名空间 | sha256 |
| --- | --- | --- | --- |
| `fabric-renderer-indigo.accesswidener` | `fabric-api-0.92.12+1.20.1.jar` → 嵌套 `META-INF/jars/fabric-renderer-indigo-0.92.12.jar`（该模块 `fabric.mod.json` 里真版本 `1.5.3+85287f9f77`），文件在嵌套模块根目录 | **`intermediary`**（首行 `accessWidener v2 intermediary`） | `81cdfe3fa292b8cc6e409e8ffbb549cb995b8ac5faf5b4d24fa27030a3d22d0c` |

**不改一字**：改了就与上游可调面不一致，放宽范围会失真。原文由 181 从制品里解出来（同一份内容另存于
`tools/classgate/shims/fabric/aw/`，两份 sha256 必须相等）。

## 为什么编译面吃仓内这一份

编译视图不该依赖「某个模组 jar 恰好被下载过」。把原文原样收进仓、sha256 写在上面，改动就能被发现；
真正的「读的是哪一份」由 `CompileView` 写进产物的 `aw.sha256`，`--verify` 会对着它核对。

## 它放宽了谁（当前唯一已知消费者）

`aocalc/VanillaAoHelper` 调 `class_778.method_3364(…)`，索引 jar 里是 `private`；上游正是靠这份清单里的
`accessible method net/minecraft/class_778 method_3364 (Lnet/minecraft/class_1920;…)V` 放宽。
描述符必须带全——只按名字放宽会把同名的另一条一起放开。
