# 那三条红线断言的是**机制**，不是需求（给 host 侧改写者）

## 事实（`#816` head `860eb3c1b`，run `49912145129`）

| 红线 | 断言原文 | 实际 |
| --- | --- | --- |
| `HostClassLoaderShimVsModPriorityTest#fabricEntryInterfaceStaysWithTheLoaderEvenWhenTheModCarriesIt` | `入口接口是加载器身份：模组自带同名类也必须由我们作答` | `expected: HostClassLoader@6fbf5db2 but was: jdk.internal.loader.ClassLoaders$AppClassLoader@639fee48` |
| `HostShimSourceTest#shimClassesAreDefinedByTheHostLoaderNotTheAppLoader` | `Fabric 入口接口同样由宿主定义` | 同上 |
| `HostLoaderSignatureIsolationTest#samePackageBothSidesStayInOurLoaderAndCarryNoSigner` | 同包两侧都该在我们的加载器里 | 同族 |

三条写成的是「**谁 define 它**」（机制），而需求是两件事：

1. **身份族垫片赢**（模组自带同名类时，解析到的**是我们垫片的字节**）；
2. **一个名字只有一个 Class 对象**（模组侧与宿主侧拿到的是同一个 `Class`，`instanceof` / 强转才不会炸）。

`#816` 把这几族交给应用加载器之后，**只要模组侧解析到的仍是同一份垫片字节**，需求依旧满足；
红的是「断言把 define 者写死」，不是「垫片输了」。所以处置是**改断言、不改机制**。

## 替代断言（两条，比「谁 define」强且换实现不假红）

### 不变量 A：一个名字一个 Class 对象

```java
Class<?> modSide  = modLoader.loadClass("net.fabricmc.api.ModInitializer");   // 模组侧入口拿到的
Class<?> hostSide = host.loadClass("net.fabricmc.api.ModInitializer");        // 宿主侧拿到的
assertSame(modSide, hostSide, "同一个名字必须是同一个 Class 对象，否则 instanceof 与强转当场失效");
```

这条正是 `dev.unimute.host.FabricModIndex$Container` 那个 `ClassCastException` 的最小复现——
**它红 ⇒ 真的有两个定义者；它绿 ⇒ 不管谁 define，身份都是同一份。**

### 不变量 B：模组自带同名类时，解析到的仍是垫片字节

```java
Class<?> resolved = host.loadClass("net.fabricmc.api.ModInitializer");       // 制品里也带了同名类
byte[]   actual   = readAll(resolved.getResourceAsStream("/net/fabricmc/api/ModInitializer.class"));
assertArrayEquals(HostClassLoader.shimBytes("net/fabricmc/api/ModInitializer").orElseThrow(), actual,
        "模组自带同名类不许改写我们的身份面：解析到的必须是垫片字节");
```

字节比较用**全量** sha256/数组相等，不用类名、不用 `getClassLoader()`——后者正是被写死的那种机制断言。

## 两族的方向不要搞混（`#812`/`#816` 的分界）

| 族 | 谁赢 | 该断言什么 |
| --- | --- | --- |
| `net/fabricmc/api/**`、`net/fabricmc/loader/**` | **垫片**（身份） | 不变量 A + B |
| `net/fabricmc/fabric/**` | **模组**（上游是一个模组） | 不变量 A（同一 Class 对象）+ 字节 sha256 **等于上游那份**（见 `handoffs/mod-first-test-inputs.md` 的四个真 FQN） |

`fabric/**` 那一向的字节基准我已在 `handoffs/mod-first-test-inputs.md` 给到每个类的上游 sha256（前 16 位供人读，落地请用全量）。

## 边界

- 本文只给判据形态，不改 `host/**`，不改既有用例（三条用例的归属在 host 侧，由它的写者改）。
- `VersionIdentityAbsentCodeTest#aContractThatDropsTheMcpRowThrowsTheRegisteredCode`（`NoSuchFieldException: versions`，
  `:95` 反射读的私有字段已改名）**与本议题无关**，归 161 那批。

---

# fixture 规格：反向一向（模组不带 ⇒ 垫片兜底）怎么造

**先说事实**：语料里**没有现成输入**——`handoffs/fabric-api-overlapping-shims.tsv` 实测
`net/fabricmc/fabric/**` 我们垫的 75 个类上游 fabric-api 0.92.12 **全都有**（overlap 75 / ours-only 0）。
所以这一向必须**造**。两形状都行，第 1 种最省事。

## 形状 1：最小 mod jar（推荐）

| 项 | 内容 |
| --- | --- |
| 文件 | `@TempDir` 里现造一只 `.jar`，条目只有 `fabric.mod.json`（`{"schemaVersion":1,"id":"fixture","version":"1.0.0"}`），**不含任何 `.class`** |
| 探针 | `net/fabricmc/api/ModInitializer`（身份族，垫片必须赢） |
| 期望 | `host.loadClass("net.fabricmc.api.ModInitializer")` 成功；读回字节 **等于** `HostClassLoader.shimBytes("net.fabricmc.api.ModInitializer")` |
| 对照 | 同一棵树上再跑一次「模组自带同名类」的 fixture（见 `handoffs/mod-first-test-inputs.md` ①），两条的**唯一变量是模组带不带这个类** |

## 形状 2：截断的真 fabric-api

| 项 | 内容 |
| --- | --- |
| 文件 | 把 `fabric-api-0.92.12+1.20.1.jar` 里的 `fabric-renderer-api-v1-0.92.12.jar` 整只**去掉**再打一只 |
| 探针 | `net/fabricmc/fabric/api/renderer/v1/Renderer` |
| 期望 | 上游这份没有该类 ⇒ 由我们的垫片供字节（字节 == `shimBytes`） |
| 注意 | 这条**只造输入、不下载**：截断在测试里对 `@TempDir` 的副本做，别改 corpus 原件 |

## 两种形状都要求的断言形态

1. **字节相等**（全量 sha256 / `assertArrayEquals`），不用 `getClassLoader()`、不用类名——理由同上文「不变量 B」；
2. **成对出现**：同一 FQN 的「模组带」与「模组不带」两条必须在同一个测试类里，否则「唯一变量是模组带不带」这句话没人能核；
3. 反例（判据不是常量）：把 fixture 里**加上**同名类后，同一条断言必须变红——这条证明判据真的在看「谁供字节」。
