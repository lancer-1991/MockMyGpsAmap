package com.locationlab.fixedpoint;

import android.Manifest;
import com.github.warren_bank.mock_location.R;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.location.*;
import android.net.Uri;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.*;
import com.amap.api.maps.*;
import com.amap.api.maps.model.*;
import com.amap.apis.utils.core.api.AMapUtilCoreApi;
import org.json.JSONObject;
import java.util.Locale;

public final class MapPickerActivity extends Activity {
    private static final int LOCATION_PERMISSION=71, TEAL=Color.rgb(8,127,116);
    private static final String POLICY="https://lbs.amap.com/pages/privacy/";
    private static final String CONSENT = "amap_privacy_accepted_v2";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private FrameLayout mapFrame;
    private TextView hint,coordinates;
    private Button confirm;
    private Button search;
    private PlaceSearchDialog searchDialog;
    private String lastQuery = "";
    private String placeTitle = "";
    private MapView mapView;
    private AMap map;
    private AmapCoordinates conversion;
    private MockEngine.Point selectedGps;
    private boolean chosen,loaded,conversionReady,resumed,destroyed;
    private double mapLatitude=39.908823,mapLongitude=116.397470;
    private double initialGpsLatitude=Double.NaN,initialGpsLongitude=Double.NaN;
    private float zoom=5;
    private boolean restoreMapPoint;
    private Bundle restored;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);restored=saved;
        if(saved!=null) {
            mapLatitude=saved.getDouble("picker.mapLatitude",39.908823);mapLongitude=saved.getDouble("picker.mapLongitude",116.397470);
            zoom=saved.getFloat("picker.zoom",5);chosen=saved.getBoolean("picker.chosen",false);restoreMapPoint=true;
            lastQuery = saved.getString("picker.query", "");
            placeTitle = saved.getString("picker.placeTitle", "");
        } else if(getIntent().getBooleanExtra("hasPoint",false)) {
            try {
                MockEngine.Point point=new MockEngine.Point(getIntent().getDoubleExtra("latitude",Double.NaN),getIntent().getDoubleExtra("longitude",Double.NaN),8);
                initialGpsLatitude=point.latitude;initialGpsLongitude=point.longitude;chosen=true;zoom=16;
            } catch(Exception ignored) { }
        } else {
            Location last=latestSystemLocation();
            if(last!=null) {initialGpsLatitude=last.getLatitude();initialGpsLongitude=last.getLongitude();zoom=15;}
        }
        createLayout();
        if(getPreferences(MODE_PRIVATE).getBoolean(CONSENT,false)) initializeMap();
        else showMapConsent();
    }

    private void createLayout() {
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(Color.WHITE);
        root.setFitsSystemWindows(true);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(8),dp(4),dp(12),dp(4));
        Button back=button("返回",false);back.setOnClickListener(v->finish());header.addView(back,new LinearLayout.LayoutParams(dp(72),dp(52)));
        setTitle("高德地图选点");
        search = button("搜索地名或地址", false);
        search.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        search.setSingleLine(true);
        search.setEllipsize(android.text.TextUtils.TruncateAt.END);
        search.setCompoundDrawablesRelativeWithIntrinsicBounds(android.R.drawable.ic_menu_search, 0, 0, 0);
        search.setCompoundDrawableTintList(ColorStateList.valueOf(TEAL));
        search.setCompoundDrawablePadding(dp(8));
        search.setEnabled(false);
        search.setOnClickListener(v -> openSearch());
        LinearLayout.LayoutParams searchLayout = new LinearLayout.LayoutParams(0, dp(52), 1);
        searchLayout.leftMargin = dp(6);
        header.addView(search, searchLayout);
        root.addView(header);
        mapFrame=new FrameLayout(this);mapFrame.setBackgroundColor(Color.rgb(234,241,237));root.addView(mapFrame,new LinearLayout.LayoutParams(-1,0,1));
        coordinates=new TextView(this);coordinates.setText("地图会自动将选点转换为系统坐标");coordinates.setTextColor(TEAL);coordinates.setTextSize(13);coordinates.setLineSpacing(dp(3),1);
        coordinates.setPadding(dp(14),dp(10),dp(14),dp(10));
        GradientDrawable bg=new GradientDrawable();bg.setColor(Color.WHITE);bg.setCornerRadius(dp(14));coordinates.setBackground(bg);
        FrameLayout.LayoutParams coordinateLayout=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);coordinateLayout.setMargins(dp(12),dp(12),dp(12),0);mapFrame.addView(coordinates,coordinateLayout);
        LinearLayout bottom=new LinearLayout(this);bottom.setOrientation(LinearLayout.VERTICAL);bottom.setPadding(dp(16),dp(10),dp(16),dp(14));
        hint=new TextView(this);hint.setText("正在准备高德地图…");hint.setTextColor(Color.rgb(91,109,122));hint.setTextSize(12);hint.setPadding(0,0,0,dp(8));bottom.addView(hint);
        LinearLayout row=new LinearLayout(this);
        Button system=button("系统位置",false);system.setOnClickListener(v->centerOnSystem());row.addView(system,new LinearLayout.LayoutParams(0,dp(52),1));
        confirm=button("使用这个位置",true);confirm.setEnabled(false);
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,dp(52),1.35f);cp.leftMargin=dp(10);row.addView(confirm,cp);
        confirm.setOnClickListener(v->{
            if(!chosen || !loaded || !conversionReady || selectedGps==null)return;
            setResult(RESULT_OK,new Intent().putExtra("latitude",selectedGps.latitude).putExtra("longitude",selectedGps.longitude));finish();
        });
        bottom.addView(row);root.addView(bottom);setContentView(root);
    }

    private void showMapConsent() {
        hint.setText("请先选择是否启用高德地图服务");
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("高德地图服务说明")
            .setMessage("高德地图和搜索服务需要联网加载地图并验证应用。点击搜索时，会将输入的地名或地址发给高德查询。详情见《高德开放平台隐私权政策》。\n\n你也可以返回主界面手动输入坐标。")
            .setPositiveButton("同意并加载地图",(d,w)->{getPreferences(MODE_PRIVATE).edit().putBoolean(CONSENT,true).apply();initializeMap();})
            .setNegativeButton("暂不使用",(d,w)->finish()).setNeutralButton("查看政策",null).setCancelable(false).create();
        dialog.show();dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(POLICY)));}catch(ActivityNotFoundException error){toast("可在浏览器打开："+POLICY);}});
    }

    private void initializeMap() {
        if(destroyed || mapView!=null)return;
        try {
            MapsInitializer.updatePrivacyShow(this,true,true);
            MapsInitializer.updatePrivacyAgree(this,true);
            AMapUtilCoreApi.setCollectInfoEnable(false);
            MapsInitializer.setProtocol(MapsInitializer.HTTPS);
            MapsInitializer.initialize(getApplicationContext());
            mapView=new MapView(this);mapFrame.addView(mapView,0,new FrameLayout.LayoutParams(-1,-1));mapView.onCreate(restored);
            if(resumed)mapView.onResume();
            map=mapView.getMap();conversion=new AmapCoordinates(getApplicationContext());
            map.getUiSettings().setRotateGesturesEnabled(false);map.getUiSettings().setTiltGesturesEnabled(false);
            map.getUiSettings().setScaleControlsEnabled(true);map.getUiSettings().setZoomControlsEnabled(true);
            ImageView pin=new ImageView(this);pin.setImageResource(R.drawable.map_pin);pin.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(dp(32),dp(42),Gravity.CENTER);pin.setTranslationY(-dp(21));mapFrame.addView(pin,pp);coordinates.bringToFront();
            LatLng target=new LatLng(mapLatitude,mapLongitude);
            if(!restoreMapPoint && Double.isFinite(initialGpsLatitude))target=conversion.toMap(new MockEngine.Point(initialGpsLatitude,initialGpsLongitude,8));
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(target,zoom));
            map.setOnMapTouchListener(event->{if(event.getActionMasked()==MotionEvent.ACTION_MOVE){chosen=true;confirm.setEnabled(false);}});
            map.setOnMapClickListener(point->{chosen=true;map.moveCamera(CameraUpdateFactory.newLatLng(point));updateSelection(point);});
            map.setOnCameraChangeListener(new AMap.OnCameraChangeListener(){
                public void onCameraChange(CameraPosition camera){confirm.setEnabled(false);}
                public void onCameraChangeFinish(CameraPosition camera){zoom=camera.zoom;updateSelection(camera.target);}
            });
            map.setOnMapLoadedListener(()->{
                if(destroyed)return;loaded=true;
                try {
                    double maxError=conversion.verify();conversionReady=true;
                    Log.i("LocationLabMap","AMAP_COORD_SELF_TEST_PASS cases=4 max_round_trip_m="+maxError);
                    JSONObject check=new JSONObject();check.put("cases",4);check.put("maximumRoundTripMeters",maxError);check.put("sdk",MapsInitializer.getVersion());
                    Journal.event(this,"map_sdk_coordinate_check",check);
                    updateSelection(map.getCameraPosition().target);
                    search.setEnabled(true);
                    if (restored != null && restored.getBoolean("picker.searchOpen")) openSearch();
                } catch(Exception error){showMapError(error);}
            });
            hint.setText("高德地图加载中，请保持联网");
            handler.postDelayed(()->{if(!destroyed && !loaded)hint.setText("地图加载较慢，请检查网络及 Android Key 的包名、签名绑定");},25000);
        } catch(Exception | LinkageError error){showMapError(error);}
    }

    private void openSearch() {
        if (searchDialog != null || isFinishing() || destroyed) return;
        searchDialog = new PlaceSearchDialog(this, lastQuery, place -> {
            LatLng target = new LatLng(place.latitude, place.longitude);
            map.stopAnimation();
            chosen = true;
            confirm.setEnabled(false);
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(target, 17));
            updateSelection(target);
            placeTitle = place.title;
            search.setText(placeTitle);
        });
        searchDialog.setOnDismissListener(dialog -> {
            lastQuery = searchDialog.keyword();
            searchDialog = null;
        });
        searchDialog.show();
    }

    private void updateSelection(LatLng point) {
        if(destroyed)return;
        if (Math.abs(mapLatitude - point.latitude) > 0.00002 ||
                Math.abs(mapLongitude - point.longitude) > 0.00002) {
            placeTitle = "";
        }
        search.setText(placeTitle.isEmpty() ? "搜索地名或地址" : placeTitle);
        mapLatitude=point.latitude;mapLongitude=point.longitude;
        if(!loaded || !conversionReady)return;
        try {
            CoordinateSolver.Result value=conversion.toGps(point);selectedGps=value.gps;
            coordinates.setText(String.format(Locale.US,"高德 GCJ-02：%.7f, %.7f\n系统 WGS84：%.7f, %.7f",point.longitude,point.latitude,value.gps.longitude,value.gps.latitude));
            confirm.setEnabled(chosen);
            hint.setText(chosen?"确认后回填坐标，返回后点击启动或更新":"拖动地图或点击选点，再确认使用这个位置");
            if(chosen)Log.i("LocationLabMap","AMAP_SELECTION_READY iterations="+value.iterations+" residual_m="+value.residualMeters);
        } catch(Exception failure){selectedGps=null;confirm.setEnabled(false);hint.setText("坐标转换失败，请重新选点");Log.w("LocationLabMap","Coordinate conversion failed: "+failure.getClass().getSimpleName());}
    }

    private void showMapError(Throwable error) {
        confirm.setEnabled(false);hint.setText("地图初始化失败，请检查网络或重试");Log.e("LocationLabMap","Map initialization failed",error);
    }
    private Location latestSystemLocation() {
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)return null;
        Location best=null;
        try{LocationManager manager=getSystemService(LocationManager.class);for(String p:manager.getAllProviders()){Location v=manager.getLastKnownLocation(p);if(v!=null&&(best==null||v.getElapsedRealtimeNanos()>best.getElapsedRealtimeNanos()))best=v;}}catch(Exception ignored){}
        return best;
    }
    private void centerOnSystem() {
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},LOCATION_PERMISSION);return;}
        if(map==null || !loaded){toast("请先完成高德地图加载");return;}
        Location value=latestSystemLocation();if(value==null){toast("暂无系统位置，请先获取一次位置");return;}
        try {
            chosen=true;LatLng point=conversion.toMap(new MockEngine.Point(value.getLatitude(),value.getLongitude(),8));
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(point,16));updateSelection(point);
            long age=Math.max(0,(SystemClock.elapsedRealtimeNanos()-value.getElapsedRealtimeNanos())/1_000_000_000L);
            toast("使用 "+age+" 秒前的系统位置"+(value.isMock()?"（模拟位置）":""));
        }catch(Exception invalid){toast("系统位置转换失败，请重新选点");}
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){super.onRequestPermissionsResult(code,permissions,grants);if(code==LOCATION_PERMISSION){if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED)centerOnSystem();else toast("仍可手动拖动地图选点");}}
    @Override public void onSaveInstanceState(Bundle out) {
        out.putDouble("picker.mapLatitude", mapLatitude);
        out.putDouble("picker.mapLongitude", mapLongitude);
        out.putFloat("picker.zoom", zoom);
        out.putBoolean("picker.chosen", chosen);
        out.putString("picker.placeTitle", placeTitle);
        out.putBoolean("picker.searchOpen", searchDialog != null && searchDialog.isShowing());
        out.putString("picker.query", searchDialog == null ? lastQuery : searchDialog.keyword());
        if (mapView != null) mapView.onSaveInstanceState(out);
        super.onSaveInstanceState(out);
    }
    @Override public void onResume(){super.onResume();resumed=true;if(mapView!=null)mapView.onResume();}
    @Override public void onPause(){resumed=false;if(mapView!=null)mapView.onPause();super.onPause();}
    @Override public void onLowMemory(){super.onLowMemory();if(mapView!=null)mapView.onLowMemory();}
    @Override public void onDestroy() {
        destroyed = true;
        if (searchDialog != null) searchDialog.dismiss();
        handler.removeCallbacksAndMessages(null);
        if (mapView != null) mapView.onDestroy();
        super.onDestroy();
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private Button button(String label,boolean primary){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(15);b.setTextColor(primary?Color.WHITE:TEAL);b.setBackgroundTintList(ColorStateList.valueOf(primary?TEAL:Color.rgb(234,244,242)));return b;}
    private void toast(String value){Toast.makeText(this,value,Toast.LENGTH_LONG).show();}
}
