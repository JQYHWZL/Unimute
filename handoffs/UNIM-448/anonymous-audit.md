# UNIM-448 / 子线程 1 — net/fabricmc 在册匿名/合成 `$N` 类审计

**结论**：`libs/shim-surface/fabricmc-in-registry-classes.tsv` 的 291 条在册缺失类均为
`sweep` 的 `absent-class`：144 条 `package-info` 与 147 条 `$N`/匿名/局部类。

- **144 条 package-info**：不是缺口。上游字节 144/144 均在 jar 内，公开成员数为 **0**；
  它们只是包声明/包注解，没有可声明 API。
- **147 条匿名/合成类**：不是缺口。其中 145 条是 javac 匿名内部类（`InnerClasses.inner_name=0`），
  2 条是 javac 局部类（`FabricDataGenHelper$1BuilderData`、`ItemGroupsMixin$1ItemGroupPosition`）。
  104 条带有 209 条 `missing` 成员行；其余 43 条无公开非合成成员。
  209 条成员全部是父类型公开方法的覆写 / record 生成成员 / 局部实现细节，**没有独立可声明的 API 面**。

统计核对（`~/.capy/work/family-sweep-fabric-shim/after-now.tsv`，family=`net/fabricmc/`）：

| 指标 | 数值 | 构成 |
| --- | ---: | --- |
| missing 成员 | 792 | **209 = 104 个匿名类** + 583 其他缺失类 |
| absent-class | 291 | **147 $N/匿名类** + **144 package-info** |
| TSV 行数 | 291 | 147 anonymous / 144 package-info |

## 审计方法（可复现）

读取的上游字节与 sha256（与 `tools/shim-surface/upstream-src.manifest` 一致）：

| 来源 | sha256 | 说明 |
| --- | --- | --- |
| `fabric-loader-0.15.11.jar` | `f58fca271b5b48dd4f8faad792b09002439e8444d50af670b8493de3b2d85f08` | `net/fabricmc/loader/**` |
| `fabric-api-0.92.2+1.20.1.jar` | `4500f844c45573d039d68d3963c9885aa9de7712670216e0ad3e5df16c6770fc` | 顶层 + `META-INF/jars/` 下 52 个嵌套 jar |

对 147 个 `$N` 类逐个解析 classfile（constant pool / `InnerClasses` / `EnclosingMethod` / `Record` /
methods / fields），并用 **`sample supertype` 闭包** 判定每条 missing 成员是否为父类型覆写；
父类型搜索覆盖 fabric-loader / fabric-api（含嵌套 jar）、MC `client-intermediary-4c74a547.jar`、
JDK 21 `jmods`、asm-9.6/asm-tree-9.6/asm-commons-9.6。`InnerClasses.inner_name=0` 即匿名类。

判定档位：
- **exact**：父类型同 `name + descriptor` 方法存在（183 条）；
- **erased**：泛型擦除/协变特化后的覆写（按方法名 + 参数个数 + `Object`/数组可兼容判定）（22 条）；
- **非覆写**（4 条）：3 条 record 组件访问器（`column/page/row`）+ 1 条匿名类内部公开辅助方法
  （`ClientTagsLoader$1#direct(Identifier)->Identifier`，不被任何父类型声明，仅局部实现内部使用）。

在册 147 条的结构（`report3.json` 复核）：

| 分类 | 条数 | 说明 |
| --- | ---: | --- |
| 匿名类 `InnerClasses.inner_name=0` | 145 | javac 生成 `Outer$1` … `Outer$N` |
| javac 局部类 `inner_name != 0` | 2 | `FabricDataGenHelper$1BuilderData`、`ItemGroupsMixin$1ItemGroupPosition` |
| 带 missing 成员行 | 104 | 209 条，1–19 条/类（45 类各 1 条，44 类各 2 条，9 类各 3 条，其余 6 类 5–19 条） |
| 无 missing 成员行 | 43 | 上游读取后保留的均为合成/桥接成员（`is_public` 过滤后为 0）或仅构造器 |

209 条 missing 成员分类：

| 类别 | 数量 | 例 |
| --- | ---: | --- |
| 父类型精确覆写 | 183 | `KeyBindingRegistry$1#addCategory/register` → `KeyBindingRegistry` |
| 父类型泛型擦除/协变覆写 | 22 | `ColorProviderRegistry$1#get/register` → `ColorProviderRegistry`；`ModNioResourcePack$1#visitFile` → `SimpleFileVisitor` |
| record 组件访问器 | 3 | `ItemGroupsMixin$1ItemGroupPosition#column/page/row` |
| 匿名类内部的局部公开辅助方法 | 1 | `ClientTagsLoader$1#direct` |

覆写父类型共 59 个：fabric 36、JDK 14、ASM 5、MC 4。36 个 fabric 父类型全部存在于现有 shim；
其中 `ModDiscoverer$ZipEntrySource`、`ConflictTimerAdapter`、`AbstractPBDataStructureFactory$INormalizer`
本身另有 9 条 missing（属于 "其他 583 条" 而非匿名桶）。

## 样例（字节证据）

1. `net/fabricmc/fabric/api/client/keybinding/KeyBindingRegistry$1`
   - `InnerClasses`: `inner_name=0`；`implements KeyBindingRegistry`
   - 方法：`addCategory(Ljava/lang/String;)Z`、`register(Lnet/fabricmc/fabric/api/client/keybinding/FabricKeyBinding;)Z`
   - 两条均为 `KeyBindingRegistry` 的精确覆写 → 无独立声明面。
2. `net/fabricmc/fabric/api/client/render/ColorProviderRegistry$1`
   - `implements ColorProviderRegistry`
   - missing `get(Lclass_1935;)Lclass_326;`、`register(Lclass_326;[Lclass_1935;)V` 是泛型接口擦除后的特化覆写。
3. `net/fabricmc/loader/impl/lib/sat4j/specs/Constr$1`
   - missing **19** 条：14 条 `Constr` + 5 条 `IConstr` 的公开方法覆写（`assertConstraint` … `size`）。
4. `net/fabricmc/fabric/impl/tag/client/ClientTagsLoader$1`
   - `InnerClasses inner_name=0`，`implements net/minecraft/class_3497$class_7474`
   - missing 2 条：`method_43949` 是 MC 接口覆写；`direct` 是局部辅助方法（接口仅有
     `method_43948/43949`，无 `direct`）→ 即使公开也只在匿名类内部使用。
5. `net/fabricmc/fabric/mixin/itemgroup/ItemGroupsMixin$1ItemGroupPosition`
   - `EnclosingMethod=ItemGroupsMixin`、`Record` 属性存在；组件 `column/page/row`
   - missing 6 条：3 个组件访问器 + `equals/hashCode/toString`（覆写 `java/lang/Record`）
   - Mixin 方法的局部 record，非 mod-facing API；无法用 Java 源码声明 `Outer$1Name` 这个二进制名。
6. `net/fabricmc/fabric/impl/datagen/FabricDataGenHelper$1BuilderData`
   - `EnclosingMethod=FabricDataGenHelper`，0 个公开成员、0 条 missing。
7. `net/fabricmc/loader/impl/lib/tinyremapper/TinyRemapper$1`
   - `extends SimpleFileVisitor`，missing `visitFile(Path, BasicFileAttributes)` 为 JDK 泛型父类的覆写。

## package-info（144 条）

逐一在 fabric-loader / fabric-api（含 52 个嵌套 jar）里定位到 classfile：`144/144` 全部存在，
公开字段/方法数为 **0**；`sweep` 也没有为它们产出任何成员行（只有 `absent-class`）。
它们只承载包声明/包注解，不构成 API 面。disposition 维持 `not-a-gap`。

## 处置与落盘

- `libs/shim-surface/fabricmc-in-registry-classes.tsv`：291 条 reason 全部按上述证据重写：
  - 147 条 anonymous：写明 `InnerClasses.inner_name`、父类型、missing 数、覆写明细/record 组件、
    以及 `源=` 上游产物；无独立公开可声明 API 面。
  - 144 条 package-info：写明上游 0 公开成员、sweep 0 missing、仅包声明/注解。
- 未修改 `src/main/java/**`、`contracts/**`、`schema/**`，未启动 gradle/daemon。
- 复算脚本与逐类原始 JSON 留在 `~/.capy/work/unim-448-audit/`（scratch，不入库）。

## 边界

- 审计只判断“这些 `$N` 类的公开成员是否构成独立可声明 API 面”；没有改动任何 shim 源码。
  若后续要为 `ClientTagsLoader$1#direct`、局部 record 等行为提供实际运行语义，
  属于功能实现（另行派活），不影响本审计的“不可声明”处置。
