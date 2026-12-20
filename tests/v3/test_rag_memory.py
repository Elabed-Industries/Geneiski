import pathlib
import sys
import unittest

ROOT = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(ROOT.parent.parent / "desktop"))
from rag_memory import Memory, Mock, est, usd


class Tests(unittest.TestCase):
    def setUp(self):
        self.m = Memory(":memory:")
        self.a = self.m.chat("one")
        self.b = self.m.chat("two")

    def tearDown(self):
        self.m.close()

    def test_arabic_retrieval_and_isolation(self):
        self.m.add(self.a, "user", "الاتفاق مع أحمد يوم الخميس")
        self.m.add(self.b, "user", "الاتفاق مع أحمد يوم الأحد")
        for n in range(8):
            self.m.add(self.a, "user", f"Unrelated {n}")
        p, ids = self.m.context(self.a, "إيه الاتفاق مع احمد؟")
        self.assertEqual(len(ids), 1)
        self.assertIn("الخميس", p[-1]["content"])
        self.assertNotIn("الأحد", p[-1]["content"])
        self.assertEqual(p[-2]["content"], "Unrelated 7")

    def test_budget_and_full_current_message(self):
        self.m.add(self.a, "assistant", "ع" * 4000)
        p, _ = self.m.context(self.a, "What's next?", 800)
        self.assertEqual(p[-1]["content"], "What's next?")
        self.assertLessEqual(sum(est(x["content"]) for x in p) + 24, 800)
        with self.assertRaises(ValueError):
            self.m.context(self.a, "x" * 900, 800)

    def test_mock_reply_and_clear(self):
        answer, _ = self.m.reply(self.a, "hello", Mock(), 1500, 50)
        self.assertIn("No text was sent", answer)
        self.assertEqual(self.m.totals(self.a), (0, 0, 0))
        self.m.remove(self.a)
        self.assertFalse(self.m.db.execute("SELECT * FROM search").fetchall())

    def test_confirmed_usage_and_cost(self):
        class Fake:
            model = "fixture"
            def complete(self, messages, max_output):
                return "ok", (2000, 500)
        self.m.reply(self.a, "hi", Fake(), 2000, 100)
        self.assertEqual(self.m.totals(self.a), (1, 2000, 500))
        self.assertEqual(self.m.totals(self.b), (0, 0, 0))
        self.assertEqual(self.m.totals(self.a, "1900-01"), (0, 0, 0))
        self.assertAlmostEqual(usd(1200 * 2000, 1200 * 500), .432)
        self.assertAlmostEqual(usd(1200 * 20000, 1200 * 500), 2.7)

    def test_no_save_on_failure(self):
        class Broken:
            def complete(self, messages, max_output):
                raise RuntimeError("simulated")
        with self.assertRaises(RuntimeError):
            self.m.reply(self.a, "hi", Broken(), 2000, 100)
        self.assertEqual(self.m.db.execute("SELECT COUNT(*) FROM messages").fetchone(), (0,))


if __name__ == "__main__":
    unittest.main()
