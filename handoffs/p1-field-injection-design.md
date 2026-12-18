# P1 成员通道：给原版类补成员（设计页，B 档）

> 2026-12-18 主导者裁定 A（只补方法）后要求先把 B 的设计写成一页，让 B 不再是未知量。
> **本文件不改变任何代码**，只固定形态、读档路径、判据与失败码。

## 0. 现在是什么形态

上游 Forge 有大量成员**不在自己名下**，而是打在**原版类**上（`ItemStack`、`Block`、`BlockEntity`、`Entity` …）。
模组字节码直接 `invokevirtual` 到那些原版类，所以「类在、成员不在」的后果是 `NoSuchMethodError`。

我们今天的三种处置：

| 处置 | 形态 | 债务标记 |
| --- | --- | --- |
| 接口 `default` 带码抛 | 成员名在接口上有，体抛 `UnsupportedOperationException` | `FORGE_PATCH_MEMBER_ABSENT` |
| 接口 `default` 真实现 | 语义等价、只是放置位置不同 | `SHIM_IMPLEMENTED_PER_INSTANCE` 等 |
| 不声明 | 模组链接期就失败（明确） | 缺口表 `fill` 行 |

**A 档（本轮已裁定）**：只补**方法**——`ItemStack#getBurnTime`、`Block#getRailDirection`/`isFlexibleRail`/`canSustainPlant`、
`IntrinsicHolderTagProvider#getKey` 这类**主体自足**的成员，体按上游字节码照抄。

**B 档（本页）**：要补**实例字段**的那一类——`BlockEntity#getPersistentData` 的 `forgeData`、
`Entity#getFluidTypeHeight` 的 `forgeFluidTypeHeight` 表。**没有字段就没有数据源**，接口层补不出来。

## 1. 通道形态（方法）

沿用 `getCapability` 那条已走通的路（`#833`/`#835`/`#843`：声明式注入源 → 宿主按条目改写原版类 → 台账记账）。
每条条目至少带五格：

```
target    = net/minecraft/class_2248            # 原版类（intermediary 名）
member    = getRailDirection(Lclass_2680;...)   # 名字 + 描述符（**必须成对**）
access    = public
body      = <上游字节码原文 / 对应接口的同名体>
evidence  = javap -p -c <上游类> 的字节码行号或接口方法全名
code      = HOST_MEMBER_PATCHED                  # 台账码
```

补的方法是**桥接**：真正实现仍在我们自己的 `IForge*` 接口里，注入体只做「`this` → 静态实现」的转发。
**不许**在注入体里写业务逻辑——否则同一语义两处实现，将来只改一处就会出现「接口对、原版类错」。

## 2. 通道形态（字段）

字段比方法多三件事，缺一件就是「看起来有了」：

1. **声明**：`private <T> forgeXxx;` 注入到原版类，**不进公开面**（模组不直接读它，只经由方法）。
2. **构造器初始化**：所有构造器路径都要走到。原版类构造器可能有多个重载，**漏一个就会出现「某些实例字段为 null」**。
   判据：注入后逐个构造器核对（字节码级，不是抽样）。
3. **读档/反序列化后重建**：见下一节。

失败形态：注入体拿不到字段（给定版本的类形态不符）→ **带码拒绝该条目并继续加载其余条目**，码沿用
`HOST_MEMBER_PATCH_ABSENT`（或本批新增 `HOST_FIELD_PATCH_ABSENT`），并在启动摘要写一行「本次放弃了哪些补丁成员」。

## 3. 读档路径（B 的关键，不能含糊）

给原版类加字段以后，**对象从 NBT 重建时字段是空的**——这不是理论问题，是必然：

| 类 | 读档入口（本仓已核） | 写档入口（本仓已核） |
| --- | --- | --- |
| `BlockEntity` | `class_2586.method_11014(class_2487)` | `method_11007(class_2487)` |
| `Entity` | **待核（未验证）**：`class_1297` 上以 `class_2487` 为参的恢复方法名本页未取到 | 同上 |

所以字段型条目必须同时注入**两条钩子**：

- 读：在 `method_11014` **返回前**用同一个 `CompoundTag` 重建字段（从 `forgeXxx` 子标签读）；
- 写：在 `method_11007` **调用前**把字段写回同一个 `CompoundTag`。

三种失败形态各有结局（按本项目既有口径）：

| 情形 | 结局 |
| --- | --- |
| 标签里没有这个子标签 | **正常**：字段保持初始值（上游同样如此） |
| 子标签存在但读不懂（类型不符） | 带码拒绝该实体/方块的加载，**不静默吞** |
| 我们的钩子没挂上（版本形态变了） | 启动期带码拒绝该条目，摘要里列出来 |

`Entity` 那条恢复入口**必须先取到真名再写页**——本页把它记成「待核」，是因为本仓还没取到；
按仓库规矩**未取到不许当结论**，B 开工第一步就是把这条补上。

## 4. 判据

1. **零模组闸扩到字段**：`host-patch none targets=0` 之外新增 `host-patch-field class=*` 计数必须为 **0**
   （零模组时我们不改原版类的字段表，与不改成员表同理）。
2. **每个字段条目两条用例**：①字段真的在（字节级 `javap` 或 ASM 读入产物）；②读档往返——存一次再读一次，值不变。
3. **每个方法条目两条用例**：①成员真的在（同上）；②真实制品调用不再 `NoSuchMethodError`（或按上游语义的等价断言）。
4. **台账**：每条补丁一行 `HOST_MEMBER_PATCHED` / `HOST_FIELD_PATCHED`，带 target、member、evidence；
   启动摘要一节「本次对原版类做了哪些修改」逐条列出（190 已经在做这一节）。

## 5. B 之后：⑦ slave/staged 注册表

`RegistryManager#getRegistry(ResourceLocation, RegistryManager)` **不是成员问题，是机制问题**：
上游是「从属注册表向属主管理器要一份 staged 副本」，需要 `registries` 的 BiMap、`persisted` 集合与
`ForgeRegistry.copy(RegistryManager)`。它不在这条通道的射程内，单独排（记在此处，免得被当成「再补一个成员」）。

## 6. 与 A 的衔接

A 档落完之后，`modifier-exceptions.tsv` 里 8 条 `FORGE_PATCH_MEMBER_ABSENT` 会分成两半：

- **主体自足**（`getBurnTime`、Block 的三条、`getKey`）→ A 档改回 `abstract` 并登记为已补；
- **要字段**（`getPersistentData`、`getFluidTypeHeight`、`isInFluidType`）→ 继续带码抛，正文点名「需要字段，见本页 §2/§3」。

`STALE-EXCEPTION` 会替我们盯这件事：A 档补一条，对应登记行就必须删；删漏了闸会红。
