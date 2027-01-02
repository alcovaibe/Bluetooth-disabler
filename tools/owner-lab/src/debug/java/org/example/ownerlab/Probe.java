package org.example.ownerlab;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.os.UserHandle;

public final class Probe extends Instrumentation {
    private String phase;
    private String marker;

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        phase = args.getString("phase");
        marker = args.getString("marker");
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            runProbe();
            result.putString("verified", phase);
            finish(Activity.RESULT_OK, result);
        } catch (RuntimeException error) {
            result.putString("failure", error.getClass().getSimpleName());
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private static void require(boolean value) {
        if (!value) throw new IllegalStateException();
    }

    private void runProbe() {
        Context context = getTargetContext();
        String pkg = context.getPackageName();
        require("org.example.ownerlab".equals(pkg));
        require((context.getApplicationInfo().flags & ApplicationInfo.FLAG_TEST_ONLY) != 0);
        require(Build.HARDWARE.startsWith("ranchu") || Build.HARDWARE.startsWith("goldfish"));
        require(Process.myUserHandle().equals(UserHandle.getUserHandleForUid(0)));
        require(marker != null && marker.matches("[a-f0-9]{32}"));
        DevicePolicyManager dpm = context.getSystemService(DevicePolicyManager.class);
        ComponentName admin = new ComponentName(context, Admin.class);
        SharedPreferences state = context.getSharedPreferences("probe", Context.MODE_PRIVATE);
        if ("verify".equals(phase)) {
            require(marker.equals(state.getString("attempt", null)));
            require(!dpm.isDeviceOwnerApp(pkg));
            require(!dpm.isAdminActive(admin));
            return;
        }
        require("clear-once".equals(phase));
        require(!state.contains("attempt"));
        require(dpm.isDeviceOwnerApp(pkg) && dpm.isAdminActive(admin));
        require(state.edit().putString("attempt", marker).commit());
        require(dpm.isDeviceOwnerApp(pkg) && dpm.isAdminActive(admin));
        dpm.clearDeviceOwnerApp(pkg);
    }
}
