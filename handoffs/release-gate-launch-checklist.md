# 发布闸门：一次启动要拿全的证据清单

> 用途：发布闸门那次真实启动（我们自己的 `boot/**`/`host/**` 拉起 1.20.1）**一次**把下面五组证据取齐，
> 取完就能当场判完，不需要回头再要第二次启动。
>
> 每条都写三样：**要在日志里看到的原文** / **取不到怎么写** / **失败长什么样**。
> 取不到 ≠ 通过；`classes=0` 或 `injection=0/0` 这类**不可观测**读数一律记「未取到」，并说明缺的是哪一环。

前置：本次启动必须是我们自己拉起的（日志里有 `UNIMUTE_ENTRY`/`HostLauncher` 的痕迹），
外部启动器或原版类加载器跑起来的那次**不算**——那是「环境已证」，不是「加载器已证」。

---

## 1. P5：成员命名空间改名的运行期读回

**要看到什么**

```
MEMBER_RENAMED owner=… member=<名+描述符> from=<被改单元> to=<被改单元>$<原名> keep=<保留单元> keep-rank=… drop-rank=… fingerprint=…
UNIMUTE_MEMBER_PROBE ok side=<a|z> value=<n>
```

第一条证明**改名的裁定与方向**（谁被改、谁保持原名）；第二条来自被改那件制品的处理器——
它在改名后**仍然读写同一个字段**并把读到的值打出来，这才叫「引用跟着重定向了」。

**取不到怎么写**
- 日志里没有 `MEMBER_RENAMED`：写「本次没有成员冲突」（合法结果，`renamed=0` 是允许的），**不要**写成「P5 已验证」；
- 有 `MEMBER_RENAMED` 但**没有** `UNIMUTE_MEMBER_PROBE`：写「改名已发生、引用重定向**未取到**」——
  缺的是探针那一步是否真的跑到（该件是否进入注入相位）。

**失败长什么样**
- `NoSuchFieldError` / `NoSuchMethodError` 计数 > 0：引用没跟着改，属缺陷；
- 两件制品都被改（`to=` 出现两次、`keep=` 各指对方）：判据失效；
- 改名后探针值**不增长**（同一 `side` 两次 `value` 相同）：字段被改到了另一份字节上。

---

## 2. MixinExtras：带码拒绝 + 注解**全限定名**

**要看到什么**

```
… UNMAPPED_ANNOTATION … @com.llamalad7.mixinextras.sugar.Local …
… UNMAPPED_ANNOTATION … @com.llamalad7.mixinextras.injector.WrapOperation …
```
（或注入面同义的带码行。）这是 `#628` 的正向证据：注入分派真的跑到时，MixinExtras 的注解**落到带码拒绝**，
而不是被静默 `continue` 掉。

**取不到怎么写**
- 日志里只有 `injection applied=0 located=0 refused=0 classes=0`：写「注入面**不可观测**（`classes=0`，宿主类未载入）」；
- 有 `injection applied>0` 但没有 MixinExtras 的行：写「本次装载集合里没有 MixinExtras 制品」，并列出集合里应有的那几件。

**失败长什么样**
- 装载集合里有 MixinExtras 制品、日志里**一条都没有**（既无计划也无拒绝）——静默少做，回归；
- 出现带码行但理由只有简单名（`@Local`）而没有全限定名：`#628` 的正向未生效。

---

## 3. 嵌套模块当提供者（`fabric-api-base` 在 `META-INF/jars/**`）

**要看到什么**

```
artifact mod=<外层>,fabric-api-base,… units=…
providers … fabric-api-base … <外层>.jar!/<模块>.jar
```

要点是**来源标识带 `<外层>!/<模块>`**：它证明提供者是从嵌套 jar 里认出来的，而不是把嵌套内容当成不存在。

**取不到怎么写**
- 没有 `fabric-api-*.jar` 在装载集合里：写「本次没有 Fabric API，跳过」；
- 有但这行不出现：写「嵌套模块的提供者**未取到**」。

**失败长什么样**
- `fabric-api-base` 被报「整批没有任何制品提供」而同批里有 `fabric-api-*.jar`：闭包漏了嵌套层。

---

## 4. `exclusive-prefix-from-mod`（模组自己的事件类被采用）

**要看到什么**

```
exclusive-prefix-from-mod … mod=<modId> prefix=<包前缀>
```

它证明**模组自带的事件 API 优先于我们的垫片**——这是「谁提供类，按命名空间三分」的落地证据。

**取不到怎么写**
- 日志里没有该行、且本次组件里没有自带事件 API 的模组：写「本次无此形态」；
- 有这类模组却没有该行：写「未取到」。

**失败长什么样**
- 同一前缀既出现垫片类、又出现模组类（`ConflictingClassException` 或两份定义）：闸门该拦。

---

## 5. 事件真派发

**要看到什么**

```
event dispatch … subscribers=<n> dispatched=<n>
```
或探针自己的 token：`S5PROBE-<uuid>` 一类出现在派发回调里。判据是 **`dispatched > 0`**。

**取不到怎么写**
- `dispatched=0` 且 `subscribers=0`：写「本次没有订阅者」，不算失败但也不算通过；
- `subscribers>0` 而 `dispatched=0`：写「订阅者存在但一次都没派发」——这是缺陷的方向。

**失败长什么样**
- 订阅者数 > 0、派发数 = 0，且日志无解释行：静默不派发。

---

## 一次判完的最小清单（照抄进启动报告）

| # | 项 | 通过 | 未取到 | 失败 |
| --- | --- | --- | --- | --- |
| 1 | P5 读回 | `MEMBER_RENAMED` + `UNIMUTE_MEMBER_PROBE` 且值递增 | 有改名无探针 / 无冲突 | `NoSuchFieldError`、两件都被改 |
| 2 | MixinExtras | 带码行 + 全限定名 | `classes=0` 或集合里没有该族 | 有制品却一条都没有 |
| 3 | 嵌套提供者 | 来源标识带 `<外层>!/<模块>` | 无 Fabric API / 行未出现 | 报「没有任何制品提供」 |
| 4 | exclusive-prefix | `exclusive-prefix-from-mod` 行 | 本次无此形态 | 同前缀两份定义 |
| 5 | 事件派发 | `dispatched > 0` | 无订阅者 | 有订阅者、零派发 |

> 每项按「通过 / 未取到 / 失败」三态记，**不合并成一个总通过率**：「未取到」既不能进分子，也不能记「没发生」。
