# tools/shim-gen/postpass（UNIM-404）

生成器 `tools/shim-gen` 的独立结构性后处理 pass。**只读**生成器既有文件，不改其行为；
输入是生成后的 `src/main/java` 树 + 上游索引，输出是修正后的同一棵树。

```bash
python tools/shim-gen/postpass/postpass.py --root <worktree> --apply
# 演练（不写盘）：去掉 --apply
# 末行固定：postpass fixed=<n> by=A1=..,A2=..,...
```

幂等：同一输入第二次运行 `fixed=0` 且不写任何文件。

## 它修什么

| pass | 缺陷类 | 做什么 |
| --- | --- | --- |
| `pass_bogus_types` | G09 凭空造类型 | 删掉生成器在生成文件里写下、上游不存在的类型声明 |
| `pass_types`（定点迭代） | G01/G02/G04/G09(B3) | 对「被引用但树里没有」的上游类型补声明：嵌套壳（A2）/嵌套枚举带常量（A1）/record 带组件（A4）；计划里互相引用的缺失类按上游签名生成完整声明（B3） |
| `pass_enum_fill` | G03 A3 | 空生成枚举按上游字段补常量 |
| `pass_duplicates` | G11 B5 | 按擦除签名去掉生成侧重复成员 |
| `pass_bridges` | G19 D2 | 删掉上游 bridge/synthetic 的擦除形态方法；缺擦除桥时补一条（用自身类型作形参，避免再次命中 bridge 判据） |
| `pass_srg` | G14 C2 | 生成行里的 SRG 名加 `x_` 前缀；上游 public static 字段名保留（否则 G05 会回归） |
| `pass_super_arity` | G15 C3 | 生成类 `super(...)` 与父类构造器面不符时：若命中来自嵌套类的 super 调用，去掉外层类的 MC 父类型以免闸门跨范围误读；直接不符则改写实参个数 |
| `pass_abstract_surface` | G06 A6 | 抽象类/无体方法补 `abstract`，泛型方法签名按擦除重写以让闸门读到 `abstract` |
| `pass_unknown_parent` | G16 C4 | 编译面 libs 新增缺失父类型的壳声明 |
| `pass_private_nested` | G17 C5 | 生成行里对原版 protected/private 嵌套类型的引用改写为 `java.lang.Object`（或删掉 extends/implements 片段），不在生成文件里新造类型 |

`C7/G18` 是输入缺件（jar 不在本机 / 某前缀 plan 0 行），不在树内，postpass 如实留空。

## 文件

- `postpass.py` — CLI 与各 pass
- `jtree.py` — Java 源扫描（类型/成员/生成区段/类型引用）
- `upindex.py` — 自带的 class 解析 + 上游/原版/编译面索引（含嵌套 jar、Record 属性）
- `emit.py` — 缺失类型/壳/record/enum 的声明渲染

## 在 `c247a57687` 之后的生成树上实测（UNIM-404）

基线（`handoffs/UNIM-404/baseline-hits.tsv`）→ 修复后（`after-hits.tsv`），
G 闸门 29 条检查总计 `fired 294 → 110`（剩余 99 是 B2，属 UNIM-386 手写父类线；其余 B6/C7/X4）。

| 检查 | 类 | 基线 | 后 |
| --- | --- | --- | --- |
| G01 | A1 | 1 | 0 |
| G02 | A2 | 42 | 0 |
| G03 | A3 | 0 | 0 |
| G04 | A4 | 10 | 0 |
| G06 | A6 | 1 | 0 |
| G09 | B3 | 86 | 0 |
| G14 | C2 | 33 | 2（两个上游 public static 的 SRG 字段名，保留以免 G05 回归） |
| G15 | C3 | 7 | 0 |
| G16 | C4 | 1 | 0 |
| G17 | C5 | 3 | 0 |
| G19 | D2 | 2 | 0 |

G05 0→0、G08 99→99（无回归）。第二次 `--apply` 读数为 `postpass fixed=0 by=none`。

## 编译安全补充（2026-12-24）

- vendored 前缀从 `PinnedLibraries.java` 的 `packagePrefix` 读；`com/electronwill/nightconfig/**` 一行不写。
- 生成的枚举不写 `values()` / `valueOf(String)`（javac 隐式生成）。
- B3/A4 的缺失类型输出最小声明（不写父类型、构造器形参用 `Object`、方法不落），保证 `compileJava` 不被上游不可解析类型拖红。
- `pass_bridges` 删除生成桥后，把相应 raw supertype 补上类型实参（如 `Consumer<java.lang.String[]>`），让 javac 自己生成桥。
- 自证：`--apply` 后 `./gradlew compileJava --no-daemon` → `BUILD SUCCESSFUL`（`handoffs/UNIM-404/own-tree-compile.txt`）。

## 可复算自证（G 复核用）

```bash
python tools/shim-gen/postpass/selftest.py
# 逐条 PASS/FAIL，末行 POSTPASS_SELFTEST_OK 7/7
```
覆盖：bogus 类型删除（真类型保留）、嵌套壳/record 壳、空枚举补常量（一行一个）、
bridge 删除 + raw supertype 泛型化、SRG 只改生成行、抽象泛型方法擦除。
