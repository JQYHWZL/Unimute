# shim 修饰符处置记录（`Modifier parity` 的 52 条）

**本文件不再是豁免清单。** 它记录 52 条修饰符差异**每一条怎么改成上游形态**，不登记任何一条不改。

判据只有一条：CI `Modifier parity`（`tools/classgate/shims/fabric/check_modifiers.py`）的
`mismatches=0`，且 `modifier-excess-allow.tsv` / `modifier-exceptions.tsv` 里**没有一条属于这 52 条**。

复验命令（与 CI 同一份输入，`--upstream-jar` 缺省自动发现 `forge-1.20.1-47.4.28-universal.jar`）：

```bash
bash scripts/gradle-with-retry.sh --max-workers=1 compileJava
python3 tools/classgate/shims/fabric/check_modifiers.py \
  --baseline libs/shim-upstream-surface-fe28d5b9.tsv.gz \
  --classes build/classes/java/main \
  --exceptions tools/classgate/shims/fabric/modifier-exceptions.tsv
```

2026-12-21 在本机跑出的原样末行（同一棵树、同一份 baseline/jar/例外表）：

```
OK: compared=5550 mismatches=0 missing=0 excess=0 excepted=11 excess-registered=36 stale-exceptions=0
stale-entries=0 upstream_source=baseline+jar refs_source=45 artifacts
```

`excepted=11` 是 `modifier-exceptions.tsv` 里那 11 条**产品会印给玩家的**例外（`FORGE_PATCH_MEMBER_ABSENT` 等，
不属于这 52 条）；`excess-registered=36` 是 `modifier-excess-allow.tsv` 里既有的可见性/`final` 具名通道，
**也不属于这 52 条**。这 52 条一条都不在两张表里。

---

## 上游判据怎么取

基线 `libs/shim-upstream-surface-fe28d5b9.tsv.gz` 的 `access` 列（ASM 十进制；`0x08 = ACC_STATIC`、
`0x400 = ACC_ABSTRACT`、`0x10 = ACC_FINAL`）：

```bash
zcat libs/shim-upstream-surface-fe28d5b9.tsv.gz | awk -F'\t' '$1=="MEMBER" && $2=="<类内部名>"'
```

「包内可见」这一类基线看不见（它只收 public/protected），只有 `--upstream-jar` 那条路看得见。

---

## 一、本批落地（2026-12-21，28 条，全部对齐）

落地提交：见本批 push 到 `main` 的那一条（`git log -1 --format=%h -- docs/shim-modifier-excess.md`）。

### A. 上游 `static`、我们实例（15 条）——状态改成静态字段，方法改 `static`，调用点跟着改

| 坐标 | 上游 | 改法 |
| --- | --- | --- |
| `FMLConfig#defaultConfigPath()` | static | `values`/`loaded` 改静态字段，7 个方法全 `static`（静态初始化块填缺省值） |
| `FMLConfig#getBoolConfigValue(ConfigValue)` | static | 同上 |
| `FMLConfig#getConfigValue(ConfigValue)` | static | 同上 |
| `FMLConfig#getIntConfigValue(ConfigValue)` | static | 同上 |
| `FMLConfig#getListConfigValue(ConfigValue)` | static | 同上 |
| `FMLConfig#load()` | static | 同上（`LOADED[0] = true`） |
| `FMLConfig#updateConfig(ConfigValue, Object)` | static | 同上 |
| `ModWorkManager#parallelExecutor()` | static | 方法改 `static`；无实例状态 |
| `ModWorkManager#syncExecutor()` | static | 同上，并返回同一个驱动式执行器（上游就是单例语义的门面） |
| `ModWorkManager#wrappedExecutor(Executor)` | static | 同上，每次包一个新实例 |
| `EventListenerHelper#getListenerList(Class)` | static | 方法改 `static`；按类缓存表本来就是静态字段 |
| `EventListenerHelper#isCancelable(Class)` | static | 同上 |
| `ListenerList#clearBusID(int)` | static | `lists` 改静态字段，方法改 `static` |
| `ListenerList#unregisterAll(int, IEventListener)` | static | 同上 |
| `HandshakeHandler#packetNeedsResponse(class_2535, int)` | static | 方法改 `static` |

多实例语义逐类核过（这是「能不能静态化」的唯一真问题）：

- `FMLConfig`：配置是进程一份（同一份 `fml.toml`），上游也没有「每实例一份配置」，静态化不改变语义。
- `ModWorkManager`：驱动队列改静态后，`syncExecutor()` 与 `wrappedExecutor()` 共享同一条队列。**这不是退化**：
  包装式执行器把任务直接交给被包装的执行器、`driveOne()` 恒答「没有剩余」，所以它不会去偷队列里的任务；
  队列只由排队式那一个实例使用——与上游「驱动队列唯一」一致。
- `ListenerList`：静态化后所有外壳共用同一张 `busId → 分桶表` 映射。上游的 bus id 是全局唯一分配的
  （每个事件类一个），映射本来就是进程唯一一份；分桶、`HIGHEST → LOWEST` 的顺序、`unregister` 的
  「只摘一次」都不变。
- `EventListenerHelper`：按事件类缓存的那张表本来就是 `static final`，方法去实例化不影响它。

### B. 上游 `abstract`、我们具体（3 条）——按上游改成抽象，由子类作答

| 坐标 | 上游 | 改法 |
| --- | --- | --- |
| `Target#targetName()` | abstract（1025） | `Target` 改抽象类，`targetName()` 抽象；新增静态解析入口 `Target.parse(String)` + 私有子类 `Target$Parsed` 提供实现。调用点（`AccessTransformerList`、相容用例）一起改 |
| `ModWorkManager$DrivenExecutor#driveOne()` | abstract（1025） | `DrivenExecutor` 改抽象基类，`driveOne()`/`selfDriven()` 抽象；私有子类 `ModWorkManager$Driven` 同时答「排队」与「直交」两种形态；`queue` 改静态 |
| `ModWorkManager$DrivenExecutor#selfDriven()` | abstract（1025） | 同上 |

`Target` 的上游形制是三个子类（`ClassTarget`/`FieldTarget`/`MethodTarget`）各答一格；本仓一条解析、
一个子类答三态，所以多了一条 `Target#parse`（已按 `intentional` 登记缺口表，见下）。

### C. 上游实例、我们 `static`（1 条）——改回实例方法

| 坐标 | 上游 | 改法 |
| --- | --- | --- |
| `MixinEnvironment#getPhase()` | default（实例，access=1） | 去掉 `static`。模组写的是 `MixinEnvironment.getCurrentEnvironment().getPhase()`；仓内零静态调用点 |

### D. `final`（7 条）——两个方向都按上游

| 坐标 | 上游 | 我们 | 改法 |
| --- | --- | --- | --- |
| `ServerStatusPing#equals(Object)` | non-final | final | 去掉 `final` |
| `ServerStatusPing#hashCode()` | non-final | final | 去掉 `final` |
| `ServerStatusPing$ChannelData#equals(Object)` | final | non-final | 补 `final` |
| `ServerStatusPing$ChannelData#hashCode()` | final | non-final | 补 `final` |
| `ServerStatusPing$ChannelData#toString()` | final | non-final | 补 `final` |
| `MixinEnvironment$CompatibilityLevel#DEFAULT` | non-final | final | 去 `final`（上游 access=9） |
| `MixinEnvironment$CompatibilityLevel#MAX_SUPPORTED` | non-final | final | 去 `final`（同上） |

「我们更严」也是不一致：`CompatibilityLevel` 那两个字段本仓没有任何写入点（`grep -rn
"CompatibilityLevel\.\(DEFAULT\|MAX_SUPPORTED\) *=" src/` 为空），去掉 `final` 只改形态、不改行为。

### E. 可见性（2 条，只有 `--upstream-jar` 看得见）

| 坐标 | 上游 | 我们 | 改法 |
| --- | --- | --- | --- |
| `HandshakeHandler#<init>()` | private | public（隐式） | 补 `private HandshakeHandler()`：握手处理器由加载器装配，模组不 new 它 |
| `ModelBuilder$ElementBuilder$FaceBuilder#<init>(ElementBuilder)` | package | public（隐式） | 补包内可见的无参构造器：面由 `ElementBuilder#face(direction)` 建 |

这两条原先写在「单列备查、不在这 52 条里」，**以闸门为准**：它们是 `MISMATCH`，不修就到不了 `mismatches=0`。

---

## 二、前几批已落主干（27 条，保持不动）

- `a775ae7b8`（2 条）：`BasicItemListing#price/price2/priceMult` → `protected final`；
  `InterModComms$IMCMessage#getModId` → `final`。
- `c1d3ca369`（21 条）：
  - 收窄为 `protected`：`BasicItemListing#forSale/maxTrades/xp`、`CompoundIngredient#<init>(List)/#invalidate()`、
    `ListenerList#getInstance(int)`、`ListenerList$ListenerListInst#forceRebuild()/#shouldRebuild()`、
    `FMLModContainer#acceptEvent(Event)`、`PathPackResources#resolve(String[])`
  - 补 `final`：`Target#getASMType()`、`FluidInteractionRegistry$InteractionInformation#{equals,hashCode,toString}`、
    `ServerStatusPing#toString()`、`ServerStatusPing$ChannelData#{equals,hashCode,toString}`、
    `PermissionDynamicContextKey#{equals,hashCode,toString}`
- `2f1f3c82f`（4 条）：`ForgeConfig#<init>`、`ResourcePackLoader#<init>` → `public`；
  `DifferenceIngredient#<init>(Ingredient,Ingredient)`、`IntersectionIngredient#<init>(List)` → `protected`。

## 三、口径核对：52 这个数怎么对上

旧文档的分法是「27 改回 + 23 登记（21 静态/抽象 + 2 有调用点）+ 2 保持更严」。**按闸门实测，这份分法与代码不符**，
逐条核过之后以代码为准：

1. 旧「21 条」的枚举里混进了 3 条已经在 `c1d3ca369` 收窄成 `protected` 的坐标
   （`ListenerList#getInstance`、`ListenerListInst#forceRebuild/#shouldRebuild`）——它们在闸门上早已不是差异；
   而旧清单把 `ListenerList#getInstance`/`forceRebuild`/`shouldRebuild` 写成「要改 `static`」也是错的：
   基线里这三条的 access 是 4（`protected`，实例方法）。
2. 旧清单漏了 5 条 `final`（`ServerStatusPing#{equals,hashCode}`、`ServerStatusPing$ChannelData#{equals,hashCode,toString}`
   的相反方向）与 2 条包内可见性（`HandshakeHandler#<init>`、`FaceBuilder#<init>`）——它们都在闸门的 `MISMATCH` 里。
3. 所以「合并后剩余的 28 条」不等于「旧文档的 23 + 2」。地址是同一个：**以上游 access 列为准，不以旧清单为准**。
4. 老实话：旧文档的 52 里有 **4 个坐标从未被点名**（「21 条」只枚举了 17 条），所以那个 52 无法逐条核对。
   本批的口径不是「凑够 52 条」，而是「闸门的差异清零」——闸门清空即视为这 52 条全部对齐，
   它比任何一份手写清单更硬：`compared=5550 mismatches=0`。

---

## 四、配套改动（同一批）

- `libs/shim-surface/shim-surface-gaps.tsv`（垫片成员面缺口表，`ShimSurfaceCompletenessTest` 的判据）：
  - 新增 3 行：`MEMBER Target#parse`（`intentional`）、`CLASS Target$Parsed`（`own-class`）、
    `CLASS ModWorkManager$Driven`（`own-class`）——抽象化必然带出的新类型，逐个写明为什么模组链接不到它；
  - 删除 6 行过期行：`HandshakeHandler#<init>`、`FaceBuilder#<init>`（本批收窄后 EXTRA 消失）＋
    `ForgeConfig#<init>`、`ResourcePackLoader#<init>`、`DifferenceIngredient#<init>`、`IntersectionIngredient#<init>`
    （`2f1f3c82f` 放宽后 MISSING 已消失，当时漏删）。
- `libs/shim-surface/shim-surface-fill-baseline.txt`：棘轮只拦涨，本批四格全降，按实测数字下调并写明来处。
- `tools/classgate/shims/fabric/modifier-excess-allow.tsv`：删掉已失效的
  `InterModComms$IMCMessage#getModId` 一行（`a775ae7b8` 之后它已经与上游一致，闸门在打 `STALE-ENTRY`）。

## 五、没有再登记什么

`ListenerList#clearBusID` 与 `Target#targetName` 的原登记**已撤销**：前者改 `static`（唯一实例调用点
`ListenerListInst#dispose()` 一起改），后者改 `abstract`（实现搬到 `Target$Parsed`）。
本文件里没有任何一条「保持现状」的登记。
