package org.tome.mobilelab;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashMap;

final class MenuLanguage {
    private static final String[] CODES={"auto","zh","en","ja"};
    private static final HashMap<String,String[]> WORDS=new HashMap<>();
    static {
        WORDS.put("选择源码包或 ZIP",new String[]{"Choose archive","アーカイブを選択"});
        WORDS.put("纯净版导入",new String[]{"Select the official t-engine4-src-1.7.6.tar.bz2 or a compatible resource ZIP. Do not extract it or select the GitHub source archive. Keep at least 1 GB free.","公式の t-engine4-src-1.7.6.tar.bz2 または対応する ZIP を解凍せずに選択してください。GitHub のソースは使えません。空き容量は 1 GB 以上必要です。"});
        WORDS.put("等待导入游戏资源",new String[]{"Waiting for game files","ゲームファイル待機中"});
        WORDS.put("导入游戏资源",new String[]{"Import game files","ゲームファイルのインポート"});
        WORDS.put("选择资源包 ZIP",new String[]{"Choose resource ZIP","リソース ZIP を選択"});
        WORDS.put("重新检查",new String[]{"Check again","再確認"});
        WORDS.put("退出",new String[]{"Exit","終了"});
        WORDS.put("正在检查游戏资源…",new String[]{"Checking game files…","ゲームファイルを確認中…"});
        WORDS.put("未找到系统文件选择器，请使用 tome4 目录。",new String[]{"File picker unavailable. Use the tome4 folder.","ファイル選択が使えません。tome4 フォルダーを使用してください。"});
        WORDS.put("资源说明",new String[]{"Choose the matching resource ZIP without extracting it. You can also put it in internal storage under tome4 and tap Check again. Do not select DLC here. Required file","対応する ZIP を解凍せず選択してください。DLC はここでは読み込めません。必要なファイル"});

        WORDS.put("目录",new String[]{"Contents","目次"});
        WORDS.put("手册目录",new String[]{"Guide contents","ガイドの目次"});
        WORDS.put("显示设置已保存",new String[]{"Display settings saved","表示設定を保存しました"});
        WORDS.put("游戏内下载 MOD · 触控指南",new String[]{"Mods and touch controls","MOD とタッチ操作"});
        WORDS.put("知道了，进入游戏",new String[]{"Start playing","ゲーム開始"});
        WORDS.put("首次提示",new String[]{
            "Tap ☰ → Settings → Menu language to change language. User guide is the first item in Settings.\n\nPlay switches between joystick and D-pad or direct touch and trackpad. Tap the same tile twice within 1.8 seconds to move.\n\nLayout → Edit panel lets you drag or edit controls. Tap Save to save. Tap Show to bring hidden buttons back.\n\nFind mods in Settings. Back up first, import trusted mods, then restart and check Addons.",
            "☰ → システム設定 → メニュー言語で変更できます。操作ガイドは設定の先頭です。\n\nゲーム操作で移動方式を選びます。同じマスを2回タップすると移動します。\n\nパネル編集でボタンを移動し、保存してください。"});
        WORDS.put("开",new String[]{"On","オン"});
        WORDS.put("关",new String[]{"Off","オフ"});
        WORDS.put("游戏操作",new String[]{"Play","ゲーム操作"});
        WORDS.put("常用指令",new String[]{"Commands","コマンド"});
        WORDS.put("角色与任务",new String[]{"Character & quests","キャラクターとクエスト"});
        WORDS.put("物品与装备",new String[]{"Items & equipment","アイテムと装備"});
        WORDS.put("探索与战斗",new String[]{"Exploration & combat","探索と戦闘"});
        WORDS.put("保存游戏",new String[]{"Save game","ゲームを保存"});
        WORDS.put("开发者工具",new String[]{"Developer tools","開発者ツール"});
        WORDS.put("移动与输入",new String[]{"Movement & input","移動と入力"});
        WORDS.put("碰敌普攻",new String[]{"Attack on bump","接触攻撃"});
        WORDS.put("切换为摇杆",new String[]{"Use joystick","スティックに切替"});
        WORDS.put("切换为方向键",new String[]{"Use D-pad","方向キーに切替"});
        WORDS.put("改用直接触屏",new String[]{"Use direct touch","タッチに切替"});
        WORDS.put("改用全屏触控板",new String[]{"Use full-screen trackpad","マウスに切替"});
        WORDS.put("直触点地移动",new String[]{"Tap to move","タップ移動"});
        WORDS.put("英文键盘",new String[]{"English keyboard","英語キーボード"});
        WORDS.put("系统输入法",new String[]{"System keyboard","システム入力"});
        WORDS.put("切换系统输入法",new String[]{"Switch system keyboard","入力方式の切替"});
        WORDS.put("确认 / Enter",new String[]{"Confirm / Enter","決定 / Enter"});
        WORDS.put("显示与隐藏",new String[]{"Visibility","表示設定"});
        WORDS.put("显示/隐藏快捷按键",new String[]{"Toggle shortcuts","ボタンの表示切替"});
        WORDS.put("隐藏方向键",new String[]{"Hide D-pad","方向キーを隠す"});
        WORDS.put("显示方向键",new String[]{"Show D-pad","方向キーを表示"});
        WORDS.put("隐藏移动摇杆",new String[]{"Hide joystick","スティックを隠す"});
        WORDS.put("显示移动摇杆",new String[]{"Show joystick","スティックを表示"});
        WORDS.put("隐藏数字技能栏",new String[]{"Hide skill bar","スキルバーを隠す"});
        WORDS.put("显示数字技能栏",new String[]{"Show skill bar","スキルバーを表示"});
        WORDS.put("隐藏独立鼠标键",new String[]{"Hide mouse buttons","マウスボタンを隠す"});
        WORDS.put("显示独立鼠标键",new String[]{"Show mouse buttons","マウスボタンを表示"});
        WORDS.put("网络",new String[]{"Network","ネットワーク"});
        WORDS.put("联网开关",new String[]{"Online mode","通信の切替"});
        WORDS.put("界面定制",new String[]{"Layout","画面のカスタマイズ"});
        WORDS.put("面板与按键",new String[]{"Panels & buttons","パネルとボタン"});
        WORDS.put("自定义面板",new String[]{"Edit panel","パネル編集"});
        WORDS.put("调整头像与等级、按键、摇杆、光标和布局",new String[]{"Adjust portrait, level, buttons, joystick, cursor and layout","アイコン、レベル、ボタン、スティック、カーソルの配置"});
        WORDS.put("我的面板  /  ",new String[]{"My panels  /  ","マイパネル / "});
        WORDS.put("切换、新建、复制、重命名或删除面板",new String[]{"Switch, create, copy, rename or delete panels","パネルの切替・新規作成・複製・名前変更・削除"});
        WORDS.put("屏幕与视角",new String[]{"Display & camera","画面と視点"});
        WORDS.put("分辨率与显示",new String[]{"Resolution & display","解像度と表示"});
        WORDS.put("设置画面宽高和游戏界面大小",new String[]{"Set width, height and game UI scale","画面サイズと UI 倍率"});
        WORDS.put("双指视角",new String[]{"Two-finger gestures","2本指の操作"});
        WORDS.put("调整缩放灵敏度和触发阈值",new String[]{"Adjust zoom sensitivity and threshold","感度としきい値の調整"});
        WORDS.put("系统设置",new String[]{"Settings","システム設定"});
        WORDS.put("用户手册",new String[]{"User guide","操作ガイド"});
        WORDS.put("资料片与模组",new String[]{"DLC & mods","DLC と MOD"});
        WORDS.put("DLC 导入与管理",new String[]{"Import and manage DLC","DLC の管理"});
        WORDS.put("模组导入与管理",new String[]{"Import and manage mods","MOD の管理"});
        WORDS.put("在线模组 · 搜索与下载",new String[]{"Find and download mods","MOD の検索とダウンロード"});
        WORDS.put("账号与联机",new String[]{"Accounts & online play","アカウントと通信"});
        WORDS.put("游戏联机 · 登录、聊天与角色表",new String[]{"Sign in, chat and character sheet","ログイン、チャット、キャラクター"});
        WORDS.put("官网账号 · 登录与管理",new String[]{"Manage website account","公式アカウント管理"});
        WORDS.put("数据与诊断",new String[]{"Data & diagnostics","データと診断"});
        WORDS.put("备份迁移",new String[]{"Back up and transfer","バックアップと移行"});
        WORDS.put("权限与存放位置",new String[]{"Permissions & storage","権限と保存先"});
        WORDS.put("错误报告 · 查看与导出",new String[]{"View and export error reports","エラーの確認と出力"});
        WORDS.put("单击移动",new String[]{"Single tap","1回で移動"});
        WORDS.put("再点同一格确认（推荐）",new String[]{"Tap the same tile twice (recommended)","同じマスを再タップ（推奨）"});
        WORDS.put("禁止点地移动",new String[]{"Disable tap to move","タップ移動を無効化"});
        WORDS.put("直触点地移动 · ",new String[]{"Tap to move · ","タップ移動 · "});
        WORDS.put("二次确认光圈",new String[]{"Confirmation ring","確認リング"});
        WORDS.put("取消",new String[]{"Cancel","キャンセル"});
        WORDS.put("关闭",new String[]{"Close","閉じる"});
        WORDS.put("直触地图时，两指同向移动会锁定平移。要缩放，请抬手后重新捏合或分开。阈值越大，越不容易误触。",new String[]{"Moving two fingers together locks panning. Lift both fingers before pinching to zoom. A higher threshold reduces accidental zoom.","2本指を同じ方向に動かすと視点が移動します。ズームするには指を離してからピンチしてください。"});
        WORDS.put("缩放灵敏度",new String[]{"Zoom sensitivity","ズーム感度"});
        WORDS.put("触发阈值",new String[]{"Threshold","しきい値"});
        WORDS.put("只影响当前面板。游戏列表和全屏触控板仍用双指上下滑动滚动。",new String[]{"Only affects this panel. Swipe vertically with two fingers to scroll lists or use the trackpad wheel.","現在のパネルのみ。リストとマウスモードでは2本指でスクロールします。"});
        WORDS.put("应用",new String[]{"Apply","適用"});
        WORDS.put("恢复默认",new String[]{"Reset","初期値に戻す"});
        WORDS.put("返回",new String[]{"Back","戻る"});
        WORDS.put("角色属性",new String[]{"Character sheet","能力値"});
        WORDS.put("升级",new String[]{"Level up","レベルアップ"});
        WORDS.put("技能",new String[]{"Talents","スキル"});
        WORDS.put("任务日志",new String[]{"Quest log","クエスト"});
        WORDS.put("背包",new String[]{"Inventory","所持品"});
        WORDS.put("拾取",new String[]{"Pick up","拾う"});
        WORDS.put("使用",new String[]{"Use","使う"});
        WORDS.put("穿戴",new String[]{"Equip","装備"});
        WORDS.put("卸下",new String[]{"Unequip","外す"});
        WORDS.put("丢弃",new String[]{"Drop","捨てる"});
        WORDS.put("切换武器",new String[]{"Switch weapons","武器切替"});
        WORDS.put("自动探索",new String[]{"Auto-explore","自動探索"});
        WORDS.put("休息",new String[]{"Rest","休息"});
        WORDS.put("等待一回合",new String[]{"Wait one turn","1ターン待機"});
        WORDS.put("上下楼梯",new String[]{"Use stairs","階段"});
        WORDS.put("查看",new String[]{"Look around","調べる"});
        WORDS.put("地图",new String[]{"Map","マップ"});
        WORDS.put("居中",new String[]{"Center camera","視点を戻す"});
        WORDS.put("战术显示",new String[]{"Tactical display","戦術表示"});
        WORDS.put("菜单语言",new String[]{"Menu language","メニュー言語"});
        WORDS.put("跟随系统",new String[]{"System default","システムに従う"});

    }
    private final Context context;
    private final SharedPreferences prefs;
    private final int selected, column;

    MenuLanguage(Context context){
        this.context=context;
        prefs=context.getSharedPreferences("android_menu",Context.MODE_PRIVATE);
        String code=prefs.getString("language","auto");
        int index=0;
        for(int i=1;i<CODES.length;i++)if(CODES[i].equals(code))index=i;
        selected=index;
        if(index==0)code=context.getResources().getConfiguration().getLocales().get(0).getLanguage();
        column="zh".equals(code)?-1:"ja".equals(code)?1:0;
    }
    int column(){return column;}
    boolean chinese(){return column<0;}
    String guideResource(){
        return column<0?"controls":column==1?"controls_ja":"controls_en";
    }
    static String[] lookup(String key){return WORDS.get(key);}
    String text(String key){
        String[] pair=WORDS.get(key);if(pair==null)pair=Deep.lookup(key);
        return column<0||pair==null?key:pair[column];
    }
    void choose(Runnable refresh){
        String[] labels={text("跟随系统"),"简体中文","English","日本語"};
        new AlertDialog.Builder(context).setTitle(text("菜单语言"))
            .setSingleChoiceItems(labels,selected,(dialog,index)->{
                prefs.edit().putString("language",CODES[index]).apply();
                Deep.init(context);
                dialog.dismiss();
                refresh.run();
            }).setNegativeButton(text("取消"),(d,n)->refresh.run()).show();
    }
}
