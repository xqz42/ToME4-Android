# ToME4 Android · V0.06 纯净版

在安卓上用触屏玩 Tales of Maj’Eyal。基于 T-Engine 1.7.6 的非官方 ARM64 原生移植。游戏逻辑在设备本地运行，默认离线。游戏内可选 5 种语言，安卓操作界面目前仅提供简体中文。

**[① 下载安卓 APK](https://github.com/xqz42/ToME4-Android/releases/download/v0.06/ToME4-Android-V0.06-Clean-ARM64.apk)　·　[② 下载官方完整游戏源码包](https://te4.org/dl/t-engine/t-engine4-src-1.7.6.tar.bz2)　·　[操作手册](Docs/Controls.md)**

## 兼容范围与语言

| 项目 | V0.06 纯净版 |
| --- | --- |
| Android 系统 | 最低 Android 7.0（API 24），目标 Android 17（API 37）。未设置系统版本上限 |
| 已验证环境 | Android 9 模拟器已完成官方源码包导入、启动和面板操作。尚未逐版实测 Android 7.0 至 17，也未完成各机型真机验证 |
| 设备要求 | 支持 64 位 ARM 应用（arm64-v8a）和 OpenGL ES 2.0。仅支持 32 位应用的系统无法安装 |
| 游戏版本 | 仅支持 ToME4 **1.7.6 完整版**。不接受其他版本或 no-music 包 |
| 原版游戏界面 | 英语、简体中文、繁体中文、日语、韩语。语言选项来自玩家导入的官方游戏包 |
| 安卓移植界面 | **目前仅提供简体中文**。首次导入、分辨率设置、触控菜单、面板编辑和用户手册不会随游戏语言切换 |

游戏内可选择语言。安卓端的按钮文字可以自行修改，英文虚拟键盘用于输入。两者都不会翻译安卓菜单。第三方模组的语言取决于模组作者。

**English** · Android 7.0+ (ARM64), targeting Android 17. Only the full ToME 1.7.6 archive is supported. The game offers English, Simplified Chinese, Traditional Chinese, Japanese and Korean. Android setup and touch controls are in Simplified Chinese only.

## 安装与首次启动

1. 在手机上下载并安装上面的 APK。若已有其他版本，先在游戏内备份存档和面板。依赖模组的旧角色要先补齐依赖再读档。
2. 下载 **t-engine4-src-1.7.6.tar.bz2**（500,085,010 字节）。直链打不开时，进入[官网版本列表](https://te4.org/download)，找到 **1.7.6 → Source → full**。请保留压缩包原样。
3. 打开应用，点 **选择源码包或 ZIP**，选刚下载的 .tar.bz2 文件。无需解压、编译或手动移动文件。请预留至少 1 GB 内部空间，等待导入和校验完成。首次解压可能需要数分钟，请保持应用在前台。
4. 选择推荐分辨率与游戏 UI 大小，进入游戏。以后启动可直接使用已导入的资源。

> GitHub 的 Code → Download ZIP 和 Releases 下自动生成的 Source code 是移植工程，不能导入游戏。官网的 no-music、桌面安装包也不能替代完整源码包。

![首次启动时选择游戏源码包](Docs/images/import.png)

## 触屏操作

![角色画面与触控面板](Docs/images/game.png)

| 想做什么 | 操作 |
| --- | --- |
| 走路、等待 | 推动八向摇杆，轻点中心等待。也可在 ☰ → 游戏操作 切换到方向键 |
| 查看远方 | 直触时双指平移、捏合缩放，点「居中」找回角色 |
| 减少误触 | 点地默认需要再点同一格。可在游戏操作里禁用点地移动 |
| 精确选目标 | 点「直触」切到全屏触控板，单指滑动移光标，轻点左键，双指轻点右键，上下滑动滚轮 |
| 使用快捷键 | 轻点技能图标施放，ABC 打开英文键盘，Esc 取消选取 |
| 腾出屏幕 | 轻点「隐藏」，在原位点「显示」恢复 |
| 导入附加内容 | ☰ → 系统设置，分别进入 DLC 或模组管理，选对应文件夹。只导入可信、合法取得的内容 |

## 按自己的习惯排布

打开 **☰ → 界面定制 → 自定义面板**。拖动按钮、摇杆、头像和生命条，轻点修改尺寸、颜色和透明度。快捷栏拖左侧 ≡ 移动整栏。所有变动可一起保存或取消，游戏中滑过按钮不会改动位置。

![面板编辑与保存工具栏](Docs/images/edit.png)

用「全部控件」找回隐藏或重叠的键。可为不同职业维护不同布局，在「我的面板」复制和切换。备份、迁移、错误报告和用户手册在「系统设置」中。截图为安卓模拟器画面，部分界面示例使用同版移植的本地测试配置。

## 版本范围

- 纯净 APK 不附带游戏文件、DLC、第三方模组或本机设计器模板。合法持有的游戏内容由玩家自行准备。请勿上传游戏资源、账号、存档或签名密钥到仓库。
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
