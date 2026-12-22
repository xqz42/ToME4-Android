$root=Split-Path $PSScriptRoot
Set-Location $root
$env:JAVA_HOME=(Get-Item Tools/zulu* -ErrorAction SilentlyContinue | Select-Object -First 1).FullName
$env:ANDROID_HOME="$root\Tools\sdk"
$env:ANDROID_USER_HOME="$root\Cache\android"
$env:GRADLE_USER_HOME="$root\Cache\gradle"
$env:ANDROID_NDK_HOME="$root\Tools\sdk\ndk\28.2.13676358"
$env:Path="$env:JAVA_HOME\bin;$root\Tools\gradle-8.10.2\bin;$root\Tools\sdk\platform-tools;$root\Tools\sdk\build-tools\35.0.1;$root\Tools\sdk\cmake\3.22.1\bin;$env:ANDROID_NDK_HOME\toolchains\llvm\prebuilt\windows-x86_64\bin;$env:Path"

