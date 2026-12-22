from zipfile import ZipFile
from pathlib import Path
import sys
with ZipFile(sys.argv[1]) as src, ZipFile("Build/app/bzip.jar","w") as dst:
    for path in src.namelist():
        key=path.split('/')[-1].split('$')[0].split('.')[0]
        if path.endswith('.class') and key in {'CompressorInputStream','BZip2CompressorInputStream','BZip2Constants','CRC','Rand','BitInputStream','CountingInputStream','InputStreamStatistics','CloseShieldFilterInputStream'}:
            dst.writestr(path,src.read(path))
    for name in ['LICENSE.txt','NOTICE.txt']:
        Path('Build/app',name).write_bytes(src.read('META-INF/'+name))
