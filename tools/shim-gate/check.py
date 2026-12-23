"""垫片生成物守门（G 审查员）。

两个入口：
  python check.py --root <worktree> [--surface ...] [--plan ...] [--idempotency]
      跑 20 条缺陷类检查，末行 `GATE defects=20 fired=N verdict=PASS|FAIL`
  python check.py --self-test
      每条检查的正反例（必然命中 / 合规输入），末行 `SELFTEST_OK 42/42`

判据：`fired>0` 就是 FAIL，没有「轻微」「可接受」。检查全部只读树，不起 JVM。
"""

import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

if __name__ == "__main__":
    if "--self-test" in sys.argv or "--selftest" in sys.argv:
        import selftest
        sys.exit(selftest.run())
    import gate
    sys.exit(gate.main())