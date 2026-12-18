
## 附录：1.21.1 运行面第一次实测（2026-12-19，零模组不可达，先量了「一真件」）

引导链（开窗客户端）**没有跑**，原因是产品按设计还不接 1.21.1；为了不让第 6 格停在「未验」，先跑了
**不需要开窗的那条产品路**：`LoaderMain`（convert + preflight + 静态计划），输入是真实的 1.21.1 客户端 jar、
1.21.1 的三列表、以及一件真实的 1.21.1 NeoForge 制品。

```bash
java -Dunimute.repoRoot=<repo> -cp <classes + runtime libs> dev.unimute.host.LoaderMain \
  --mappings libs/version-tables/maps-1.21.1/official-mojmap-intermediary-33d365d0.tiny \
  <1.21.1 客户端 jar（mojmap 名）> <jei-1.21.1-neoforge-19.76.1.484.jar>
```

判决（原文，中文按 ASCII 转写以免终端编码吞掉）：

```
host-index target-namespace intermediary namespaces=official,mojmap,intermediary pairs=6
host-index coverage=HOST_UNKNOWN libs=0 source=client-jar provenance=none indexed=8269
index-selfreport choices=0 hits=0 unjudged-members=0 projection=present
target-projection present=true source=host-index target-namespace=intermediary
REFUSED jei-1.21.1-neoforge-19.76.1.484.jar code=TARGET_VERSION_MISMATCH
refusal MOD_DEFECT/TARGET_VERSION_MISMATCH clause=CLS-006 subject=jei-…jar
tally CAPABILITY_GAP=0 LOADER_SELF_DEFECT=0 LOADER_DEFECT=0 MOD_DEFECT=1 MOD_CONFLICT=0 total=1
```

读数：**退出码 1（带码拒绝）、没有 `Exception in thread "main"`、不是 3（加载器崩溃）**；
预检在 1.21.1 的宿主 jar 上真的跑起来了（`indexed=8269`、`projection=present`）。
拒绝的理由是制品声明 `minecraft [[1.21, 1.21.1)]` 而我们答 1.20.1——**这是 1.20.1-only 产品该有的判决**，
不是缺陷；它也顺带证明了版本闸门在真实 1.21.1 语料上是活的。

论证「现在不该开引导链」的四条：

1. **没有 1.21.1 档案**：`profiles/index.json` 只有 1.20.1，`Versions.minecraft()` 答 1.20.1，
   引导侧要按 1.21.1 求档会落 `MISSING_PROFILE`；要开就得先把档案放进索引——而那是第 5 格明令禁止提前做的动作。
2. **没有 1.21.1 的启动别名 json**：`scripts/pcl2-alias.sh` 是参数化的（`--parent/--entry-jar/--id`），
   但仓里没有任何 1.21.1 别名产物，`hostJar` / `mappings` 在引导契约里由 `LaunchRequest` 传入，需要一条专门的装配。
3. **沙箱里没有 1.21.1 的库/资源/原生集**：`D:/Minecraft/meta` 有 1.21.1 的 natives 与 libraries 树，
   但从没按 1.21.1 解析过一次 `--version-json`（1.20.1 那次 `declared=141 resolved=99` 是跑出来的，1.21.1 没有对应读数）。
4. **产品的判决已经是拒**（上表）：在它拒的前提下起一个零模组的 1.21.1 客户端，验到的只是「原版 1.21.1 + 我们这层壳」，
   没有档案支撑——那不是可复盘的证据，是碰运气。

所以第 6 格④的判据从「未验」改成：**先决条件如上四条；四条都成立前，1.21.1 引导链的证据不存在**。
