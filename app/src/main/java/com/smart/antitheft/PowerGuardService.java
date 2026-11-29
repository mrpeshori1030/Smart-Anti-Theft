package com.smart.antitheft;

import android.accessibilityservice.AccessibilityService;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

public class PowerGuardService extends AccessibilityService {

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        SharedPreferences prefs = getSharedPreferences("SmartAntiTheftPrefs", MODE_PRIVATE);
        if (!prefs.getBoolean("lifetime_active", false)) return;

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;

        if (isBlockedActionOnScreen(root)) {
            performGlobalAction(GLOBAL_ACTION_BACK);
            performGlobalAction(GLOBAL_ACTION_HOME);

            DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
            ComponentName admin = new ComponentName(this, AdminReceiver.class);
            if (dpm != null && dpm.isAdminActive(admin)) {
                dpm.lockNow();
            }

            Intent lockIntent = new Intent(this, MainActivity.class);
            lockIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            lockIntent.putExtra("FORCE_PIN_LOCK", true);
            startActivity(lockIntent);
        }
    }

    private boolean isBlockedActionOnScreen(AccessibilityNodeInfo node) {
        if (node == null) return false;
        if (node.getText() != null) {
            String txt = node.getText().toString().toLowerCase();
            if (txt.contains("power off") || txt.contains("restart") || txt.contains("reboot")
                    || txt.contains("shut down") || txt.contains("airplane mode") || txt.contains("flight mode")
                    || txt.contains("aeroplane") || txt.contains("factory data reset")
                    || txt.contains("erase all data") || txt.contains("reset all settings")
                    || txt.contains("smart anti-theft pro") || txt.contains("device admin apps")) {
                return true;
            }
        }
        if (node.getContentDescription() != null) {
            String desc = node.getContentDescription().toString().toLowerCase();
            if (desc.contains("airplane mode") || desc.contains("flight mode") || desc.contains("aeroplane")) {
                return true;
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            if (isBlockedActionOnScreen(node.getChild(i))) return true;
        }
        return false;
    }

    @Override
    public void onInterrupt() {}
}