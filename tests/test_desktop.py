import json,pathlib,sys,tempfile,unittest,zipfile
sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]/"desktop"))
from geneiski import Workspace,worker
class DesktopTests(unittest.TestCase):
    def test_run_archive_and_history(self):
        with tempfile.TemporaryDirectory() as td:
            w=Workspace(td)
            f=pathlib.Path(td)/"synthetic.csv"
            f.write_text("value,group\n1,A\n3,B\n")
            r=w.run("inspect values",f)
            self.assertEqual(r["result"]["status"],"completed")
            self.assertEqual(r["result"]["observations"]["columns"][0]["mean"],2)
            self.assertEqual(w.recent()[0]["id"],r["id"])
            with zipfile.ZipFile(w.artifacts/r["artifact"]) as z:
                self.assertIsNone(z.testzip());self.assertEqual(set(z.namelist()),{"report.json","report.md"})
                self.assertEqual(json.loads(z.read("report.json"))["status"],"completed")
            with w.db() as db:self.assertEqual(db.execute("select succeeded from route_stats where route='tabular_qc'").fetchone()[0],1)
    def test_invalid_command(self):
        self.assertEqual(worker({"task":"calculate","expression":"open('/etc/passwd')"})["status"],"failed")
    def test_pdb_inventory(self):
        with tempfile.TemporaryDirectory() as td:
            p=pathlib.Path(td)/"synthetic.pdb"
            p.write_text("ATOM      1  CA  ALA A   1      11.104  13.207   9.657  1.00 20.00           C\nEND\n")
            r=worker({"task":"pdb_qc","path":str(p)})
            self.assertEqual(r["status"],"completed")
            self.assertEqual(r["observations"]["atom_records"],1)
if __name__=="__main__":unittest.main()
