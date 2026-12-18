
## 退役产物（不进 `host-jars.json`，但账不洗掉）

`client-intermediary-4c74a547.jar`（sha256 `4c74a547…`）是 1.21.1 最早的 intermediary 索引，
**今天用仓里的输入重建不出来**：客户端 jar 是混淆名，而库里的 `mojmap-intermediary-d858585c.tiny` 第一列是 mojmap，
同一条命令重建得到 `d5438898…`（`mapped.classes=2 / ratio=0.0000`）。它出自上一版生成器
（`generator.class.sha256=2618bdb9…`）与一份已不在库里的三列表，**不能当基准**。

`host-jars.json` 里因此只留当前可复现的两只（`…-intermediary-40f892d0.jar`、`…-mojmap-c5f39228.jar`）——
那份清单的不变量是「同一版本 + 同一命名空间只允许**一条当前**声明」，退役品留在这一节里，
不塞进清单去让不变量失效。
