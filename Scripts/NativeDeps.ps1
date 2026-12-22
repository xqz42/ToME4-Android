$ErrorActionPreference="Stop"
Set-Location "$PSScriptRoot/.."
$base="https://mirrors.huaweicloud.com/debian/pool/main"
$deps=@{
 SDLfull="https://mirror.nju.edu.cn/freebsd-ports/distfiles/SDL2-2.32.10.tar.gz"
 image="$base/libs/libsdl2-image/libsdl2-image_2.8.8+dfsg.orig.tar.gz"
 ttf="$base/libs/libsdl2-ttf/libsdl2-ttf_2.24.0+dfsg.orig.tar.gz"
 png="$base/libp/libpng1.6/libpng1.6_1.6.48.orig.tar.gz"
 al="$base/o/openal-soft/openal-soft_1.24.2.orig.tar.gz"
 ogg="$base/libo/libogg/libogg_1.3.5.orig.tar.xz"
 vorbis="$base/libv/libvorbis/libvorbis_1.3.7.orig.tar.gz"
 ft="$base/f/freetype/freetype_2.13.3+dfsg.orig.tar.xz"
 gl="https://codeload.github.com/ptitSeb/gl4es/tar.gz/refs/tags/v1.1.6"
}

$lock=Get-Content "$PSScriptRoot/NativeDeps.lock.json" -Raw | ConvertFrom-Json -AsHashtable
New-Item -Force -ItemType Directory Dependencies,Downloads,Build | Out-Null
foreach($k in $deps.Keys){
 $file=if($k -in 'SDLfull','gl'){"Downloads/$k.tgz"}else{"Downloads/native-$k.src"}
 if(!(Test-Path $file)){
   curl.exe --ssl-revoke-best-effort -fsSL --retry 2 -o "$file.partial" $deps[$k]
   if($LASTEXITCODE -or (Get-FileHash "$file.partial").Hash -ne $lock[$k]){throw "Download failed: $k"}
   Move-Item "$file.partial" $file
 }
 if((Get-FileHash $file).Hash -ne $lock[$k]){throw "Mismatch: $k"}
 if(!(Test-Path "Dependencies/$k/CMakeLists.txt")){
   python Scripts/Extract.py $file Dependencies/$k
   if($LASTEXITCODE){throw "Extraction failed: $k"}
 }
 "OK $k"
}
