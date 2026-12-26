# 编译口径按目标 MC 版本分线（P-07，方案 A）

## 为什么

`src/main/java/net/neoforged/**` 是 **1.21.1** 的 NeoForge 垫片：它引用 1.21.1 才有的
`net.minecraft.class_*` 类型与上游 NeoForge 类；而 `main` 源集的编译视图是 **1.20.1** 的
intermediary 视图（`libs/minecraft-1.20.1-intermediary.jar` + `build/at-view/...`）。

运行期已经按目标版本分线：`HostClassLoader.shimPrefixesFor(targetMcVersion)` 只在 `1.21.1`
线把 `net/neoforged/` 加进垫片前缀表，1.20.1 线不加。但**编译期没有分线**——`main` 源集
对整棵 `src/main/java` 编译，`--proc:none` 也没关掉、也没有任何 exclude，于是整树
`compileJava` 必然红（228 条错误中绝大多数来自 1.21.1 源码在 1.20.1 视图下缺类型）。
**编译期与运行期口径不一致**，且两处各写一份硬编码清单，迟早还会漂。

## 改什么

1. **版本 → 垫片前缀的唯一配置**：新增 `src/main/resources/dev/unimute/host/shim-lines.properties`，
   运行期（`HostClassLoader`）与编译期（`build.gradle`）都只读这一份。1.21.1 线在基础表上
   追加 `net/neoforged/`，1.20.1 线只有基础表。`HostClassLoader` 不再硬编码
   `NEOFORGED_SHIM_LINES` / `NEOFORGED_PREFIX`。
2. **`main` 源集 = 1.20.1 线**：按配置里「只属于 1.21.1 线」的前缀排除 `net/neoforged/**`
   （以及实现 `net.neoforged.bus.api.IEventBus` 的 `dev/unimute/host/shims/NeoForgeEventBus.java`），
   继续用 1.20.1 intermediary 视图。
3. **`neoforge1211` 源集 = 1.21.1 线**：只含上述 1.21.1 专属源码，编译视图为
   `build/mc-views/minecraft-1.21.1-intermediary.jar`（由 `scripts/build-1211-view.sh` 生成的
   Mojang 1.21.1 client + Fabric intermediary 重映射视图），任务
   `compileNeoforge1211Java`；它的产物并入运行期/测试 classpath 与发行 jar，运行期按
   `shimPrefixesFor` 只在 1.21.1 线加载。
4. **CI**：`compileJava compileTestJava staticCheck` 那一步加入 `compileNeoforge1211Java`，
   并让 1.21.1 视图在编译前就绪（同时把 `scripts/build-1211-view.sh` 与
   `tools/remap-view/RemapView.java` 入库）。仍然不对 `staticCheck` 做任何排除。

## 验收

- `./gradlew compileJava` 退出码 0（1.20.1 线路由，不含 `net/neoforged/**`）。
- `./gradlew compileNeoforge1211Java` 退出码 0（1.21.1 线在 1.21.1 视图下）。
- `staticCheck` 仍扫描整棵 `src/main/java`，未新增 exclude / 未用 `--proc:none`。
- 未改动 `contracts/**` 与 `schema/**`。
