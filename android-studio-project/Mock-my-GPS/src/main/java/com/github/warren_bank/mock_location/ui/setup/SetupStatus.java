package com.github.warren_bank.mock_location.ui.setup;

import android.Manifest;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.os.Process;
import android.provider.Settings;
import com.github.warren_bank.mock_location.data_model.SharedPrefs;
import com.github.warren_bank.mock_location.service.LocationService;

/** Reads system authorization; never grants privileges or changes system settings. */
public final class SetupStatus {
    public static SetupFlow.Snapshot read(Context context) {
        boolean mock = false, enabled = false;
        try {
            AppOpsManager ops = (AppOpsManager)context.getSystemService(Context.APP_OPS_SERVICE);
            mock = ops != null && ops.unsafeCheckOpNoThrow("android:mock_location", Process.myUid(),
                context.getPackageName()) == AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException ignored) { }
        try {
            LocationManager manager = (LocationManager)context.getSystemService(Context.LOCATION_SERVICE);
            enabled = manager != null && manager.isLocationEnabled();
        } catch (RuntimeException ignored) { }
        return new SetupFlow.Snapshot(mock,
            context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED,
            enabled, SharedPrefs.getFixedJoystickEnabled(context), Settings.canDrawOverlays(context));
    }

    public static void setJoystick(Context context, boolean enabled) {
        SharedPrefs.putFixedJoystickEnabled(context, enabled);
        syncRunningPreferences(context);
    }

    public static void syncRunningPreferences(Context context) {
        if (LocationService.isStarted()) LocationService.doSharedPrefsChange(context, true);
    }
}
