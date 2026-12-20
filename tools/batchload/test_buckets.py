#!/usr/bin/env python3
"""`buckets.py` 的可执行证据：造三件分别落在三桶的产物，断言件数、占比与三种拒绝出数。

跑法：python tools/batchload/test_buckets.py
"""
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import buckets  # noqa: E402

PRODUCT = """# batchload group=T (synthetic)
# artifacts=4
artifact=alpha.jar verdict=REFUSED refusal=STAGE_OUTCOME_UNKNOWN unmapped=0 gaps=0 attrib=加载器债
artifact=beta.jar verdict=REFUSED refusal=MOD_METADATA_MISSING unmapped=0 gaps=2 attrib=模组缺陷
artifact=gamma.jar verdict=REFUSED refusal=REGISTRY_DUPLICATE unmapped=0 gaps=0 attrib=冲突
artifact=delta.jar verdict=PASS refusal=- unmapped=0 gaps=0 attrib=none
batch group=T artifacts=4 pass=1 refused=3 partial=0 topcodes=-
batch-attrib artifacts=4 clean=1 our_debt=1 mod_defect=1 conflict=1 missing=0 unjudged=0 our_debt_ratio=0.2500
"""


class BucketCensusTest(unittest.TestCase):
    def write(self, text):
        handle = tempfile.NamedTemporaryFile("w", suffix=".txt", delete=False, encoding="utf-8")
        handle.write(text)
        handle.close()
        self.addCleanup(os.unlink, handle.name)
        return handle.name

    def test_three_buckets_are_counted_by_piece(self):
        path = self.write(PRODUCT)
        self.assertEqual(0, buckets.main([path]))
        report, code = buckets.census(buckets.parse(PRODUCT)[0])
        self.assertEqual(0, code)
        self.assertEqual(4, report["artifacts"])
        self.assertEqual(1, report["clean"])
        self.assertEqual({"加载器债": 1, "模组缺陷": 1, "冲突": 1}, report["by_bucket"])
        self.assertEqual(0.25, report["ratio"]["加载器债"])
        self.assertEqual({"STAGE_OUTCOME_UNKNOWN": 1}, report["codes"]["加载器债"])

    def test_missing_attribution_is_not_a_zero(self):
        text = PRODUCT.replace(" attrib=加载器债", "")
        report, code = buckets.census(buckets.parse(text)[0])
        self.assertEqual(3, code, "缺 attrib= 必须记未取到（退出码 3），不许当 0")
        self.assertEqual(["alpha.jar"], report["no_attrib"])

    def test_refused_without_bucket_is_a_contradiction(self):
        text = PRODUCT.replace("attrib=加载器债", "attrib=none")
        _report, code = buckets.census(buckets.parse(text)[0])
        self.assertEqual(4, code, "被拒的件不可能没有桶：字段与判决不同步必须出数失败")

    def test_self_report_mismatch_is_caught(self):
        text = PRODUCT.replace("our_debt=1", "our_debt=0")
        rows, self_reports = buckets.parse(text)
        report, code = buckets.census(rows)
        self.assertEqual(0, code)
        self.assertTrue(buckets.self_report_mismatch(report, self_reports), "产物自述与实算不一致必须被发现")

    def test_unjudged_pieces_do_not_enter_the_denominator(self):
        text = PRODUCT + "artifact=epsilon.jar verdict=NO-VERDICT refusal=- unmapped=0 gaps=0 attrib=MISSING\n"
        rows, _self_reports = buckets.parse(text)
        report, code = buckets.census(rows)
        self.assertEqual(0, code, "没跑起来的件不进分母，也不必编一个桶给它")
        self.assertEqual(4, report["artifacts"], "分母仍是 4 件已判决制品")
        self.assertEqual(1, report["unjudged"], "没判决行单独计数，不许折成通过、也不许折成任何一桶")
        self.assertEqual(0.25, report["ratio"]["加载器债"])


if __name__ == "__main__":
    unittest.main()
