# ToME4 Android · V0.08 Clean · Build 51

[Download the ARM64 APK](https://github.com/xqz42/ToME4-Android/releases/download/v0.08-build51/ToME4-Android-V0.08-Build51-Clean-ARM64.apk) · [Official ToME 1.7.6 archive](https://te4.org/dl/t-engine/t-engine4-src-1.7.6.tar.bz2) · [English guide](Android/res/raw/controls_en.txt) · [日本語](Android/res/raw/controls_ja.txt) · [中文](Docs/Controls.md)

An unofficial Android port for landscape play. The APK contains the runtime and touch interface. **Game sources, game assets, DLC and third-party add-ons are not distributed here.**

## Install

1. Install the APK on an ARM64 Android device with OpenGL ES 2.0. Minimum Android 7.0 (API 24), target Android 17 (API 37). These are build settings. Device support varies.
2. Keep at least 1 GB free. On first launch, choose **Download official game files** (beta) and confirm the 500 MB transfer from te4.org. The installer streams, extracts and verifies the files in private app storage. It keeps no extra archive. This one-time transfer leaves online play off.
3. **Manual alternative** — download the [official 1.7.6 archive](https://te4.org/dl/t-engine/t-engine4-src-1.7.6.tar.bz2), then tap **Choose archive** and select the untouched .tar.bz2. GitHub’s source archives contain only this port. A file you download manually remains yours to remove after installation.
4. Set display size. Open ☰ → Settings → Menu language to override the system language. Chinese, English and Japanese are supported for the Android menu. Other locales use English. Some Japanese descriptions use English. The game has its own language setting.

Back up saves and panels before changing installations. This release focuses on fresh installs. It does not guarantee migration from older versions.

To reinstall game files, enable **Settings → Online mode**, then choose **Download official game files**. Save, exit and restart when finished. Clearing app data or uninstalling removes private files, including local saves. Export backups first.

## DLC and mods

**DLC import (Build 51)** — Open ☰ → Settings → Import and manage DLC → Import DLC. Choose a single matching .teaac expansion, a folder such as `tome4/dlc`, or the original matching V0.04–V0.06 ZIP. Each verified file is added independently. You can import more before restarting. The theme uses both .teaa files. Save, quit and restart to refresh the list. Files must match the signed catalog. Removal still affects all imported DLC. Build 50 requires the complete set.

| Content / 内容 | Required files / 必要ファイル / 所需文件 |
| --- | --- |
| Ashes of Urh’Rok | `ashes-urhrok.teaac` |
| Embers of Rage | `orcs.teaac` |
| Forbidden Cults | `cults.teaac` |
| Steamtech UI | `boot-steamui.teaa`, `tome-steamui.teaa` |

**Online mods** — Enable Settings → Online mode, then open **Find and download mods**. Search by name or tag. Filter loaded results by date, rating, author, game version or local history. Download counts are local. Open a mod, check its dependencies and 1.7.6 compatibility, then choose **Download and check → Confirm import**.

**Local mods** — Under **Import and manage mods**, choose a folder such as `tome4/mod`. Subfolders are scanned. Use .teaa files, a ZIP containing .teaa files, or a single-mod ZIP containing init.lua. Select trusted mods in the preview. Split large batches at 32 mods, 256 MiB input, 512 MiB expanded and 128 MiB per entry. Use the DLC importer for .teaac files.

**Activation and recovery** — Save, exit normally, restart and check **Main menu → Addons → Tales of Maj’Eyal**. Importing does not guarantee activation. Mods run Lua code. Checks cannot guarantee compatibility. Back up before changing dependencies. Disable one of two conflicting mods, or switch back if a previous version is available. Undo scheduled removal before restart. Keep the original installation files.

## First launch · 初回起動

| English | 日本語 |
| --- | --- |
| ![Import game files](Docs/images/import.png) | ![ゲームファイルのインポート](Docs/images/import-ja.png) |
| Download official game files or choose archive | 公式データを取得、またはアーカイブを選択 |

Android menu language and game language are separate. For matching screenshots, select the same language in both.

Android メニューとゲーム本体の言語は別々に設定します。両方を日本語にすると下の画面のように表示されます。一部の技術説明は英語です。

## Play

Move with the stick or directional pad. In touch mode, tap the same tile twice to confirm movement. In mouse mode, slide to move the pointer and use two fingers to scroll. Drag controls in the panel editor and save. Double-tap the minimap to open the map.

Open Inventory for scrolling item lists and equipment details. Use Talents to choose categories, preview allocations and apply or undo them. Adjust row heights, icons and colors from the header. Items and game text depend on your installation.

| English | 日本語 |
| --- | --- |
| ![Inventory](Docs/images/en-bag.png) | ![所持品](Docs/images/ja-bag.png) |
| ![Talent tree](Docs/images/en-skill.png) | ![スキル](Docs/images/ja-skill.png) |
| ![Backup](Docs/images/en-backup.png) | ![バックアップ](Docs/images/ja-backup.png) |

Screenshots from the isolated emulator build. Back up your saves before upgrading. Build 51 uses the same signing certificate as build 50.

## 日本語

- **初回起動** — 1 GB 以上の空きを確保し、「公式ゲームデータをダウンロード」（試験機能）を選択します。約500 MB を取得しながらアプリ内に展開・検証します。圧縮ファイルのコピーは残りません。失敗時は[公式アーカイブ](https://te4.org/dl/t-engine/t-engine4-src-1.7.6.tar.bz2)を解凍せず「アーカイブを選択」で指定してください。再取得はシステム設定で通信を有効にしてから行います。
- **DLC** — システム設定 → DLC の管理 → DLC を追加で対応する .teaac を1本ずつ追加できます。フォルダーまたは対応する元の一括 ZIP も選択できます。テーマは .teaa が2つ必要です。既存の DLC は保持されます。最後に保存して再起動してください。削除は全 DLC が対象です。
- **オンライン MOD** — 通信を有効にし、「MOD の検索とダウンロード」で名前やタグを検索します。日付、評価、作者、対応版で絞り込めます。取得数は端末内の記録です。1.7.6 対応と依存関係を確認し、「ダウンロードして確認」からインポートを確定します。
- **ローカル MOD** — 「MOD の管理」で `tome4/mod` などを選択します。サブフォルダー内の .teaa、.teaa を含む ZIP、init.lua を含む単体 MOD の ZIP が対象です。一度に32件、入力256 MiB、展開後512 MiB、各項目128 MiB までです。
- **有効化と復旧** — 保存して再起動し、メインメニューの Addons で有効化を確認します。信頼できる MOD のみ導入し、競合時は片方を無効にします。旧版があれば切替可能です。削除予約は再起動前に取り消せます。依存関係の変更やアンインストール前にセーブをバックアップしてください。ゲーム本体と Android メニューの言語設定は別です。

## 中文

- **首次安装** — 预留至少 1 GB，选择「下载并安装官方游戏数据」（试用），确认从 te4.org 下载约 500 MB。边下载边解压校验，安装到应用私有目录，不留压缩包，不开启游戏联机。失败时可[下载官方 1.7.6 完整源码包](https://te4.org/dl/t-engine/t-engine4-src-1.7.6.tar.bz2)，无需解压，选择原始文件导入。不要选 GitHub 自动生成的源码包。手动下载的文件需自行清理。重新下载需先在系统设置打开联网开关。
- **DLC 导入** — ☰ → 系统设置 → DLC 导入与管理 → 导入 DLC。可以只选一部匹配的 .teaac，也可以选择文件夹或配套 V0.04～V0.06 原始整包。无需凑齐三部，追加导入会保留已有文件。主题需两个 .teaa。按清单逐个校验，全部导完再保存退出并重启。删除仍是全部移除，请先备份。Build 50 仍需要整套。
- **在线 MOD** — 打开联网开关，进入「在线模组 · 搜索与下载」，按名称或标签搜索。可按日期、评分、作者、适用游戏版本和本机记录筛选已加载结果。下载次数只统计本机。检查 1.7.6 兼容性和前置依赖，点「下载并检查」，核对后确认导入。
- **本地 MOD** — 在「模组导入与管理」中选择文件夹，例如 `tome4/mod`。自动扫描子目录，支持 .teaa、包含多个 .teaa 的 ZIP、含 init.lua 的单模组 ZIP。每批最多 32 个模组，输入上限 256 MiB、展开后 512 MiB、单项 128 MiB。请查看跳过与冲突提示，.teaac 要走 DLC 入口。
- **启用与回退** — 正常保存退出，重启后到主菜单「插件 / Addons」确认启用状态。只导入可信 MOD，文件检查不能保证所有组合兼容。功能冲突时只启用其中一个，有历史版本时可切回，预约删除可在重启前撤销。改动前备份依赖这些内容的角色。卸载或清除应用数据会移除本地资源和存档，请先导出存档和布局。安卓菜单语言与游戏语言分别设置。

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

