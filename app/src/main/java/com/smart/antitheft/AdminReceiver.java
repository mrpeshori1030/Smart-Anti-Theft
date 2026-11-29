package com.smart.antitheft;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.UserManager;
import android.widget.Toast;

public class AdminReceiver extends DeviceAdminReceiver {
    @Override
    public void onEnabled(Context context, Intent intent) {
        applyEnterpriseLocks(context);
        Toast.makeText(context, "EMI & Anti-Theft Shield 100% ACTIVE", Toast.LENGTH_LONG).show();
    }

    @Override
    public void onProfileProvisioningComplete(Context context, Intent intent) {
        applyEnterpriseLocks(context);
        Intent launch = new Intent(context, MainActivity.class);
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(launch);
    }

    public static void applyEnterpriseLocks(Context context) {
        DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(context, AdminReceiver.class);
        if (dpm != null && dpm.isDeviceOwnerApp(context.getPackageName())) {
            try {
                dpm.addUserRestriction(admin, UserManager.DISALLOW_FACTORY_RESET);
                dpm.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT);
                dpm.addUserRestriction(admin, UserManager.DISALLOW_USB_FILE_TRANSFER);
                dpm.addUserRestriction(admin, UserManager.DISALLOW_MOUNT_PHYSICAL_MEDIA);
                dpm.addUserRestriction(admin, UserManager.DISALLOW_ADD_USER);
                dpm.setUninstallBlocked(admin, context.getPackageName(), true);
            } catch (Exception ignored) {}
        }
    }

    @Override
    public CharSequence onDisableRequested(Context context, Intent intent) {
        return "SECURITY ALERT: Protected by Smart Anti-Theft Pro!";
    }
}
