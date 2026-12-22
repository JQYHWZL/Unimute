# shim-surface: 垫片面的唯一基准产出方

这五张表由本脚本产出，**别人不要手改**：

| 文件 | 内容 |
| --- | --- |
| `libs/shim-upstream-surface-<sha8>.tsv.gz` + `.properties` | 上游成员集基准（按内容寻址） |
| `libs/shim-surface/shim-surface-gaps.tsv` | 差异与处置（缺口表） |
| `libs/shim-surface/shim-surface-marks.tsv` | 人工裁定（精确行 + 带守卫的 RULE 行），重生成时叠加 |
| `libs/shim-surface/shim-surface-extra.tsv` | 多出来的可见成员，按引用面排序 |
| `libs/shim-surface/shim-surface-priority.tsv` | 派活顺序（包排名 + 引用面最高的成员 + 签名冲突） |
| `libs/shim-surface/shim-surface-fill-baseline.txt` | 闸门的棘轮基线 |

## 本机不许跑 gradle

这台 16 GB 的设备有停跑令，构建走 CI。**比对用的「我们自己的编译产物」直接取 CI 已经产出的那一份**：

```bash
# 1. 找到要重生的那条分支最近一次 CI run（拿到 run id 与 run 里的 unimute-build-<sha> 产物名）
gh run list --branch <branch> --limit 1 --json databaseId -q '.[0].databaseId'
gh api repos/gongchanwangzilin/Unimute/actions/runs/<run-id>/artifacts \
    -q '.artifacts[]|select(.name|startswith("unimute-build-"))|.name'

# 2. 下载并解包（产物里有 build/classes/java/main）
gh run download <run-id> -R gongchanwangzilin/Unimute -n "<artifact-name>" -D <dir>

# 3. 用产物重生（脚本自己会进 build/classes/java/main）
python tools/shim-surface/shim-surface.py --repo . --classes-from <dir>
```

`--classes-from` 传**绝对路径**（`C:/...` 或 `/home/...`），`~` 在部分 shell 下不会被展开。

## 补完成员之后

闸门**只拦涨**：计数超过基线是红（新增缺口，先处置再改基线）；计数低于基线放行，但会打一行 `ratchet stale` 提醒下调基线，并按 `owner.missing.*` 那一栏点名**是哪个 owner 降的、降的是「补掉」还是「改判」**（总数同额下降=补掉，总数不变=这些行被改判成 `deferred`/`declared-gap`）。补完的成员对应的行会被脚本自动删掉，`marks` 里指向它的精确裁定会以 `unused marks` 打出来，一并删掉。

基线维护批的规矩：**补完成员的那一批里重生这五张表**（或通知基线维护者重生），把基线一起降下来；不降不会红，但 `ratchet stale` 会一直挂着。

类级行（`absent-class` / `own-class`）也收 `declared-gap`：整族类按裁定不做时（例如要先建五个前置类的那一族），必须能连码与理由一起落进表里。只收类级两栏的话，这种裁定在标记文件里写了、生成器也照着写了，读表的口却抛异常——闸门就红在格式上而不是事实上。

合并摘要读一行就够：

```
shim.surface missing=1601 referenced=245 extra=252 gaps=1059 unassigned=98 table=…
```

`missing` 对不齐的缺失成员、`referenced` 其中被 1.20.1 语料引用过的、`extra` 多出来的可见成员、`gaps` 还没处置的缺失（债）。这四个数的单位都是**成员条**，与模组屏按**件**数的 `gaps` 不是一回事，报表里不许混着报。

## 引用面（`refs` / `refs_source` 的口径）

`--refs` 默认读 `~/.capy/work/corpus-scan/` 下的逐制品扫描表（45 件 1.20.1 语料），语料摘要印在缺口表表头。**引用面必须同时算三处**，否则会漏掉一类真需求：

| `refs_source` | 证据 | 数据来源 |
| --- | --- | --- |
| `owner` | 模组里有一条成员引用打到这个成员（`getstatic`/`new`/`checkcast`/`invoke*`） | `refs.<artifact>.tsv` |
| `descriptor` | 这个**类**出现在被引用成员的描述符里（参数、返回、字段类型） | `classrefs.*.tsv` 的 `method-param` / `method-return` / `field-type` |
| `hierarchy` | 这个类出现在模组类的父类或接口上 | `classrefs.*.tsv` 的 `super` / `interface` |
| `-` | 三处都没有证据 | — |

第一版只算了 `owner`，于是 `PlayMessages$SpawnEntity` 被记成 `refs=0`——它其实被 create 的 `PackageEntity#spawn` 签名引用（`descriptor` 那一档）。**排序派活前先看 `refs_source`**：`descriptor` 档的成员同样是真需求，只是调用点在签名里。`refs` 取「有证据的制品数」，同一成员三类证据取最强的一档（`owner` > `descriptor` > `hierarchy`）。

## 垫片做法：**先抄签名，再抄实现**（2026-12-20 UNIM-315）

这一条是踩出来的，不是想出来的。`IGlobalPropertyService` 曾被抄成**字符串键版**
（`getProperty(String)` 一族），上游 0.8.5 是**键对象版**（`resolveKey` + 四个以 `IPropertyKey` 为第一参数的成员）。
两版在字节码上**没有一条对得上**，而类在、方法名也在、模组能过导入检查——崩溃只发生在链接期，
表现是 `NoSuchMethodError`，看起来像我们的运行时坏了。

所以流程定死：

1. **先取上游 `javap -p`（或源码），把成员集与描述符逐条对齐**，再动行为。签名是契约，行为是内容；
   签名错了，行为对也只是对在一个摸不到的位置上。
2. **「有没有这个类」的探针抓不到这类错误**，能抓到的只有描述符比对。补垫片之前先跑
   `python tools/shim-surface/shim-surface.py --classes-from <编译产物>`，看 `missing` 那一栏里
   这个类还剩几条。
3. **上游的返回值是不是一条有内容的事实**：是，就不能拿「我们没有对应实现」当理由填 `null`／抛异常。
   两个实例都在 UNIM-315：`getService()` 直接抛、`getActiveTransformer()` 恒 `null` 而我们的注入其实在跑——
   后者尤其坏，因为 `null` 在上游语义里明确表示「注入没在跑」。
4. **基线只在「逐项对得上」之后才动**：写清每个计数的增减由谁带来（旧表与新表按成员键做差集，
   按 owner 归组），对不上不改基线。

## `pretend-success.py`：「返回默认值假装成功」的候选表（问题表 P3）

`hidden_audit.py` 的形态 2（`stub-return` / `stub-empty-collection`）判的是**我们自己的源码形态**，
两条判据把它和真正危险的那批挡开了：带 `@Override` 的直接跳过，`Optional` 返回值也跳过——
而垫片里「返回假值假装成功」九成带 `@Override`。它也没有上游证据：`ChunkRenderTypeSet.None#contains`
返回 `false` 是上游语义，`ForgeRegistry#isLocked` 返回 `false` 是没实现，两者在源码上长得一模一样。

`pretend-success.py` 就是补这一格的三条判据：

1. **我们的方法体**：整段方法体只有一条 `return <默认值>;`（`null` / `false` / `true` / `0` /
   `-1` / `""` / `Optional.empty()` / `List.of()` / `Map.of()` / `Set.of()` / `Collections.empty*()` /
   `new ArrayList<>()` 一族）。方法体里出现第二句（判断、日志、记账）就不算——那已经有形了。
2. **上游的方法体**：从 `upstream-src.manifest` 点名的上游 jar 里读同名同参数个数方法的 `Code`
   属性，按字节码判 `constant`（整段只有压常量 + 返回）还是 `computed`（有调用/字段/新建/分支/
   数组/算术）。**我们常量 + 上游 `computed`** 才是候选。
3. **引用面**：`--refs` 读语料扫描表，被真实制品调用过的排最前（`REAL-RISK`）。

档位（`bucket`）只由证据决定，不设「必须为 0」的闸门：

| bucket | 含义 | 该怎么处置 |
| --- | --- | --- |
| `REAL-RISK` | 上游算过 + 语料里有制品调用 | 先补，补不了记缺口 |
| `CANDIDATE` | 上游算过、语料没调用 | 人读一遍，别批量改 |
| `SEMANTIC-CONSTANT` | 上游自己也是常量 | 不是缺口（这是**证据**，不是安慰） |
| `NOT-UPSTREAM` | 上游**面**（成员基线）里没有这个方法 | 我们自造的 API，恒值可疑 |
| `OWN-TYPE` | 上游面里没有这个**类**，且它不在任何缺件 jar 的包下 | 我方自有类型：恒值可能是合理实现 |
| `UNVERIFIED` | 成员在上游面里登记过但取不到字节码 / 同名多义 | **不猜**：查不到不等于不存在 |

`UNVERIFIED` 与 `OWN-TYPE` 的区分靠两件证据，缺一件就会把「我们没取到」读成「上游没有」：

1. **上游成员面基线**（`libs/shim-upstream-surface-<sha8>.tsv.gz`，jar 在场时生成、带 sha）：
   类/成员在不在上游面里，不依赖这一次能不能读到 jar；
2. **jar 的物理缺件清单**（清单坐标对应文件在本机取不到）：缺 `fabric-loader` 时只有
   `net/fabricmc/loader/**` 会受影响，`net/minecraftforge/**` 的类不可能是它提供的——于是
   「forge 包下、面里没有、jar 在盘上」判 `OWN-TYPE`，不是含糊的 `UNVERIFIED`。

两条容易混的事实，工具里分开印：

- **jar 物理缺件**（`# upstream jars absent:`）：这些类可能就在缺的那件里 → `UNVERIFIED`；
- **基线没收录但在场**（`# upstream surface baseline did not record:`）：只作提示，不参与判 own-type——
  `log4j-api` 就是这种（jar 在场、基线没收录），它的类字节码读得到，成员不在里面就是**上游没有**
  （`LogManager#isShutdown` 判 `NOT-UPSTREAM`）。把「基线没收录」当「缺件」，就会把这类说成「也许在缺件里」。

`FAMILY_PREFIXES` 表必须覆盖清单里每一个 `group:artifact`——**漏一个坐标就是漏一族**。自测里有一条
不变量用例专门咬这个（读 `upstream-src.manifest`，缺一族就红）。

人工裁定写 `libs/shim-surface/pretend-success-marks.tsv`（`class<TAB>member<TAB>disposition<TAB>reason`），
重生成时叠加；指向已消失候选的 marks 行会以 `unused mark` 打出来。

本机复跑（2026-12-22，`D:/Minecraft/meta/libraries` 为上游根，fabric-api、fabric-loader 从
`~/.capy/work/upstream-src` 回落；fabric-loader 与 ant 两件本机没有、下载超时）：

自测 19 条（含 4 条 `OWN-TYPE`/`UNVERIFIED` 反向夹具、1 条「清单每一族都有前缀映射」不变量）。

```bash
python tools/shim-surface/pretend-success.py --self-test
python tools/shim-surface/pretend-success.py --repo . \
    --upstream-root D:/Minecraft/meta/libraries \
    --refs C:/Users/<you>/.capy/work/corpus-scan \
    --out libs/shim-surface/pretend-success-candidates.tsv
```

`--refs` 必须给**真实路径**：Git-Bash 会把 `~` 展开成 `/c/...`，Windows 的 python 读不了那个形式；
目录不存在时脚本打一行 `WARN --refs 指向的目录不存在`（不许静默缺席——引用面缺席时 `REAL-RISK` 判不出来）。

实测读数：`candidates=56 real-risk=0 candidate=16 semantic-constant=16 own-type=11 unverified=12 not-upstream=1`。
`unverified` 按原因拆开：`class-not-in-surface-with-missing-jars=3`（fabric-loader 那一族本机没有）、
`namespace-mismatch=6`（上游面登记 `method_9211↔m_81377_`，jar 里是 `m_81377_`：**两套拼写**，
要比字节码得先映射）、`name+arity=2`/`name-only=1`（同名多义）。这三类都**没并进「不是缺陷」**。
`not-upstream=1` 是 `LogManager#isShutdown`：它的类字节码已读到、里面没有这个方法，属自造 API。

**边界**：`namespace-mismatch` 那 6 条只做到「如实说明为什么没比」，**没有**真的套映射比字节码——
那需要 mojmap↔intermediary 的成员表，留给 P3 的下一批。本工具只看**一条 return**的方法体。多分支但每条都返回常量的方法它不抓（`hidden_audit`
形态 2 的「末尾无条件返回」那一档管那种）；它也不判语义——`CANDIDATE` 是候选，不是结论。
