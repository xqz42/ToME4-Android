from pathlib import Path
import tarfile,shutil,sys
archive,folder=sys.argv[1:]
dest=Path(folder).resolve()
if dest.parent!=Path('Dependencies').resolve() or dest.exists(): raise ValueError(dest)
stage=Path('Build')/('unpack-'+dest.name)
stage.mkdir(parents=True,exist_ok=True)
with tarfile.open(archive) as t:
    for member in t:
        if not member.isfile(): continue
        relative=Path(member.name).parts[1:]
        if not relative: continue
        out=stage.joinpath(*relative).resolve()
        if stage.resolve() not in out.parents: raise ValueError(out)
        out.parent.mkdir(exist_ok=True,parents=True)
        with t.extractfile(member) as src,out.open('wb') as f: shutil.copyfileobj(src,f)
assert (stage/'CMakeLists.txt').is_file()
stage.rename(dest)
