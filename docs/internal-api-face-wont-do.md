# 内部私有 API 面：这一轮不做的那几条，以及理由

这份清单只收**模组直接引用过、而我们明确不做**的内部成员（范围来自 45 件 1.20.1 制品的常量池扫描，
复算脚本与三张表在交接目录 `UNIM-315/handoffs`）。「不做」不是「还没做」：每一条都要能说出为什么做了更糟。

## 一、Forge FML 的加载状态机（`ModLoader` / `FMLLoader` / `LoadingModList` / `ModFileInfo` / `ModContainer`）

涉及成员：`ModContainer` 16 条、`ModFileInfo` 13 条、`FMLLoader` 11 条、`LoadingModList` 8 条、`ModLoader` 7 条。

**理由**：这些成员不是「取值」，是 **FML 自己的加载阶段机**在工作：
`ModContainer#modLoadingStage`、`#activityMap`、`#buildTransitionHandler` 是阶段迁移的记录，
`ModLoader#loadMods/finishMods/gatherAndInitializeMods` 是那台阶段机的驱动，
`ModFileInfo#getConfigList/requiredLanguageLoaders/usesServices` 要读 FML 的 `mods.toml` 模型。

复刻它们的**唯一办法**是在我们里面再养一台 FML——那正好违反「唯一主导原则」第 1 条（上游加载器不进运行期、
不承担加载职责）。我们已经用 `FabricModIndex` + `ModContainer` 的取值面回答了模组真正会问的那部分
（`isLoaded`、`getModContainerById`、`getMods`、`getModFileById`）；把阶段机也搬过来，等于让两套阶段机
同时对同一个模组推进，而失败会记到模组头上（`MOD_DEFECT`），这是我们最不该制造的错。

**处置**：整族按 `deferred` 挂在垫片线（`UNIM-117`）名下；真正出现「模组读阶段机」的真机证据时再按证据补。

## 二、`cpw.mods.modlauncher.**`（5 个类，2 个有成员引用）

`Launcher`、`ModuleLayerHandler`、`TransformerAuditTrail` 等。

**理由**：ModLauncher 是**上游的启动器**，不是模组 API。模组引用它通常是两种情况：① 它是 coremod/插件体系的一部分
（那要整条 launcher 生命周期）；② 它被模组自己的工具链带进来、运行期根本走不到。两种情况都不该由我们提供实现。
**不做的代价**：这类模组在链接期得 `NoClassDefFoundError`；**做的代价**：我们要复刻一个别人的启动器，
并与自己的注入管线抢同一个字节入口——后者会让「谁改了字节」重新变成说不清的事。

## 三、`MixinEnvironment#getOption(MixinEnvironment.Option)`

**理由**：上游的 `Option` 是一张带阶段门槛的表（每个选项在哪个 phase 可读、默认值、是否只读）。我们没有这张表，
**答一个假布尔会让模组按错误的配置分支走**（例如它以为 `obfuscation` 关着，于是按明文名去找成员）。
宁可缺成员（`NoSuchMethodError`，一眼看出是我们没做），也不给一个编的 `false`。
与这条相对的是 `getSide()/getVersion()/getCompatibilityLevel()`——那三条我们答得出真事实，所以是真实现。

## 四、`net.fabricmc.loader.impl.**`

**理由**：45 件语料里**引用数为 0**（类引用、描述符、字符串三处都查过）。这不是「我们不做」，
是这批制品不需要；将来出现引用再按同一套判据补。

## 五、`IMixinTransformer` 的逐类变换方法

`transformClassBytes` / `transformClass` / `generateClass` / `computeFramesForClass` / `reload`。

**理由**：我们的注入是**装配期成批**完成的（`InjectionEngine#apply`），没有一个「类进来、字节出去」的回调点。
上游这几条的正确行为由 mixin 自己的配置状态机决定；抄过来而状态机是空的，结果是「调用成功但一个字节没改」——
比抛更糟。所以这五条带码拒绝（`SHIM_MEMBER_UNIMPLEMENTED` + 成员名 + 原因），
`getExtensions()`、`audit()` 两条是真实现。
