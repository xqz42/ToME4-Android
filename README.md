# ToME4 Android · V0.08 Clean · Build 49

[Download the ARM64 APK](https://github.com/xqz42/ToME4-Android/releases/download/v0.08-build49/ToME4-Android-V0.08-Build49-Clean-ARM64.apk) · [Official ToME 1.7.6 archive](https://te4.org/dl/t-engine/t-engine4-src-1.7.6.tar.bz2) · [English guide](Android/res/raw/controls_en.txt) · [日本語](Android/res/raw/controls_ja.txt) · [中文](Docs/Controls.md)

An unofficial Android port for landscape play. The APK contains the runtime and touch interface. **Game sources, game assets, DLC and third-party add-ons are not distributed here.**

## Install

1. Install the APK on an ARM64 Android device with OpenGL ES 2.0. Minimum Android 7.0 (API 24), target Android 17 (API 37). These are build settings. Device support varies.
2. Download the official **t-engine4-src-1.7.6.tar.bz2** above. Leave it compressed. The GitHub “Source code” downloads contain the port and cannot be imported as the game.
3. Leave at least 1 GB free. On first launch choose the archive and wait for verification. Access to the shared tome4 folder is optional for local play.
4. Set display size. Open ☰ → Settings → Menu language to override the system language. Chinese, English and Japanese are supported for the Android menu. Other locales use English. Some Japanese descriptions use English. The game has its own language setting.

Back up saves and panels before changing installations. This release focuses on fresh installs. It does not guarantee migration from older versions.

## First launch · 初回起動

| English | 日本語 |
| --- | --- |
| ![Import game files](Docs/images/import.png) | ![ゲームファイルのインポート](Docs/images/import-ja.png) |
| Choose archive → select the official tar.bz2 | アーカイブを選択 → 公式の tar.bz2 を指定 |

Build 49 expands English and Japanese coverage in mod management, filters, backups, developer tools and panel editing. Android menu language and game language are separate. For matching screenshots, select the same language in both.

Android メニューとゲーム本体の言語は別々に設定します。両方を日本語にすると下の画面のように表示されます。一部の技術説明は英語です。

## Play

Move with the stick or directional pad. In touch mode, tap the same tile twice to confirm movement. In mouse mode, slide to move the pointer and use two fingers to scroll. Drag controls in the panel editor and save. Double-tap the minimap to open the map.

Open Inventory for scrolling item lists and equipment details. Use Talents to choose categories, preview allocations and apply or undo them. Adjust row heights, icons and colors from the header. Items and game text depend on your installation.

| English | 日本語 |
| --- | --- |
| ![Inventory](Docs/images/en-bag.png) | ![所持品](Docs/images/ja-bag.png) |
| ![Talent tree](Docs/images/en-skill.png) | ![スキル](Docs/images/ja-skill.png) |
| ![Backup](Docs/images/en-backup.png) | ![バックアップ](Docs/images/ja-backup.png) |

Screenshots from the isolated emulator build. Back up your saves before upgrading. Build 49 uses the same signing certificate as build 48.

## 日本語

上の APK をインストールし、公式の t-engine4-src-1.7.6.tar.bz2 を解凍せずに選択してください。GitHub のソースでは起動できません。ゲーム本体、DLC、追加 MOD は同梱していません。☰ → システム設定 → メニュー言語から変更できます。一部の説明は英語です。ゲーム内の言語は別に設定します。

## 中文

先安装上方纯净 APK，再下载官方完整游戏源码包，首次启动时直接选择原始 tar.bz2 文件。不要解压，也不要选 GitHub 自动生成的源码包。分享版不附带原版源码、游戏资源、DLC 和模组。安卓菜单默认跟随系统，手动切换在 ☰ → 系统设置 → 菜单语言。游戏本体语言单独设置。升级前请导出存档和布局。

- 官方完整源码包 SHA-256 为 `989dea00803f8cdcade024f4647d480bb1ac0d437c254292c07549c272a4680c`。导入器仅提取签名清单列出的游戏文件。校验失败请核对版本、文件大小和剩余空间。
- 本项目与原游戏作者和发行方无隶属关系。原作、商标及第三方组件归各自权利人所有。问题反馈请注明 Android 版本、设备、复现步骤和已脱敏的报错信息。

## 开发者构建

Windows + PowerShell 7，Python 3.9+、JDK 17、SDK 37.2、Build Tools 35.0.1、NDK 28.2.13676358、CMake 3.22.1。按 Scripts/Env.ps1 设置本地 Tools 路径。SDK 命令行工具中需有 commons-compress-1.21.jar，构建脚本核对摘要并打包所用解压类和许可说明。

将官方源码解压到 Original/1.7.6/t-engine4-src-1.7.6，将 LuaCoco-1.1.9.zip 放到 Downloads/qa。按 Scripts/NativeDeps.lock.json 准备依赖。配置自己的 TOME_KEYSTORE、TOME_STORE_PASS 和 TOME_KEY_PASS 环境变量，私钥留在仓库外。

```powershell
New-Item -ItemType Directory -Force Logs, Build, Downloads, Dependencies, Cache
./Scripts/NativeDeps.ps1
./Scripts/Package.ps1 -Native
```

产物为 Output/ToME-ARM64.apk。引擎补丁只在构建副本内应用。开发时产生的配套资源 ZIP 只用于本地校验，请勿随 Release 上传。

