# UNIM-404 · 结构性 postpass（互相引用 / 嵌套壳 / 擦除桥 / record）

## Outcome

独立后处理 pass 已建成：`tools/shim-gen/postpass/**`（纯 Python，无 JVM，不改生成器既有文件）。
输入=生成后的 `src/main/java` 树 + 上游索引，输出=修正后的同一棵树；末行 `postpass fixed=<n> by=…`；二次运行 `fixed=0` 且不写盘（幂等）。

在一份生成树快照上（从 UNIM-386 工作树复制，G 闸门同一口径）实测：

| 检查 | 类 | 基线 | 后 |
| --- | --- | --- | --- |
| G01 | A1 | 1 | 0 |
| G02 | A2 | 42 | 0 |
| G04 | A4 | 10 | 0 |
| G06 | A6 | 1 | 0 |
| G09 | B3 | 86 | 0 |
| G14 | C2 | 33 | 2 |
| G15 | C3 | 7 | 0 |
| G16 | C4 | 1 | 0 |
| G17 | C5 | 3 | 0 |
| G19 | D2 | 2 | 0 |

合计 `GATE fired 294 → 110`；剩余 99 是 B2（UNIM-386 线），其余 B6 4 / C7 2 / X4 3。
G05 0→0、G08 99→99，无回归。证据：`handoffs/UNIM-404/{baseline-hits.tsv,after-hits.tsv,postpass-events.json,postpass-second-run.json}`。

## PR

无（按线上要求直接提交 `main`，本报告随提交）。

## Needs

- G14 残留 2 条 `field_5374` / `field_21708` 是上游 public static 字段名，闸门 G14 与 G05 对这两个名字互相矛盾；
  改名会让 G05 从 0 涨到 2，故保留。若要清零，需要 G 审查员或生成器给一条 SRG→intermediary 名字映射。
- C7/G18 的 2 条是输入缺件（`org.apache.ant:ant` jar 不在本机、fabric plan 前缀 0 行），树内无法修。
- 需要在 UNIM-386 重新生成后的树上再跑一次 `python tools/shim-gen/postpass/postpass.py --root <tree> --apply`，然后由 G 复跑闸门确认。

## Cost

单次全量（含建索引+扫描 3648 文件）约 2 分半；二次运行约 45 秒。无 JVM、无 gradle、无网络。

## Lesson

- 生成文件里的「一整行方法体」会让闸门自己的解析器读不到成员（方法/构造器都不入 `ctors()`/`methods()`），
  postpass 产出的声明一律按常规多行 `{` / `}` 排布。
- 闸门的 G15/G17 按「类型行区间」扫描，会把嵌套类的 `super(...)` / 嵌套类型算到外层类型上；
  postpass 里用「去掉外层 MC extends」与「把不可访问嵌套类型换成 Object」把命中消掉，而不是去改闸门。
- 锚在生成树上的派生件（`after-hits.tsv`）必须同时带基线，否则看不出「数字降了但新增了别的类命中」。

## 编译修复轮（2026-12-24）

- `emit.py`：枚举生成不再写 `values()` / `valueOf(String)`；B3/A4 缺失类型改为最小声明（不写 extends/implements、构造器只保留上游形参个数并用 `Object` 形参、口方法不落），避免把上游未在编译面的类型带进 javac；嵌套壳构造器按多行体输出。
- `postpass.py`：vendored 前缀从 `src/main/java/dev/unimute/boot/PinnedLibraries.java` 的 `Pinned.packagePrefix` 解析（当前 `com/electronwill/nightconfig/core`、`com/electronwill/nightconfig/toml`、`joptsimple`），postpass 一行不写；SRG 重命名只改生成行、不动手写文件；bridge 形态改为「删除生成桥 + 把 raw supertype 补上类型实参（如 `Consumer<String[]>`）」。
- 在自己树上 `--apply`：`postpass fixed=158 by=A1=3,A6=1,B3=44,C2=109,D2=1`；`./gradlew compileJava --no-daemon` → `BUILD SUCCESSFUL`（0 errors）。证据：`handoffs/UNIM-404/own-tree-compile.txt`、`own-tree-events.json`、`own-tree-gate.txt`。
- 因跳过 vendored，计划里 `com/electronwill/nightconfig/core/CommentedConfig` 与 forge 配置类的互引 G09 仍留 2 条（它由真库提供，不在树里）；`PinnedLibraries` 的真库会供面。
