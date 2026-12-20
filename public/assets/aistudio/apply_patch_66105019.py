"""Apply this patch to the exact Geneiski 0.7.0 source, preserving backups."""
import argparse, hashlib, json, os, pathlib, tempfile

def digest(data):return hashlib.sha256(data).hexdigest()
def apply(root, bundle, check=False):
    root=pathlib.Path(root).resolve()
    if not (root/"settings.gradle.kts").is_file():raise ValueError("Choose the extracted Geneiski root.")
    manifest=json.loads((bundle/"manifest.json").read_text(encoding="utf-8"))
    changes=[]
    for name,item in manifest.items():
        rel=pathlib.Path(name)
        dest=(root/rel)
        if rel.is_absolute() or ".." in rel.parts or not dest.resolve().is_relative_to(root):
            raise ValueError("Target resolves outside the project.")
        if any((root / pathlib.Path(*rel.parts[:i])).is_symlink() for i in range(1,len(rel.parts)+1)):
            raise ValueError("Do not apply to a symlinked project file.")
        src=(bundle/"files"/rel).read_bytes()
        if digest(src)!=item["patched"]:raise ValueError("Patch bundle does not match its manifest.")
        current=dest.read_bytes() if dest.exists() else None
        current_hash=digest(current) if current is not None else None
        if current_hash==item["patched"]:continue
        previous=item.get("previous",[])
        if isinstance(previous,str):previous=[previous]
        if current_hash not in [item["original"],*previous]:raise ValueError(f"Unexpected version or local changes: {name}. Nothing applied.")
        changes.append((dest,src,current))
    if check:return len(changes)
    backups=[]
    for dest,_,current in changes:
        if current is None:continue
        backup=dest.with_name(dest.name+".before-dataset-guide-v31")
        if backup.exists() and (backup.is_symlink() or backup.read_bytes()!=current):
            raise ValueError(f"Conflicting backup: {backup.name}. Nothing applied.")
        backups.append((backup,current))
    for b,current in backups:
        if not b.exists():
            with b.open("xb") as handle:handle.write(current)
    for dest,src,_ in changes:
        dest.parent.mkdir(parents=True,exist_ok=True)
        fd,temp=tempfile.mkstemp(prefix=".geneiski-route-",dir=dest.parent)
        try:
            with os.fdopen(fd,"wb") as f:f.write(src)
            os.replace(temp,dest)
        finally:
            if os.path.exists(temp):os.unlink(temp)
    return len(changes)

if __name__=="__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("project_root")
    p.add_argument("--check",action="store_true")
    a=p.parse_args()
    try: print(("Validated " if a.check else "Updated ")+str(apply(a.project_root,pathlib.Path(__file__).resolve().parent,a.check))+" project files.")
    except (OSError,ValueError) as ex:p.exit(1,f"Error: {ex}\n")
