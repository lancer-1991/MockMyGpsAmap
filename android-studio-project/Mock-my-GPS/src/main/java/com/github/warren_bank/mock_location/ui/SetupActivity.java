package com.github.warren_bank.mock_location.ui;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.*;
import com.github.warren_bank.mock_location.ui.setup.SetupFlow;
import com.github.warren_bank.mock_location.ui.setup.SetupStatus;

/** Local first-run guide, 2026-10-29. All system authorizations remain user choices. */
public final class SetupActivity extends Activity {
    private static final int REQUEST_LOCATION = 81;
    private static final int TEAL = Color.rgb(8,127,116);
    private SetupFlow.Snapshot state;
    private boolean startAfterSetup;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        startAfterSetup = getIntent().getBooleanExtra("start_after_setup", false);
        setResult(RESULT_CANCELED);
    }

    @Override public void onResume() { super.onResume(); SetupStatus.syncRunningPreferences(this); render(); }

    private void render() {
        state = SetupStatus.read(this);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20),dp(16),dp(20),dp(24));
        root.setBackgroundColor(Color.WHITE);
        scroll.addView(root);
        text(root,"首次使用设置",25,TEAL);
        text(root,"按提示完成一次，日常就可以直接开始或停止。",15,Color.DKGRAY);
        row(root,1,"选择本软件为模拟定位应用",state.mockSelected);
        row(root,2,"允许精确位置权限",state.preciseLocation);
        row(root,3,"开启手机位置服务",state.locationEnabled);
        row(root,4,state.joystickEnabled ? "允许显示悬浮操纵杆" : "悬浮操纵杆：已关闭，无需授权",
            !state.joystickEnabled || state.overlayAllowed);

        CheckBox joystick = new CheckBox(this);
        joystick.setText("使用悬浮操纵杆（可选）");
        joystick.setTextSize(16);
        joystick.setChecked(state.joystickEnabled);
        root.addView(joystick);
        joystick.setOnCheckedChangeListener((button,checked) -> { SetupStatus.setJoystick(this,checked); render(); });

        String instruction,action;
        switch (state.next()) {
            case MOCK_APP:
                if (!developerOptionsEnabled()) {
                    instruction="先开启开发者选项：打开“关于手机”，通常在“版本号”或“软件版本”上连续点击 7 次。若有密码提示，请在手机上完成验证，再返回本页。";
                    action="打开关于手机";
                } else {
                    instruction="打开开发者选项，找到“选择模拟位置信息应用”，选择“模拟我的GPS·高德版”，然后返回本页。\n\n部分手机仍显示旧名称“定点定位实验室”，可选择这一项。";
                    action="打开开发者选项";
                }
                break;
            case PRECISE_LOCATION:
                instruction="允许本软件使用位置，并选择“精确位置”。如果已经拒绝且不再弹窗，请在应用权限页手动允许，然后返回。";
                action="设置位置权限";
                break;
            case LOCATION_SWITCH:
                instruction="打开手机的“位置服务”或“定位”总开关，然后返回本页。";
                action="打开位置服务设置";
                break;
            case OVERLAY:
                instruction="在悬浮窗权限列表找到“模拟我的GPS·高德版”（部分手机显示“定点定位实验室”），打开开关后返回。\n\n只想固定在一点，可以取消上面的“使用悬浮操纵杆”，无需授权悬浮窗。";
                action="设置悬浮窗权限";
                break;
            default:
                instruction="首次设置已完成，所选位置会自动记住。";
                action=startAfterSetup ? "完成并开始定位" : "完成设置，返回主页";
        }
        text(root,instruction,16,Color.rgb(55,71,79));
        Button next = button(action,true);
        root.addView(next,new LinearLayout.LayoutParams(-1,dp(60)));
        next.setOnClickListener(v -> advance());
        if(state.next()==SetupFlow.Step.MOCK_APP) {
            Button direct = button("我已开启，直接找模拟定位应用",false);
            root.addView(direct,new LinearLayout.LayoutParams(-1,-2));
            direct.setOnClickListener(v -> openSettings(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)));
        }
        Button back = button("暂不设置，返回主页",false);
        root.addView(back,new LinearLayout.LayoutParams(-1,-2));
        back.setOnClickListener(v -> finish());
        setContentView(scroll);
    }

    private void advance() {
        state = SetupStatus.read(this);
        switch(state.next()) {
            case MOCK_APP:
                openSettings(new Intent(developerOptionsEnabled() ? Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS : Settings.ACTION_DEVICE_INFO_SETTINGS));
                break;
            case PRECISE_LOCATION:
                boolean asked = getPreferences(MODE_PRIVATE).getBoolean("asked_location",false);
                if(asked && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
                    openSettings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
                } else {
                    getPreferences(MODE_PRIVATE).edit().putBoolean("asked_location",true).apply();
                    requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},REQUEST_LOCATION);
                }
                break;
            case LOCATION_SWITCH:
                openSettings(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                break;
            case OVERLAY:
                openSettings(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));
                break;
            case READY:
                setResult(RESULT_OK); finish(); break;
        }
    }

    private boolean developerOptionsEnabled() {
        try {return Settings.Global.getInt(getContentResolver(),Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,0)==1;}
        catch(RuntimeException unavailable){return false;}
    }
    private void openSettings(Intent intent) {
        try {startActivity(intent);}
        catch(ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(this,"此手机未提供直接入口，请在系统设置中完成本页提示",Toast.LENGTH_LONG).show();
            try {startActivity(new Intent(Settings.ACTION_SETTINGS));} catch(RuntimeException ignored) { }
        }
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants) {
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code==REQUEST_LOCATION)render();
    }
    private void row(LinearLayout root,int index,String label,boolean complete) {
        text(root,(complete?"✓ ":"○ ")+index+". "+label,17,complete?TEAL:Color.rgb(85,85,85));
    }
    private void text(LinearLayout root,String value,int size,int color) {
        TextView view=new TextView(this);view.setText(value);view.setTextSize(size);view.setTextColor(color);
        view.setPadding(0,dp(10),0,dp(10));view.setLineSpacing(dp(3),1);root.addView(view);
    }
    private Button button(String label,boolean primary) {
        Button view=new Button(this);view.setText(label);view.setAllCaps(false);view.setTextSize(16);
        view.setTextColor(primary?Color.WHITE:TEAL);
        view.setBackgroundTintList(ColorStateList.valueOf(primary?TEAL:Color.rgb(235,244,243)));return view;
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
