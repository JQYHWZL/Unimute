# 「模组优先」成对用例的真实输入（给 189 / 145 落成用例）

sandbox 环境：`#812`（`edbc6f1c5852`）起 `net/fabricmc/fabric/**` 模组优先、`net/fabricmc/api|loader/**` 垫片独占。
下面的输入全部来自真实制品，不编造。

## ① 正向：装了 fabric-api 时应当解析到**它自己的字节**（挑 4 个）

来源：`fabric-api-0.92.12+1.20.1.jar`（corpus，含 52 只嵌套模块 jar）。下方 sha256 是**上游那份类的**前 16 位，
可以直接拿来比对（我们的同名类字节不同，见 ②）。

| FQN | 上游出自 | 上游类 sha256(前16) | 期望 |
| --- | --- | --- | --- |
| `net/fabricmc/fabric/api/event/Event` | `fabric-api-base-0.92.12.jar` | `15168066c2ea82c4` | `HostClassLoader.loadClass` 拿到的字节 sha256 **等于**上表值 |
| `net/fabricmc/fabric/impl/base/event/ArrayBackedEvent` | `fabric-api-base-0.92.12.jar` | `640e4964085ed964` | 同上 |
| `net/fabricmc/fabric/api/renderer/v1/Renderer` | `fabric-renderer-api-v1-0.92.12.jar` | `ad2cddaea1450345` | 同上 |
| `net/fabricmc/fabric/api/renderer/v1/mesh/QuadEmitter` | `fabric-renderer-api-v1-0.92.12.jar` | `6c1e1f8b94a804df` | 同上 |

选这四只的理由：前两只是**上游有真实逻辑**的类（事件派发/阶段），后两只是**我们写了桩**的类——
两组的失败形态完全不同，正好能把「拿到谁的字节」和「拿到字节之后行为对不对」分开测。

## ② 一句话判据：怎么区分「拿到模组字节」与「拿到我们的桩」

> **读 `clazz.getResourceAsStream("/"+内部名+".class")` 的字节，和我们 `HostClassLoader.shimBytes(内部名)`
> 的字节比 sha256：不相等 ⇒ 定义的是模组那一份；相等 ⇒ 定义的是我们的桩。**
> 补充判据（只对 `net/fabricmc/fabric/**` 里我们写过桩的成员有效）：调到我们桩里的未实现成员会抛
> `UnsupportedOperationException`，消息里带 `SHIM_MEMBER_UNIMPLEMENTED`；上游同一调用不会抛。

**为什么这条能站住**：实测 `fabric-api-0.92.12+1.20.1.jar` 全部 1307 个 `net/fabricmc/fabric/**` 类里，
含字符串 `SHIM_MEMBER_UNIMPLEMENTED` 的**类数为 0**（脚本：逐类读字节 `in` 判断）。
所以「出现这个串」只可能来自我们的桩，不会误判成上游。
（代价说明：该串在**我们的**类里也只出现在真的写了桩的成员上，`Renderer`/`QuadEmitter` 这类只有抽象声明的类不含它——
所以主判据用字节 sha256，这条只当旁证。）

## ③ 反向：模组不带该前缀时退到我们垫片——**语料里没有现成输入**

实测 `handoffs/fabric-api-overlapping-shims.tsv`：**overlap 75 / ours-only 0**。
即 `net/fabricmc/fabric/**` 下我们垫的 75 个类，**上游 fabric-api 0.92.12 里全都有**——
所以「上游没有、只有我们垫」的现成候选**是 0 个**，别去语料里挑，挑不到。

可用的做法（两条都是造输入，不是找输入）：
1. **截断 fixture**：把 `fabric-api-0.92.12+1.20.1.jar` 里的 `fabric-renderer-api-v1-0.92.12.jar` 整只**去掉**，
   再拿 `net/fabricmc/fabric/api/renderer/v1/Renderer` 作探针——此时上游没有这个类，必须由我们的垫片供字节；
2. **最小 fixture**：造一个只含 `fabric.mod.json` 的 fabric mod jar（不带任何 `net/fabricmc/fabric/**` 类），
   用同一个 FQN 探针。

两条都要求：断言「字节 sha256 == 我们 `shimBytes` 的 sha256」，并且与 ① 的同一 FQN **结果相反**——
这就是成对用例里「唯一变量是模组带不带」的那一对。

## 边界（不做的事）

- 不改 `host/**`（用例由 189/145 落）；本文只给输入与判据。
- 上表 sha256 只取前 16 位用于可读比对；判据落地时请用**全量** sha256 比对，前缀只用于人读。
