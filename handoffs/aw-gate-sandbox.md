
## 7. 闸门绿了（2026-12-13，构造夹具；「构造，非真实制品，不计入通过率」）

入口 jar：**自打（`--self-build-entry-jar`，含 #509 全部改动），不代表发布物**。

| 跑 | 夹具（sha256 前 32） | `access-widener` 原文 | 运行期 | 判决 |
| --- | --- | --- | --- | --- |
| 正例 | `probeaw.jar`（`c1b7063d…`）AW：`accessible field net/minecraft/class_310 field_1700 Lnet/minecraft/class_310;` | `stage=first-reached declared=1 reached=1 applied=1 missed=0` + `reached name=net/minecraft/class_310 statements=1` | **`IllegalAccessError` 0 条**、`Exception in thread` 0 | `UNKNOWN_STOP`（atlas=12, progress_steps=14, main_exceptions=0） |
| 对照 | `probeaw-control.jar`（`db77d035…`）AW 指向不存在的 `field_999999` | `reached name=net/minecraft/class_310 statements=1`（无 `applied`，字节没变） | **`entrypoints failed mod=probeaw slot=INIT code=MOD_CLASS_LINK_FAILED … java.lang.IllegalAccessError: class probeaw.Entry tried to access field net.minecraft.class_310.field_1700 (… loader 'mod:probeaw' … 'host:1.20.1.jar')`** | 同上 |

**判据**：正例「AW 生效 + 不出现 `IllegalAccessError`」；对照「同一件模组、同一处访问，AW 不适用时出现 `IllegalAccessError`」——两次的差别只在 AW 条目，**这条闸门确实会红**。

注：对照那次没有 `stage=first-reached` 行，因为该行只在「真的改了字节」时打（`widener.changed` 为真）；这是记录时机，不是判据缺失。
