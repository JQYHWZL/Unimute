# 跨版本设计：符号身份表 / 方法体指纹 / 禁忌面（UNIM-69）

基线 `origin/round19/integration @ de3d4b7d7`（`git fetch origin round19/integration` 后 `git checkout de3d4b7d7`，本机 worktree `jam_01M8PG934TZW684T5GY2177JYZ`，`git status --short` 空）。
本文件是设计与骨架，**不改 `src/main/java`、不改 `contracts/**`、不改 `schema/**`、不跑 gradle**。所有结论带 `file:line` 或命令原文；查不到的写「未找到 + 检索词」。

范围：用户 2026-11-30 定，**只走 pre-26**（26 之后删得多）。第二目标版本 = 1.21.x。26.x 只留一行结论，不为它预留形状。

---

## 0. 先说结论

1. **IR 去版本化要改 6 处**（6 个符号位点里 5 个没有命名空间列，第 6 个有列但**零消费**），另 2 处经核查属于 A/B 类、不该动。清单见 §1.1。
2. 真正卡住的是**结构**不是列：`MappingProfile.minecraft1201()` 被 7 个产品路径直接调用（§2.4），所以「加一个版本 = 加一份 JSON」今天走不通。
3. 实测「规范身份 = intermediary」站得住：1.20.1 → 1.21.1 类级 **7,011/7,413 = 94.58%** 的 intermediary 名不变，共享类内成员名 **61,627/66,090 = 93.25%** 不变（命令见附录 A-3）。这给「跨版本 = C 面被解析的比例」一个可算的分母。
4. 方法体指纹**不能用整方法字节 hash**，理由不是「怕重排」，是本仓库的宿主本身就是重映射产物（§3.2 给了字节永远不同的机制）。
5. 禁忌面必须是**可加文件**，不是改代码；且 `evidenceKind=DECLARED_BY_UPSTREAM` 的条目**只许报警不许拒**（§4.3）。
6. 码单里除了 6 个新码，还查出 **2 条已存在的登记缺口**（`TARGET_VERSION_MISMATCH` 裸串零登记、`modDefect` 一律挂 CLS-006），这两条挡住「26+ 显式拒绝」这条需求本身（§6.1）。

---

## 1. IR 去版本化现状清单

### 1.1 全部符号位点（8 处，逐个核过）

「位点」= IR 里存着一个**可能指向原版符号**的字符串的位置。`namespace 列` = 该字段旁边有没有「这个字符串属于哪套命名」的那一列。

| # | 位点 | 定义 | 今天存的是什么 | namespace 列 | 转换期是否已投影 | 版本脆性 |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | `InjectionTarget.targetClass` | `UmIr.java:297` | 投影后的运行期类名（点分） | **无**（隐含 = `MappingProfile.runtimeNamespace()`） | 是，两道：refmap 改名 `FabricConverter.java:1503` + `TargetProjection.toRuntime` `FabricConverter.java:1506-1511` | 中：名字随版本变，但至少有一份 profile 在管 |
| 2 | `InjectionTarget.member` | `UmIr.java:298` | 投影后的成员 `name(descriptor)` | **有**：`UmIr.java:302` `memberNamespace` | 是：refmap `FabricConverter.java:1519-1535`、SRG→官方 `:1537-1553` | 中：列存在但**无人读**（见 1.3） |
| 3 | `SliceAt.target`（`slice.from/to`） | `UmIr.java:233` | **注解原文**，未投影 | **无** | **否**：`MixinClassReader.java:629-640` 原样放进 `carried` | **最高**：既没归一化也没投影 |
| 4 | `MixinClass.shadowMembers` | `UmIr.java:349` | `name+descriptor` 串 | **无** | 半：`RefMap.renameMembersExact` `FabricConverter.java:1590-1593` → `RefMap.java:283-306`，**逐字命中才改名**，未命中保留原文；串里的描述符跟着 refmap 那一侧的命名走 | 高：名字换了、描述符里的类型没统一 |
| 5 | `MixinClass.finalMembers` | `UmIr.java:350` | `name+descriptor` 串 | **无** | **否**：`FabricConverter.java:1595` 直接传 `enrichment.finalMembers()` | 高：与 #4 同语义、行为却不一致 |
| 6 | `AccessWidenerDeclaration.target` | `UmIr.java:102,106` | `类名` 或 `类#成员名` 原文 | **无**（AST 头里有，解析后被丢掉：`AccessWidenerFile.java:29,75` 的 `Parsed.namespace`，只用于一次**校验** `FabricConverter.java:699-720`，不进 IR） | 否，只做命名空间校验 | 高：命名空间是**文件级**事实，逐条声明里没有 |
| 7 | `Entrypoint.className/methodName/descriptor` | `UmIr.java:199-201` | 模组自有类 | 无（不需要） | 不需要 | **A 类，不动**。依据：入口点参数类型必须落在 `provider.suppliedTypes()` 内，否则产 `ENTRYPOINT_ARGUMENT_UNSUPPORTED`（`docs/entrypoint-argument-contract.md:27,71`），所以描述符里不会出现原版类型 |
| 8 | `Entrypoint.sourceInterface` | `UmIr.java:202` | 上游垫片接口名（`net.fabricmc.api.ModInitializer`） | 无（不需要） | 不需要 | **B 类，不动**。这是我们自己冻结的 API 面，换版本只换实现不换签名 |

不计入位点（同属「不是符号」）：`MixinConfig.packageName`（`UmIr.java:502`，模组自有包）、`Dependency.modId`（`UmIr.java:565`）、`Artifact.*`、`UnmappedDeclaration.*`（自由文本）。

**数字：6 处要改**（#1–#6），**2 处经核查不改**（#7、#8）。

### 1.2 结论一：`memberNamespace` 是「改写之后」的命名空间，不是制品写的那个

`FabricConverter.java:1560` 那行 `MemberNamespace.classify(member, …)` 里的 `member` 已经被 refmap 改过名（`:1519-1535`）、也可能被 SRG→官方投影过（`:1537-1553`）。所以 `space.ir()` 记的是**IR 里那个字符串长什么样**，不是**制品原本写了什么**。

后果对跨版本很致命：符号身份表要回答的第一件事是「制品是按哪个版本的符号写的」，而 IR 已经把来源拼写抹掉了。**这是我们唯一无法从现有 IR 恢复的一格信息。**

### 1.3 结论二：那唯一一列有**零消费点**

```
$ git grep -n "memberNamespace" -- '*.java'
src/main/java/dev/unimute/ir/UmIr.java:302:            MemberNamespace memberNamespace) {
src/main/java/dev/unimute/ir/UmIr.java:308:            Objects.requireNonNull(memberNamespace, "injectionTarget.memberNamespace");
```
三个转换器写它（`FabricConverter.java:1576`、`ForgeConverter.java:1342`、`NeoForgeConverter.java:1218` 的 `space.ir()`），**产品里没有任何一处读它**；`src/test/java` 里也没有任何断言（`grep -rn "memberNamespace()" src/test/java` 无输出）。它现在是一条**只写不读的记录**——正是审计器 `[unconsumed]` 那一类形态。

这不是删掉它的理由（它是跨版本的输入之一），但意味着：**架构文档 §5 序 1 那句「`MemberNamespace` 已有这一列，继续推到所有符号位点」目前推的是一个没人用的槽位**。要让它承载判据，必须先有读者（§4 的准入）。

### 1.4 结论三：`@At` 的落点是逐字比对，跨版本第一天就会全红

`InstructionRange.java:280-300` 的 `matchesInvoke/matchesField` 拿 `at.target()` 的 owner/name/descriptor 与宿主指令键做**字符串相等**比较。也就是说 `SliceAt.target` 既不归一化也不投影，一旦目标版本改了名字，REDIRECTIVE 类注入的锚点全部落空——而落空的报法会落进 `MIXIN_*` 那一族码，看上去像「模组写错了」。这是 §1.1 里 #3 排「最高」脆性的实证。

### 1.5 结论四：`finalMembers` 与 `shadowMembers` 行为不一致（同一语义两个待遇）

`shadowMembers` 走 `RefMap.renameMembersExact`（`FabricConverter.java:1590-1593`），`finalMembers` 原样进 IR（`FabricConverter.java:1595`）。两者在 `UmIr.java:349-350` 的注释里是同一套写法（`name+descriptor`）。跨版本时它们会给出两个不同的解析结果，而 IR 上看不出差异。

---

## 2. 符号身份表 schema

### 2.1 规范身份选谁：intermediary（有实测支撑）

选 intermediary 做 `canonical`，不是因为它「更标准」，是因为它**被设计成跨版本稳定**，而这件事本机可测：

| 项 | 1.20.1 | 1.21.1 | 结论 |
| --- | --- | --- | --- |
| 客户端 jar 类数 | 7,436（`D:/Minecraft/meta/versions/1.20.1-47.4.28/1.20.1-47.4.28.jar`，`*.class` 计数） | 8,269（`…/1.21.1-52.1.20/1.21.1-52.1.20.jar`） | 两版都混淆 |
| intermediary 类（派生表 / 上游表） | 7,413（`libs/maps/mojmap-intermediary-5e1a8709.tiny`） | 8,254（`intermediary-1.21.1-v2.jar!mappings/mappings.tiny`） | — |
| 交集 | — | — | **7,011 = 94.58%**（分母取 1.20.1） |
| 只在 1.20.1 | 402 | — | 这些是「1.21.1 删了」的那部分 |
| 只在 1.21.1 | — | 1,243 | 「1.21.1 新增」 |
| 共享类内的成员名（按 intermediary 名，不带描述符） | 66,090 | — | **61,627 = 93.25%** 同名存活 |

命令见附录 A-3。**口径诚实说明**：1.20.1 一侧用的是仓库里的**派生**表（7,413 行），比官方 intermediary 的 7,436 类少 23 行——派生表只保留两侧都有的行。这不影响「同名存活率」这个方向性结论，但绝对数不该当官方数引用。

### 2.2 表形态：长表 + 内容寻址 + provenance 头

一行 = 一个 `(canonical, version, namespace)` 三元组。理由：加版本不需要改列，也不需要改解析器。

```
# format=unimute-symbol-identity/1
# canonical=intermediary
# versions=1.20.1,1.21.1
# source.1.20.1=mojmap-intermediary-5e1a8709(<sha256 前 8 位>),srg-intermediary-a11f5271(<…>)
# source.1.21.1=intermediary-1.21.1-v2.jar(<sha256 前 8 位>)
# generator=dev.unimute.preflight.host.SymbolIdentityMain
# generator.class.sha256=<64 hex>
# counts.classes=…

canonical                        kind    version  namespace     name                                    signature                                   source
net/minecraft/class_310          CLASS   1.20.1   mojmap        net/minecraft/client/Minecraft            -                                           mojmap-intermediary
net/minecraft/class_310          CLASS   1.20.1   intermediary  net/minecraft/class_310                   -                                           mojmap-intermediary
net/minecraft/class_310          CLASS   1.21.1   intermediary  net/minecraft/class_310                   -                                           intermediary-1.21.1
net/minecraft/class_310#M:method_1551  METHOD 1.20.1 mojmap    net/minecraft/client/Minecraft#getInstance  ()Lnet/minecraft/class_310;                  mojmap-intermediary
```

字段定义（这就是「字段设计」那一问）：

| 字段 | 必填 | 语义 | 为什么必须有 |
| --- | --- | --- | --- |
| `canonical` | 是 | 规范身份：`<intermediaryOwner>#<kind>:<intermediaryMember>`；类级只有 owner | 跨版本唯一键。**描述符不进 canonical**，否则改签名就换身份，「同一个成员改签名了」这件事就退化成「一删一增」 |
| `kind` | 是 | `CLASS` / `METHOD` / `FIELD` | intermediary 给方法与字段各自的编号前缀，混用会把 `method_` 与 `field_` 撞成一条 |
| `version` | 是 | 具体 MC 版本（`1.20.1`、`1.21.1`） | 存在性与签名都按版本说话 |
| `namespace` | 是 | `intermediary` / `mojmap` / `srg` / `official`(混淆) | 制品可能用其中任一套写（1.20.1 上 Forge 制品是 mojmap、Fabric 是 intermediary，见 `MappingProfile.java:452-470` 的 `artifactNamespaces`） |
| `name` | 是 | 该版本该命名空间里的名字 | 反向查表：`(version,namespace,name) → canonical` |
| `signature` | 成员必填 | **已归一化到 canonical 类型**的 JVM 描述符；类级写 `-` | 「签名变了吗」= 比两行 signature。归一化后才可跨版本比（否则 `(Lclass_310;)V` 与 `(Lnet/minecraft/client/Minecraft;)V` 是两个字符串） |
| `source` | 是 | 这一行由哪份来源表产出 | 消费方据此判断「我读的表和产物是不是同一次生成」，对应仓里既有的 provenance 纪律（见 2.4） |

「存在性」与「删除于哪个版本」不进列，由行集的差集表达：`version` 里没有这行 = 该版本不存在。生成器额外产一个 `# removed=` 段，只放 `canonical,lastVersionPresent,firstVersionAbsent`，供报表直接读「什么时候没的」而不必自己算差集。

### 2.3 与 `preflight/host/**` 索引、`libs/maps` 的共存规则

三条，每条对应仓里**已有的**纪律，不新造：

1. **同一个产出方**：身份表由 L3（`preflight/host/**` 的 owner）产出，输入是 `libs/maps/*.tiny`（已有 3 张，按内容寻址：`mojmap-intermediary-5e1a8709.tiny` 等，`build.gradle:187-197` 的 `verifyMapSnapshotNames` 强制「文件名 sha8 = 内容 sha256 前缀」）+ 每个版本的上游 intermediary（`intermediary-<ver>-v2.jar`）。**不新建第二个「解析映射」的实现**：成员级联结沿用 `HostMemberProjection` 的联结口径（`HostMemberProjection.java:1-60` 说明的那套 obf 坐标联结），SRG 名沿用 `HostSrgMappings`（它的类注释写明「本类是全仓唯一的 SRG 权威，别再建第二份」）。
2. **按内容寻址，禁止「最新版」语义**：产物名 `libs/symbols/identity-<from>-<to>-<sha8>.tsv`，sha8 = 内容 sha256 前 8 位；`build.gradle` 照 `verifyMapSnapshotNames` 加一条同样的任务。这条规则的原文依据在 `HostIndexJarMain.java:18-22`：「『最新版』这种语义在产物上不合法：消费方读固定名时必须核对 `generator.class.sha256`」。
3. **不许第三个「版本目录」概念**：身份的版本由 `contracts/version-identity.json` 的 `minecraftVersions.rows` 声明（表里已经有 `1.20.1` 与 `26.1` 两行），档案由 `MappingProfile` 带（`id`/`minecraftVersion`）。身份表的 `(from,to)` 必须来自这两处，**不许**从文件名或目录名推断版本。

### 2.4 今天挡住「加一份 JSON 就加一个版本」的三处（结构性，不是列）

要让身份表真的可加版本，这三处必须先松：

1. **`MappingProfile.minecraft1201()` 被 7 个产品路径硬调用**：`FabricConverter.java:181`、`ForgeConverter.java:263`、`NeoForgeConverter.java:240`、`NestedModules.java:181`、`RefMap.java:111`、`TargetProjection.java:52`、`TargetProjection.java:87`（`grep -rn "minecraft1201()" src/`）。与此同时 `MappingProfile.load(Path)`（`MappingProfile.java:674`，能读 JSON 档案）**只有测试在调**（`MappingProfileTest.java:345`、`MappingProfileClientMappingsTest.java:133`）。也就是说：**读档案的能力已经有了，产品路径不走它。**
2. **索引 jar 的 provenance 不含版本、不含映射表指纹**。`HostIndexJarBuilder.provenance(...)`（`:547-585`）写下的是 `format / source.jar / source.jar.sha256 / source.classes / source.interfaces / source.classes.with.fields / generator / generator.class.sha256 / namespace / namespace.mapped.* / mapped.* / total.members / classes.with.zero.mapped.members`——**没有 `source.mappings.sha256`，也没有 `target.minecraft.version` 或 `profile.id`**。后果：两份不同版本的索引 jar，只能靠文件名区分，而文件名按规矩不是证据。同理，指纹产物（§3）也必须自带这两个键，否则「我比的是哪两版」永远说不清。
3. **`MappingProfile` 里没有「身份表/指纹在哪」这一格**。档案已有 `sources`（映射来源）、`namespaceTiers`、`loaderVersionLines`，但没有指向身份表与指纹产物的键，所以装配层无处「按档案取表」，只能各自硬编码路径。建议由 L1/主加两格（键名提出、不实现）：`symbolIdentity`（`{from, to, file}`）与 `bodyFingerprints`（`{file}`）。

---

## 3. 方法体指纹

### 3.1 摘要定义（可稳定跨版本比对）

对每个方法，从 ASM 指令流（就是注入期已经在读的那一份：`HostScan.java:22-70`，`Instruction(index, opcode, key, varIndex, constant)`）算出：

```
UMIRFP1
owner#name(<canonical 描述符>)
branches = <跳转目标条数>          # 落到指令序号上的分支数，不含异常表
returns  = <RETURN 类指令条数>     # HostScan.MethodFacts.returnCount 已有
ops      = <opcode 的计数多重集，按 opcode 排序，不记偏移>
calls    = <按 canonical 键排序的多重集：(owner,name,desc)>   # INVOKE* / GETFIELD / PUTFIELD / GETSTATIC / PUTSTATIC
consts   = <常量**形态**多重集：tag + 值（int/float/string 取原文，超过阈值只留 tag+长度）>
=> sha256(上述各行以 \n 连接)
```

四条要点：

1. **`calls` 用 canonical 键**，所以「同一处调用在不同版本名字不同」不会假红。这是指纹依赖身份表的地方：**指纹 v1 必须建在身份表之后**（架构文档 §5 的序 3 → 序 4 就是这个依赖）。
2. **只记 opcode 计数，不记偏移**：重排、label 编号、插入一条无关指令的影响被限制在它真正改变了结构时才体现。
3. **`branches`/`returns` 单列**：`@Inject(at=RETURN)` 与 `@At("TAIL")` 的落点靠 return 条数，`@ModifyVariable` 的窗口靠分支结构；这两个数变了就是**落点语义变了**，哪怕 opcode 计数一样。
4. **常量池顺序不进摘要**：这正是下面 §3.2 要否掉整字节 hash 的那一类噪声。

### 3.2 为什么不用整方法字节 hash

不是泛泛的「怕重排」，本仓库有四条**具体**的假红来源，每条都能指到代码：

1. **宿主本身就是重映射产物。** 运行期宿主是混淆 jar，名字在加载期被重映射（`HostRemapTable.java`，`UMIRMAP2` 格式，混淆名↔intermediary）。制品是照着**它那套命名**的 jar 编的。同一版 MC、同一个方法，**字节层面必然不同**，hash 必然不同。整字节 hash 在这个管线上不是「有时误报」，是**恒定误报**。
2. **描述符里的类型名随命名空间变**：`(Lclass_310;)V` vs `(Lnet/minecraft/client/Minecraft;)V`。字节里编码的就是这个名字。
3. **常量池顺序与序号**：javac 版本、ProGuard/tiny-remapper 的遍历顺序都会改常量池索引；`ldc #12` 与 `ldc #37` 是同一条语义。
4. **调试信息与局部变量表**：`HostScan` 已经把 label/行号/帧排除出指令序号（`HostScan.java:45-48` 的注释「绝对序号，从 0 起，不含 label/line/frame 伪指令」），说明我们自己的读法就建立在「这些不是语义」这个前提上。

反过来，`ops + calls + branches + returns` 这四项**恰好是注入落点真正依赖的事实**：`@At("INVOKE")` 找调用键、`@At("RETURN")` 数 return、`@At("TAIL")` 取最后、`@ModifyVariable` 靠槽与分支。

### 3.3 存放位置与消费方

- **位置**：与索引 jar 并列的**独立产物**，同产出方、同命名纪律：`minecraft-1.21.1-<ns>-<sha8>.fp`（TSV/定长二进制，按 `class#method` 排序，含 `owner,name,desc,fp,branches,returns,callsDigest,constDigest`）。
  **为什么不塞进索引 jar**：`HostIndexJarBuilder` 的类注释（`HostIndexJarBuilder.java:30-50`）明写产物「只含类名、父类、声明方法/字段」，且解析标志是 `SKIP_CODE`（`:72`）。索引 jar 的字节被多个线程钉过 sha（`~/.capy/work/host-jar/` 下 10 个 jar），往里加代码事实等于换掉这个产物的语义。独立产物可以按版本各生成一份，互不影响。
- **消费方**（写清「谁在读」，否则又是只写不读）：
  1. 准入第三句（§4.5 伪码，L1 判据 / L4 落地）；
  2. `@Overwrite` 评估：`InjectionStrategy.OVERWRITE`（`UmIr.java:46`）——「模组持有一份原版体副本」这件事只有在体没变时成立；
  3. `@Redirect`/`@ModifyVariable` 的锚点重定位：`InjectTransform.java:257` 已经在 `at.target()` 上找窗口，指纹只提供「要不要重定位」这一档；
  4. 启动摘要里的「我们放弃了什么」（L5，`LoadReport` 的 `PARTIALLY_EFFECTIVE` 明细）。
- **三态**：`MATCH` / `CHANGED` / `ABSENT`，外加 `UNKNOWN`（没有该版本的指纹产物）。`UNKNOWN` **不许**读成 `MATCH`——与 `HostClassView.Lookup.Uncovered` 同一条纪律（`HostClassView.java:47-60`）。

---

## 4. 禁忌面 JSON schema + 准入口径

### 4.1 形态

一个目标版本一份文件，`forbidden/<targetVersion>.json`（如 `forbidden/1.21.1.json`）。**加版本 = 加文件**：加载器按目标版本取文件，缺文件 = 该版本「我们什么都没声明」（不是「已知安全」），必须在证据行里印成 `forbiddenSurface=none(absent)`，与 `provenance=none` 同一套写法。

```json
{
  "format": "unimute-forbidden-surface/1",
  "target": "1.21.1",
  "generated": {
    "generator": "dev.unimute.preflight.host.ForbiddenSurfaceMain",
    "source.identity": "<identity 产物 sha8>",
    "source.fingerprints": "<fp 产物 sha8>"
  },
  "forbidden": [
    {
      "kind": "CLASS",
      "id": "net/minecraft/class_4184",
      "names": { "intermediary": "net/minecraft/class_4184", "mojmap": "net/minecraft/client/Camera" },
      "motion": "RESHAPED",
      "appliesTo": ["ACCESS", "REDIRECTIVE", "OVERWRITE"],
      "reason": "渲染相机类在 1.21 重写，字段与构造入口不再等价",
      "evidence": {
        "kind": "MEASURED",
        "artifact": { "fileName": "sodium-fabric-0.6.13+mc1.21.1.jar", "sha256": "<64 hex>" },
        "symptom": "CLASS_LOAD_FAILED",
        "stream": "stdout",
        "logLine": "REFUSED loader/mixin→… 原文首行"
      }
    }
  ]
}
```

字段（这就是「字段」那一问）：

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `format` / `target` | 是 | 结构版本 + 这条禁忌面属于哪个 MC 版本。**禁忌面是目标版本的属性，不是加载器的属性** |
| `kind` | 是 | `CLASS` / `MEMBER` / `METHOD_BODY` / `SEMANTIC`。四级分档的意义：`METHOD_BODY` 只对 `OVERWRITE` 致命，加了它的 `ADDITIVE` 注入可能完全没事 |
| `id` | 是 | **canonical** id（§2），不是这一版的名字。名字随版本变，禁忌面不许跟着变 |
| `names` | 否 | 各命名空间写法，只给人和日志用，不参与判定 |
| `motion` | 是 | `REMOVED` / `RESIGNATURED` / `RESHAPED` / `BEHAVIOUR_CHANGED`。它决定 `ADDITIVE` 要不要也拒：`BEHAVIOUR_CHANGED` 对 ADDITIVE 不致命，`REMOVED` 对一切都致命 |
| `appliesTo` | 是 | 命中哪一级改动形态才拒（§4.4 的四级）。**必填**是为了逼作者想清楚「这条到底对谁致命」——全是 `["ADDITIVE","ACCESS","REDIRECTIVE","OVERWRITE"]` 的条目通常意味着证据不足 |
| `reason` | 是 | 人话一行，进玩家能看到的日志 |
| `evidence` | 是 | 见 §4.2 |

### 4.2 「证据」的形式要求（四条，缺一条该条目无效）

1. **真实制品**：`artifact.fileName` + `artifact.sha256`（64 位小写十六进制）。禁止「某模组」「某些模组」这类散文。复用 `UmIr.Artifact` 的校验形态（`UmIr.java:75-86`）。
2. **闭合的症状枚举**：`symptom ∈ {CLASS_LOAD_FAILED, NO_SUCH_METHOD, LINKAGE_ERROR, SILENT_NO_EFFECT, VISUAL_CORRUPTION, CRASH_AT_RUNTIME}`。闭合是为了让 tally 能按症状分桶；自由文本会让「静默无效」淹没在散文里。
3. **一条原文日志行**：`logLine` 必须是**判决行的原文首行**，且带 `stream`（`stdout`/`stderr`）。依据是既有实测：判决行在 stdout 不在 stderr，见 AGENTS「判决行在 stdout」那节。**没有日志行 = 没有证据**，不是「暂时没写」。
4. **`evidence.kind` 二分**：`MEASURED`（我们真跑出来的）与 `DECLARED_BY_UPSTREAM`（上游发布说明/源码里写的）。**只有 `MEASURED` 可以导致拒绝**；`DECLARED_BY_UPSTREAM` 只能进报告的「已知风险」一栏并打印。这条是把「禁忌面只从真实失败里长出来」从口号变成机制——架构文档 §3.3 规矩 1 的原话就是「凭空列的禁忌面会把正常模组打死」。

第四条还解决一个具体风险：26 之后「删得多」这件事现在是**上游声明**，我们一条实测都没有。它就不能进禁忌面、更不能用来拒件。

### 4.3 改动形态四级（怎么从 IR 判出来）

对 `MixinClass` 的每个 `InjectionTarget`，按 `strategy` + `slice` 判，然后取**最严**的一级作为该 mixin 类的形态：

| 形态 | 判据（IR 里看什么） | 跨版本要求 |
| --- | --- | --- |
| `ADDITIVE` | `strategy ∈ {INJECT, MODIFY_ARG?, MODIFY_VARIABLE?}` 且 `slice == null` 或 `@At ∈ {HEAD, TAIL, RETURN}` | 目标方法在；指纹 `MATCH` 或 `CHANGED` 但锚点（return 条数）仍在 |
| `ACCESS` | `strategy ∈ {ACCESSOR, INVOKER}`，或 AW 声明 `kind=MEMBER` | 成员在即可，不看体 |
| `REDIRECTIVE` | `strategy ∈ {REDIRECT, MODIFY_ARG, MODIFY_VARIABLE}`，或 `@At ∈ {INVOKE, FIELD, NEW, INSTANTIATE, CONSTANT, JUMP}` | 被改的那条调用（canonical 键）在目标版本**指令流里**还在；指纹 `CHANGED` 时允许按 canonical 键重定位，重定位不到就拒 |
| `OVERWRITE` | `strategy == OVERWRITE` | 体指纹必须 `MATCH`。**不重定位**：模组持有一份旧体，新版本改了就是过期语义 |

`MODIFY_ARG` 落在 `ADDITIVE` 还是 `REDIRECTIVE` 取决于它有没有 `@At`：有锚点就必须定位到那条指令，就是 `REDIRECTIVE`。这条边界要写死在实现里，不许各层各判。

### 4.4 判定伪码（三句 + 四级）

```
admit(mod, target, identity, forbidden, fingerprints) -> Decision
  # target = {version, index, fingerprints?}
  shape := max over t in mod.mixins[*].injectionTargets of shapeOf(t)     # ADDITIVE < ACCESS < REDIRECTIVE < OVERWRITE

  refs := vanillaRefs(mod)          # §1.1 的 6 个位点：#1 targetClass, #2 member, #3 sliceAt.target,
                                    # #4 shadowMembers, #5 finalMembers, #6 accessWidener.target

  # ── 第一句：引用可解析 ──────────────────────────────────────────
  for r in refs:
     if r.namespace == MOD_OWN: continue                       # A 类，永远可搬
     if r is B-face(r.targetClass): continue                    # 我们冻结的 API 面
     cid := identity.lookup(r.version_guess, r.namespace, r.name)
     if cid == MISSING:
        # 分三种，不许合成一个
        if target.index.coversClass(r.class):
            emit REFUSE CROSS_VERSION_SYMBOL_UNRESOLVED(cid=?, written=r.name, targetVersion=target.version)
        else:
            emit GAP CROSS_VERSION_SYMBOL_UNPROVEN(...)            # 视野不全 → 我方债，按 CLS-004 默认拒绝但要带码说“我们看不清”
     else:
        if identity.signature(cid, target.version) != canonicalize(r.signature):
            emit REFUSE CROSS_VERSION_SIGNATURE_MISMATCH(cid, at=r.version, target=target.version)

  # ── 第二句：零禁忌命中 ──────────────────────────────────────────
  surface := forbidden.forVersion(target.version)                # 缺文件 → none(absent)，照样打印
  for r in refs plus anchorsFor(shape):
     entry := surface.match(cid, shape)
     if entry != null:
        if entry.evidence.kind != MEASURED:
            emit WARN FORBIDDEN_DECLARED_ONLY(entry)             # 只打印，不拒
        else:
            emit REFUSE CROSS_VERSION_FORBIDDEN_SURFACE(entry.id, motion=entry.motion, shape=shape, artifact=entry.evidence.artifact)

  # ── 第三句：改动形态可信 ────────────────────────────────────────
  for t in mod.mixins[*].injectionTargets:
     fp := fingerprints.get(target.version, t.canonicalOwner, t.canonicalMember)
     switch shapeOf(t):
       ADDITIVE:    if fp == MATCH: pass
                    elif fp == CHANGED and returnsStillPresent(t, fp): pass  # 记一条 OBSERVATION，不拒
                    else: emit REFUSE CROSS_VERSION_TARGET_BODY_CHANGED(...)
       ACCESS:      pass                                         # 已由第一句保证成员在
       REDIRECTIVE: if fp == MATCH: pass
                    elif fp == CHANGED:
                        if relocate(t.anchor, target.index, fingerprints, target.version): pass
                        else: emit REFUSE CROSS_VERSION_REDIRECT_ANCHOR_LOST(anchor=t.anchor, ...)
                    else: emit GAP CROSS_VERSION_ANCHOR_UNVERIFIABLE(...)
       OVERWRITE:   if fp == MATCH: pass
                    elif fp == CHANGED: emit REFUSE CROSS_VERSION_BODY_OVERWRITE_STALE(...)
                    else: emit GAP CROSS_VERSION_OVERWRITE_UNVERIFIABLE(...)   # 我方债：我们没指纹
  if fp == UNKNOWN anywhere: 该制品最多 PARTIALLY_EFFECTIVE，不许 FULLY_EFFECTIVE

  # 三句全过
  return PASS(clean)
```

三条与既有纪律对齐的写法：

- `UNKNOWN`/`UNPROVEN` 走 `GAP`（我方债）而不是 `REFUSE(MOD_DEFECT)`，依据是 `AttributionTable` 的 `COVERAGE_DEPENDENT` 那一档（`AttributionTable.java:52-58`）：归模组的前提是我们有正面证据说视野完整。
- `GAP` 不等于放行：按「缺口是债，不是通过」那节，`gaps>0` 的制品判决 `PARTIALLY_EFFECTIVE`，不进通过率分子。
- 每个 `emit` 都要有码 + 条款 + 证据字段（§6），不许裸串。

---

## 5. 第二目标版本：1.21.x，且先做 1.21.1

### 5.1 为什么不是 26.x（一行结论，按主导者口径）

26 之后「改的不多但删的多」，用户定 pre-26 边界；且 26.3 已实测无混淆、无 `client_mappings`、无 intermediary（附录 A-4，`maven.fabricmc.net/…/intermediary/26.3/` 404），把它做目标要先补一整套「无映射」的路径——那是另一件事，不是加一个版本。

### 5.2 为什么是 1.21.x（四条依据，都能重算）

| 依据 | 1.20.1 | 1.21.1 | 1.21.4 | 26.3 |
| --- | --- | --- | --- | --- |
| 客户端 jar 类数（本机实测） | 7,436 | 8,269 | 未下载 | 11,383 |
| 是否混淆 | 是（`net/minecraft/` 只 25 个类） | 是（8,269 里只 26 个） | 是 | **否**（10,737/11,383 在 `net/minecraft/`） |
| 上游 mojmap（`client_mappings`） | 有 | **有，9,598,610 B** | 有 | **无**（json 里没有该条目） |
| 上游 intermediary（`maven.fabricmc.net`） | 有 | **有，`intermediary-1.21.1-v2.jar` 569K** | 有 | **404** |
| Modrinth 支持该版本的 mod 数（`api.modrinth.com/v2/search`，facets `versions:<v>` + `project_type:mod`） | **35,782** | **34,079（95.2%）** | **18,234（51.0%）** | **11,844（33.1%）** |
| 本机 launcher 版本目录 | `1.20.1-47.4.28` | `1.21.1-52.1.20`、`1.21.1-0.20.1` | 无 | `26.3-66.1.9` |

四条依据：

1. **它有三件我们需要的映射**（混淆 jar + mojmap + intermediary），所以 §2 的身份表在它能建起来；26.x 三件缺两件。
2. **生态规模接近 1.20.1 的 95%**，是 1.21.x 里最大的一个点（1.21.4 掉到 51%）。对「跨版本支持度 = C/D 面被解析的比例」这条口径来说，1.21.1 的样本量是 1.21.4 的 1.87 倍。
3. **本机已有两条加载器线的真实版本目录**（Forge `52.1.20` = 1.21.1 线，见 `contracts/version-identity.json` 的 `lowerBoundToTarget["52"]="1.21.1"`；Fabric `0.20.1`），第二目标**能起得来**，不是纸面。
4. **它是 1.20.1 到 1.21 这条线里离我们最近的一格**：1.20.1 → 1.21.1 的 identity 差异已经实测（94.58% 类名存活），差异最小的一届最能把「身份表到底够不够用」这个问题问清楚。

### 5.3 1.21.1 还是 1.21.4：各自代价

| | 1.21.1 | 1.21.4 |
| --- | --- | --- |
| 覆盖的 mod 数（实测） | 34,079 | 18,234 |
| 与 1.20.1 的符号差异 | 更小（同一 1.21 家族的早期补丁版） | 更大（跨了 1.21.2/1.21.3/1.21.4 三次小版本） |
| 本机数据 | 客户端 jar + 两条加载器版本目录都有 | 无客户端 jar，无加载器目录 |
| 垫片 API 面成本 | 两者相同（1.21 线一套） | 与 1.21.1 相同 |
| 代价判断 | **先做它**：同样的垫片成本换来 1.87× 的样本 | 作为 1.21.1 之后的下一个点，identity 表与指纹产物可复用 |

一句话：**垫片成本两个版本一样，样本量差一倍，所以先 1.21.1。** 1.21.4 的真实代价不是「多一点适配」，是我们得先下它的客户端 jar 与两条加载器目录，而那部分工作对 1.21.1 是零。

---

## 6. 码需求单（给 L1 / 主，`contracts/**` 只有主能改）

### 6.1 先修两条已有的登记缺口（不修则新需求落不下来）

| # | 缺口 | 证据 | 修法（主的活） |
| --- | --- | --- | --- |
| D1 | `TARGET_VERSION_MISMATCH` 是**三处裸字符串**，且 `Refusals`/`AttributionTable`/`CapabilityGapCodes` 三张表都**没有登记** | `FabricConverter.java:425`、`ForgeConverter.java:427`、`NeoForgeConverter.java:423` 三处直接写字面量；`grep -c TARGET_VERSION_MISMATCH` 在 `Refusals.java`/`AttributionTable.java`/`CapabilityGapCodes.java` 都是 **0**；测试也只能断言字符串（`TargetVersionGateTest.java:51`、`NeoForgeVersionLineGateTest.java:53`） | 提常量进 `Refusals`，`AttributionTable` 记 `MOD_DEFECT`。不然报表把一次真实拒绝算进「未登记码」，而「26+ 显式拒绝」要复用的正是这条码 |
| D2 | 版本类拒绝一律挂 **CLS-006** | `modDefect(...)` 里 clause 写死 `"CLS-006"`（`FabricConverter.java:265`，Forge/NeoForge 各有同名拷贝），`enforceTargetVersion` 走它（`:419-436`）。CLS-006 的条文是「不可完整转换即拒绝（`unmappedDeclarations` 非空不得加载）」，而版本区间不是声明——AGENTS 里 `cloth-config` 那次已经裁过同一件事 | 版本类拒绝改挂 CLS-028（版本声明表是唯一来源），或在 CLS-028 下补一条「目标版本不在支持范围内」的判据 |

### 6.2 新增拒绝码（需要 `contracts/**` + `clauses.json`，主做）

新条款建议 **CLS-030「跨版本准入三句」**（条文我给草案，主定稿）：一个制品在目标版本上被接纳，当且仅当引用可解析、零禁忌命中、改动形态可信；任一不过即带码拒绝并给证据；我们看不清的那一档一律归我方债（CLS-004），不许写成模组缺陷。

| 码 | 种类 | 产出点（今天的位置 / 将要新增的 stage） | 证据字段 | 挂条款 | 归因 |
| --- | --- | --- | --- | --- | --- |
| `TARGET_VERSION_BEYOND_SCOPE` | 拒绝 | `TargetVersion.decide`（`TargetVersion.java:39-59` 的 sealed 家族）新增一态 `BeyondScope`，由三个 converter 的 `enforceTargetVersion` 转出：`FabricConverter.java:417`、`ForgeConverter.java:419`、`NeoForgeConverter.java:415` | `declaredRaw`（原文区间）、`ourVersion`（`contracts/version-identity.json` 的 minecraft 行）、`scope`（`pre-26`）、`pointer`（`#/depends/minecraft` 或 mods.toml 对应行） | CLS-028 | `MOD_DEFECT` |
| `CROSS_VERSION_SYMBOL_UNRESOLVED` | 拒绝 | 新 stage `LoaderPipeline.admit(...)`（插在 `convert` 与 `preflight` 之间，`LoaderPipeline.java:396/697/712` 三个方法之间） | `canonical`（可空）、`written`（制品原文）、`namespace`（§1.2 恢复出来的那个）、`sourceVersionGuess`、`targetVersion`、`coverage` | CLS-030 | `MOD_DEFECT`（**前提**是 `coverage==COMPLETE`，否则走下一格） |
| `CROSS_VERSION_SYMBOL_UNPROVEN` | 缺口 | 同上 | 同上 + `uncoveredReason` | CLS-004 | `OUR_DEBT` |
| `CROSS_VERSION_SIGNATURE_MISMATCH` | 拒绝 | 同上 | `canonical`、`signatureAtSource`、`signatureAtTarget`、`targetVersion` | CLS-030 | `MOD_DEFECT` |
| `CROSS_VERSION_FORBIDDEN_SURFACE` | 拒绝 | 同上 + 禁忌面加载器 | `forbiddenId`、`kind`、`motion`、`shape`、`evidence.artifact`、`evidence.logLine`、`surfaceVersion` | CLS-030 | `MOD_DEFECT` |
| `CROSS_VERSION_BODY_OVERWRITE_STALE` | 拒绝 | 同上（`OVERWRITE` 分支） | `canonical`、`fingerprintAtSource`、`fingerprintAtTarget`、`branchCount`、`returnCount` | CLS-030 | `MOD_DEFECT` |
| `CROSS_VERSION_OVERWRITE_UNVERIFIABLE` | 缺口 | 同上（`fp==UNKNOWN` 分支） | `canonical`、`fingerprintArtifactAbsent`（点名缺哪份产物） | CLS-004 | `OUR_DEBT` |
| `CROSS_VERSION_REDIRECT_ANCHOR_LOST` | 拒绝 | 同上（`REDIRECTIVE` 分支），与 `InjectTransform.java:257` 的重定位共用判据 | `anchor`（canonical 键）、`ordinal`、`slice`、`candidatesFound` | CLS-030 | `MOD_DEFECT` |
| `CROSS_VERSION_ANCHOR_UNVERIFIABLE` | 缺口 | 同上 | `anchor`、`fingerprintArtifactAbsent` | CLS-004 | `OUR_DEBT` |

### 6.3 复用（不许新建同义码）

| 已有码 | 在哪 | 复用点 |
| --- | --- | --- |
| `HOST_INDEX_PROVENANCE_MISMATCH` | `CapabilityGapCodes.java`（枚举里已有） | 身份表/指纹产物的自证失配（§2.3 第 2 条）直接复用它，**不要**新建 `SYMBOL_TABLE_PROVENANCE_MISMATCH` |
| `MIXIN_TARGET_SIGNATURE_MISMATCH` | `CapabilityGapCodes` | 第一句在**同一版本内**的签名对不上，已能表达；只有跨版本那一档才用新码 |
| `MIXIN_TARGET_MEMBER_UNRESOLVED` / `MIXIN_TARGET_CLASS_UNRESOLVED` | `CapabilityGapCodes`（`COVERAGE_DEPENDENT`） | 第一句的「目标版本里确实没有」与本版内的「宿主里确实没有」是同一种否定证据，**判定函数共用一份** |
| `MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT` | `CapabilityGapCodes` | 「我们看不清」那一档的既有名字 |
| `MIXIN_TARGET_SELECTOR_NAMESPACE_UNKNOWN` | `CapabilityGapCodes` | 身份表上线前的过渡：`namespace=UNKNOWN` 的选择器 |
| `TARGET_VERSION_MISMATCH` | 裸串（见 D1） | 目标版本不匹配（1.21.4 制品在 1.21.1 上跑）仍然用它 |
| `MC_VERSION_UNDECLARED` | `CapabilityGapCodes` | 「没声明目标版本」仍是缺口（不是拒绝），口径不变 |

### 6.4 需要主加的两格档案键（§2.4 第 3 条）

`MappingProfile` 增 `symbolIdentity {from,to,file}` 与 `bodyFingerprints {file}`；同时把 `minecraft1201()` 的 7 个硬调用点改成「装配层按档案传入」。**这两件不做，「加一份 JSON 就等于加一个版本」这句话不成立。**

---

## 附录 A：复现命令（原文）

**A-1 基线**
```
git fetch origin round19/integration
git checkout de3d4b7d7
git status --short          # 空
```

**A-2 IR 位点与零消费点**
```
git grep -n "memberNamespace" -- '*.java'
grep -rn "memberNamespace()" --include=*.java src/main/java src/test/java   # 无输出
grep -rn "minecraft1201()" src/                                            # 7 处产品路径 + 测试
grep -c "TARGET_VERSION_MISMATCH" src/main/java/dev/unimute/failure/{Refusals,AttributionTable,CapabilityGapCodes}.java  # 0 0 0
```

**A-3 intermediary 稳定性（§2.1 的 94.58% / 93.25%）**
```
curl -sS -o inter1211.jar https://maven.fabricmc.net/net/fabricmc/intermediary/1.21.1/intermediary-1.21.1-v2.jar
# 解析 inter1211.jar!mappings/mappings.tiny（tiny v2, official→intermediary）
# 与 libs/maps/mojmap-intermediary-5e1a8709.tiny（tiny v2, mojmap→intermediary）对比 intermediary 列
# 结果：7413 / 8254 / 交集 7011 / 只在 1.20.1 402 / 只在 1.21.1 1243
#      共享类内成员名 61627 / 66090 = 93.25%
```

**A-4 版本形态与上游制品**
```
# 客户端 jar 类数 / 是否混淆（D:/Minecraft/meta/versions/<dir>/<dir>.jar，只读）
1.20.1-47.4.28.jar  classes=7436  net/minecraft=25
1.21.1-52.1.20.jar  classes=8269  net/minecraft=26
26.3-66.1.9.jar     classes=11383 net/minecraft=10737      # 未混淆
# 上游映射
1.21.1 version json: downloads.client_mappings = 9,598,610 B
26.3   version json: 无 client_mappings 条目
maven.fabricmc.net/net/fabricmc/intermediary/1.21.1/  → intermediary-1.21.1-v2.jar 569K
maven.fabricmc.net/net/fabricmc/intermediary/26.3/    → 404
# 生态规模
api.modrinth.com/v2/search?limit=1&facets=[["versions:<v>"],["project_type:mod"]]  → total_hits
1.20.1=35782  1.21.1=34079  1.21.4=18234  26.3=11844
```

**A-5 未找到（检索词）**
- `handoffs/api-surface/refs-evidence.tsv`（架构文档 §3.1 提到 23,400 行需求清单）：drive 上没有这个文件（`find ~/.capy/drive/project-unimute -name "refs-evidence*"` 无结果），**L3 造身份表前要先补这份需求清单**。
- 反射名位点：`grep -rn "Class.forName" src/main/java` 命中 18 个文件、24 行代码，全部是**我们自己的类**在运行期的查找（`boot/**` 的模块查找、`host/**` 的宿主/模组加载、`inject/**` 的注入落点、`decision/RecordReferenceResolver` 的 record 解析）。**转换与预检里零命中**：我们从不读模组字节码里 `LDC` 出来的原版反射名。所以「反射名」这一类今天既不进 IR、也不在 §1.1 的 6 个位点里——它是**没建的位点**，不是要去版本化的位点；将来若建，落点不在 `Entrypoint`/`InjectionTarget` 上，必须新开一格（模组字节码的常量池扫描），并且要和 §1.2 同样的问题正面撞上：IR 恢复不出「制品原本写了什么」。
- `MixinConfig.packageName` 是否可能写原版包名：未找到明文禁止（检索词：packageName、package）；按模组自有处理，不计入位点。
