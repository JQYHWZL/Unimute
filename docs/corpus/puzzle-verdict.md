# Puzzle 模组取证（Minecraft 1.20.1）

外部质疑：「unimute 不支持 Puzzle 模组」。这份文件是它的取证记录，只写读数支持的结论。

**读数树**：`e238db745`（`main`），`compileJava processResources` 编到 `build/classes/java/main`（3455 个 class）。
**跑法**：`dev.unimute.host.LoaderMain --assemble-only --game-dir <dir>`——走到注入面就停，**游戏主类一次都没被调用**；
未起 Minecraft，未改产品代码。每件制品一个进程、一次一件。

> 树的一处差异要知道：`e238db745` 之后主干上了 `455da69ea fix(host): --assemble-only 成功路径也打 tally`。
> 它只给成功路径补一行汇总，不改任何判决与计数；本文件的数字来自 `e238db745`。

**输入指纹**（每次运行同一份）：宿主 jar `D:/Minecraft/meta/versions/1.20.1-47.4.28/1.20.1-47.4.28.jar`
（混淆名，7436 类）；映射 `libs/maps/official-mojmap-intermediary-d725f882.tiny`；
库清单 `libs/version-json/1.20.1-47.4.28.json`（declared=98 resolved=98）；库根 `D:/Minecraft/meta/libraries`（只读）。

## 一、制品与校验（真实下载，非构造语料）

| 制品文件 | 项目 / 版本 | 字节 | SHA-512（发布方 = 本地） | SHA-256（本地计算） |
| --- | --- | --- | --- | --- |
| `puzzle-fabric-2.3.0+1.20.1.jar` | `3IuO68q1` / `iDnrnpRl`，2.3.0+1.20.1 | 144445 | `cb46e6a985206c9f5fb5a0fbd4044642390bb8ab8765790cb23a0ef71252cc529ed911c48ed72c74ed88408c2dc9922e1a92436032d0cea1ad6b9a593d7885f0` | `76d3405214fc7e68ebafee557bb94275b80de08d05887b6cc81839ebe5e42224` |
| `puzzle-code-forge-2.2-1.20.1.jar` | `lQI4JCnA` / `3fWBJIXG`，2.2 | 10962162 | `68fcc96db731b60756ef63abbeef1ca5e587d62197ef22b300e29c59e6058bf82615140f8648cb2ff18113d2ae146d21665218901c6b13cf54e6468474f723fa` | `37244a0b326cf6005b7de7861976bff72f077022586c9d9bea24613f6d3135a5` |
| `puzzleconsolidation-0.1-1.20.1_vanilla_craftable.jar` | `kj90pVdC` / `iknco0SU`，0.1-1.20.1 | 162389 | `3fb6a19c79b649682f3d806d02fa34e21c1e2edd273561f95ed08e4068cc5c7b306bfcfc128bb192f0f82254a20efec98fcaf42443ffdf2e22eb4c800a77839e` | `39a0c0e7a7873ab2d37f7163d07bee983d58101a6b802af58ed0d2c5cd06a559` |
| `fabric-api-0.92.12+1.20.1.jar`（同集合依赖） | Fabric API 0.92.12 | — | — | `4197ff4fbdac13cffccd267c1bc59e9fbabb2b5683a9d5f8023f4b5ea16a1c1e` |

下载来源：Modrinth CDN，URL 逐件为
`https://cdn.modrinth.com/data/3IuO68q1/versions/iDnrnpRl/puzzle-fabric-2.3.0%2B1.20.1.jar`、
`https://cdn.modrinth.com/data/lQI4JCnA/versions/3fWBJIXG/Puzzle%20Code%20%5BV2.2%5D%20%28FORGE%29%20-%201.20.1.jar`、
`https://cdn.modrinth.com/data/kj90pVdC/versions/iknco0SU/puzzleconsolidation-0.1-1.20.1_vanilla_craftable.jar`；
三件的 SHA-512 与发布方给出的值逐位一致。

## 二、候选定案（格式按**文件内描述符**判，不看项目级 `loaders`）

| 候选 | 1.20.1 件 | 格式（文件自述） | 依赖（文件自述） | 判决 | 归属 |
| --- | --- | --- | --- | --- | --- |
| Puzzle（Motschen，`3IuO68q1`） | `puzzle-fabric-2.3.0+1.20.1.jar` | Fabric：`fabric.mod.json` 在；**同 jar 另有 `META-INF/neoforge.mods.toml`（`neoforge [21.0,)`）** | `fabric`、`minecraft >=1.20 <=1.20.1`；jar-in-jar 内嵌 `midnightlib-1.9.2+1.20.1-fabric.jar`；**无 Iris / Oculus / Sodium** | 装配通过，**13 个注入点落地 5 个，8 条我方缺口** | 我方·注入层 |
| Puzzle Code（CristalGaming，`lQI4JCnA`） | `Puzzle Code [V2.2] (FORGE) - 1.20.1.jar` | Forge：`mods.toml`（`javafml`，`loaderVersion="[47,)"`）；同 jar 另有 `neoforge.mods.toml` | 仅 `minecraft=[1.20.1]`；mixin 配置为空（`mixins: []`、`client: []`） | 装配通过，0 注入（本就无 mixin），**18 条成员投影我方债** | 我方·成员投影表 |
| Puzzle Consolidation（Happy1speed，`kj90pVdC`） | `puzzleconsolidation-0.1-1.20.1_vanilla_craftable.jar` | Fabric：只有 `fabric.mod.json` | `fabric-api`、`fabricloader >=0.14.21`、`java >=17` | 注入面干净（1/1） | — |
| Puzzles Lib（Fuzs，`QAGBst4M`） | 既有语料 `PuzzlesLib-v8.1.36-1.20.1-Forge.jar` | Forge/Fabric 两条线 | — | **不是 Puzzle**，另一件东西 | — |

1.20.1 上标题以 `Puzzle` 开头的 Modrinth 项目共 5 个（`puzzle`、`puzzles-lib`、`puzzle-code`、`puzzle-consolidation`、
`puzzleds-custom-animals`，最后一个是资源包）。**Motschen 的 Puzzle 在 1.20.1 只有 fabric / quilt 件，没有 Forge / NeoForge 构建**；
NeoForge 支持属 1.20.4+ 那一代（其 `neoforge.mods.toml` 写 `neoforge [21.0,)`）。

## 三、五次运行的读数（每行都带运行标签）

| 运行标签 | 加载集合 | `--target-namespace` | 退出码 | 判决 / 汇总行 | Puzzle 自身 APPLIED / REFUSED |
| --- | --- | --- | --- | --- | --- |
| `puzzle-alone-mojmap` | Puzzle | mojmap | 1 | `REFUSED` + `tally LOADER_DEFECT=1` | 0 / 0（在注入面之前停） |
| `puzzle-fabricapi-mojmap` | Puzzle + Fabric API | mojmap | 0 | `assemble-only reached=injection … mods=56 libraries=98` | **5 / 8** |
| `puzzle-fabricapi-intermediary` | Puzzle + Fabric API | intermediary | 0 | 同上（`mods=56 libraries=98`） | **5 / 8**（与上一行逐数相同） |
| `code-alone-mojmap` | Puzzle Code | mojmap | 0 | `assemble-only reached=injection … mods=1 libraries=98` | 0 / 0 |
| `consolidation-fabricapi` | Puzzle Consolidation + Fabric API | intermediary | 0 | `assemble-only reached=injection … mods=55 libraries=98` | 1 / 0 |

聚合行（`puzzle-fabricapi-mojmap`）：`injection applied=372 located=0 refused=201 classes=187`。
按来源拆：Puzzle `5/8`、内嵌 MidnightLib `1/0`、Fabric API `366/193`（**Fabric API 自己的记录，不记到 Puzzle 头上**）。

### 3.1 单件（不装 Fabric API）——被拒的原文

```
artifact mod=puzzle gaps=0 verdict=REFUSED
REFUSED
refusal LOADER_DEFECT/DEPENDENCY_MISSING clause=none subject=assembly detail=DEPENDENCY_MISSING: 模组 midnightlib 声明必需依赖 fabric-resource-loader-v0，但本次加载集合里没有任何制品提供 fabric-resource-loader-v0（安装侧：它必须和这个模组装进同一个加载集合），声明范围 "*"（装配面在调游戏主类之前失败：这个码由 HostLauncher 产出，不挂契约条款）
tally CAPABILITY_GAP=0 LOADER_SELF_DEFECT=0 LOADER_DEFECT=1 MOD_DEFECT=0 MOD_CONFLICT=0 total=1
```

要点：**Puzzle 本体 `gaps=0`**（转换零缺口）；被拒的是它内嵌的 MidnightLib 要 Fabric API 的子模块。
把整包 `fabric-api` 放进同一集合后这条消失（`puzzle-fabricapi-*` 两次运行 `exit=0`）。

### 3.2 Puzzle 自己的 8 条拒绝（`puzzle-fabricapi-mojmap`，原文）

```
injection REFUSED net.puzzlemc.models.mixin.MixinModelElementDeserializer Inject net.minecraft.class_785$class_786#method_3410(Lcom/google/gson/JsonObject;)Lnet/minecraft/class_789; at=INVOKE Lorg/joml/Vector3f;mul(F)Lorg/joml/Vector3f; shift=AFTER by 1 code=INJECT_HANDLER_SHAPE_UNSUPPORTED
injection REFUSED net.puzzlemc.splashscreen.mixin.MixinSplashScreen Inject net.minecraft.class_425#method_18103(Lnet/minecraft/class_332;IIIIF)V at=HEAD code=HANDLER_NOT_STATIC
injection REFUSED net.puzzlemc.splashscreen.mixin.MixinSplashScreen ModifyArg net.minecraft.class_425#method_18103(Lnet/minecraft/class_332;IIIIF)V at=INVOKE net/minecraft/class_332.method_25294(IIIII)V ordinal=0 code=INJECTION_OUTPUT_UNVERIFIABLE_TYPE_ABSENT site=#36 arg@INVOKEVIRTUAL net/minecraft/class_332.method_25294(IIIII)V arg=4
injection REFUSED net.puzzlemc.splashscreen.mixin.MixinSplashScreen ModifyArg net.minecraft.class_425#method_18103(Lnet/minecraft/class_332;IIIIF)V at=INVOKE net/minecraft/class_332.method_25294(IIIII)V code=INJECTION_OUTPUT_UNVERIFIABLE_TYPE_ABSENT site=#50 arg@INVOKEVIRTUAL net/minecraft/class_332.method_25294(IIIII)V arg=4
injection REFUSED net.puzzlemc.splashscreen.mixin.MixinSplashScreen Inject net.minecraft.class_425#method_18819(Lnet/minecraft/class_310;)V at=TAIL code=HANDLER_NOT_ACCESSIBLE
injection REFUSED net.puzzlemc.splashscreen.mixin.MixinSplashScreen Inject net.minecraft.class_425#method_25394(Lnet/minecraft/class_332;IIF)V at=INVOKE Lcom/mojang/blaze3d/systems/RenderSystem;blendFunc(II)V shift=AFTER by 1 code=HANDLER_NOT_STATIC
injection REFUSED net.puzzlemc.splashscreen.mixin.MixinSplashScreen Inject net.minecraft.class_425#method_25394(Lnet/minecraft/class_332;IIF)V at=INVOKE Lnet/minecraft/class_332;method_51421()I ordinal=2 code=HANDLER_NOT_STATIC
injection REFUSED net.puzzlemc.splashscreen.mixin.MixinSplashScreen Redirect net.minecraft.class_425#method_25394(Lnet/minecraft/class_332;IIF)V at=INVOKE Ljava/util/function/IntSupplier;getAsInt()I code=HANDLER_NOT_STATIC
```

同一次运行里落地的 5 条：

```
injection APPLIED net.puzzlemc.gui.mixin.MixinOptionsScreen Inject net.minecraft.class_429#method_25426()V at=HEAD
injection APPLIED net.puzzlemc.models.mixin.MixinFaceBakery Inject net.minecraft.class_796#method_3463(Lorg/joml/Vector3f;Lnet/minecraft/class_789;)V at=HEAD
injection APPLIED net.puzzlemc.models.mixin.MixinModelElementDeserializer Inject net.minecraft.class_785$class_786#method_3403(Lcom/google/gson/JsonObject;)F at=HEAD
injection APPLIED net.puzzlemc.models.mixin.MixinModelElementDeserializer Inject net.minecraft.class_785$class_786#method_3405(Lcom/google/gson/JsonObject;)Lorg/joml/Vector3f; at=HEAD
injection APPLIED net.puzzlemc.models.mixin.MixinModelElementDeserializer Inject net.minecraft.class_785$class_786#method_3407(Lcom/google/gson/JsonObject;)Lorg/joml/Vector3f; at=HEAD
```

内嵌 jar 这条路是通的（`puzzle-fabricapi-mojmap`）：

```
injection APPLIED eu.midnightdust.core.mixin.MixinOptionsScreen Inject net.minecraft.class_429#method_25426()V at=HEAD
load-order tier=4 附属 artifact=puzzle-fabric-2.3.0+1.20.1.jar!/META-INF/jars/midnightlib-1.9.2+1.20.1-fabric.jar mod=midnightlib —— 必需依赖 fabric-resource-loader-v0，且没有改它的字节
```

### 3.3 Puzzle Code（`code-alone-mojmap`）

```
injection applied=0 located=0 refused=0 classes=30
injection member-projection requested=18 translated=0 via-refmap=0 refmap-absent=18 refmap-nokey=0 srg-miss=18 mojmap-miss=18 not-covered=18 tables=2 refmaps=0
```

### 3.4 Puzzle Consolidation（`consolidation-fabricapi`）

```
injection APPLIED net.happyspeed.puzzleconsolidation.mixin.ExampleMixin Inject net.minecraft.server.MinecraftServer#method_3735()V at=HEAD
```

## 四、8 条拒绝的定性：全部是我方债

| 现象 | 条数 | 机制（坐标） | 修复归属 |
| --- | --- | --- | --- |
| `HANDLER_NOT_STATIC` ×4、`HANDLER_NOT_ACCESSIBLE` ×1 | 5 | `src/main/java/dev/unimute/inject/injectAt/HandlerLookup.java:57-72`：实例处理器只在 `mergedIntoHost`（处理器所属类 == 正在变换的宿主类）时放行；private 处理器只在可见时放行。上游 Mixin 靠把处理器**合入目标类**给出接收者与可见性。本次 `net.puzzlemc.splashscreen.mixin.MixinSplashScreen` 的处理器一个都没合入（同一次运行里 `MixinOptionsScreen` 的实例处理器能过，说明不是整条合入路没通） | 注入层：处理器合入未覆盖这一支混入 |
| `INJECT_HANDLER_SHAPE_UNSUPPORTED` ×1 | 1 | 处理器 `getRotation(JsonObject, CallbackInfoReturnable<class_789>, Vector3f)`：回调对象不在参数末尾、后面还跟一个捕获的局部量，`InjectTransform` 的形状判据不认（码表 `failure/LedgerCodes.java:555`） | 注入层：处理器形状 |
| `INJECTION_OUTPUT_UNVERIFIABLE_TYPE_ABSENT` ×2 | 2 | 码表原文（`failure/LedgerCodes.java:591`）：「校验器拿到的类表里没有这条引用指向的类型：**加载器没把类型交进去**，不是字节被写坏了」 | 注入层：校验器类表 |
| Puzzle Code `member-projection not-covered=18` | 18 | 它的字节码写 mojmap 名（如 `net/minecraft/resources/ResourceLocation`），18 条成员引用在 `tables=2` 里一条都没覆盖（`srg-miss=18 mojmap-miss=18`，且 `refmaps=0`，不是 refmap 缺失） | 成员投影表覆盖 |

**没有一条 `MOD_DEFECT`**（`tally MOD_DEFECT=0`），也没有任何一条拒绝指向「模组引用了不存在的上游成员」。

一处属于制品自身形态、不构成拒绝的观测：`puzzle-models.accesswidener` 表头写 `intermediary`，6 条内容里 5 条写的是
mojmap 名（`net/minecraft/client/render/RenderLayer#of`、`RenderLayer$MultiPhaseParameters`、`RenderPhase$Texture`、
`Builder#texture`、`Builder#build`），只有 1 条是 intermediary（`class_785$class_786`）。我们按原文逐条解析、逐条列未应用原因。

记录缺口一条：`MixinSplashScreen` 的合入失败在日志里**没有任何一行**，只有下游 8 条拒绝行。按「我们做了 / 没做都要留痕」的口径，
这本身是缺陷，与上面 5 条同源。

## 五、最小证据：8 条拒绝涉及的键，我们索引里全部存在

`javap` 直读 `libs/minecraft-1.20.1-intermediary.jar`（名称用 `libs/maps/official-mojmap-intermediary-d725f882.tiny` 对回 mojmap）：

| 拒绝行里的键 | 我们索引里的事实 |
| --- | --- |
| `class_429#method_25426()V` | `protected void method_25426();`（`class_429` = `OptionsScreen`） |
| `class_785$class_786#method_3410(Lcom/google/gson/JsonObject;)Lnet/minecraft/class_789;` | 类存在（`BlockElement$Deserializer`，返回 `BlockElementRotation`）；同族 `method_3403/3405/3407` 本次全部 APPLIED |
| `class_796#method_3463(Lorg/joml/Vector3f;Lnet/minecraft/class_789;)V` | 存在（`FaceBakery`；MixinFaceBakery 本次 APPLIED） |
| `class_425#method_18103(Lnet/minecraft/class_332;IIIIF)V` | `private void method_18103(class_332,int,int,int,int,float);`（实例方法；`class_425` 是启动画面覆盖层，映射表 mojmap 名写作 `LoadingOverlay`；`class_332` = `GuiGraphics`） |
| `class_425#method_18819(Lnet/minecraft/class_310;)V` | `public static void method_18819(class_310);`（**静态**） |
| `class_425#method_25394(Lnet/minecraft/class_332;IIF)V` | `public void method_25394(class_332,int,int,float);`（实例） |
| `com/mojang/blaze3d/systems/RenderSystem#blendFunc(II)V` | `public static void blendFunc(int,int);`（`remap=false` 的 mojmap 目标，索引里就是这个名字） |
| `class_332#method_51421()I` | `public int method_51421();` |

处理器侧（`javap -p` 读制品）：
`private static void puzzle$initSplashscreen(MinecraftClient, CallbackInfo)`、
`private void puzzle$betterBlend(...)`、`private void puzzle$renderSplashBackground(...)`、
`private int puzzle$modifyBackground(IntSupplier)`。
**实例处理器配实例目标、private static 处理器配 static 目标——这正是上游 Mixin 的合法形态**，所以这 8 条不能记成模组写错。

## 六、能说 / 不能说

能说（读数支持）：

1. Puzzle 的 1.20.1 件**能转换、能装配、能进注入面**（`gaps=0`，`exit=0`），不是「加载器不认这一件」。
2. 它的 13 个注入点里 5 个落地、8 个被我方拒绝，**8 条全部是我方债**（处理器合入 / 处理器形状 / 校验器类表）。
3. 「不支持因为它依赖 Iris/Oculus 那类渲染加载器」是错的：`depends` 里没有 Iris；`net/puzzlemc/gui/compat/IrisCompat`
   对 `net/irisshaders/iris/api/v0/IrisApi` 的引用只出现在 `lambda$init$3` 一个方法体里（按需解析），加载期不需要 Iris 在场。
4. 单件被拒的唯一原因是 Fabric API 子模块缺失（安装侧），不是 Puzzle 本身。
5. 换 `--target-namespace`（mojmap ↔ intermediary）两种喂法，Puzzle 的数逐条相同（5/8），
   所以这 8 条不是「多描述符 ⇒ 按 mojmap 判」造成的假缺口。

不能说：

1. **不能说 Puzzle 干净通过**。注入面 5/13 落地，按项目口径这是「带未实现项」，记 REFUSED（我方债），不进分子。
2. **不能拿本次读数断言访问放宽（access widener）如何**。`--assemble-only` 不加载目标类，全部 AW 条目必然印成
   `access-widener not-applied … reason=target-class-not-in-load`——那是这一档的定义，既不是缺口也不是通过。
3. **不能断言进世界能玩**。装配面不含入口点执行、注册表、事件派发；这三项要真启动才有读数。
4. **不能把 Puzzle Code 的 18 条算成 Puzzle 的记录**——那是另一件制品（Forge / MCreator 生成），归属在成员投影表覆盖。

## 七、对外一句话

> 按现行加载器（`main@e238db745`）的装配面实测：Minecraft 1.20.1 的 Puzzle 2.3.0 能成功读取、转换并装配到注入面，
> 13 个注入点中 5 个生效；未生效的 8 个全部是加载器自身尚未实现的注入能力（处理器合入与处理器形状、校验器类表），
> 没有任何一条指向模组写错。它不依赖 Iris、Oculus 或 Sodium，单件加载时会因为内嵌的 MidnightLib 需要 Fabric API 的
> 子模块而被拒绝——把 Fabric API 一起装上即通过。所以「Puzzle 不被支持」这个说法，准确的表述是
> 「部分注入尚未实现，责任在加载器这一侧」。

## 附：复现

```bash
# 语料（SHA-512 见 §一）
mkdir -p ~/.capy/work/corpus-puzzle
curl -fL -o ~/.capy/work/corpus-puzzle/puzzle-fabric-2.3.0+1.20.1.jar \
  'https://cdn.modrinth.com/data/3IuO68q1/versions/iDnrnpRl/puzzle-fabric-2.3.0%2B1.20.1.jar'
# 一次运行（每件一个进程；不起游戏）
java -cp <loader-classpath> dev.unimute.host.LoaderMain --assemble-only --game-dir <dir> \
  --mappings libs/maps/official-mojmap-intermediary-d725f882.tiny \
  --libraries D:/Minecraft/meta/libraries \
  --version-json libs/version-json/1.20.1-47.4.28.json \
  --target-namespace mojmap \
  D:/Minecraft/meta/versions/1.20.1-47.4.28/1.20.1-47.4.28.jar \
  ~/.capy/work/corpus-puzzle/puzzle-fabric-2.3.0+1.20.1.jar \
  ~/.capy/work/corpus1201/fabric-api-0.92.12+1.20.1.jar
```
