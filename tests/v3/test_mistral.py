import io
import json
import pathlib
import sys
import unittest
from unittest.mock import patch

ROOT = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(ROOT.parent.parent / "desktop"))
from rag_memory import Memory, Mistral, MODEL, usd


class MistralTests(unittest.TestCase):
    def test_http_contract_and_text_chunks(self):
        payload = {
            "choices": [{"message": {"content": [
                {"type": "thinking", "thinking": "hidden"},
                {"type": "text", "text": "Answer."},
            ]}}],
            "usage": {"prompt_tokens": 121, "completion_tokens": 45},
        }
        with patch.dict("os.environ", {"MISTRAL_API_KEY": "test-key"}, clear=True):
            with patch("rag_memory.urllib.request.urlopen",
                       return_value=io.BytesIO(json.dumps(payload).encode())) as call:
                reply, usage = Mistral().complete([{"role": "user", "content": "hello"}], 200)
        req = call.call_args.args[0]
        body = json.loads(req.data)
        self.assertEqual(req.full_url, "https://api.mistral.ai/v1/chat/completions")
        self.assertEqual(req.get_header("Authorization"), "Bearer test-key")
        self.assertEqual(body["model"], MODEL)
        self.assertEqual(body["max_tokens"], 200)
        self.assertNotIn("enable_thinking", body)
        self.assertEqual((reply, usage), ("Answer.", (121, 45)))

    def test_plain_reply_missing_usage(self):
        payload = {"choices": [{"message": {"content": "plain"}}]}
        with patch.dict("os.environ", {"MISTRAL_API_KEY": "test-key"}, clear=True):
            with patch("rag_memory.urllib.request.urlopen",
                       return_value=io.BytesIO(json.dumps(payload).encode())):
                self.assertEqual(Mistral().complete([], 100), ("plain", None))

    def test_legacy_usage_not_priced_as_mistral(self):
        memory = Memory(":memory:")
        try:
            chat = memory.chat("kept")
            memory.add(chat, "user", "old conversation")
            with memory.db:
                memory.db.execute("INSERT INTO usage(chat,model,input,output) VALUES(?,?,?,?)",
                                  (chat, "qwen3.7-flash-2026-07-15", 900, 200))
                memory.db.execute("INSERT INTO usage(chat,model,input,output) VALUES(?,?,?,?)",
                                  (chat, MODEL, 2000, 500))
            self.assertEqual(memory.totals(chat, model=MODEL), (1, 2000, 500))
            self.assertEqual(memory.totals(chat), (2, 2900, 700))
            self.assertIn("old conversation", str(memory.context(chat, "continue")[0]))
            self.assertAlmostEqual(usd(2_400_000, 600_000), .432)
        finally:
            memory.close()
