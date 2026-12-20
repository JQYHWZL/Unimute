# 第十三轮交付清单（S5 探针：`S5PROBE` token 在 Fabric Loader 起的服务端里被执行）

本轮回答两件事，**两件事的证据不同源，不许互相顶替**：

1. 一个 1.20.1 纯 Fabric、无 Mixin 的模组文件，能不能被 **Unimute 的流水线**一路判定到 PLANNED（第二节，证据是我们自己的 `LoaderMain` 输出）；
2. 它自己的入口点在被加载时会不会真的被执行（第三节，**把游戏拉起来的是 Fabric Loader 的服务端启动器，不是我们的入口**）。

第 2 条**不能**读成「Unimute 的宿主执行了入口点」——见第三节开头的说明。真宿主索引（把 `preflight/host` 换成真模组测试模组集合的索引）不在本轮，
由另一条并行任务负责。

仓库内本轮只有两处改动：本节文档，以及 `src/test/java/dev/unimute/host/EntrypointOnlyProbeModTest.java`。
探针模组的源码、构建脚本与模组文件都在仓库外（`~/.capy/work/s5-probe/`），不进仓库。
未触碰 `contracts/`、`schema/`、`records/`、`convert/`、`preflight/`、`host/`、`build.gradle`。

## 一、模组文件与来源

探针不是从 Modrinth 下载的模组：源码在本机现场构建，jar 的 SHA-256 是当场算的。

| 模组文件 | 来源 | SHA-256 | 大小 |
| --- | --- | --- | --- |
| `s5probe-0.1.0.jar`（探针模组，本轮构建） | 本机 `~/.capy/work/s5-probe/`，`./build.sh` 现场构建 | `7909614c14cbb4acb5ddea0aa71a5f9b7d4892d9f8c47e3820d73be94595475f` | 1,989 B |
| `fabric-loader-0.20.1.jar`（唯一编译期依赖） | https://maven.fabricmc.net/net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.jar | `d0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad` | 1,988,880 B |
| `fabric-server-mc.1.20.1-loader.0.20.1-launcher.1.1.2.jar`（Fabric 服务端启动器——第三节里把游戏拉起来的是它） | https://meta.fabricmc.net/v2/versions/loader/1.20.1/0.20.1/1.1.2/server/jar | `91bc2142c1fc9ddfac4819612dc74c5759a4c8ef4bb4897f70d289b70ba8787d` | 181,836 B |

文件内容只有两个条目：`fabric.mod.json` 与 `dev/unimute/probe/S5ProbeMod.class`（字节码级别 17）。
`fabric.mod.json` 只有一个入口点 `entrypoints.main = ["dev.unimute.probe.S5ProbeMod"]`，**没有 `mixins` 段**，
依赖只有 `fabricloader: ">=0.14.0"` 与 `minecraft: "1.20.1"`（单字符串版本范围，走 v1 的无损搬运路径）。

令牌是源码常量，本轮现场生成，只可能来自这一份模组文件：

```
S5PROBE-2ff92a59-f78b-4d0f-ba22-1b8eca6cbcea
```

构建可复现：`jar --date=2026-01-01T00:00:00Z` 固定条目时间戳，同一份源码两次构建的 SHA-256 相同
（本轮实测两次都是 `7909614c…475f`，字节级 `cmp` 一致）。

## 二、流水线：转换 → 预检 → PLANNED

用的是仓库自己的生产入口 `dev.unimute.host.LoaderMain`（判决只来自 `LoaderPipeline`，`PASS` 即
`Verdict.Planned`，退出码 0）。宿主 jar 用真模组文件 `D:/Minecraft/meta/versions/1.20.1-47.4.28/1.20.1-47.4.28.jar`。

```bash
export JAVA_HOME=/d/Minecraft/meta/java_versions/mojang-java-runtime-epsilon-windows-x64-b374544c680d
CP="build/classes/java/main;<jackson-core>;<jackson-databind>;<jackson-annotations>;<asm>"
"$JAVA_HOME/bin/java" -cp "$CP" dev.unimute.host.LoaderMain \
    "D:\Minecraft\meta\versions\1.20.1-47.4.28\1.20.1-47.4.28.jar" \
    "$(cygpath -w ~/.capy/work/s5-probe/out/s5probe-0.1.0.jar)"
```

```
PASS
modIds: s5probe
skipped=0
traceFingerprint: 06742ffcb9bfeea0288b55b0ec66242d9335182530e8ffa6823483e1bd9e4332
```

`skipped=0` 是关键：没有 Mixin 的模组不是「被跳过」，静态计划为空是因为它没有声明任何注入；
模组身份与 INIT 入口点都进了 IR，这一点由下面的用例逐字段锁住。

## 三、入口点执行（Fabric Loader 起的隔离服务端）

**这一发不是我们入口起的，先写明再贴日志。** 启动命令是 `-jar fabric-server-mc.1.20.1-loader.0.20.1-launcher.1.1.2.jar nogui`，
日志第一行原文是 `Loading Minecraft 1.20.1 with Fabric Loader 0.20.1`，`Loading 5 mods` 里有 `fabricloader 0.20.1`。
所以本节只证明一件事：**这个模组的 `main` 入口点在 Fabric 生态里会被执行**（令牌在 INIT 阶段打印）。
它**不是**「我们的宿主/入口执行入口点」的证据；那条证据到今天仍然没有（见 `KNOWN-ISSUES.md`「入口点执行未证明」）。

沙箱是 `~/.capy/work/mc-sandbox/s5-fabric/`：`run/` 是独立 gameDir，Fabric 加载器与 Minecraft 服务端下载物
全部落在 `run/` 内。`D:/Minecraft` 下只用了 java 运行时的可执行文件，**从未读写 `D:/Minecraft/profiles/`，
也没有改 `meta/**`**（全部输出里 `grep -rl profiles` 为空）。

```bash
cd ~/.capy/work/mc-sandbox/s5-fabric
cp ~/.capy/work/s5-probe/out/s5probe-0.1.0.jar run/mods/
printf 'eula=true\n' > run/eula.txt        # offline-mode 服务端，只为本机验证入口点
cd run
"$JAVA_HOME/bin/java" -Xms256M -Xmx512M -XX:MaxMetaspaceSize=384M \
  -jar ../fabric-server-mc.1.20.1-loader.0.20.1-launcher.1.1.2.jar nogui
```

日志 `~/.capy/work/mc-sandbox/s5-fabric/logs/server-console-2.log`（副本 `run/logs/latest.log`），逐字摘录：

```
[05:11:19] [main/INFO]: Loading Minecraft 1.20.1 with Fabric Loader 0.20.1
[05:11:19] [main/INFO]: Loading 5 mods:
	- fabricloader 0.20.1
	   \-- mixinextras 0.5.5
	- java 25
	- minecraft 1.20.1
	- s5probe 0.1.0
[05:11:33] [main/INFO]: [STDOUT]: S5PROBE-2ff92a59-f78b-4d0f-ba22-1b8eca6cbcea java=25.0.1 thread=main jar=file:/C:/Users/Administrator/.capy/work/mc-sandbox/s5-fabric/run/mods/s5probe-0.1.0.jar
[05:11:37] [Server thread/INFO]: Starting minecraft server version 1.20.1
```

三次独立启动（`logs/server-console.log` 的 05:10:43、`logs/server-console-2.log` 的 05:11:33、
`logs/server-console-3.log` 的 05:25:15）打到同一令牌，时间都在 Fabric 报告
`Starting minecraft server version 1.20.1` 之前：入口点在 INIT 阶段被执行，不是启动中或启动后才被顺带加载。
三次的堆配置不同（`-Xmx1G` / `-Xmx512M` / `-Xmx384M -XX:+UseSerialGC`），令牌行逐字段相同。

## 四、用例

| 锁住的事实 | 用例 |
| --- | --- |
| 无 Mixin 的探针形状 → `main` 承载为 INIT 的 `onInitialize()V`，无 Mixin 配置、无未映射声明，IR 里的 SHA-256 等于被转换字节的 SHA-256 | `dev.unimute.host.EntrypointOnlyProbeModTest#theProbeShapeIsConvertedIntoTheInitSlotWithTheArtifactHashOfTheSameBytes` |
| 同一份 jar 两次装配都到 PLANNED、模组标识固定、静态计划没有注入插槽（空计划不是拒绝） | `dev.unimute.host.EntrypointOnlyProbeModTest#theSameProbeJarReachesPlannedTwiceWithNoInjectionSlots` |

两条都是纯函数级，样本在 `@TempDir` 里构造。真模组文件那条路径由第二节的 `LoaderMain` 现场命令承担；
第三节的 Fabric Loader 日志只承担「入口点形状在 Fabric 下会被执行」，**不承担**「我们的宿主执行了入口点」。

## 五、已知边界

1. **服务端没有跑到 `Done`。** 三次启动都在世界的 `Preparing start region` 阶段结束：前两次被 JVM 杀掉，
   报 `os::commit_memory ... failed; error='The paging file is too small'`，第三次在
   `Exception: java.lang.OutOfMemoryError thrown from the UncaughtExceptionHandler` 处收尾
   （`hs_err_pid*.log` 在 `run/` 里）。这台机器页面文件固定在 4,238 MB 且已用满，同期还有别的构建在跑。
   令牌在崩溃之前已经打印，但「服务端正常 `stop`」这一步没有在这台机器上做完，属环境限制而非模组行为。
2. **只验证了 `main` 入口点。** `client` / `server` / `preLaunch` 三个插槽没有在游戏里跑过的样本。
3. **第三节的宿主是 Fabric Loader 起的 1.20.1 服务端（Java 25 跑）。** 本轮没有一次由我们自己的入口拉起的服务端，
   「我们的引导链能起 1.20.1 且有主循环证据」这件事与本节无关，只由沙箱 `mods=none` 那一发（报表 `artifacts:[]`）担保。
   1.20.1 的官方运行时是 17，这里靠「主版本 ≥ 17」放行；
   服务端里有 `sun.misc.Unsafe` 弃用警告，能跑到模组加载与入口点执行，但这是未登记的组合。
4. **真实客户端 jar 的索引未接入。** 本轮 `PLANNED` 的宿主 jar 只提供类结构；探针没有注入，所以没有触发任何
   `MIXIN_TARGET_*` 决议。真模组的注入目标解析由并行任务负责。
5. **没有做在线身份与资源完整性校验**，服务端用 `online-mode=false`，只用于本机入口点验证。

## 六、验收命令结果

```
./gradlew staticCheck   → OK: 0 findings — SC001…SC007 全部通过
./gradlew test          → 386 passed / 0 failed（含本轮新增 2 条）
@ExplicitAbstain        → 使用数 0
ContractIntegrityTest   → 未触碰冻结文件，未重算清单（新增文件在 src/test 与 docs，均不受覆盖检查约束）
```

基线说明：本轮工作分支从 `960244d`（合并 S3 后的 round10/trace-substance）引出。
更晚的 `origin/round14/member-annotations`（`8163a84`）尖端本身有 6 条失败用例
（`ContractIntegrityTest#chainIsAnchoredToGitHistory`、`ConverterContractTest#refusesAmbiguousInjectionSelectorInsteadOfGuessing`、
`RealArtifactTest` 两条、`RealArtifactTraceTest#goldenTracesMatchAFreshRun`、`ProductionPathCodesTest` 一条），
与探针无关，未在本轮修复。
