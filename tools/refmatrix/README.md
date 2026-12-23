# `tools/refmatrix` — 引用面 → 提供方矩阵

回答一个问题：**45 件真实制品对着我们（和游戏本体）的字节，究竟点名了哪些类/字段/方法，其中哪些我们其实没有？**

它只读字节：语料里每个 `.class` 的常量池（含 `META-INF/jars/**` 下的嵌套 jar），我们自己的产物 jar，
原版 1.20.1 intermediary jar，以及 `libs/maps/**` 的映射表。不读源码，不跑 gradle，不启动 JVM。

## 跑法

```bash
python tools/refmatrix/refmatrix.py --repo . --out libs/refmatrix
# 三件输入（都没有本机默认值：缺了就是 INPUT_MISSING 退出 2）：
#   --corpus <解包后的语料根>                 或 UNIMUTE_REFS_CORPUS
#   --shim-jar <加载器成品 jar>               或 UNIMUTE_LOADER_JAR（缺省 build/loader-dist/unimute-loader.jar）
#   --library-root <1.20.1 库树根>            或 UNIMUTE_MC_LIBRARIES（缺省 build/mojang-inputs/libraries）
# 可选：
#   --group maid            # 只扫一组（可重复）
#   --tree-sha <sha>        # 默认取 git rev-parse HEAD
#   --emit-refs-tsv <dir>   # 顺带产出 refs.<artifact>.tsv / classrefs.<group>.tsv（见下）
#   --refs-only             # 扫完即止，不跑 verdict 段（不需要原版 jar / 产物 jar / 库清单）
```

产出：

| 文件 | 内容 |
| --- | --- |
| `libs/refmatrix/refmatrix.tsv` | `kind(class\|field\|method) owner name descriptor artifacts count`，只收 `net/minecraft/**`、`net/minecraftforge/**`、`net/fabricmc/**`、`org/spongepowered/**`、`com/electronwill/**`、`org/apache/logging/**` 的引用 |
| `libs/refmatrix/refmatrix-verdict.tsv` | `owner name descriptor provider artifacts count evidence`，按 `absent` 优先、件数降序排 |
| `libs/refmatrix/refmatrix-meta.txt` | 输入身份（树 sha、语料件数、映射/原版/产物 sha、各桶计数、缺失的语料条目） |
| `<emit>/refs.<artifact>.tsv` | 仅 `--emit-refs-tsv`：`owner name descriptor artifact`，4 列无表头，一件一个文件 |
| `<emit>/classrefs.<group>.tsv` | 仅 `--emit-refs-tsv`：`owner kind artifact`，3 列无表头，一组一个文件 |

运行约 20~40 秒（45 件、23461 个 class、161 个嵌套 jar）。

## 作为 `refs.*.tsv` 的产出方（`--emit-refs-tsv` / `--refs-only`）

`tools/shim-surface` 的 `read_reference_surface` 只读传入目录**顶层**的 `refs.*.tsv`（不递归、不读
class 树），所以喂它必须先扫成语料引用面。这件事由本工具的同一遍常量池扫描顺带做完，不另起第二个扫描器：

- `refs.<artifact>.tsv`：`owner \t name \t descriptor \t artifact`，**原始名字**（模组字节里怎么写就怎么写：
  Forge 的 mojmap 类名 + SRG 成员名、Fabric 的 intermediary），因为消费者按 `(owner, member, descriptor)`
  先比中间名、再比上游拼写（`member.upstream`），两种拼写都要能命中。只收上游前缀的 owner。
  **一件制品一个文件，即使零引用也要写**——消费者的 `artifacts` 数就是文件数。
- `classrefs.<group>.tsv`：`owner \t kind \t artifact`，`kind` 取
  `class-ref` / `method-param` / `method-return` / `field-type` / `super` / `interface`，
  供 `descriptor` / `hierarchy` 两档证据（只出现在签名里的类型，成员引用那一档看不到它）。
  描述符取自**被引用的成员**和**制品自己声明的成员**两处——create 的 `PackageEntity#spawn` 是把
  `PlayMessages$SpawnEntity` 当参数用，只扫被引用成员时那个类是 `refs=0`。
- 制品自己声明的类不算「对上上游的引用」，所以这三档都会把它剔掉。

`--refs-only` 只做扫描 + 上面两份产出：verdict 段要的原版 jar、产物 jar、库清单在 CI 上不存在，
而产出方不该为了用不到的输入崩掉。默认跑法（不带 `--refs-only`）行为完全没有变化。

接线在 `.github/workflows/shim-surface.yml`：解包语料到 `build/shim-corpus/<group>/<制品名>/` →
`refmatrix --emit-refs-tsv build/shim-refs --refs-only` → 数 `refs.*.tsv` 文件数，
**不足 manifest 件数（45）就 `REFS_TSV_MISSING have=<n> want=45` 并 exit 1**；生成后还要核缺口表表头
`# refs: … (<N> artifacts digest=…)` 的 N=45，否则同样记「形态没对齐」并红。

运行约 20~40 秒（45 件、23461 个 class、161 个嵌套 jar）。

## 提供方七档（为什么不止三档）

任务要求 `patch|shim|absent` 三档。三档不够，因为「原版 jar 里就有」既不是补丁面也不是垫片面，更不是根因；
把 1.5 万条原版引用记成 `absent` 会让根因清单彻底失效。所以实际是：

| provider | 含义 | 判据 |
| --- | --- | --- |
| `patch` | 我们在 `ForgeVanillaPatchTable` 里登记了这条成员 | 逐行解析那张表（不猜），目标类 + 成员名 + 描述符全等 |
| `shim` | 我们自己的产物里有这个类/成员 | `javap` 可复核的字节（从入口 jar 读，不读源码），含继承链 |
| `vanilla` | 原版 1.20.1 jar 里有 | `libs/minecraft-1.20.1-intermediary.jar`，含继承与接口 default |
| `corpus` | 同批另一件制品自己声明了它 | 语料 45 件互相提供（fabric-api、mixin 扩展、JiJ 库） |
| `library` | 随启动库清单发布 | `libs/*.jar` + `--library-root` 里版本清单解析到的 jar |
| `jdk` | `java.lang`/`java.util` 的成员 | 仅在类层级真的走到 `java/**` 时才认 |
| `unresolved` | 名字没映射出来，**证不了缺席** | 既不进 `absent`，也不进任何提供方；见下 |

## 名字空间

模组字节里三套名字混着来（Forge 用 mojmap 类名 + SRG 成员名，Fabric 用 intermediary，注入目标偶尔是字符串）。
工具把它们统一切到 **intermediary** 再比：

```
mojmap/SRG 类名  --mojmap-intermediary / mojmap-srg-->  中间名
SRG 成员名       --srg-intermediary-->                  中间名（含按描述符、按全局唯一名、按祖先类三种回退）
描述符里的类型   --同一张类表逐个 L...; 重写-->          中间名
```

`libs/maps/**` 的成员表跨了多个 MC 版本（`method_47307` 这种 1.20.5 的名字也在里面），所以任何一次映射结果都要
再用 1.20.1 的类层级验一遍：**映出来的名字在 1.20.1 里真存在**才用它。验不过就退回原名并标 `unresolved`。

## `unresolved` 为什么必须单列

「查不到」不等于「不存在」（项目规则里的老坑）。凡是名字映射不出来的引用，工具不把它记成 `absent`——
那会把我们的映射债算成补丁面工作量。当前 284 条 `unresolved` 全是这条路：SRG/mojmap 名在表里找不到，
且 Forge 补丁面表里也没有同名的行。它们要单独查（补映射表），不是派活的依据。

## 语料路径

本机语料是**解包目录**（原始 jar 已解压），路径 `<语料根>/{create,maid,overall,render}/<制品名>/`，
45 件齐（`scripts/corpus-1201.tsv` 里 45 行，`manifest.missing=0`）。`libs/` 下没有这 45 件。

## 已知边界

1. `corpus` 档优先于 `shim`：同批制品自己声明了某个类时，记「提供方=该制品」，不记成我们的垫片缺口。
2. 补丁面的证据是**登记表**，不是 donor 字节：程序化 donor（`ProgrammaticDonors`）的字节运行期才生成，
   `javap` 只能验另外 5 个 materialized donor。两条证据分开写在 `evidence` 里。
3. 继承链只在单一索引内走（原版 / 垫片 / 语料 / 库各自成表），跨索引的继承（模组类继承原版类再引用成员）不追。
4. 只收常量池里的引用，不收注解字符串、`Signature` 泛型属性里的类型。
