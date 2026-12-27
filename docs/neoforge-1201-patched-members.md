# NeoForge 1.20.1 补丁面：installer 的 binpatch 打出 patched client 与字节码表

日期：2026-12-27　输入：`~/.capy/work/neoforge-src/NeoForge-1.20.1/patches`（661 个 `.java.patch`）+
`net.neoforged:forge:1.20.1-47.1.106` installer jar

## 结论（2026-12-27）

**能。** 官方 maven 目录没有 `-client.jar`，但 installer 自带 `data/client.lzma`（binpatch）与
`install_profile.json` 里的 processor，把 binpatch 直接打到只读的 1.20.1 SRG 客户端上就能得到
**与官方安装产物逐字节一致**的 patched client（sha1 与 `PATCHED_SHA` 相等）。字节码口径的
patched-members 索引与差集表已落，**`MEMBER_ADDED` 覆盖 1642/1642，缺 0**。

| 产物 | 路径 | 读数 |
| --- | --- | --- |
| patched client（binpatch 直接输出，只有被补丁的类） | `~/.capy/work/neoforge-1.20.1-patched/patched-client-srg.jar` | 1425 类，sha256 `3a6cdc85…`，sha1 `b6153073abfb19dc7373f1e09f9b51b8ffc72b38`（= `PATCHED_SHA` client） |
| patched client（叠加到 vanilla SRG，供差集用） | `~/.capy/work/neoforge-1.20.1-patched/patched-client-full-srg.jar` | 7441 类，sha256 `046c4ac0…` |
| 我们的 patched-members 索引 | `src/main/resources/patched-members/neoforge-1.20.1-7616e425.tsv` | 1642 行，sha256 `7616e425…`（`manifest.properties` 已登记） |
| 上游差集（vanilla vs patched，intermediary 投影） | `libs/patched-members/neoforge-1.20.1-47.1.106-surface-88cb71f1.tsv` | 2641 行，sha256 `88cb71f1…` |
| 缺口表 | `libs/patched-members/neoforge-1.20.1-47.1.106-surface-gaps.tsv` | 仅表头，0 条 |

## 取数路径（可复现）

### 1. installer：官方不通，走镜像

| URL | 结果 |
| --- | --- |
| `https://maven.neoforged.net/releases/net/neoforged/forge/1.20.1-47.1.106/forge-1.20.1-47.1.106-installer.jar` | **不通**：curl (28) 连接超时（DNS 解析到 208.31.254.33，443 不可达） |
| `https://maven.minecraftforge.net/net/neoforged/forge/1.20.1-47.1.106/forge-1.20.1-47.1.106-installer.jar` | **不通**：curl (28) 连接超时 |
| `https://repo1.maven.org/maven2/net/neoforged/...` | 404（中央仓库没有这个坐标） |
| `https://bmclapi2.bangbang93.com/maven/net/neoforged/forge/1.20.1-47.1.106/forge-1.20.1-47.1.106-installer.jar` | **200**，7,836,067 字节，sha256 `82e897a03d02ba505112dcce238d70ded4381349ffbbbf806d66e6621831dc20` |

installer 内的 `install_profile.json` 写明生成 patched client 的 processor 9 是
`net.minecraftforge:binarypatcher:1.1.1`：

```
--clean {MC_SRG} --apply {BINPATCH} --output {PATCHED}
```

`BINPATCH` 是 installer 内 `data/client.lzma`（2,756,813 字节）；`MC_SRG` 用本机只读的
`D:/Minecraft/meta/libraries/net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-srg.jar`。

### 2. 执行 binpatch

依赖 jar 也都从同一镜像取：`net.minecraftforge:binarypatcher:1.1.1`、`lzma-java:1.3`、
`javaxdelta:2.0.1`、`jopt-simple:5.0.4`、`commons-io:2.4`（guava 用仓库内 `libs/guava-31.1-jre.jar`）。

```bash
java -Xmx2g -cp "bp.jar;lzma-java-1.3.jar;javaxdelta-2.0.1.jar;jopt-simple-5.0.4.jar;commons-io-2.4.jar;libs/guava-31.1-jre.jar" \
  net.minecraftforge.binarypatcher.ConsoleTool \
  --clean D:/Minecraft/meta/libraries/net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-srg.jar \
  --output ~/.capy/work/neoforge-1.20.1-patched/patched-client-srg.jar \
  --apply ~/.capy/work/neoforge-1.20.1-patched/installer-extracted/data/client.lzma
```

输出 jar 的 sha1 = `b6153073abfb19dc7373f1e09f9b51b8ffc72b38`，与 installer `install_profile.json`
的 `PATCHED_SHA.client` **逐字节一致**。

binpatch 只写「被补丁的类」（1425 个），与 Forge 1.20.1 的 `-client.jar`（1442 类）同形态。做
「vanilla vs patched」差集时，把 patched 覆盖回只读 vanilla SRG 得到完整客户端
`patched-client-full-srg.jar`（7441 类），否则会把 6016 个未改动的原版类误记成 `CLASS_REMOVED`。

### 3. 出表

```bash
# 索引（新增 --vanilla-srg：按原始 SRG 名判定原版已有成员，再 srg→mojmap→intermediary 投影）
python tools/patched-members/gen.py \
  --patched-client patched-client-srg.jar \
  --vanilla-intermediary libs/minecraft-1.20.1-intermediary.jar \
  --vanilla-srg .../client-1.20.1-20230612.114412-srg.jar \
  --mapping libs/maps/mojmap-intermediary-a577a487.tiny \
  --mojmap-srg libs/maps/mojmap-srg-780bea7c.tiny --srg-named \
  --patches ~/.capy/work/neoforge-src/NeoForge-1.20.1/patches \
  --mc-version 1.20.1 --loader neoforge --loader-version 47.1.106 \
  --out src/main/resources/patched-members/neoforge-1.20.1-7616e425.tsv

# 差集（新增 --srg-named / --mojmap-srg）
python tools/patched-members/surface.py \
  --vanilla .../client-1.20.1-20230612.114412-srg.jar \
  --patched patched-client-full-srg.jar \
  --mapping libs/maps/mojmap-intermediary-a577a487.tiny \
  --mojmap-srg libs/maps/mojmap-srg-780bea7c.tiny --srg-named \
  --mc-version 1.20.1 --loader neoforge --loader-version 47.1.106 \
  --out libs/patched-members/neoforge-1.20.1-47.1.106-surface-88cb71f1.tsv

# 缺口
python tools/patched-members/compare.py \
  --surface libs/patched-members/neoforge-1.20.1-47.1.106-surface-88cb71f1.tsv \
  --index src/main/resources/patched-members/neoforge-1.20.1-7616e425.tsv \
  --mapping libs/maps/mojmap-intermediary-a577a487.tiny --mc-version 1.20.1 --loader neoforge \
  --gaps-out libs/patched-members/neoforge-1.20.1-47.1.106-surface-gaps.tsv \
  --families-out libs/patched-members/neoforge-1.20.1-47.1.106-surface-families.tsv
```

读数：

```
gen.py:     rows=1642 duplicates.dropped=0 checked.members=31594 skipped.class.not.vanilla=5 with.patch.source=1435 without.patch.source=207
surface.py: rows=2641 class_added=0 class_removed=0 class_access=18 member_added=1642 member_removed=497 member_access=484 member_compared=97757 skipped=5
compare.py: families=29 added=1642 missing=0
```

按类族的差集（`neoforge-1.20.1-47.1.106-surface-families.tsv`，29 族，`missing_added` 全 0）：

| 族 | 上游行 | MEMBER_ADDED | 索引 | 缺 |
| --- | ---: | ---: | ---: | ---: |
| `com/mojang/blaze3d` | 28 | 28 | 28 | 0 |
| `com/mojang/math` | 3 | 3 | 3 | 0 |
| `com/mojang/realmsclient` | 11 | 6 | 6 | 0 |
| `net/minecraft/CrashReportCategory` | 1 | 1 | 1 | 0 |
| `net/minecraft/Util` | 2 | 2 | 2 | 0 |
| `net/minecraft/Util$10` | 2 | 1 | 1 | 0 |
| `net/minecraft/Util$11` | 2 | 1 | 1 | 0 |
| `net/minecraft/Util$5` | 4 | 2 | 2 | 0 |
| `net/minecraft/Util$6` | 2 | 1 | 1 | 0 |
| `net/minecraft/Util$7` | 2 | 1 | 1 | 0 |
| `net/minecraft/Util$8` | 2 | 1 | 1 | 0 |
| `net/minecraft/Util$OS` | 1 | 0 | 0 | 0 |
| `net/minecraft/Util$OS$1` | 1 | 0 | 0 | 0 |
| `net/minecraft/Util$OS$2` | 1 | 0 | 0 | 0 |
| `net/minecraft/advancements` | 5 | 5 | 5 | 0 |
| `net/minecraft/client` | 696 | 393 | 393 | 0 |
| `net/minecraft/commands` | 30 | 11 | 11 | 0 |
| `net/minecraft/core` | 66 | 31 | 31 | 0 |
| `net/minecraft/data` | 175 | 98 | 98 | 0 |
| `net/minecraft/gametest` | 10 | 6 | 6 | 0 |
| `net/minecraft/locale` | 4 | 3 | 3 | 0 |
| `net/minecraft/nbt` | 5 | 1 | 1 | 0 |
| `net/minecraft/network` | 47 | 33 | 33 | 0 |
| `net/minecraft/resources` | 50 | 29 | 29 | 0 |
| `net/minecraft/server` | 210 | 124 | 124 | 0 |
| `net/minecraft/stats` | 1 | 1 | 1 | 0 |
| `net/minecraft/tags` | 30 | 25 | 25 | 0 |
| `net/minecraft/util` | 2 | 0 | 0 | 0 |
| `net/minecraft/world` | 1248 | 835 | 835 | 0 |

（全量 29 族逐条即上表，源文件 `neoforge-1.20.1-47.1.106-surface-families.tsv`。）

### 4. gen.py / surface.py 的两处口径修正（SRG 名补丁成员）

1. **SRG 名不能一律当「原版成员」跳过**：补丁会给已有 SRG 名加新描述符重载（例：`Boat.m_20348_ (Entity)V`、
   `LivingEntity` 新增 `m_xxxx_` lambda）。旧 `gen.py` 见 `^[mf]_\d+_$` 就 continue，漏了 26 条。
   现在给了 `--vanilla-srg` 就按「原始 (name, desc) 在不在 vanilla SRG 类里」精确判定；没给时仍按旧行为。
2. **SRG 名要投影到 intermediary**：这类新重载的字节码名仍是 SRG，不能用其 mojmap 名当索引名。
   修法：SRG 名走 `srg→mojmap→intermediary`（全局唯一名回退），普通 mojmap 名（补丁新增成员）保持原名。
   `surface.py` 同步同样规则，故两边在 1642 条上逐条对齐（缺口 26 → 0）。

## 历史：声明级近似（已被上面的字节码表取代）

2026-12-26 在只有补丁树、没有 patched client jar 时，用 `tools/patched-members/from_patches.py`
出过一张声明级近似表 `libs/patched-members/neoforge-1.20.1-from-patches.tsv`（269 条，sha256
`dcf1aafc…`），拿 Forge 1.20.1 字节码表校对只覆盖 199/1643（12.1%）。该表是补丁面的下界，
**不得注册进 `manifest.properties`**；现已由字节码表取代，保留作历史对照。
