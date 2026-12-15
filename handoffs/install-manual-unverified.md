# 手装路径（**未验证**）—— beta1 不含安装程序

> **未验证：先读这段再动手，三步里没有一步在真实启动器上跑通过。**
>
> **原文引用（`docs/launcher-pcl2.md:7-9`）**
>
> > **边界先写清楚**：这台机器上没有装 PCL2，所以本文没有「在 PCL2 里点启动成功」的实测。已验证的是：
> > 生成器产出结构正确、能被本仓库自己的 `VersionManifest` 读回（用例锁住往返）、以及用真实原版 1.20.1 json +
> > 真实 `1.20.1-47.4.28.json` 生成的别名文件（第 3 节）。PCL2 的每条要求都对着它的源码指了行号，不是凭印象。
>
> **原文引用（`docs/installer-codes.md:30-34`）**
>
> > **安装程序未在真实启动器（官方启动器 / PCL2 / HMCL）上做过端到端验证**：目前全部判据都在临时目录里的假实例上，
> > 「装完在启动器里真的能选到 `1.20.1-unimute` 并启动成功」这一步没有实测。装完请按第 5 节的两行日志自查；
> > 如果你在真实启动器上装失败了，把安装输出的 `REFUSED code=…` 那行和启动日志一起发给我们。

**三条没有依据、因此不在覆盖范围内的东西**：

1. **官方启动器是否接受 `inheritsFrom`**：无依据（`inheritsFrom` 是 PCL2 / HMCL 的继承语义；官方启动器一般要求整份 version json）。
2. 库条目的 `downloads.artifact.path` **相对谁**（实例根 / `libraries/` / 版本目录）：无依据。
3. 本地库（`url:""`，或再带 `sha1`）能否被真实启动器解析出 jar：无依据。

## 步骤与每步的证据状态

| # | 动作 | 证据状态 |
| --- | --- | --- |
| 1 | 生成版本 json：`bash scripts/pcl2-alias.sh --parent <原版 1.20.1 的 json> --entry-jar <unimute-loader.jar> --out-dir <实例>/versions` | **已验（仅结构）**：脚本产出 `inheritsFrom` + 子覆盖 `mainClass=dev.unimute.boot.UnimuteEntry` + 一条本地库；本仓 `src/test/java/dev/unimute/boot/launcher/Pcl2VersionJsonTest.java:114` 的 `generatedAliasIsReadBackByOurOwnParser` 锁住「生成 → 落盘 → 读回」往返。**未验证**：真实启动器是否按此加载 |
| 2 | 把 `unimute-loader.jar` 放到 `<实例>/versions/<id>/`（与 json 同目录） | **未验证**：脚本里库 `path` 只有 jar 文件名，相对谁没有依据 |
| 3 | 在启动器里选 `<id>` 启动，日志出现 `UNIMUTE_VERSION version=…` | **未验证**（本机无启动器实测）。这行是**唯一判据**——产出点在 `src/main/java/dev/unimute/boot/UnimuteEntry.java:169`；不要用窗口标题判断 |

## 失败时给我们什么

`UNIMUTE_VERSION` 相关行 + 完整启动日志 + 启动器名字与版本；若是「找不到 xxx.jar」一类，请把启动器报错原文一起附上——那正好是上面第 2 或第 3 条「无依据」的地方。
