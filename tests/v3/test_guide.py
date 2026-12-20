import json, pathlib, sys, tempfile, unittest, zipfile
from unittest.mock import patch

ROOT = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(ROOT.parent.parent / "desktop"))
from v3.pipeline import inspect_upload, run
from v3.planner import fingerprint, validate, propose


class GuidedTests(unittest.TestCase):
    def setUp(self):
        self.t = tempfile.TemporaryDirectory()
        self.d = pathlib.Path(self.t.name)

    def tearDown(self):
        self.t.cleanup()

    def table(self, contents):
        p = self.d / "data.csv"
        p.write_text(contents)
        return p

    def test_matrix_without_assay_claim_then_local_analysis(self):
        p = self.table("feature_id,secret_A,s2,s3\nf1,3,0,1\nf2,5,2,1\nf3,1,2,3\n")
        with patch("urllib.request.build_opener", side_effect=AssertionError("unexpected network")):
            result = inspect_upload(p)
            self.assertFalse(result["analysis_run"])
            self.assertEqual(result["inspection"]["kind"], "integer_matrix_candidate")
            self.assertEqual(result["proposed_plan"]["action"], "matrix_qc")
            self.assertNotIn("secret_A", json.dumps(fingerprint(result["inspection"])))
            output = run(p, {"design": "matrix_qc"}, self.d / "output")
        self.assertEqual(output["report"]["facts"]["feature_rows"], 3)
        self.assertNotIn("p_value", output["report"]["facts"])
        with zipfile.ZipFile(output["artifacts"]) as z:
            self.assertIn("design.json", z.namelist())

    def test_groups_need_design_and_unknown(self):
        p = self.table("condition,value\nA,1\nA,4\nB,2\nB,3\n")
        r = inspect_upload(p)
        self.assertEqual(r["inspection"]["two_group_hint"]["outcome"], "value")
        self.assertEqual(r["proposed_plan"]["action"], "describe")
        self.assertIn("independent", r["inspection"]["questions"][0])
        p = self.table("name,comment\nAlex,alpha\nTaylor,beta\n")
        self.assertEqual(inspect_upload(p)["inspection"]["kind"], "unclassified_table")

    def test_validate_model_answer_and_no_automation(self):
        with self.assertRaises(ValueError):
            validate({"action": "execute_python", "rationale": "run code"}, ["describe"])
        with self.assertRaises(ValueError):
            validate({"action": "matrix_qc", "rationale": "foo", "script": "bad"}, ["matrix_qc"])
        with self.assertRaises(ValueError):
            validate({"action": "paired", "rationale": "guess"}, ["describe", "confirm_two_group"])
        self.assertEqual(
            validate({"action": "confirm_two_group", "rationale": "Ask about pairing."}, ["describe", "confirm_two_group"])["action"],
            "confirm_two_group",
        )

    def test_reject_matrix_qc_on_standard_table(self):
        p = self.table("g,value\nA,1\nB,3\n")
        with self.assertRaises(ValueError):
            run(p, {"design": "matrix_qc"}, self.d / "no")
