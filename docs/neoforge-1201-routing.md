# 1.20.1 的 NeoForge 模组文件要走 NeoForge 路径：最小改动方案（待批，不实现）

## 结论先行

今天 1.20.1 的 NeoForge 模组文件**全程走 Forge 转换器**。判据其实已经算出来了，但**没有接回路由**：
`adapt/identity/ForgeLineIdentity#judge` 会给出 `verdict=ambiguous decisive=net-neoforged-references`，
`LoaderClaims#withIdentity` 只把它 `println` 出去、并在需要时记一笔 `LOADER_FAMILY_AMBIGUOUS` 未实现项，
`Chosen#format()` 仍然是 `FORGE`，于是 `AdapterRegistry` 分派到 Forge 适配器。

后果（三条，都是「按 Forge 装载」直接导致的）：

| 现象 | 原因 |
| --- | --- |
| 入口点找不到 | NeoForge 模组文件的 `@Mod` 是 `Lnet/neoforged/fml/common/Mod;`，Forge 转换器只认 `Lnet/minecraftforge/fml/common/Mod;`，于是「零 `@Mod` 类」→ `FORGE_ENTRYPOINT_AMBIGUOUS` / `FORGE_ENTRYPOINT_CONSTRUCTOR_NOT_UNIQUE` 一类 |
| 依赖读错 | NeoForge 1.20.1 的依赖块写 `type="required"`，Forge 方言是 `mandatory=true`；Forge 转换器按 Forge 方言读，`type` 进「不认识的键」 |
| 每件都记一笔未实现项 | `convert/ForgeLineGap` 按引用范围逐件产 `LOADER_FAMILY_AMBIGUOUS`——未实现项是真的，但它是「我们没分流」的未实现项，不是「1.20.1 分不清」的未实现项 |

本方案的核心主张：**这不是「再造一个转换器」，是把已经算出来的判定接回路由**。

---

## 1. 判什么形态（判据表）

| 证据 | 强度 | 从哪里读 | 为什么成立 |
| --- | --- | --- | --- |
| 有类带 `Lnet/neoforged/fml/common/Mod;` 注解 | **强（正）** | 类字节（`LoaderClaims` 已有常量 `NEOFORGE_MOD_ANNOTATION`） | 这个注解 1.20.1 的 Forge 不存在 |
| 有类引用 `net/neoforged/**`（含反射串） | **强（正）** | 类字节（`NeoForgeIdentityReferences.scan` 已实现） | 同上；1.20.1 的 Forge 线模组文件一处都不该有 |
| `[[dependencies.<id>]]` 里出现 `modId="neoforge"` | **强（正）** | `mods.toml` 文本 | NeoForge 模组文件必须依赖 `neoforge`；Forge 模组文件依赖 `forge` |
| 有类引用 `net/minecraftforge/**` 且无上面任何一条 | **反证** | 类字节 | 这条对 1.20.1 的 NeoForge 也成立（它沿用 Forge 包），所以它只在「没有正向证据」时用来断言 Forge |
| `loaderVersion="[47,)"` / 版本号 47.x | **不是判据** | `mods.toml` | Forge 47.4.28 与 NeoForge 47.1.x **共用 47 这套编号**，拿它判等于两边都对 |
| `META-INF/neoforge.mods.toml` | **强（正）** | 条目名 | 1.20.2+ 的形态；今天已按 NeoForge 处理，本方案不动 |

三条强证据**任一成立**即判 NeoForge。三条都不成立、且有 `net/minecraftforge` 引用 → Forge。
全都不成立 → 保持今天的行为（按 Forge 兜底 + 记 `LOADER_FAMILY_AMBIGUOUS`），**不新增默认值**。

## 2. 在哪判（三处，都不新开判据）

### 2.1 `convert/LoaderClaims.java` —— 把判定接回 `Chosen`

- `withIdentity(...)` 今天已经调用 `ForgeLineIdentity.judge(evidence)`（`LoaderClaims.java:520-533`）。改动：
  - 新增 `record Routed(Format declared, Format effective, ForgeLineIdentity.Judgement judgement)`；
  - `Chosen` 增加字段 `routed`（缺省等于 `declared`，兼容既有构造）；
  - 新增 `Chosen#effectiveFormat()`：`routed.effective()`。
- **不新写判据**：`judge` 的四个分支原样复用；只是把 `AMBIGUOUS + Cue.NEOFORGE_MOD_ANNOTATION` /
  `Cue.NEOFORGED_REFERENCES` 这两支从「歧义」改成「判 NeoForge」。
- 判定只在**描述符是 `META-INF/mods.toml`** 时生效；`fabric.mod.json` 与 `neoforge.mods.toml` 两条路不受影响。

### 2.2 `convert/NestedModules.java` / `host/LoaderPipeline.java` —— 调用点

两处都只读 `chosen.format()`。改动是把它们改成读 `chosen.effectiveFormat()`（各一行）。
**公共路径仍然不认识任何格式实现类**：#1200 建好的注册点不变。

### 2.3 `convert/neoforge/NeoForgeAdapter.java` —— 单元内选描述符

今天 `NeoForgeAdapter#descriptorEntry()` 返回 `META-INF/neoforge.mods.toml`，`convert` 也只认它。改动：
按模组文件实际有的那份选——

```
META-INF/neoforge.mods.toml 有 → 用它（1.20.2+ 形态）
否则 META-INF/mods.toml 有   → 用它（1.20.1 形态）
```

这条**留在单元内**：公共路径只问「按 neoforge 转」，不问用哪个文件。

## 3. 怎么与 Forge 线分开（转换器侧的三条差异）

| 差异 | 1.20.1 形态（`mods.toml`） | 1.20.2+ 形态（`neoforge.mods.toml`） | 处理 |
| --- | --- | --- | --- |
| 入口点注解 | `Lnet/neoforged/fml/common/Mod;` | 同上 | 已经是 NeoForge 转换器的行为，无需改 |
| 依赖方言 | `mandatory=true/false`（Forge 方言）+ `side` | `type=required/optional/...` | **必须两种都读**：否则改路由会把正常件判死（见 §5 风险） |
| 侧别 | 顶层 `clientSideOnly`（Forge 方言） | 注解 `dist` | 同上，两种都接受 |

实现落点：
- `NeoForgeConverter` 的 `private static final String MODS_TOML = NeoForgeModsToml.PATH`（`NeoForgeConverter.java:83`）
  改成实例字段，构造器多一个描述符参数；
- `depend/NeoForgeModsToml` 的解析入口接受 `descriptor`（它已经是「按内容解析」，主要是错误信息里印的路径）；
- 依赖与侧别两条方言判断放进 `NeoForgeConverter` 的既有分支（合并读，不新增第二份判据）。

## 4. 留什么痕（三条，都要可 grep、可复算）

1. **改路由的行**（新）：
   ```
   LINE_ROUTED artifact=<file> declared=forge routed=neoforge cue=<Cue.label> refs=<n> annotations=<n>
   ```
   与既有 `identity family=forge-line …` 同一前缀家族，`grep '^LINE_ROUTED'` 就能把「本次改判了几件、凭什么」数出来。
2. **未实现项的记录要平**：`LOADER_FAMILY_AMBIGUOUS` 的产出条件收紧为「仍然按 Forge 兜底」。
   被改路由的件**不再记**这一项——未实现项还了，不是还没实现的部分不见了（报表上这一栏应该减少，减少的件数必须等于 `LINE_ROUTED` 的行数）。
3. **适配器缺席时的行为变化**：NeoForge 单元被摘掉（`adapters-removable` 作业的 neoforge 腿）时，这些件从今天的
   「按 Forge 跑」变成 `FORMAT_ADAPTER_ABSENT`。这是**有意的行为变化**，属于「这一版不带这种格式」，
   启动摘要里由 `AdapterRegistry#absenceNotes()` 逐条印出来。

## 5. 用例（5 条，正反各留一侧）

| # | 输入 | 断言 |
| --- | --- | --- |
| 1 | `mods.toml` + 类带 `Lnet/neoforged/fml/common/Mod;` | `effectiveFormat()==NEOFORGE`，且入口点解析得到（不再 `FORGE_ENTRYPOINT_*`） |
| 2 | `mods.toml` + 依赖块 `modId="neoforge"`、零 `net/neoforged` 引用 | 同上（描述符级证据单独成立） |
| 3 | `mods.toml` + 只引用 `net/minecraftforge` | `effectiveFormat()==FORGE`（不许被新判据误吸） |
| 4 | 两侧都有（`net/minecraftforge` **与** `net/neoforged`） | 明文规则：按 `@Mod` 注解所属包判；注解不在 neoforged 侧则 **仍按 Forge** 并留 `LINE_ROUTED … declined=ambiguous` |
| 5 | NeoForge 单元被摘除 + 一件判为 NeoForge 的模组文件 | 拒绝码 `FORMAT_ADAPTER_ABSENT`（与 `adapters-removable` 作业同一条判据） |

用例 4 是这套改动唯一可能伤到玩家的地方，必须先立规则再写代码。

## 6. 不做什么

- 不动 `contracts/**`、`schema/**`（不新增条款；`LOADER_FAMILY_AMBIGUOUS` 的登记与标签都不变）；
- 不引入上游 jar，不改运行期身份答复（`ForgeLineIdentity.isForge()/isNeoForge()` 说的是垫片怎么回，不是字节判出什么）；
- 不碰 1.20.2+ 的 `neoforge.mods.toml` 路径（今天已正确）；
- 不改 `adapters-removable` 作业的判据（新用例会自动进入两条腿的基线差分）。

## 7. 风险与工作量

**风险（按代价排序）**

1. **误判 Forge→NeoForge**：45 个测试模组里引用了 `net/neoforged` 的有 2 件（多合一兼容件）。它们会从 Forge 方言走到 NeoForge 解析；
   缓解＝依赖方言双读（§3）+ 用例 3/4。
2. **两份方言各写一份**：这是本仓反复踩的坑（「两处各写一份判据早晚分叉」）。判据只放在转换器里一份，`NeoForgeModsToml` 只做语法。
3. **未实现项的记录对不上**：`LINE_ROUTED` 行数与 `LOADER_FAMILY_AMBIGUOUS` 的减少量必须相等，否则报表两头都不可信。这一条要进验收口径。

**工作量**：4 处产品改动（`LoaderClaims` 路由、两个调用点各一行、`NeoForgeConverter`/`NeoForgeAdapter` 描述符参数化）+ 5 条用例。
不新增契约条款、不改冻结清单。
