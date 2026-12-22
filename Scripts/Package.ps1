param([switch]$ReuseJava,[switch]$Thin,[switch]$Native,[switch]$Install)
$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
. "$PSScriptRoot/Env.ps1"
New-Item -Force -ItemType Directory Logs,Cache,Build,Output | Out-Null
if($Native){& "$PSScriptRoot/Native.ps1"}
if(!$Thin){
    $options=Get-Content Build/native/CMakeCache.txt
    foreach($opt in 'PATCH_PROBE','SWEEP','LAB','LUAJIT21'){
        if("TOME_${opt}:BOOL=OFF" -notin $options){throw "正式构建必须关闭 $opt，运行 Scripts/Native.ps1"}
    }
    foreach($opt in 'COCO','MOBILE_HOOKS','ATOMIC_SAVE','NATIVE_CORE_FIXES','UPSTREAM_FIXES','SINGLE_SURFACE_QUERY','DISPLAY_MODES','SURFACE_SHUTDOWN','CALLBACK_BOUNDARIES','LUA_INTERFACE_GUARDS','CONTINUOUS_CAMERA','TEXTURE_PITCH','LOCAL_CHOICES','AUDIO_LIFECYCLE'){
        if("TOME_${opt}:BOOL=ON" -notin $options){throw "正式构建必须开启 $opt，运行 Scripts/Native.ps1"}
    }
    if(!$env:TOME_KEYSTORE -or !(Test-Path $env:TOME_KEYSTORE)){throw '未找到已有签名密钥，拒绝更换正式包证书'}
    if((Get-Content -Raw Android/AndroidManifest.xml) -notmatch 'android:debuggable="false"'){throw '正式 APK 不能启用调试'}
}
$platform="Tools/sdk/platforms/android-37.2/android.jar"
$work="Build/app"
$classes=if($ReuseJava){"$work/classes"}else{"$work/classes-$([guid]::NewGuid().ToString('N'))"}
New-Item -Force -ItemType Directory $classes,"$work/lib",Output | Out-Null
if(!$ReuseJava){
$bz=(Get-ChildItem Tools/sdk/cmdline-tools -Recurse -Filter commons-compress-1.21.jar|Select-Object -First 1).FullName
if((Get-FileHash $bz).Hash -ne "6AECFD5459728A595601CFA07258D131972FFC39B492EB48BDD596577A2F244A"){throw "Check Commons Compress version"}
python -B Scripts/Bzip.py $bz
$java=Get-ChildItem Dependencies/SDLfull/android-project/app/src/main/java/org/libsdl/app/*.java,Android/*.java,TouchUI/*.java
javac -encoding UTF-8 --release 8 -classpath "$platform;$bz" -d $classes $java.FullName
jar cf "$work/classes.jar" -C $classes .
d8.bat --min-api 24 --lib $platform --output $work "$work/classes.jar" "$work/bzip.jar"
}
# Never reuse the old aapt tree. It may still contain all 20 optional archives.
$res="$work/split-res"
New-Item -Force -ItemType Directory $res/raw | Out-Null
Copy-Item Android/res/* $res -Recurse -Force
Copy-Item Docs/Controls.md $res/raw/controls.txt
if(!$Thin -or !(Test-Path "$work/resource-pack.tsv") -or !(Test-Path "$work/upstream.tsv")){
 python -B -X utf8 Scripts/ResourcePack.py
}
aapt2 compile --dir $res -o "$work/resources.zip"
aapt2 link "$work/resources.zip" -I $platform --manifest Android/AndroidManifest.xml -o "$work/base.apk"
foreach($file in "libmain.so","SDLfull/libSDL2.so","libGL.so"){
 llvm-strip --strip-unneeded "Build/native/$file" -o "$work/lib/$(Split-Path -Leaf $file)"
}
python -B Scripts/Bundle.py
zipalign -f -P 16 4 "$work/base.apk" "$work/aligned.apk"
$apk=if($Thin){"Build/app/reinstall.apk"}else{"Output/ToME-ARM64.apk"}
apksigner.bat sign --ks $env:TOME_KEYSTORE --ks-pass env:TOME_STORE_PASS --key-pass env:TOME_KEY_PASS --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false --out $apk "$work/aligned.apk"
$verification=apksigner.bat verify --verbose --min-sdk-version 24 --max-sdk-version 37 $apk
$verification
foreach($v in 'v2','v3'){
    if(!($verification -match "^Verified using $v scheme .*: true\s*$")){throw "APK 缺少有效的 $v 签名"}
}
$package=(aapt2 dump badging $apk)[0]
$manifest=([xml](Get-Content -Raw Android/AndroidManifest.xml)).manifest
foreach($field in 'versionCode','versionName'){
    if(!$package.Contains("$field='$($manifest.$field)'")){throw "APK 与清单字段 $field 不符"}
}
if(!$package.Contains("name='org.tome.mobilelab'")){throw '意外的正式 APK 包名'}
$package
python Tests/AndroidAudit.py $apk
zipalign -c -P 16 4 $apk
Get-FileHash $apk | Format-List
if($Install){
 if(!$env:ANDROID_SERIAL){throw "Select test device"}
 adb install -r $apk
 adb shell am start -W -n org.tome.mobilelab/.Start
}
