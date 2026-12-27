import re
from pathlib import Path
root=Path(__file__).resolve().parents[1]/'TouchUI'
read=lambda name:(root/(name+'.java')).read_text(encoding='utf8')
menu=read('TouchMenu')
system=menu.split("private Page system(){")[1].split("return p;")[0]
assert "用户手册" in system.split("p.add(")[1]
assert "lang.choose" in system.split("p.add(")[-1]
rows=re.findall(r'WORDS.put\("([^"]+)",new String\[\]\{"([^"]+)","([^"]+)"\}',read('MenuLanguage'))
keys={z for z,e,s in rows}
assert len(keys)==len(rows)>0
assert all(not re.search('[一-龥]',e) and s.strip() for z,e,s in rows)
groups=re.findall(r'ui.actions\(lang.text\("[^"]+"\),"([^"]+)",([^)]+)\)',menu)
assert len(groups)==3
used=set(re.findall(r'lang.text\("([^"]+)"\)',menu+read('Controls')))
for labels,codes in groups:
    assert len(labels.split())==len(codes.split(','))
    used.update(labels.split())
assert not used-keys,used-keys
extra=re.findall(r'WORDS.put\("([^"]+)",new String\[\]\{"([^"]+)","([^"]+)"\}',read('Deep'))
assert all(e.strip() and s.strip() and not re.search('[一-龥]',e) and s.strip() for z,e,s in extra)
keys.update(z for z,e,s in extra)
for f in [*root.glob("*.java"), *(root.parent/"Android").glob("*.java")]:
    literal=set(re.findall(r'Deep\.t\("([^"]*[一-龥][^"]*)"\)',f.read_text('utf8')))
    assert not literal-keys,(f,literal-keys)
used.update(re.findall(r'Deep\.t\([^;\n]*?"([^"]+)"',menu))
used.update(('切换为触屏','切换为鼠标','鼠标','触屏'))
assert not used-keys,used-keys
inline=re.findall(r'lang.column\(\)<0\?"([^"]+)":lang.column\(\)==1\?"([^"]+)":"([^"]+)"',menu)
assert ('完整消息日志','メッセージ履歴','Message history') in inline
for zh,ja,en in inline:
    assert ja.strip() and en.strip() and not re.search('[一-龥]',en)
    used.update((zh,ja))
raw=set(re.findall(r'"([^"\n]*[一-龥][^"\n]*)"',menu))
assert not raw-used-{a for a,b in groups},raw-used
print(len(keys),'translations per language;',sum(len(a.split()) for a,b in groups),'shortcuts')

# Language preference and packaged guide integrity
import sys
from zipfile import ZipFile
lang=read("MenuLanguage")
assert 'getString("language","auto")' in lang
assert 'lang.guideResource()' in read("Guide")
assert all(key in keys for key in ("用户手册","目录","手册目录","关闭","返回"))
docs=root.parent/"Docs"
files={"controls":docs/"Controls.md"}
for code in ("en","ja"):
    name="controls_"+code
    files[name]=root.parent/"Android/res/raw"/(name+".txt")
    assert '"'+name+'"' in lang
for name,path in files.items():
    content=path.read_text(encoding="utf8").split("## 验证")[0]
    chapters=content.split("\n## ") if name=="controls" else ("\n"+content).split("\n## ")
    assert len(chapters)==26,(name,len(chapters)-1)
    assert all(c.partition("\n")[2].strip() for c in chapters[1:])
if len(sys.argv)==2:
    with ZipFile(sys.argv[1]) as apk:
        for name,path in files.items():
            assert apk.read("res/raw/"+name+".txt")==path.read_bytes()
    print("APK guide files match sources")
print("3 guides, 25 chapters each")


for folder in (root,root.parent/"Android"):
    for file in folder.glob("*.java"):
        for i,line in enumerate(file.read_text("utf8").splitlines(),1):
            assert not re.search(r'(?:setTitle|setText|setMessage|setHint|setPrompt|setPositiveButton|setNegativeButton|setNeutralButton|setItems|setContentDescription)\("[^"]*[一-龥]', line),(file,i,line)
            assert not any(term in line for term in ["Ajustar cruceta","Registro de combate","Beneficios y perjuicios","Criaturas y mapa"]),(file,i)
