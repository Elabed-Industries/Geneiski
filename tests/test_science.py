import json
import pathlib
import sys
import tempfile
import unittest

sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]/"app/src/main/python"))
from geneiski_science import execute, execute_json, calculate

class ScienceTests(unittest.TestCase):
    def run_file(self, name, text, task):
        with tempfile.TemporaryDirectory() as td:
            p=pathlib.Path(td)/name; p.write_text(text)
            return execute({"task":task,"path":str(p)})
    def test_csv(self):
        r=self.run_file("test.csv","a,b\n1,3\n2,\n3,x\n","tabular_qc")
        self.assertEqual(r["status"],"completed")
        a,b=r["observations"]["columns"]
        self.assertEqual(a["mean"],2)
        self.assertEqual(a["sample_sd"],1)
        self.assertEqual(b["missing"],1)
        self.assertEqual(b["non_numeric"],1)
        self.assertEqual(len(r["sha256"]),64)
    def test_bad_csv(self):
        self.assertEqual(self.run_file("x.csv","a,b\n1\n","tabular_qc")["status"],"failed")
    def test_fasta(self):
        r=self.run_file("x.fa",">one\nACGTN\n>two\nGG\n","fasta_qc")
        self.assertEqual(r["observations"]["records"],2)
        self.assertAlmostEqual(r["observations"]["gc_pct_canonical"],100*4/6)
    def test_fastq(self):
        r=self.run_file("x.fq","@x\nACGT\n+\nIIII\n","fastq_qc")
        self.assertEqual(r["observations"]["q30_pct"],100)
        self.assertEqual(r["observations"]["mean_phred"],40)
    def test_truncated_fastq(self):
        self.assertEqual(self.run_file("x.fq","@x\nACGT\n+\n","fastq_qc")["status"],"failed")
    def test_calculation(self):
        self.assertAlmostEqual(calculate("sqrt(4)+2**3")["value"],10)
        self.assertEqual(json.loads(execute_json('{"task":"calculate","expression":"print(3*7)"}'))["observations"]["value"],21)
    def test_code_rejected(self):
        for expr in ["__import__('os')","(1).__class__","2**10000","[0]*10000000","open('/etc/passwd')"]:
            self.assertEqual(execute({"task":"calculate","expression":expr})["status"],"failed")
    def test_unknown(self):
        self.assertEqual(execute({"task":"docking"})["status"],"failed")
if __name__=="__main__": unittest.main()
