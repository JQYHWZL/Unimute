# 跨版本符号表（version-table v1，数据）

某个 Minecraft 版本在**某个命名空间**里有哪些类、哪些成员（名字 + 描述符）。判定的代码里没有一行
`if (version == ...)`：加一个版本、换一套名字，都是加一份表。

## 覆盖：扁平化之后的全部 Java 正式版（45 个，用户 2026-12-02 定）

谱系（旧 → 新，`manifest.json` 的 `lineage` 原样照录，**不解析版本号**）：

```
1.13 1.13.1 1.13.2
1.14 1.14.1 1.14.2 1.14.3 1.14.4
1.15 1.15.1 1.15.2
1.16 1.16.1 1.16.2 1.16.3 1.16.4 1.16.5
1.17 1.17.1
1.18 1.18.1 1.18.2
1.19 1.19.1 1.19.2 1.19.3 1.19.4
1.20 1.20.1 1.20.2 1.20.3 1.20.4 1.20.5 1.20.6
1.21 1.21.1 1.21.2 1.21.3 1.21.4 1.21.5 1.21.6 1.21.7 1.21.8 1.21.9 1.21.10 1.21.11
26.1 26.1.1 26.1.2 26.2 26.3
```

`26.3-snapshot-2` 也在这份 lineage 里（排在 `26.3` 之前）：它是 26.3 的快照构建，表早就存在，
不在官方的「正式版」清单里，所以它没有 `sources.json` 的下载记录，只沿用既有产物。

## 三档名字来源：每档的判据是量出来的，不是传闻

| 档 | 版本 | 判据（可复核） | 命名空间 | 成员级可判 |
| --- | --- | --- | --- | --- |
| 官方 ProGuard | 1.14.4 … 1.21.11（33 个） | version json 里有 `downloads.client_mappings` | `mojmap` | 是 |
| jar 自带官方名 | 26.1、26.1.1、26.1.2、26.2、26.3（5 个） | 没有映射，但 jar 里**全部**类都在 `net/minecraft/` 下 | `mojmap` | 是 |
| 只有混淆名 | 1.13、1.13.1、1.13.2、1.14、1.14.1、1.14.2、1.14.3（7 个） | 没有映射，jar 里 `net/minecraft/` 类为 **0** | `obf` | **否** |

第三档没有别的选择：Mojang 的官方映射从 **1.14.4** 才开始提供（`1.14.3` 及更早的 version json 里
根本没有 `client_mappings` 这个下载项），社区映射（MCP / yarn）给的是另一套名字，把它们的名字写进
`mojmap` 表会让每一条跨版本判定都指向模组——那是把命名空间差异说成「模组引用了不存在的东西」。

所以第三档的表如实记两件事，并且**只做得到这两件事**：

- 命名空间是 `obf`，不是 `mojmap`；判定侧要 `mojmap`/`intermediary` 表，拿到 `obf` 表按
  `XV_NOT_COMPARABLE_NAMESPACE` 拒——不会有人把混淆名当官方名查；
- 表里**只有类行**（`member.judgeable=false`，`coverage` 是「空前缀 + 成员 false」），
  自述的 `source.names.authority=obfuscated`。

一句话：**这 7 个版本只有混淆名，成员级不可判。** 想要成员级，得先有一份官方映射——那不存在。

## 别名

`26.1` 就是「本来会叫 1.22」的那个版本（Mojang 2025-12-02 公告改用日历年编号；
<https://www.minecraft.net/en-us/article/minecraft-new-version-numbering-system>）。
以 `26.x` 为准，别名记在 manifest 的 `aliases` 键里（规范名 → 旧名数组），消费方 `VersionTables`
查询前先折成规范名；`lineage` 与 `versions()` 只报规范名——别名是同一个版本的第二种写法，不是第二个版本。
别名不许指向 `lineage` 之外的版本、不许与任何真实版本同名、同一个旧名不许挂在两个规范名下，三条都带码拒。

## 格式

`version-table v1`，制表符分隔，第一行 `# version-table v1`，八列：

```
CLASS    <owner>  -    -            <super>  <interfaces,>  <access>  <coverage>
METHOD   <owner>  <名> <描述符>      -        -               <access>  <coverage>
FIELD    <owner>  <名> <描述符>      -        -               <access>  <coverage>
```

- **super / interfaces 是记了的**（`hierarchy: true`），继承来的成员由消费方沿链解析；表本身只记
  「这个类自己声明了什么」。
- `coverage` 只声明 `net/minecraft/` 成员完整。库类（guava、fastutil、brigadier……）只收类名——
  它们的成员查询得到「未核」，不是「不存在」。`com/mojang/blaze3d` 的类与成员都在客户端 jar 里，
  照实收全。
- **同名是 identity，不是 absent**：官方映射没给名字的成员保留原名进表（1.20.1 有 1194 条，
  主要是 `<init>`/`<clinit>` 与私有助手）。

## 自述（每条产物旁边一份 `.properties`，manifest 的 `source` 里再写一遍）

版本号、客户端 jar 的 **sha256**（自算）与 **sha1**（官方公布）与下载地址、映射表名与 sha256/sha1/
格式/下载地址、`classes.mapped`、`classes.identity`、`members.mapped`、`members.identity`、
生成者与生成者 sha256、生成日期（UTC）。自述里**不写本机绝对路径**，只写文件名与 sha256——
「哪一份字节」这件事由内容决定，不由路径决定。

## 内容寻址

文件名带内容指纹（`<version>-<namespace>-<sha8>.tsv.gz`；指纹与 manifest 的 `sha256` 都是**解压后**那份内容的 sha256），manifest 里记完整 sha256，消费方读到不符
按 `XV_TABLE_FINGERPRINT_MISMATCH` 拒。所以「最新版」这种语义在这里不合法：只有内容。

## 重新生成（官方来源，任何人可复算）

```bash
# 0) 输入清单：官方版本元数据（URL + 官方 sha1 + jar 的命名形态）
python tools/version-table/inventory.py --artifacts ~/.capy/work/vt/artifacts

# 1) 下载 jar 与映射（下载物不进仓库，见下节）
python tools/version-table/download.py 1.20.1,1.21.1 ...

# 2) 生成表 + 组装 manifest（三档由 sources.json 的判定规则自动分派）
python tools/version-table/build-all.py \
  --artifacts ~/.capy/work/vt/artifacts --libraries-root ~/.capy/work/vt/libs \
  --out-dir libs/version-tables
# 只重做一批：
python tools/version-table/build-all.py ... --versions 1.20,1.20.1,1.21,1.21.1

# 3) 抽样核对：100 个符号对真实 jar 字节（34 类 / 33 方法 / 33 字段），另加变异对照
python tools/version-table/verify-symbols.py --table libs/version-tables/<表>.tsv \
  --jar <客户端 jar> --mapping <映射表> --sample 100 --mutation-check
```

`inventory.py` 会把「这个 jar 里 `net/minecraft/` 类有多少个」一起记进 `sources.json`——
它既是分档判据，也是「这版到底有没有去混淆」的证据；`build-all.py` 每次都会重新量一遍并与清单比对，
不一致就停。

## 磁盘

- **提交进仓库的只有表与自述**：45 张表合计约 0.8GB（1.13 最小约 13MB，26.3 最大约 23MB）。
- **不提交的输入**：客户端 jar（1.22GB）、官方映射（0.31GB）、库 jar。全部落在
  `~/.capy/work/vt/`（`artifacts/<version>/`、`libs/`），仓库里只留 URL 与校验和。
- 删除 `~/.capy/work/vt/artifacts` 不会损坏仓库：任何一张表都能用 `sources.json` 里的 URL 重新取回
  同一份字节再生成。

## 加载器版本 → Minecraft 版本（`loader-versions.json`）

模组的依赖声明里给的经常是**加载器**版本区间（`[47,)`、`[21.1,)`），而相容性判定要拿 MC 版本比。
`loader-versions.json` 是这两套编号之间唯一的对照，规则是**只收官方发布物能直接证明的行**：

| 加载器 | 依据 | 收不收 |
| --- | --- | --- |
| Forge | 官方 Maven 的版本串本身就是 `<MC>-<Forge>`（`1.20.1-47.4.29`），区间由已发布端点算出 | 收，每行带一条 metadata 原文 |
| NeoForge | 官方发布物（`maven.neoforged.net`）取不到时**不写这一档**，把「取不到什么」记在 `sources.neoforge` | 取不到就不收 |
| fabricloader | 编号与 MC 版本无关（0.15.x 既能带 1.20.1 也能带 1.21.1） | **一条都不收** |

生成：`python tools/version-table/loader-versions.py --out libs/version-tables/loader-versions.json`。
没有 Forge 发布物的版本（例如 1.13、1.17、1.20.5）在表里是 `forge: null` 加一句原因——
「Forge 没发布过」与「我们没查」是两件事，表里分开写。

### 取不到时的证据：`reachability/neoforge.json`

「NeoForge 那一档取不到」不再是几段文字，而是一份可复算的台账
（`python tools/version-table/probe-neoforge.py` 生成，**不许手写**）：

- **缺哪张表**：`needed` 段写明要哪些键、要覆盖哪些线；
- **从哪能拿到**：`channels` 逐条列官方通道，每条带 URL、期望的内容、本次的 `result`、
  HTTP 状态或错误原文、探测时间。`result` 有四档，不许折成一个布尔：`reachable` /
  `reachable-but-empty`（200 但正文里一条可用行都没有）/ `unreachable` / `not-probed`（依赖通道不可达，
  无从构造 URL）。还有一条 `role=control` 的对照通道（fabric maven）：它通而官方通道不通，
  才说明是这几个域名取不到，而不是这台机器没网；
- **拿到后怎么自证**：`selfProof` 段给出文件名形态（内容寻址）、manifest 必填字段
  （sha256 / source.url / 取件时间 / 上游字节 sha256 / generator）、读前校验口径
  （不符按 `XV_TABLE_FINGERPRINT_MISMATCH`、缺 provenance 按 `XV_TABLE_REJECTED`）；
- **档案里现存的数字**：`carried` 段由脚本从所有版本档案现数，每条只能写
  `sourced:<通道 url>#sha256=<hex>`（要求该通道本次 `reachable`）或 `unverified:<一句原因>`。

`NeoForgeCorrespondenceProvenanceTest` 把它钉成判据：`verdict` 必须能从 `channels` 重算；
档案里每一行 neoforge 编号都要在 `carried` 里有一格（反方向也查）；`verdict` 不是 `reachable` 时
`loader-versions.json` 一条 neoforge 行都不许有。**补一个数字就必须同时给出通道和它当时的回应。**

## 跨版本差异怎么处理：`crossversion/`

换一个版本会遇到哪几种变化、按**用途**分类之后各自怎么处理——这是数据，不是代码
（`libs/version-tables/crossversion/taxonomy.json`）：

- **三种东西分开放**：`purposes`（用途类别）、`modes`（变化模式：同名同形 / 挪包 / 换名 / 签名变了 /
  一类拆多 / 没了 / 判不了）、`policy`（每一对 `(用途, 模式)` 的结局）。结局只有四条：
  `carry`（沿用）、`evidence`（按证据映射，每处落一行证据）、`signed`（要签字行）、`refuse`（不放行）。
- **查表顺序先具体后通配**：`(用途, 模式)` 没有再查 `(*, 模式)`；都没有就是 `resolution.default`，
  而默认结局写死是 **refuse**——没想过的事不许发生。
- **每一项都要说出凭什么**：每个用途、每个模式都带 `provenance`（指向本仓哪条规矩或哪个类），
  没有信号可判的用途必须写 `why.no-signal`。没有信号的用途不许只写个名字。
- **决策行与版本无关**：键只有 `purpose` / `mode` / `outcome` / `reason`。版本只出现在映射行的
  「适用版本区间」里——1.20.1 上成立的「同一个包里的类不会拆开」在 26.x 上不成立，把这种经验写进键，
  等于用一个版本的经验回答所有版本。

清单 `crossversion/manifest.json` 记每份字节的 sha256（**未压缩内容**的指纹），由
`python tools/version-table/crossversion-manifest.py` 生成，`--check` 可核对是否过期。
`CrossVersionTaxonomyTest` 把它钉成判据：指纹对不上、默认结局不是拒绝、某个模式没有任何决策行、
用途没有信号又不说为什么、决策行的键里混进版本号——任何一条都红。

### 映射行：`<版本>-purpose-maps-<sha8>.tsv.gz`

每行六列：`用途类别 / 上游名 / 中间名 / 官方名 / 适用版本区间 / 来源`。上游名、中间名、官方名分别是哪个
命名空间**由数据自己回答**——文件第二行是列声明 `# upstream=mojmap middle=intermediary official=official`，
读侧（`PurposeMaps`）按这一行绑定，**不是按列位猜**；声明缺失或与本层期望不一致就拒。三列换位不报错，
它只会让每条查询查的是隔壁那一列的名字，报表上全是「目标不存在」——这个仓库因为这件事已经错过一次。

生成：`python tools/version-table/purpose-maps.py --version 1.20.1 --tiny libs/maps/official-mojmap-intermediary-*.tiny`。
分类规则只有一份——就是决策表里的 `purposes[].signals`；没有信号命中的落 `unclassified`（显式一桶）。
生成器写完先断言再落盘：`rows > 0`、`mapped > 0`、`intermediary`（`class_` 形态）计数 > 0、
`official > 0`。任一条为零就不写表，因为**方向反了的表会全 identity 假绿**：每一行上下游同名，
查什么都能查到，报表上每一条都是「已映射」。

读法与查询：`dev.unimute.preflight.host.PurposeMaps`。它一次读两件东西（决策表与映射行），
逐份核指纹（表与它的 `.properties` 自述各核一次；不符按 `MAPPING_TABLE_SHA_MISMATCH`、缺登记按
`MAPPING_TABLE_UNPINNED`、清单缺席按 `MAPPING_TABLE_ABSENT`；目录里有表没进清单也是 `UNPINNED`；
行不成形/列声明缺失/清单代次不对另用 `MalformedDataException`，不借「指纹不符」这个码撒谎），
然后回答两类问题：

- `find(版本, 用途, 名字)` → `Single` / `Ambiguous`（两行以上都成立，不挑）/ `Unproven`（区间判不了，
  不等于没有）/ `Missing`（reason 会区分「这一版没有表」与「这一版的表里没有这个符号」）；
- `decide(用途, 模式)` → 决策表给出的结局与理由；用途或模式不在表里时直接**拒绝**（fail-closed）。

2026-12-22 首次生成的覆盖率（1.20.1，7423 行）：`client-render` 1099、`client-hook` 674、
`registry-site` 24、`unclassified` 5626。**unclassified 占 75.8%**——这是当前的实测读数，
不是「其余都算普通」：信号只覆盖了包前缀能判的那几类，事件与注入目标是制品上的注解，不在类的属性里。

`unclassified` 这一桶**不吃通配**：决策表里有它自己的 `moved → signed` 一行。理由是「连它是什么用途都
说不清时，自动改名落在哪个面（渲染 / 注册 / 事件）也不知道」，要放开就先把这个符号分进某个用途。
这条是这条数据里唯一一处「按桶」的例外，写在这儿是为了防止有人以后觉得它多余。

## 存储形态

- 表存成 `.tsv.gz`：全长构建那一次 53 张表从 768MB 降到 **53.9MB**（一张 21.6MB 的表解压 0.075 秒；随仓的只有 12 张）。文件名与 `sha256` 始终是
  **未压缩内容**的指纹——内容寻址讲的是内容，不是压缩产物。读的一方按扩展名（或 gzip 头）解压后再算哈希。
- **内容相同的两张表只存一份**：`1.16`/`1.16.1`、`1.20.3`/`1.20.4`、`26.1`/`26.1.1` 的符号面一字不差，
  manifest 里两条自述指向同一个文件，但各自保留自己的 provenance（客户端 jar 的 sha1 不同）。这不是合并版本。

## 现状：60 条登记，12 张随仓（`absent` 标记）

2026-12-27 实测：`manifest.json` 登记 60 条（53 个版本；1.20.1 有 `mojmap` 与 `srg` 各一条；
1.19.2 / 1.16.5 / 1.14.4 各有 `mojmap` / `intermediary` / `srg` 各一条）。磁盘上随仓 12 张——
`1.20.1-mojmap-fc1c18e0.tsv.gz`、`1.21.1-mojmap-058c9c6a.tsv.gz`、`26.3-snapshot-2-mojmap-43673019.tsv.gz`，
以及老版本线三个代表版本的三张一组：1.19.2（`35a2c13d` / `4565a8a6` / `8416bbe0`）、
1.16.5（`1f4ba9f7` / `646d6606` / `f20755f5`）、1.14.4（`09699e04` / `9a37c6ce` / `dc9ce40f`），
见 `docs/version-line-1.19.2.md`、`docs/version-line-1.16.5.md`、`docs/version-line-1.14.4.md`；其余 48 条带 `absent`。

1.20.1 / 1.21.1 / 26.3-snapshot-2 三张与 `contracts/version-identity.json` 的 `knownVersions` 对应（1.20.1 / 1.21.1 / 26.1 / 26.3-snapshot-2，
其中 26.1 只为「已知版本」登记，没有表、也没有产物，那边写着 `basis=unverified`）。1.19.2 / 1.16.5 / 1.14.4 的表已随仓，
但 `version-identity.json` 的 `knownVersions` 与 `versionLines` 还没有这三行——那是 `主` 的契约变更，尚未做。
此前 `VersionTables.load` 逐条急切读文件，第一张缺文件就中止，于是跨版本判定整条门打不开，
而症状看起来像「这一版没有表」——那会把我们的缺席说成上游的缺席。

现在两边分开说：

| 状态 | manifest 长什么样 | 消费方读到什么 |
| --- | --- | --- |
| 随仓 | 有条目、**没有** `absent` 键，文件在 | `tables()` 里可查 |
| 声明未随仓 | 有条目 + `"absent": "<一句理由>"` | `absentTables()` 里有它、`table()` 拒绝并点名「未随仓发布」 |
| 自相矛盾 | 有条目 + `absent`，文件却也在 | **拒绝**：两边只能有一边说真话 |

- lineage 里的每个版本都必须至少有一条条目（随仓或 `absent`）；一个条目都没有仍然拒绝。
- `absent` 只允许写在**知道 provenance 的表**上：条目里的 `sha256` / `coverage` / `source` 是当初生成时的自述，
  留着它们，补表时才不用重新推导一遍。
- 补齐一张表：把 `.tsv.gz` 放进本目录、删掉那条 `absent` 键即可；不删键会被上面第三条挡住。
- 重算 manifest（`tools/version-table/manifest-from-properties.py`）会把已有的 `absent` 条目原样带回来，
  并且对同一个目录是**幂等**的（不改文件顺序、不换行尾），diff 里只会出现真正变了的那几行。
