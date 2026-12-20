# 上游补丁层：按需应用

## 一句话

上游对原版类做的那些补丁（摘 `final`、放宽构造器、往类上补静态成员），我们**只应用本次加载真的有人需要的那几条**；
没被需要的一条都不应用，原版类字节保持原样。每应用一条，日志里有一行说清「哪条补丁、哪个类、因为哪件制品、证据是什么」。

## 语义（为什么不是「调用那一刻才改」）

JVM 在 `defineClass` 那一刻就把字节定死，所以「模组调用时才补」在字节层面不可能。正确的落法是：

1. **装配期**（任何原版类被定义之前）扫本次加载集合里每个类的常量池，算出「谁引用了哪条补丁的目标」——
   要继承 `Ingredient` 的类，`super_class` 就是它；要调 `MappedRegistry.getKnownRegistries()` 的类，
   常量池里就有那条 `Methodref`。Java-in-Jar 里的制品一起扫（`META-INF/jars/**`、`META-INF/jarjar/**`）。
2. **只把被需要的那几条**应用到宿主视图上，每条打一行
   `UPSTREAM_PATCH applied id=… target=… member=… because=<制品>!<类>(<证据>)`。
3. **没被需要的**既不打日志也不应用：`UpstreamPatchLayer#apply` 返回**同一个数组**，调用方据此区分「改了」与「没改」。
   零模组启动时原版类与游戏 jar 逐字节相同，这条对照因此成立。

判据不按模组 id、不按制品名，按**字节码引用**：Forge 生态没有一条元数据写着「我用到 Ingredient 可继承」，
按声明判会漏掉绝大多数，漏掉的症状是模组在链接期撞 `NoSuchMethodError`、而报错指向它自己。

## 唯一清单 + 唯一应用器

| 东西 | 唯一位置 | 说明 |
| --- | --- | --- |
| 全量目录（机器可读） | `rules/upstream-patches.tsv` | 3531 条：上游 `patches/**` 的每一处改动 + 上游 `accesstransformer.cfg` 的每一条放宽 |
| 全量目录（人读） | `docs/upstream-patches.md` | 同一次生成、同一份 `id` |
| 生成器 | `tools/upstream-patches/extract_upstream_patches.py` | `--check` 只比对不写：产物过期即退出码 1 |
| 已实现的那几条 | `dev.unimute.host.patch.UpstreamPatchTable` | 每条的 `id` 必须能在目录里查到（用例逐个核） |
| 需求计算 | `dev.unimute.host.patch.UpstreamPatchDemand` | 扫制品字节码 → 需求 + 证据 + 冲突 |
| 应用器 | `dev.unimute.host.patch.UpstreamPatchLayer` | 挂在 `host/ViewPatches` 流水线的**第一步** |

`ViewPatches` 是编译视图与运行期视图共用的那一条次序，所以「同一批类在两套视图里落出同一组 access 位与成员」
是定义而不是巧合：

```
upstream-patches → widening(AT∪AW) → class-transforms → static-members → interfaces
```

**别人要打补丁只能走这个入口**：在 `UpstreamPatchTable` 加一行（带上游依据 + 「原版确实没有这一项」的核对形态），
其余不用改。自己再写一份 applier 就等于出现了第二条真相。

## 迁移清单（收口成一份，按风险从低到高）

现有几条线也在改原版类。它们要迁进来的顺序与前提如下：

| 序 | 现在在哪 | 迁进本层后需求判据 | 前提 / 代价 |
| --- | --- | --- | --- |
| 1 | `host/ClassTransforms` 的类级白名单里 `class_1856` 那一行 | 模组类 `super_class`/`interfaces` 指向它；或成员引用指向它 | **已迁（2026-12-20）**：白名单只剩 `class_1886`；`ClassTransformsTest` 与 `ViewPatchesParityTest` 两条既有断言按新语义翻正，注释里写明旧断言为何过期 |
| 2 | AT 资产里「上游比我们多出来的 61 行」（含 Ingredient 那两行） | 制品引用该目标类（类级行）或 `类#成员`（成员级行） | **已迁（2026-12-20）**：`forge-47.4.28.cfg` 删掉 Ingredient 两行（457→455），差集由 `tools/upstream-patches/derive_at_extra.py` 生成 `upstream-only-47.4.28.cfg`（61 条），应用器 `host/UpstreamWidening` 走 `AccessTransformers` 的**按规则过滤**入口 |
| 3 | `host/patch/StaticMemberPatch` + `ForgePatchMembers`（donor 补成员） | 制品引用了 `类#成员`（目标原版类看官方名，接口 default 看 `net/minecraftforge/**` 的本名） | **已迁（2026-12-20）**：表按需求键过滤行，空需求 ⇒ 一行不选、目标类集合为空；donor 仍负责取字节 |
| 4 | `host/InterfaceInjection`（补 `implements IForge*` 与换超类） | 本次制品引用了该接口**或**加载器自己的垫片引用了它（我们的 `IForgeBlock` 会 `(IForge*) (Object) vanilla` 收窄） | **已迁（2026-12-20）**：`retainReferenced` 按接口逐行收窄，换超类也要判需求 |

第 1 条是**同一件事有两条 owner**，第 2 条是**同一份数据有两个应用时机**——这两处不收口，
「哪条补丁改了这个类」在日志里就永远答不全。

## 判据（可重算）

| 判据 | 读数形态 |
| --- | --- |
| 没需求 ⇒ 一个字节不动 | `UpstreamPatchLayer.apply` 返回**同一个数组**（`assertSame`） |
| 有需求 ⇒ 改到点子上 | `Ingredient`：`ACC_FINAL` 摘掉、构造器 `private`→`protected`；`MappedRegistry`：`getKnownRegistries`/`markKnown`/`KNOWN` 三个成员齐、两个构造器都在 `return` 前调 `markKnown` |
| 有需求 ⇒ 有证据 | `UPSTREAM_PATCH applied id=… target=… because=<制品>!<类>(<证据>)` |
| 两条需求相反 ⇒ 带码拒绝 | `ACCESS_TRANSFORMER_FINAL_CONFLICT`，点名「哪条补丁要摘 final」与「哪件制品的 AT 要保住 final」 |
| 没写的补丁不许存在 | 每条已实现条目与它的配套条目，`id` 都必须在 `rules/upstream-patches.tsv` 里查得到 |

## 下一档：`behavior` 补丁（Window 早期介入 / 配方 tag 语义）

这两件事要的都不是「改 access 位」也不是「补一个静态成员」，而是**改既有方法体**。本层目前只有
`CLASS_ACCESS` / `MEMBER_ACCESS` / `STATIC_MEMBER` 三档，所以它们还没法按需应用——不是没做，是缺一档。

| 需求 | 目录里的行（`rules/upstream-patches.tsv`） | 要改的方法体 | 为什么现有三档接不住 |
| --- | --- | --- | --- |
| Window 早期介入（窗口先立起来、再给标题/图标） | `UP-694e8197`（`Window.java:7`，`glfwCreateWindow` 换成 `ImmediateWindowHandler.setupMinecraftWindow` + `positionWindow` 守卫）、`UP-05af319d`（`:17`）、`UP-b2dc4a5a`（`:25`，帧缓冲为 0 时回落 `updateFBSize`） | `class_1041` 的三处方法体 | 不是新增成员、也不是摘 access 位：要把上游那一份**体**落进原方法，并要求 `net/minecraftforge/fml/loading/ImmediateWindowHandler` 这个垫片在场 |
| 配方材料的 tag 语义（`Ingredient` 的失效计数、`TagValue` 的序列化与提示） | `Ingredient.java:48-56` 一组（`invalidateAll` / `checkInvalidation` / `markValid` / `invalidate` / `isSimple` / `serializer`）、`:95`（`TagValue` 网络写）、`:118`（空 tag 提示） | `class_1856.method_8105`（`getItems`）等 | 与上面同形：既有方法体要插入一次 `checkInvalidation()` 并新增配套成员，缺一条就变成假实现（缓存永远不失效） |

**这一档已落地**（`Kind.BEHAVIOR`，`2026-12-20`）：`UP-c82f4193` 已能把 `Ingredient` 的成员组整组搬进宿主/编译视图。
下面这段是当时的判据，保留下来当规格：`Kind.BEHAVIOR` —— 条目携带「上游补丁后的方法体」与「落点（类 + 名字 + 描述符）」，
应用器把 donor 里那一份体搬过来（复用 `inject/patch/ClassPatchAppender` 的搬运路径），需求判据按模组是否引用该方法
（与 `MEMBER_ACCESS` 同一条），并且**整条搬或整条拒**：半个体（只补成员不改调用点）比不补更糟，因为它看起来生效了。

判据不变：没需求时字节不动（`assertSame`）、应用时打 `UPSTREAM_PATCH applied id=…`、两条相反要求带码拒绝。

### 上游补丁后的方法体从哪来（已核实）

`D:/Minecraft/meta/libraries/net/minecraftforge/forge/1.20.1-47.4.28/forge-1.20.1-47.4.28-client.jar`
里有**补丁后的客户端类**（与 `preflight/host/ForgePatchDonorMain` 吃的是同一份输入）。实测 `Ingredient`：

```
public class net.minecraft.world.item.crafting.Ingredient …
  private static final java.util.concurrent.atomic.AtomicInteger INVALIDATION_COUNTER;
  private int invalidationCounter;
  public static void invalidateAll();
  public net.minecraft.world.item.ItemStack[] m_43908_();   ← getItems（宿主里是 class_1856.method_8105）
  public final boolean checkInvalidation();
  protected final void markValid();
  protected void invalidate();
  …（javap -p -c 里 checkInvalidation 有 2 处调用点：m_43908_ 与 m_43931_）
```

这份输入是 **SRG 成员名**（`m_43908_`），宿主是 intermediary（`method_8105`），中间要过一次
`libs/maps/srg-intermediary-a11f5271.tiny` 的投影——与 `ForgePatchDonorMain` 现有的那条搬运路径同一件工具。

### 这一档的原子性（「整条搬或整条拒」的可执行形态）

一个 `BEHAVIOR` 条目是一个**成员组**，不是单个方法：`getItems` 的体里调用 `checkInvalidation()`，
而后者读 `INVALIDATION_COUNTER` 与 `invalidationCounter`。所以条目要么把「字段 + 3 个新方法 + 2 个替换后的方法」
整组落下去，要么一条都不落——半组的表现是 `NoSuchFieldError`/`NoSuchMethodError` **或者**（更坏）
方法被替换了、计数字段没补上，于是缓存永远不失效而日志里写着 `applied`。

## 实测

真实宿主字节（`libs/minecraft-1.20.1-intermediary.jar`）+ 用例现场用 ASM 造的制品：

```
NEG ingredient same-array=true registry same-array=true
POS ingredient final-before=true final-after=false ctor-before=private ctor-after=protected changed=true
POS registry changed=true getKnownRegistries=true markKnown=true ctors-hooked=2
CONFLICT code=ACCESS_TRANSFORMER_FINAL_CONFLICT（点名补丁 id 与制品名）
NESTED nested-demand-visible=true sites=4
RESULT passed=6 failed=0（UpstreamPatchLayerTest）
RESULT passed=6 failed=0（ClassTransformsTest）
RESULT passed=5 failed=0（ViewPatchesParityTest，含零需求反例 withoutDemandIngredientKeepsFinalInBothViews）
```

按需 AT（61 条）的逐类读数，41 个目标类逐个取 sha256 比：

```
EXTRAS rules=61 owners=41 mapped-targets=41
ZERO-DEMAND same=41 changed=0      ← 零模组：装配前后宿主字节逐类 sha256 相同
ONE-DEMAND  applied=1 unchanged=40 ← 只引用 CriteriaTriggers.m_10595_：只有 class_174 变，其余 40 个逐字节不变
```

③ 静态成员补丁（16 个目标类）与 ④ 接口注入（78 行）同口径：

```
STATIC ZERO-DEMAND classes=16 same-array=16 changed=0 skipped=16 rows=0
STATIC ONE-DEMAND  key=class_1297#getCapability rows=1 applied-classes=1 untouched=15
IFACE  ZERO-DEMAND rows=78 dropped=78 same-array=78 changed=0
IFACE  ONE-DEMAND  iface=…IForgeAdvancementBuilder dropped=77 applied-classes=1 untouched=77
```

## 已知边界

- **`Ingredient` 的恒开入口已删除**（AT 资产两行 + `ClassTransforms` 白名单那一行），现在它只由本层按需应用；
  产品日志里 `UPSTREAM_PATCH applied id=UPA-1af479b9` 出现在真有制品要继承它时，零需求时该类的字节与游戏 jar 相同。
- 恒开那份 `forge-47.4.28.cfg`（455 条）仍然恒开：它是「我们答的这个 Forge 版本」的 API 面，不属于「上游多出来的补丁」。
  这两类必须分开——把它们并成一个数，会让「没装相关模组也改原版字节」重新混进来。
- 目录里 `behavior` 那 1919 条（改既有成员体内的行为）**不进本层**：它们改的是上游自己的调用链，
  我们的宿主按原版行为跑。列出来是为了让「上游改过这里」可查。
- 需求扫描读的是常量池引用；**反射调用的目标读不到**（`Class.forName("…")` + `getMethod("getKnownRegistries")`）。
  这类模组在扫描里不会产生需求，属于已知边界，不是「没人需要」。
