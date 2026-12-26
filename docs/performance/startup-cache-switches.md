# 启动耗时：两个提速开关与一套测量口径

- 适用基线：main `f9ed358ff`（2026-12-26）
- 相关提交：本文件随 `perf/host-bytes-share` 一起进（见补丁包 `02-修复/`）
- 关联读数：`docs/performance/startup-baseline-20261226.md`

---

## 1. 这次加了什么

两处「同一份字节被算两遍」的地方，改成按**内容**只算一次：

| 开关 | 默认 | 管哪一段 | 关掉之后的行为 |
| --- | --- | --- | --- |
| `-Dunimute.perf.shareHostBytes=0`<br>或 `UNIMUTE_SHARE_HOST_BYTES=0` | 开 | 装配段：宿主 jar / 库 jar 的类字节 | 回到逐条 inflate 的流式读法，一个字节都不缓存 |
| `-Dunimute.perf.shareParse=0`<br>或 `UNIMUTE_SHARE_PARSE=0` | 开 | 预检段：索引源的 ASM 解析结果 | 回到每次重新解 ASM，一份缓存都不用 |

两个开关是**独立的**，可以只关一个——排查「到底是解压贵还是解析贵」时正好用得上。

## 2. 判据（为什么可以放心开）

- 键是**内容 sha256**，不是路径、不是大小、不是修改时间。同一路径换了内容，sha 变，命中失效；内容相同但路径不同（去重临时 jar），照样命中。
- 解析结果的键是「内容 sha **+ 口径戳**」（`host-class-index/1 asm<ASM版本> flags<FLAGS>`）。口径戳一改，旧键全失效——只有内容 sha 时，「字节没变、我们换了 ASM 版本」会被当成命中，那是最难查的一类错。
- 上限判据**一个字没改**：`MAX_HOST_BYTES` 仍在**解压途中**逐条生效，不是读完再判。整份读完再判上限，等于把压缩炸弹的结局从「带码拒绝」换成 OOM。
- 坏 jar 仍折成 `UnusableJarException`（同一句话、同一个码），不吞、不改结局。
- 共用的数组是**只读**的：取用方要改就先 clone。

## 3. 怎么量（同一台机器、成对读数）

`PhaseTimings` 现在多了一行缓存读数，它与 `timings total` 是两笔账：

```
timings cache kind=host-bytes hits=3 misses=1 files-read=4 bytes-read=88000000 bytes-saved=240000000
timings cache kind=host-index-parse hits=12 misses=2 files-read=2 bytes-read=12000000 bytes-saved=88000000
```

- `bytes-read` 是**真的碰过的盘**（命中那一次也要通读一遍算 sha——读盘省不掉，省的是解压与分配）。
- `bytes-saved` 是**省下来的解压/解析字节**。
- 两个数分开写，读者才不会把「读盘省了」与「解压省了」混成一笔。

成对测量的做法：同一个 JVM 参数下跑两遍，唯一差别是这两个开关：

```bash
# 改动前（把两处优化都关掉）
java -Dunimute.perf.shareHostBytes=0 -Dunimute.perf.shareParse=0 \
     -cp "<dist classpath>" dev.unimute.host.LoaderMain --run --timings ...

# 改动后（默认）
java -cp "<dist classpath>" dev.unimute.host.LoaderMain --run --timings ...
```

顺序必须是「先 off 再 on」在同一次会话里各跑 3 次取中位数——启动抖动 10~20 秒，单次数字不成立。

## 4. 没有证明的事

- 本轮**没有**跑出 before/after 的真实秒数：本机没有 1.20.1 client jar 与 45 件语料，`LoaderMain` 起不来。改动只做了编译级验证与单元级判据验证。
- 真实收益必须由 `perf-timings` 工作流（三场景 ×3 次、成对）给出，读数落 `PERF_MEDIAN` 行。
