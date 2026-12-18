# 成员「名字 / 描述符」切分点：一张表，三个洞

**要再加第四处之前先读这张表。** 名字与描述符的边界全仓只许有一处实现（`dev.unimute.inject.MemberSelectorText`），
上面每一个洞都是「某处自己又切了一刀」造成的，而症状全都指向模组（「成员不存在」）或指向我们自己（`INTERNAL_DEFECT`），
没有一条会指向切分点。三处合起来是 2026-12-18 那天从随机矩阵里挖出来的同一族问题（#921 / #925 / #934）。

## 先说清楚「哪一处是唯一实现」

| 用途 | 唯一实现 | 契约 |
| --- | --- | --- |
| 拆 `名字:描述符` / `名字(参数)返回` | `MemberSelectorText#parse`（`inject/MemberSelectorText.java:23`） | 冒号属于分隔符，**不进入描述符**；拆不开回空，不猜 |
| 拼回 | `MemberSelectorText#selectorOf`（同文件 `:58`） | 方法拼 `名字(参数)返回`，字段拼 `名字:描述符`（冒号由它重新加） |

任何「按名字长度截断得到描述符」的写法都是第二处实现。判断方法：搜索 `substring(name.length())`、
`substring(owner.length())`、`substring(split)`，逐条看它**产出**的字符串进不进 ASM 的 `Type.getType` /
`HostNameMappings#remapDescriptor`。只做「匹配比较」的不算（例如 `AccessWidenerEngine#matchesMember` 的
`tail` 只用来 `equals/startsWith`，它正需要接受 `:`/`(`/`L`/`[` 四种尾段）。

## 三个洞（每个都先有夹具红、再有修）

| # | 位置（修前 → 修后） | 最小夹具 | 触发条件 | 什么输入会让它再出现 |
| --- | --- | --- | --- | --- |
| 1 | `inject/InjectionEngine.java:1011` `translateTargetLiteral`（修前 1006–1014 自己切：`paren`/`colon` 二选一 + `rest.substring(split)`） | `src/test/java/dev/unimute/inject/TargetLiteralColonSplitTest.java`（7 条）：反例 `foo:Lnet/minecraft/class_293;`、`name:Z`；正向 `L…;`、`[[L…;`；两条真路径字段字面量；一条方法字面量；一条「无描述符不猜」 | `@At(target = "Lowner;name:desc")` 的**字段**形态（方法形态命中的是 `'('`，不受影响） | 任何在 `translateTargetLiteral` 里再写一遍 `indexOf('(')` / `indexOf(':')` 的改动；或给 `@At(target=…)` 增加新的字段写法（如 `owner.name:desc` 点分 owner） | 
| 2 | `inject/SrgMemberProjection.java:192` `srgName`（修前 `translateMemberName` 直接借 `srgMember`，后缀粘在名字上） | `src/test/java/dev/unimute/inject/SrgMemberNameDescriptorGlueTest.java`（3 条）：tsrg2 字段行 `\tf_1_ tracked`、方法行 `\tm_1_ ()V tick`；断言 `translateMemberName(…,"f_1_","I") = tracked`、`(…,"m_1_","()V") = tick`；对照 `translateMember(…,"m_1_()V") = tick()V` | 制品用 **SRG 名**（`f_1_`/`m_1_`）且**refmap 这一跳没命中**时才会走到这一支——refmap 先答，所以平时不显形 | 有人再把名字查询改成「借选择器入口」；或给 `translateMemberName` 加新的 SRG 形态（如 `name+desc` 无冒号、带 owner 前缀）而没有同一个 `withoutDescriptor` |
| 3 | `inject/SrgMemberProjection.java:328` `srgMember` 的最后一步（「声明在父类」）——修前 `officialCandidates(...) + suffix` | `src/test/java/dev/unimute/inject/SrgInheritedSelectorProjectionTest.java`（2 条）：tsrg2 方法行挂在**声明者** `test/host/Parent`、请求给**子类** `test/host/Child`（子类只有类行）；断言 `translateMember(…,Child,"m_1_()V") = tick()V`；对照打声明者自己 | 成员**声明在父类/接口**、请求给的是**子类**，且「精确命中」与「裸名」两步都落空 → 落到「全表唯一候选」 | 任何在 `officialCandidates` 结果上再拼一次描述符的改动（它按契约**已经**是 `名字+描述符`）；或放宽「唯一候选」的过滤条件 |

## 为什么每个夹具都带一条「对照项」，而且对照项必须是绿的

三个洞的修法都收窄了某处的行为，而**收窄**与**改坏**在「全红」与「全绿」这两种读数上长得一样：

- 洞 1 的对照是「方法形态本来就不崩」——它证明修完以后方法路径没被顺手改掉；
- 洞 2 的对照是「整串选择器本来就该带描述符」——它证明我没把选择器那一路的契约一起改掉（那才是 `translateMember` 的语义）；
- 洞 3 的对照是「打声明者自己本来就走另一条路」——它证明两条路径给出同一个形态，而不是我把两条都改成同一个错。

**只有反例的夹具是单向偏置**：它只证明「该拒的拒了」，证明不了「该放过的没被一起打死」。
所以这三份用例的判据都是一对：（唯一变量 = 输入形态）×（反例红 + 对照绿 → 修后两条都绿）。

## 已经查过、确认不需要改的（别在下一轮把它们当缺口重开）

| 位置 | 形态 | 为什么不动 |
| --- | --- | --- |
| `host/AccessWidenerEngine.java:434` `matchesMember` | `member.substring(name.length())` | 只做**匹配比较**（`equals` / `startsWith(":"/"("/"L"/"[")`），不产出描述符、不进 ASM；而且它正需要接受带冒号的尾段 |
| `inject/SrgMemberProjection.java:207` `withoutDescriptor` | `text.endsWith(descriptor)` 才截 | 这是**修后**的一处「去后缀」，不是第二处切分：它不动冒号、只在已知描述符时去掉表回显的同一段；官方名恰好以同样字符结尾时不会被截（`endsWith` 判的是整段） |
| `convert/RefMap.java:792/821`、`inject/injectAt/InstructionRange.java:308`、`inject/redirect/RedirectTransform.java:594` | 各自按 `'('` 或 `':'+1` 切 | 都是干净切分（冒号已丢），并且各有既有用例：动它们属于「同一件事第二处实现」，要动先合并成 `MemberSelectorText`，不要就地改 |
