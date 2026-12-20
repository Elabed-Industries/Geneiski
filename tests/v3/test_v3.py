import hashlib, json, pathlib, sys, tempfile, unittest, zipfile
from email import policy
from email.parser import BytesParser
from unittest.mock import patch

ROOT = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(ROOT.parent.parent / "desktop"))
from v3.pipeline import run, plan, parse_prompt
from v3.analysis import analyze
from v3.artifacts import scrub_cloud, checked_notes, export
from v3.runner import worker_route

CONFIG = {"design": "independent", "outcome": "value", "group": "condition", "group_a": "A", "group_b": "B"}


class V3Tests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.d = pathlib.Path(self.tmp.name)

    def tearDown(self):
        self.tmp.cleanup()

    def test_pipeline_and_attachments(self):
        raw = (ROOT / "sample.csv").read_bytes()
        with patch("urllib.request.build_opener", side_effect=AssertionError("Offline ran a network call")):
            result = run(ROOT / "sample.csv", CONFIG, self.d / "results")
        result_dir = self.d / "results"
        f = result["report"]["facts"]
        self.assertAlmostEqual(f["difference_a_minus_b"], -3)
        if f["p_value"] is not None:
            self.assertAlmostEqual(f["p_value"], .021311641128756713)
        self.assertEqual(json.loads((result_dir / "provenance.json").read_text())["input_sha256"], hashlib.sha256(raw).hexdigest())
        with zipfile.ZipFile(result["artifacts"]) as z:
            self.assertIsNone(z.testzip())
            self.assertNotIn("sample.csv", z.namelist())
            self.assertIn(b"math", z.read("manuscript.html"))
            self.assertIn(b"Delta", z.read("manuscript.md"))
        eml = BytesParser(policy=policy.default).parsebytes(pathlib.Path(result["email_draft"]).read_bytes())
        self.assertIsNone(eml.get("To"))
        self.assertEqual(next(eml.iter_attachments()).get_filename(), "research_artifacts.zip")

    def test_missing_design_describes_only(self):
        self.assertEqual(parse_prompt("/analyze"), {"design": "describe"})
        with self.assertRaises(ValueError):
            plan({"design": "paired"})
        x = analyze(ROOT / "sample.csv", {})
        self.assertNotIn("p_value", x["facts"])

    def test_paired_matches_ids(self):
        f = self.d / "pairs.csv"
        f.write_text("g,v,id\nA,3,k\nA,7,m\nA,10,n\nB,1,k\nB,8,n\nB,4,m\nB,6,z\n")
        x = analyze(f, {"design": "paired", "outcome": "v", "group": "g", "group_a": "A", "group_b": "B", "pair_id": "id"})
        self.assertAlmostEqual(x["facts"]["difference_a_minus_b"], 7 / 3)
        self.assertEqual(x["facts"]["n_a"], 3)
        f.write_text(f.read_text() + "A,9,k\n")
        with self.assertRaises(ValueError):
            analyze(f, {"design": "paired", "outcome": "v", "group": "g", "group_a": "A", "group_b": "B", "pair_id": "id"})

    def test_bad_input_blocks(self):
        for data, ext in [(b"fake", ".zip"), (b"x,y\n1\n", ".csv"), (b"x,x\n1,2\n", ".csv")]:
            with self.subTest(data=data), self.assertRaises(ValueError):
                worker_route(data, ext, {"design": "describe"})

    def test_cloud_forbidden_numbers(self):
        report = worker_route((ROOT / "sample.csv").read_bytes(), ".csv", CONFIG)
        safe = json.dumps(scrub_cloud(report))
        self.assertNotIn("condition", safe)
        self.assertNotIn('"label"', safe)
        self.assertNotIn('"values"', safe)

        def response(s):
            return {"choices": [{"message": {"content": json.dumps({"discussion": s, "limitations": "Review assumptions."})}}]}

        with self.assertRaises(ValueError):
            checked_notes(response("p was 0.05"))
        self.assertEqual(checked_notes(response("The comparison warrants validation."))["limitations"], "Review assumptions.")

    def test_cloud_failure_keeps_draft(self):
        def fail(r):
            raise OSError("offline")

        report = analyze(ROOT / "sample.csv", {})
        output = export(self.d / "fallback", report, "fixture", {}, "process", True, fail)
        self.assertIn("local draft kept", output["model_status"])
