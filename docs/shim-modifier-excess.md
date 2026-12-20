# shim 修饰符 excess 登记（`Modifier parity` 的 `bucket=excess` 一侧）

工作清单来自 CI `Modifier parity` 的 52 条原文（run 50659102115）。本文件只登记**不改回上游**的那些，
每条必须带判据与证据；没有证据的一律写「未验证」，不编理由。

列：`坐标	上游	我们	basis	处置	理由/证据`

## 处置分布（52 条）

| 处置 | 条数 |
| --- | --- |
| 改回上游形态 | 27 |
| 登记 EXCESS-REGISTERED | 23（2 条有调用点 + 21 条实现体读实例状态，编译期即证） |
| 未验证 | 0 |
| 保持更严（我们 `final`、上游非 `final`，不是 excess） | 2 |

**那 21 条为什么只能登记**：试过改成 `static`，`compileJava` 直接编不过——实现体要读**接口实例状态**，
改成 `static` 就得改签名（把实例当参数传）并改语义，那不是修饰符对齐。云端原文（run 50662713554）：

```
ListenerList.java:92: error: non-static variable lists cannot be referenced from a static context
FMLConfig.java:87/124: error: non-static variable loaded / values cannot be referenced from a static context
FMLConfig.java:91/95/103/112: error: non-static method raw(ConfigValue) cannot be referenced from a static context
ModWorkManager.java:79/80/83/84: error: non-static variable queue cannot be referenced from a static context
```

## 改回上游（27 条，已落主干）

`a775ae7b8`（2 条）：`BasicItemListing#price/price2/priceMult` → `protected final`；`InterModComms$IMCMessage#getModId` → `final`。

`c1d3ca369`（21 条）：
- 收窄为 `protected`：`BasicItemListing#forSale/maxTrades/xp`、`CompoundIngredient#<init>(List)/#invalidate()`、
  `ListenerList#getInstance(int)`、`ListenerList$ListenerListInst#forceRebuild()/#shouldRebuild()`、
  `FMLModContainer#acceptEvent(Event)`、`PathPackResources#resolve(String[])`
- 补 `final`：`Target#getASMType()`、`FluidInteractionRegistry$InteractionInformation#{equals,hashCode,toString}`、
  `ServerStatusPing#toString()`、`ServerStatusPing$ChannelData#{equals,hashCode,toString}`、
  `PermissionDynamicContextKey#{equals,hashCode,toString}`

`2f1f3c82f`（4 条）：`ForgeConfig#<init>`、`ResourcePackLoader#<init>` → `public`；
`DifferenceIngredient#<init>(Ingredient,Ingredient)`、`IntersectionIngredient#<init>(List)` → `protected`。

## 登记 EXCESS-REGISTERED（2 条，有证据）

| 坐标 | 上游 | 我们 | basis | 理由与证据 |
| --- | --- | --- | --- | --- |
| `net/minecraftforge/eventbus/ListenerList#clearBusID(I)V` | static | default | baseline | 我们的垫片把它做成接口 `default`，仓内有实例调用点：`grep -rn "\.clearBusID(" src/main/java` 命中 1 处。改 `static` 会连带改调用点，属结构改动 |
| `net/minecraftforge/accesstransformer/Target#targetName()Ljava/lang/String;` | abstract | default | baseline | 同上：接口 `default` + 仓内实例调用点 1 处（`grep -rn "\.targetName("`）。上游是抽象方法（由实现类提供），我们的垫片把默认实现放在接口上 |

## 登记 EXCESS-REGISTERED（21 条：实现体读实例状态，编译期即证）

上游是 `static`/`abstract`，我们的垫片是 `default`。改成 `static` 时 `compileJava` 报「non-static … cannot be
referenced from a static context」（上列四行原文），即实现体读实例状态；改它需改签名与语义。逐条坐标：

`ListenerList#unregisterAll(int,IEventListener)`、`EventListenerHelper#getListenerList(Class)`、
`EventListenerHelper#isCancelable(Class)`、`FMLConfig#defaultConfigPath()/#getBoolConfigValue/#getConfigValue/#getIntConfigValue/#getListConfigValue/#load()/#updateConfig`、
`ModWorkManager#parallelExecutor()/#syncExecutor()/#wrappedExecutor(Executor)`、
`ModWorkManager$DrivenExecutor#driveOne()/#selfDriven()`、`HandshakeHandler#packetNeedsResponse(class_2535,I)`、
`MixinEnvironment#getPhase()`。

## 保持更严（2 条，不是缺陷）

`org/spongepowered/asm/mixin/MixinEnvironment$CompatibilityLevel#DEFAULT`、
`#MAX_SUPPORTED`：上游 `non-final`、我们 `final`。**我们更严**不是 excess，保持原样，不登记。

## 我们更窄但按上游收窄待判的 2 条（不在这 52 条里，单列备查）

`ModelBuilder$ElementBuilder$FaceBuilder#<init>(ElementBuilder)`（上游 package、我们 public）、
`HandshakeHandler#<init>()`（上游 private、我们 public）：仓内 `new FaceBuilder(` 命中 1 处（自己用），
`new HandshakeHandler(` 命中 0 处。收窄需要连调用点一起判，留作下一笔。
