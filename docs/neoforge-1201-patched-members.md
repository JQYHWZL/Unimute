# NeoForge 1.20.1 补丁面：能不能就地打出 patched 成员表

日期：2026-12-26　输入：`~/.capy/work/neoforge-src/NeoForge-1.20.1/patches`（661 个 `.java.patch`）+
只读 1.20.1 客户端 jar（`libs/minecraft-1.20.1-intermediary.jar` 等）

## 结论

**不能**按 `src/main/resources/patched-members/forge-1.20.1-c23138f8.tsv` 的口径（**字节码差集**）就地打出来。
**能**打出一张**声明级近似**表（补丁 `+` 行的成员声明），但这张表只是补丁面的下界，不能冒充字节码表。

| 口径 | 输入 | 能否就地做 | 产物 |
| --- | --- | --- | --- |
| 字节码差集（`tools/patched-members/gen.py`） | patched client jar + 原版 jar + 映射表 | **不能** | 无 |
| 声明级近似（`tools/patched-members/from_patches.py`） | 补丁树 + 映射表 | 能 | `libs/patched-members/neoforge-1.20.1-from-patches.tsv`（269 条） |

### 为什么字节码表做不出来

`gen.py` 的输入是「打完补丁的客户端**字节码**」。补丁树是 Java 源码 diff，要变成字节码得：

1. 先把 1.20.1 客户端反编译成 mojmap 源码（本机没有反编译源，也没有反编译器）；
2. 把 661 个 `.patch` 打到源码上；
3. 用 NeoGradle / Gradle 编译 patched client jar（要联网拉依赖；本机 `D:/Minecraft/meta/libraries/net/neoforged`
   不存在，`~/.gradle` 缓存里也没有 neoforged 制品）。

这三步任何一步都不在「只读客户端 jar + 补丁树」能覆盖的范围内。所以按字节码口径**补不出来**。

## 能就地做的：声明级近似

```bash
python tools/patched-members/from_patches.py \
  --patches "$(cygpath -w ~/.capy/work/neoforge-src/NeoForge-1.20.1/patches)" \
  --mc-version 1.20.1 --loader neoforge --loader-version 47.1.x \
  --out libs/patched-members/neoforge-1.20.1-from-patches.tsv
```

读数（本次实跑）：

```
patches=661 files=661 declarations=269 unresolved=162 nested_or_body=98 type_decls=80
```

- `declarations`：在 `+` 行里、被括号深度判为类体层级的成员声明（方法 / 字段 / 构造器）。
- `unresolved`：看起来是声明但签名里的类型翻不出 1.20.1 intermediary 名（多是签名跨多行 / 泛型嵌套）。
- `nested_or_body`：出现在更深括号层级（内层类、匿名类、方法体里的声明），没算。
- 字段：`mc_version loader loader_version owner owner_mojmap name descriptor mods visibility kind patch_file patch_line`。

### 这张表有多全（拿 Forge 1.20.1 做校对）

用同一脚本跑 Forge 1.20.x 补丁树（`~/.capy/work/src-read/MinecraftForge-1.20.x/patches`，622 个 patch），
对 `forge-1.20.1-c23138f8.tsv`（字节码差集，1643 行）：

| 项目 | 数 |
| --- | ---: |
| 声明级近似抽出的行 | 268 |
| 与字节码表按 (owner_mojmap, name, kind) 交集 | 199 |
| 字节码表总行 | 1643 |
| 其中 `lambda$` 合成名 | 389 |
| 非 lambda 方法 | 926（其中 public 656 / private 208） |
| 字段 / 方法 / lambda | 328 / 926 / 389 |

结论：声明级近似只覆盖字节码表的 **199/1643（12.1%）**，主要漏在三处：编译器合成物（lambda、桥方法）、
跨多行的签名、以及补丁里不是「声明」而是「改已有成员访问位/加接口实现」的形态。
**所以它只能是补丁面的下界，不能当 patched 成员表用**（不要塞进 `src/main/resources/patched-members/`
的 `manifest.properties` 注册表）。

## 2026-12-27 复核

- 复算声明级近似表：`python tools/patched-members/from_patches.py --patches C:/Users/Administrator/.capy/work/neoforge-src/NeoForge-1.20.1/patches --mapping libs/maps/mojmap-intermediary-a577a487.tiny --mc-version 1.20.1 --loader neoforge --loader-version 47.1.x --out ...` → `patches=661 files=661 declarations=269 unresolved=162 nested_or_body=98 type_decls=80`，产出 sha256 `dcf1aafcbbff6e638380049f9e5eb91e6544fe12983e297f4ea0f73ff83f6e5e`，与已落表的 `libs/patched-members/neoforge-1.20.1-from-patches.tsv` 逐字节一致。
- 本机仍无 patched client jar：`D:/Minecraft/meta/libraries/net/neoforged` 不存在；`~/.gradle` 缓存无 `neoforged` 制品；`~/.m2` 不存在；`~/.capy/work` 与 `D:/Minecraft/meta` 下没有任何 1.20.1 NeoForge patched client jar。
- 另试一条本地路并确认走不通：用 `client-1.20.1-20230612.114412-srg.jar` 解出目标类 → 本机 `cfr.jar` 反编译 → 套 `.patch`。反编译输出与 Forge 官方反编译源格式不一致（如常量带 `(int)` 强转），且补丁 hunk 是 `@@ -N,M +_,K @@` 无行号格式，`patch` 在第一块就报 `missing line number`。本地输入做不出字节码级差集。
- 缺的输入（要出字节码表只有这些）：NeoForge 1.20.1 patched client jar（`net/neoforged/neoforge/1.20.1-47.1.x/...-client.jar` 或等效的补丁后客户端）或可离线编译 patched client 的完整 NeoForge 源码 + 依赖（当前只有 `patches/` 树）。

## 官方 maven 上有什么（2026-12-27 查）

- NeoForge 1.20.1 的制品挂在 **`net.neoforged:forge`** 坐标下（不是 `net.neoforged:neoforge`；后者只有 20.2+/21.x 的新版）。
  目录 `https://maven.neoforged.net/releases/net/neoforged/forge/1.20.1-47.1.106/`（1.20.1 最新，2024-05-28）只发布：
  `changelog.txt`、`installer.jar`、`.pom`、`sources.jar`、`universal.jar`、`userdev.jar` —— **没有 `-client.jar`**（没有 patched client 这一项）。
- 本地 `D:/Minecraft/meta/libraries/net/minecraftforge/forge/1.20.1-47.4.28/forge-1.20.1-47.4.28-client.jar` 是 Forge 的，不是 NeoForge 1.20.1 的补丁树产物；拿它代替会混两张补丁面。
- 怎么补：从上面目录取 `forge-1.20.1-47.1.106-installer.jar`（LegacyInstaller v3）在联网机器上执行安装（`java -jar …-installer.jar`，或解出里面的 binpatch 用 ApplyBinPatches 对 vanilla 1.20.1 client.jar 打补丁），得到 patched client jar 后，用 `tools/patched-members/gen.py --patched-client <该 jar> --vanilla-intermediary <1.20.1 vanilla intermediary jar> --mapping libs/maps/mojmap-intermediary-a577a487.tiny --srg-named --mojmap-srg libs/maps/mojmap-srg-780bea7c.tiny --mc-version 1.20.1 --loader neoforge --loader-version 47.1.106` 生成，再按 `manifest.properties` 的格式登记。非字节码口径的声明级近似仍保留为下界，不注册。
