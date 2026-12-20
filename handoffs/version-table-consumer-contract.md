# 版本符号表 → 相容性判定流水线：消费方契约（UNIM-94）

我方（UNIM-94）只做**判定流水线**：读一张「某版本某命名空间有哪些符号」的表，对一件制品给出三条结论。
符号表本身由另一条线程产出。本文件是**唯一接口**：表长成什么样、我方问什么、缺什么必须拒。

依据：`handoffs/cross-version-architecture.md` §2（C 面 = 原版符号，必须按目标版本解析）、
`handoffs/cross-version-spec.md` §2.2（符号身份表：一行 = `(canonical, version, namespace)`、内容寻址、provenance 头）。
本契约不推翻这两份，只把「判定流水线实际问的那几个问题」钉死。

---

## 1. 版本身份

1. **`versionKey` 是不透明字符串**（`1.20.1`、`1.21.1`、`26.1` 都是合法取值）。**我方从不解析它**：
   不做 `version.split(".")`、不比数值、不做字符串排序。26.x 的编号形态与 1.x 不同，这一点在我方代码里没有任何分支。
2. **顺序只来自 manifest 的 `lineage` 数组**（最旧 → 最新）。我方的「新增/删除于哪个版本」一律按
   `lineage` 里的位置算，不按版本号算。
3. **不认识的版本一律拒**（`XV_VERSION_UNSUPPORTED`），**绝不回落到最近的版本**。回落就是猜，猜错时症状是
   一套符号套在另一版上，且日志上看不出是猜的。
4. `(versionKey, namespace)` 是表的唯一键；同一 pair 不允许两张表。

## 2. 我方只问两个问题（其余一律由这两问推导）

表的单位是 `(versionKey, namespace)`。`namespace` 是**制品字节码里那一套写法**（`intermediary` / `mojmap` / …），
类名与描述符都用这一套；我方不做跨命名空间的改名。

### 2.1 类存在吗

```
classStatus(namespace, internalName)            # internalName 用内部名写法：net/minecraft/class_310
  → PRESENT  { super, interfaces, access }
  → ABSENT                                    # 该命名空间的类表是完整的，确实没有
  → UNCOVERED { prefixCovered }                # 这个包前缀不在表的覆盖范围内 → 我方不下结论
```

### 2.2 成员存在吗（按 **name + descriptor**，并沿继承链解析）

```
memberStatus(namespace, kind∈{METHOD,FIELD}, owner, name, descriptor)
  → PRESENT  { declaredIn, access, inherited } # 沿 super + interfaces 解析；declaredIn = 真正声明它的类
  → ABSENT                                     # owner 及其全部超类型都没有
  → UNCHECKED { owner }                        # owner 在表里，但它的成员表是 names-only → 未核，不是不存在
  → UNCOVERED { prefixCovered }
```

硬要求（每一条都对应一次真实事故）：

1. **必须接受 name + descriptor**，不接受「只按名字」的查询。同名同描述符的私有助手方法/合成 lambda 体是常态，
   只按名字查会命中另一条。
2. **必须沿 `super` 与 `interfaces` 解析**（继承来的成员也算存在）。这正是判定 2 要用的：一个模组类
   `extends net/minecraft/class_310` 并声明 `method_1551()V`，我方只需要问 `class_310` 有没有 `method_1551()V`。
3. **`access` 用 ASM 访问位原值（十进制）**。判定 2 要用它排除 `static`/`private`（它们不构成覆写）。
4. **`ABSENT` 与 `UNCHECKED`/`UNCOVERED` 必须分开**。`ABSENT` 是我方唯一允许写「制品碰了不存在的东西」的依据；
   另外两种只能写「我方未证」。把两者折成一种，就是把我们的视野缺口算到模组头上。

### 2.3 我方**不**要求的查询

- **不要求 `introducedIn` / `removedIn`**：我方按 `lineage` 逐版问 `classStatus`/`memberStatus` 自己算。
- **不要求跨命名空间归一（canonical）**：判定用的是「制品写法 → 目标版本同一写法存在吗」。canonical 身份是
  报表与将来的跨命名空间投影用的，不是这条流水线的输入。
- **不要求方法体指纹**：`@Overwrite`/`@Inject` 的落点可重定位是另一个判据（`cross-version-spec.md` §3.2），
  这里只判「被改写的那个成员在目标版本存在吗」。

## 3. 表形态（最小形状）

一个目录，一份 manifest + 每 `(version, namespace)` 一个表文件（TSV），表按内容寻址命名
（`<versionKey>-<namespace>-<sha8>.tsv`）。TSV 一行的列固定为：

```
kind	owner	member	descriptor	super	interfaces	access	coverage
CLASS	net/minecraft/class_310	-	-	net/minecraft/class_4370	net/minecraft/class_1297,...	1	full
METHOD	net/minecraft/class_310	method_1551	()Lnet/minecraft/class_310;	-	-	9	full
FIELD	net/minecraft/class_310	field_1724	Lnet/minecraft/class_1297;	-	-	2	full
CLASS	it/unimi/dsi/fastutil/ints/Int2ObjectMap	-	-	-	-	1537	names-only
```

- `coverage` 两档：`full`（这个类的成员表完整）/ `names-only`（只保证类名完整）。库 jar 用后者。
- `descriptor` 用与 `owner` 同一套命名空间；`-` 表示该列不适用。
- 行按 `(kind, owner, descriptor, member)` 排序：同一份输入必须得到逐字节相同的文件。

`manifest.json`：

```json
{
  "formatVersion": 1,
  "lineage": ["1.20.1", "1.21.1"],
  "tables": [
    { "version": "1.20.1", "namespace": "intermediary",
      "path": "1.20.1-intermediary-1a2b3c4d.tsv",
      "sha256": "<64 hex，表文件字节的 sha256>",
      "rows": 100000, "classes": 7436, "members": 90000,
      "coverage": [
        { "prefix": "net/minecraft/", "members": true },
        { "prefix": "com/mojang/",    "members": true },
        { "prefix": "",               "members": false }
      ],
      "source": {
        "client.jar": "minecraft-1.20.1-intermediary.jar",
        "client.jar.sha256": "<64 hex>",
        "client.classes": 7436,
        "mappings": "mappings.tiny",
        "mappings.sha256": "<64 hex>",
        "libraries.count": 126,
        "libraries.absent": 40
      },
      "generator": "dev.unimute.<Producer>",
      "generator.version": "<git sha 或 version 串>"
    }
  ]
}
```

`coverage` 是**前缀 → 成员是否完整**的有序表，最长前缀优先；`""` 是兜底（写 `members:false` 表示
「这个表里的库类只收了名字」）。**没有出现在任何 prefix 下的类 = `UNCOVERED`，不是 `ABSENT`。**

## 4. 我方对 provenance 的要求（缺一条就拒，不降级）

下表任一条缺失或与实物不符，我方产出 `XV_TABLE_REJECTED` 并以退出码非零结束——**不猜、不兜底、不继续**：

| 键 | 为什么必须是它 |
| --- | --- |
| `sha256`（表字节） | 拿过期表当基准得到的结论会集体指向模组，而模组是对的（索引 jar 那次的翻版） |
| `version` + `namespace` | 「我比的是哪两个版本/哪套写法」必须由产物自答，不许靠文件名 |
| `source.client.jar.sha256` + `client.classes` | 才能分辨「这一版本来就没有」与「我们生成时少读了一批类」 |
| `generator` + `generator.version` | 换生成器=换判据，报表要能把两次结果分开 |
| `coverage` | `ABSENT` 的唯一凭据。没有它，任何「不存在」都只是「我们没查」 |
| `source.mappings.sha256`（改名表版本才有） | 换名表就换了一份符号集合 |
| `libraries.count` / `libraries.absent` | `absent>0` 时，库类的「不存在」只对已并进来的那部分成立 |

`lineage` 必须与我方看到的 `tables[].version` 集合一致：表多一个版本而 lineage 没写 = 顺序来源缺失，拒。

## 5. 「这一版我们需要什么形状」的边界（用户 2026-12-01 定）

1. **一个版本只需要一份表，不需要一条代码路径**。加版本 = 加表 + 加 lineage 一行；判定代码里不许出现
   任何 `if (version == …)` 一类分支。
2. **只追扁平化之后的版本**。若某个版本需要**新机制**（不在 `classStatus`/`memberStatus` 两个查询内）才能判，
   那它对这条流水线是**超范围**：我方产出 `XV_VERSION_OUT_OF_SCOPE` 并说清缺哪个信息，**不新增分支去猜**。
3. 26.x 的编号形态与 1.x 不同，`versionKey` 不透明这一条就是为了它：26.1 排在 1.21.1 之后**只因为
   `lineage` 这么写**，不是因为任何人解析了版本号。

## 6. 我方现有的状态（避免另一边按不存在的东西对齐）

- 流水线按本契约对一张 **stub 表**（`src/test/resources/version-tables/stub/`）跑通，stub 满足本文件 §3 的全部字段，
  只是内容很小。
- 正式表接进来时，唯一要改的是 `--tables <dir>` 指向的目录；判定代码不变。
- 表的**内容**（哪个版本有哪个符号）我方不判断对错，只核对 §4 的 provenance 与 §3 的形状。
