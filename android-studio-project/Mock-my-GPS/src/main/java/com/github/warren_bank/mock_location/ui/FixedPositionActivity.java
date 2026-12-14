package com.github.warren_bank.mock_location.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.TextView;
import android.widget.Toast;
import com.github.warren_bank.mock_location.R;
import com.github.warren_bank.mock_location.data_model.BookmarkItem;
import com.github.warren_bank.mock_location.data_model.LocPoint;
import com.github.warren_bank.mock_location.data_model.SharedPrefs;
import com.github.warren_bank.mock_location.service.LocationService;
import com.github.warren_bank.mock_location.ui.interfaces.RuntimePermissionsListener;
import com.github.warren_bank.mock_location.ui.setup.SetupFlow;
import com.github.warren_bank.mock_location.ui.setup.SetupStatus;

/** Fixed-position UI adapted from upstream; local AMap/setup changes, 2026-10-29. */
public class FixedPositionActivity extends Activity implements RuntimePermissionsListener {
    private static final String DRAFT_POINT = "amap_pending_fixed_point";
    private final SetupFlow setupFlow = new SetupFlow();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LocPoint originalLoc;
    private TextView label, input, setupSummary, runStatus;
    private Button toggle, update, setup;
    private CheckBox joystick;
    private boolean bindingJoystick, commandBusy;
    private final Runnable refresh = new Runnable() {
        @Override public void run() { refreshControls(); handler.postDelayed(this,1000); }
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_fixed_position);
        originalLoc = SharedPrefs.getTripOrigin(this);
        label = findViewById(R.id.label_fixed_position);
        input = findViewById(R.id.input_fixed_position);
        toggle = findViewById(R.id.button_toggle_state);
        update = findViewById(R.id.button_update);
        setup = findViewById(R.id.button_first_setup);
        setupSummary = findViewById(R.id.setup_summary);
        runStatus = findViewById(R.id.location_run_status);
        joystick = findViewById(R.id.checkbox_joystick);

        SharedPreferences prefs = SharedPrefs.getSharedPreferences(this);
        // Default new installs to fixed positioning, preserving existing configured users.
        if (!prefs.getBoolean("first_setup_defaults_v1",false)) {
            SharedPreferences.Editor editor=prefs.edit();
            String joystickKey=getString(R.string.pref_fixed_joystick_enabled);
            if (!prefs.contains(joystickKey))
                editor.putBoolean(joystickKey,prefs.contains(getString(R.string.pref_trip_origin_lat)));
            editor.putBoolean("first_setup_defaults_v1",true).commit();
        }
        String initial=prefs.getString(DRAFT_POINT,null);
        if(initial==null && prefs.contains(getString(R.string.pref_trip_origin_lat))) initial=originalLoc.toString();
        if(saved!=null)initial=saved.getString(DRAFT_POINT,initial);
        input.setText(initial==null?"":initial);
        input.addTextChangedListener(new TextWatcher() {
            public void afterTextChanged(Editable value){label.setVisibility(View.GONE);refreshControls();}
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
        });
        findViewById(R.id.button_amap_picker).setOnClickListener(v -> openMap());
        findViewById(R.id.button_joystick_settings).setOnClickListener(v ->
            startActivity(new Intent(this,PreferencesActivity.class)));
        setup.setOnClickListener(v -> {setupFlow.cancel();parent().openFirstSetup(false);});
        toggle.setOnClickListener(v -> {
            if(commandBusy)return;
            if(LocationService.isStarted()) {
                setupFlow.cancel();
                try {LocationService.doStop(this,true);afterCommand();}
                catch(RuntimeException error){toast("停止失败，请重新尝试");}
            } else beginStart();
        });
        update.setOnClickListener(v -> {if(!commandBusy && LocationService.isStarted())beginStart();});
        joystick.setOnCheckedChangeListener((button,checked) -> {
            if(bindingJoystick)return;
            SetupStatus.setJoystick(this,checked);
            refreshControls();
            if(checked && !SetupStatus.read(this).overlayAllowed) {
                setupFlow.cancel();parent().openFirstSetup(false);
            }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        SetupStatus.syncRunningPreferences(this);
        refreshControls();
        handler.removeCallbacks(refresh);handler.postDelayed(refresh,1000);
        try {
            BookmarkItem item=SharedPrefs.getBookmarkItem(this,validatedPoint());
            if(item!=null){label.setText(item.title);label.setVisibility(View.VISIBLE);}
        } catch(RuntimeException ignored) { }
    }
    @Override protected void onPause() {
        saveDraft();handler.removeCallbacks(refresh);super.onPause();
    }
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle out) {
        out.putString(DRAFT_POINT,input.getText().toString());super.onSaveInstanceState(out);
    }

    private AospMainActivity parent(){return (AospMainActivity)getParent();}
    private void openMap(){setupFlow.cancel();parent().openMapPicker(input.getText().toString());}
    private void saveDraft(){SharedPrefs.getSharedPreferences(this).edit().putString(DRAFT_POINT,input.getText().toString()).apply();}
    private LocPoint validatedPoint() {
        LocPoint point=new LocPoint(input.getText().toString());
        if(!Double.isFinite(point.getLatitude()) || Math.abs(point.getLatitude())>90 ||
           !Double.isFinite(point.getLongitude()) || Math.abs(point.getLongitude())>180)
            throw new IllegalArgumentException("Invalid coordinate");
        return point;
    }
    private void beginStart() {
        setupFlow.cancel();
        try {validatedPoint();}
        catch(RuntimeException invalid){toast("请先在地图上选一个位置");openMap();return;}
        if(setupFlow.requestStart(SetupStatus.read(this)))startAtCurrentPoint();
        else parent().openFirstSetup(true);
    }
    public void onSetupFinished(boolean confirmed) {
        boolean requested=setupFlow.isStartPending();
        if(setupFlow.finishSetup(confirmed,SetupStatus.read(this)))startAtCurrentPoint();
        else if(confirmed)toast("设置已完成，可以点击开始定位");
        else if(requested && !LocationService.isStarted())toast("设置未完成，定位尚未启动");
        SetupStatus.syncRunningPreferences(this);refreshControls();
    }
    private void startAtCurrentPoint() {
        if(!SetupStatus.read(this).ready()){toast("设置发生变化，请重新检查首次设置");refreshControls();return;}
        try {
            LocPoint point=validatedPoint();
            LocationService.doStart(this,true,point,null,0);
            SharedPrefs.putTripOrigin(this,point);originalLoc=point;saveDraft();afterCommand();
        } catch(RuntimeException failure){toast("未能启动，请检查首次设置后重试");}
    }
    private void afterCommand() {
        commandBusy=true;refreshControls();
        handler.postDelayed(() -> {commandBusy=false;refreshControls();},400);
    }
    private static void setText(TextView view,String text) {
        if(!text.contentEquals(view.getText()))view.setText(text);
    }
    private void refreshControls() {
        if(toggle==null)return;
        boolean running=LocationService.isStarted();
        SetupFlow.Snapshot state=SetupStatus.read(this);
        setText(toggle,running?"停止定位":"开始定位");toggle.setEnabled(!commandBusy);
        boolean changed=false;
        try {changed=!originalLoc.equals(validatedPoint(),1e-8);} catch(RuntimeException ignored) { }
        update.setVisibility(running && changed?View.VISIBLE:View.GONE);update.setEnabled(!commandBusy);
        setText(runStatus,running?"运行中 · 模拟所选位置":"已停止");
        runStatus.setTextColor(running?Color.rgb(8,127,116):Color.DKGRAY);
        setText(setupSummary,state.ready()?"✓ 首次设置已完成":"首次设置还有步骤未完成");
        setText(setup,state.ready()?"查看设置状态":"完成首次设置");
        bindingJoystick=true;joystick.setChecked(state.joystickEnabled);bindingJoystick=false;
    }
    public void applyMapPoint(double latitude,double longitude) {
        if(!Double.isFinite(latitude) || Math.abs(latitude)>90 || !Double.isFinite(longitude) || Math.abs(longitude)>180)return;
        input.setText(String.format(java.util.Locale.US,"%.7f, %.7f",latitude,longitude));
        saveDraft();refreshControls();
        toast(LocationService.isStarted()?"选点已回填，点击应用新位置":"选点已记住，点击开始定位");
    }
    @Override public void doStart(){beginStart();}
    private void toast(String value){Toast.makeText(this,value,Toast.LENGTH_LONG).show();}
}
