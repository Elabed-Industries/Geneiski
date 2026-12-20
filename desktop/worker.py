"""Apply POSIX limits before importing the trusted scientific kernel."""
import json, pathlib, resource, sys
resource.setrlimit(resource.RLIMIT_CPU,(35,40))
resource.setrlimit(resource.RLIMIT_AS,(512*1024**2,512*1024**2))
resource.setrlimit(resource.RLIMIT_FSIZE,(32*1024**2,32*1024**2))
resource.setrlimit(resource.RLIMIT_NOFILE,(32,32))
sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]/"app/src/main/python"))
from geneiski_science import execute_json
print(execute_json(sys.stdin.read(65536)))
