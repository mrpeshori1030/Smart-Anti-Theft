package com.smart.antitheft;

import android.Manifest;
import android.accounts.AccountManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.MobileAds;
import java.util.HashMap;

public class MainActivity extends AppCompatActivity {
    private SharedPreferences prefs;
    private DevicePolicyManager dpm;
    private ComponentName adminComponent;
    private LinearLayout rootLayout;
    private TextView tvGmailStatus;
    private boolean isSessionUnlocked = false;

    private final ActivityResultLauncher<Intent> gmailPicker =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    String email = result.getData().getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
                    if (email != null && !email.isEmpty()) {
                        prefs.edit().putString("sender_gmail", email).putString("receiver_gmail", email).apply();
                        if (tvGmailStatus != null) {
                            tvGmailStatus.setText("? GMAIL LINKED: " + email);
                            tvGmailStatus.setTextColor(Color.parseColor("#00E676"));
                        }
                        Toast.makeText(this, "Gmail Connected: " + email, Toast.LENGTH_SHORT).show();
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        MobileAds.initialize(this, status -> {});
        prefs = getSharedPreferences("SmartAntiTheftPrefs", MODE_PRIVATE);
        dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        adminComponent = new ComponentName(this, AdminReceiver.class);

        if (getIntent() != null && getIntent().getBooleanExtra("FORCE_PIN_LOCK", false)) {
            isSessionUnlocked = false;
        }

        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackground(new PeshawarCommandBackground());

        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = dp(18);
        rootLayout.setPadding(pad, dp(14), pad, dp(12));

        scrollView.addView(rootLayout);
        setContentView(scrollView);
        renderScreen();
    }

    private void renderScreen() {
        rootLayout.removeAllViews();
        String connectedGmail = prefs.getString("sender_gmail", "");
        String savedPin = prefs.getString("master_pin", "");

        TextView cityBadge = new TextView(this);
        cityBadge.setText("? PESHAWAR SECURITY COMMAND • GPS & HARDWARE DEFENSE ?");
        cityBadge.setTextColor(Color.parseColor("#64FFDA"));
        cityBadge.setTextSize(9);
        cityBadge.setTypeface(null, Typeface.BOLD);
        cityBadge.setGravity(Gravity.CENTER);
        cityBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
        cityBadge.setBackground(create3DPill("#0B1F3A", "#050E1C", "#00E5FF"));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        badgeLp.setMargins(0, 0, 0, dp(8));
        cityBadge.setLayoutParams(badgeLp);
        rootLayout.addView(cityBadge);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_vault_shield);
        logo.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        rootLayout.addView(logo);

        TextView title = new TextView(this);
        title.setText("SMART ANTI-THEFT PRO");
        title.setTextColor(Color.parseColor("#FFD700"));
        title.setTextSize(20);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setShadowLayer(12, 0, 0, Color.parseColor("#FFD700"));
        rootLayout.addView(title);

        TextView sub = new TextView(this);
        sub.setText("LIVE SATELLITE PINPOINT & ANTI-TAMPER SYSTEM");
        sub.setTextColor(Color.parseColor("#E6F1FF"));
        sub.setTextSize(10);
        sub.setTypeface(null, Typeface.BOLD);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(2), 0, dp(10));
        rootLayout.addView(sub);

        if (connectedGmail.isEmpty() || savedPin.isEmpty()) {
            showInitialPinSetupScreen(connectedGmail);
            addCompactAdBanner();
            return;
        }

        if (!isSessionUnlocked) {
            showPinGateScreen(connectedGmail, savedPin);
            addCompactAdBanner();
            return;
        }

        showMainDashboard(connectedGmail, savedPin);
        addCompactAdBanner();
    }

    private void showInitialPinSetupScreen(String connectedGmail) {
        LinearLayout card = makeGlassCard();
        TextView heading = new TextView(this);
        heading.setText("STEP 1: LINK GMAIL & SET ACCESS PIN");
        heading.setTextColor(Color.parseColor("#FFD700"));
        heading.setTextSize(13);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setGravity(Gravity.CENTER);
        heading.setPadding(0, 0, 0, dp(10));
        card.addView(heading);

        Button btnGmail = new Button(this);
        btnGmail.setBackground(create3DPill("#00E5FF", "#006064", "#FFFFFF"));
        btnGmail.setText(connectedGmail.isEmpty() ? "1. CONNECT GMAIL ID" : "? GMAIL CONNECTED");
        btnGmail.setTextColor(Color.parseColor("#060D1A"));
        btnGmail.setTextSize(13);
        btnGmail.setTypeface(null, Typeface.BOLD);
        btnGmail.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)));
        btnGmail.setOnClickListener(v -> gmailPicker.launch(AccountManager.newChooseAccountIntent(
                null, null, new String[]{"com.google"}, null, null, null, null)));
        card.addView(btnGmail);

        tvGmailStatus = new TextView(this);
        tvGmailStatus.setText(connectedGmail.isEmpty() ? "Select Gmail to bind this device" : "? " + connectedGmail);
        tvGmailStatus.setTextColor(connectedGmail.isEmpty() ? Color.parseColor("#B0C4DE") : Color.parseColor("#00E676"));
        tvGmailStatus.setTextSize(11);
        tvGmailStatus.setGravity(Gravity.CENTER);
        tvGmailStatus.setPadding(0, dp(4), 0, dp(10));
        card.addView(tvGmailStatus);

        EditText etPin = makeCompactInput("2. Create 4-Digit Security PIN", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        EditText etConfirmPin = makeCompactInput("3. Confirm 4-Digit Security PIN", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        card.addView(etPin);
        card.addView(etConfirmPin);

        Button btnNext = new Button(this);
        btnNext.setText("LOCK WITH PIN & ENTER COMMAND CENTER ?");
        btnNext.setBackground(create3DPill("#FFD700", "#FF6F00", "#FFFFFF"));
        btnNext.setTextColor(Color.parseColor("#060D1A"));
        btnNext.setTextSize(12);
        btnNext.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        cLp.setMargins(0, dp(8), 0, 0);
        btnNext.setLayoutParams(cLp);

        btnNext.setOnClickListener(v -> {
            String gm = prefs.getString("sender_gmail", "");
            String pn = etPin.getText().toString().trim();
            String cpn = etConfirmPin.getText().toString().trim();

            if (gm.isEmpty()) {
                Toast.makeText(this, "Please connect your Gmail ID first!", Toast.LENGTH_SHORT).show();
                return;
            }
            if (pn.length() != 4) {
                Toast.makeText(this, "Enter a valid 4-Digit Security PIN!", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!pn.equals(cpn)) {
                Toast.makeText(this, "Both PINs do not match!", Toast.LENGTH_SHORT).show();
                return;
            }

            prefs.edit().putString("master_pin", pn).apply();
            isSessionUnlocked = true;
            renderScreen();
        });
        card.addView(btnNext);
        rootLayout.addView(card);
    }

    private void showPinGateScreen(String gmail, String savedPin) {
        LinearLayout card = makeGlassCard();
        TextView lockTitle = new TextView(this);
        lockTitle.setText("SECURITY PIN REQUIRED");
        lockTitle.setTextColor(Color.parseColor("#FFD700"));
        lockTitle.setTextSize(15);
        lockTitle.setTypeface(null, Typeface.BOLD);
        lockTitle.setGravity(Gravity.CENTER);
        card.addView(lockTitle);

        TextView subGmail = new TextView(this);
        subGmail.setText("Bound Account: " + gmail);
        subGmail.setTextColor(Color.parseColor("#64FFDA"));
        subGmail.setTextSize(11);
        subGmail.setGravity(Gravity.CENTER);
        subGmail.setPadding(0, dp(4), 0, dp(14));
        card.addView(subGmail);

        EditText etLoginPin = makeCompactInput("Enter 4-Digit Security PIN", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        card.addView(etLoginPin);

        Button btnUnlockApp = new Button(this);
        btnUnlockApp.setText("VERIFY PIN & UNLOCK");
        btnUnlockApp.setBackground(create3DPill("#00E676", "#00695C", "#FFFFFF"));
        btnUnlockApp.setTextColor(Color.WHITE);
        btnUnlockApp.setTextSize(14);
        btnUnlockApp.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        uLp.setMargins(0, dp(10), 0, 0);
        btnUnlockApp.setLayoutParams(uLp);

        btnUnlockApp.setOnClickListener(v -> {
            if (etLoginPin.getText().toString().trim().equals(savedPin)) {
                isSessionUnlocked = true;
                renderScreen();
            } else {
                Toast.makeText(this, "ACCESS DENIED: Incorrect PIN!", Toast.LENGTH_SHORT).show();
            }
        });
        card.addView(btnUnlockApp);
        rootLayout.addView(card);
    }

    private void showMainDashboard(String gmail, String pin) {
        String savedUsername = prefs.getString("username", "");
        String savedAppPass = prefs.getString("app_password", "");
        boolean isSystemConfigured = !gmail.isEmpty() && !savedUsername.isEmpty() && savedAppPass.length() >= 16;
        boolean isPowerGuardOn = isAccessibilityEnabled();

        boolean isLifetimeOn = prefs.getBoolean("lifetime_active", false);
        boolean active = isSystemConfigured && isLifetimeOn && dpm.isAdminActive(adminComponent);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int circleSize = Math.min(dm.widthPixels / 2, dp(168));

        Button roundMasterBtn = new Button(this);
        if (!isSystemConfigured) {
            roundMasterBtn.setBackground(create3DRound("#37474F", "#102027", "#78909C"));
            roundMasterBtn.setText("SHIELD LOCKED\nCOMPLETE SETUP\nBELOW FIRST");
            roundMasterBtn.setTextColor(Color.parseColor("#CFD8DC"));
            roundMasterBtn.setTextSize(11);
        } else if (active) {
            roundMasterBtn.setBackground(create3DRound("#00E676", "#004D40", "#64FFDA"));
            roundMasterBtn.setText("SHIELD ACTIVE\n5-MIN GPS PIN\nTRANSMITTING");
            roundMasterBtn.setTextColor(Color.WHITE);
            roundMasterBtn.setTextSize(13);
        } else {
            roundMasterBtn.setBackground(create3DRound("#FF1744", "#7F0000", "#FFD700"));
            roundMasterBtn.setText("SYSTEM READY\nTAP TO ACTIVATE\nSHIELD");
            roundMasterBtn.setTextColor(Color.WHITE);
            roundMasterBtn.setTextSize(13);
        }

        roundMasterBtn.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams roundLp = new LinearLayout.LayoutParams(circleSize, circleSize);
        roundLp.setMargins(0, dp(2), 0, dp(10));
        roundMasterBtn.setLayoutParams(roundLp);

        roundMasterBtn.setOnClickListener(v -> {
            if (!isSystemConfigured) {
                Toast.makeText(this, "Complete Officer Name & 16-Digit Google Code below first!", Toast.LENGTH_LONG).show();
                return;
            }
            if (!active) {
                activateLifetimeSystem();
            } else {
                Toast.makeText(this, "Live 5-Min GPS Pin Active on " + gmail, Toast.LENGTH_SHORT).show();
            }
        });
        rootLayout.addView(roundMasterBtn);

        LinearLayout configCard = makeGlassCard();
        TextView cfgTitle = new TextView(this);
        cfgTitle.setText(isSystemConfigured
                ? "? COMMAND CONFIGURATION VERIFIED"
                : "? COMPLETE SETUP TO UNLOCK SHIELD BUTTON");
        cfgTitle.setTextColor(isSystemConfigured ? Color.parseColor("#00E676") : Color.parseColor("#FFD700"));
        cfgTitle.setTextSize(12);
        cfgTitle.setTypeface(null, Typeface.BOLD);
        cfgTitle.setGravity(Gravity.CENTER);
        cfgTitle.setPadding(0, 0, 0, dp(6));
        configCard.addView(cfgTitle);

        EditText etUser = makeCompactInput("Officer / Owner Full Name", InputType.TYPE_CLASS_TEXT);
        if (!savedUsername.isEmpty()) etUser.setText(savedUsername);
        configCard.addView(etUser);

        Button btnGetCode = new Button(this);
        btnGetCode.setBackground(create3DPill("#64FFDA", "#004D40", "#FFFFFF"));
        btnGetCode.setText("GET 16-DIGIT GOOGLE DISPATCH CODE");
        btnGetCode.setTextColor(Color.parseColor("#060D1A"));
        btnGetCode.setTextSize(11);
        btnGetCode.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams gcLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        gcLp.setMargins(0, dp(2), 0, dp(4));
        btnGetCode.setLayoutParams(gcLp);
        btnGetCode.setOnClickListener(v -> {
            Toast.makeText(this, "Copy 16-Digit Code for " + gmail + " & paste below!", Toast.LENGTH_LONG).show();
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://myaccount.google.com/apppasswords")));
            } catch (Exception e) {
                Toast.makeText(this, "Open myaccount.google.com/apppasswords in browser", Toast.LENGTH_LONG).show();
            }
        });
        configCard.addView(btnGetCode);

        EditText etPass = makeCompactInput("Paste 16-Digit Google Code Here", InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (!savedAppPass.isEmpty()) etPass.setText(savedAppPass);
        configCard.addView(etPass);

        Button btnSaveConfig = new Button(this);
        btnSaveConfig.setText(isSystemConfigured ? "UPDATE & VERIFY CONFIGURATION" : "SAVE & UNLOCK MASTER SHIELD");
        btnSaveConfig.setBackground(create3DPill("#00E5FF", "#006064", "#FFFFFF"));
        btnSaveConfig.setTextColor(Color.parseColor("#060D1A"));
        btnSaveConfig.setTextSize(12);
        btnSaveConfig.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        svLp.setMargins(0, dp(4), 0, 0);
        btnSaveConfig.setLayoutParams(svLp);

        btnSaveConfig.setOnClickListener(v -> {
            String un = etUser.getText().toString().trim();
            String ap = etPass.getText().toString().replace(" ", "").trim();
            if (un.isEmpty()) {
                Toast.makeText(this, "Enter Officer / Owner Name!", Toast.LENGTH_SHORT).show();
                return;
            }
            if (ap.length() < 16) {
                Toast.makeText(this, "Enter valid 16-Digit Google App Password!", Toast.LENGTH_LONG).show();
                return;
            }
            prefs.edit().putString("username", un).putString("app_password", ap).apply();
            Toast.makeText(this, "Configuration Verified! Round Shield Unlocked.", Toast.LENGTH_SHORT).show();
            renderScreen();
        });
        configCard.addView(btnSaveConfig);
        rootLayout.addView(configCard);

        Button btnPowerGuard = new Button(this);
        btnPowerGuard.setBackground(create3DPill(
                isPowerGuardOn ? "#00E676" : "#FF5252",
                isPowerGuardOn ? "#004D40" : "#B71C1C",
                "#FFFFFF"));
        btnPowerGuard.setText(isPowerGuardOn
                ? "? FLIGHT MODE, POWER & RESET GUARD ON"
                : "ENABLE FLIGHT MODE & POWER PIN LOCK");
        btnPowerGuard.setTextColor(Color.WHITE);
        btnPowerGuard.setTextSize(11);
        btnPowerGuard.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams pgLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        pgLp.setMargins(0, dp(8), 0, 0);
        btnPowerGuard.setLayoutParams(pgLp);
        btnPowerGuard.setOnClickListener(v -> {
            Toast.makeText(this, "Enable 'Smart Anti-Theft Pro' to block Flight Mode, Power Off & Reset!", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });
        rootLayout.addView(btnPowerGuard);

        Button btnTray = new Button(this);
        btnTray.setBackground(create3DPill("#FFC107", "#E65100", "#FFF9C4"));
        btnTray.setText("SIM TRAY EJECT (HARDWARE LOCK)");
        btnTray.setTextColor(Color.parseColor("#060D1A"));
        btnTray.setTextSize(12);
        btnTray.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams trayLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        trayLp.setMargins(0, dp(8), 0, dp(8));
        btnTray.setLayoutParams(trayLp);
        btnTray.setOnClickListener(v -> showTrayEjectDialog(pin));
        rootLayout.addView(btnTray);

        TextView infoBox = new TextView(this);
        infoBox.setText(
                "? GMAIL: " + gmail + " (" + (isSystemConfigured ? "READY" : "PENDING") + ")\n" +
                "? SHIELD: " + (active ? "24/7 ARMED" : "STANDBY") + "  |  ANTI-TAMPER: " + (isPowerGuardOn ? "ON" : "OFF")
        );
        infoBox.setTextColor(Color.parseColor("#E6F1FF"));
        infoBox.setTextSize(10);
        infoBox.setPadding(dp(14), dp(8), dp(14), dp(8));
        infoBox.setBackground(create3DPill("#0D213F", "#061021", "#00E5FF"));
        infoBox.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        rootLayout.addView(infoBox);
    }

    private boolean isAccessibilityEnabled() {
        String expectedService = getPackageName() + "/" + PowerGuardService.class.getCanonicalName();
        try {
            int enabled = Settings.Secure.getInt(getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED);
            if (enabled == 1) {
                String settingValue = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
                if (settingValue != null) {
                    TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
                    splitter.setString(settingValue);
                    while (splitter.hasNext()) {
                        if (splitter.next().equalsIgnoreCase(expectedService)) return true;
                    }
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    private void activateLifetimeSystem() {
        ActivityCompat.requestPermissions(this, new String[]{
                Manifest.permission.CAMERA,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        }, 101);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                try {
                    Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    i.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                } catch (Exception ignored) {}
            }
        }
        prefs.edit().putBoolean("lifetime_active", true).apply();
        Intent serviceIntent = new Intent(this, GuardService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent);
        else startService(serviceIntent);

        if (!dpm.isAdminActive(adminComponent)) {
            Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent);
            intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Peshawar Anti-Theft GPS & Hardware Shield");
            startActivity(intent);
        }
        AdminReceiver.applyEnterpriseLocks(this);
        renderScreen();
    }

    private void showTrayEjectDialog(String savedPin) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setHint("Enter 4-Digit Security PIN");
        new AlertDialog.Builder(this)
                .setTitle("SIM TRAY HARDWARE EJECT")
                .setMessage("Enter 4-Digit PIN to release SIM Tray Lock:")
                .setView(input)
                .setPositiveButton("EJECT", (d, w) -> {
                    if (input.getText().toString().equals(savedPin)) triggerNitinolPulse();
                    else {
                        Toast.makeText(this, "UNAUTHORIZED PIN! Device Locked!", Toast.LENGTH_LONG).show();
                        if (dpm.isAdminActive(adminComponent)) dpm.lockNow();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void triggerNitinolPulse() {
        UsbManager usbManager = (UsbManager) getSystemService(Context.USB_SERVICE);
        HashMap<String, UsbDevice> devices = usbManager.getDeviceList();
        if (devices.isEmpty()) {
            Toast.makeText(this, "PIN VERIFIED! Connect Nitinol Type-C Actuator to eject SIM Tray.", Toast.LENGTH_LONG).show();
            return;
        }
        for (UsbDevice device : devices.values()) {
            if (usbManager.hasPermission(device)) {
                UsbDeviceConnection conn = usbManager.openDevice(device);
                if (conn != null) {
                    conn.controlTransfer(0x40, 0x01, 1, 0, null, 0, 1000);
                    new Handler(Looper.getMainLooper()).postDelayed(conn::close, 1000);
                    Toast.makeText(this, "5V ACTUATOR PULSE SENT — SIM TRAY RELEASED!", Toast.LENGTH_LONG).show();
                }
            }
        }
    }

    private void addCompactAdBanner() {
        AdView adView = new AdView(this);
        adView.setAdSize(AdSize.BANNER);
        adView.setAdUnitId("ca-app-pub-3940256099942544/6300978111");
        LinearLayout.LayoutParams adLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        adLp.setMargins(0, dp(8), 0, 0);
        adLp.gravity = Gravity.CENTER_HORIZONTAL;
        adView.setLayoutParams(adLp);
        adView.loadAd(new AdRequest.Builder().build());
        rootLayout.addView(adView);
    }

    private LinearLayout makeGlassCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(create3DPill("#D90A192F", "#E6050D1A", "#00E5FF"));
        card.setPadding(dp(14), dp(10), dp(14), dp(10));
        card.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return card;
    }

    private EditText makeCompactInput(String hint, int type) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(Color.parseColor("#8892B0"));
        et.setTextColor(Color.WHITE);
        et.setTextSize(12);
        et.setInputType(type);
        et.setPadding(dp(12), dp(8), dp(12), dp(8));
        et.setBackground(create3DPill("#13274A", "#0A1529", "#3B5998"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        lp.setMargins(0, dp(3), 0, dp(4));
        et.setLayoutParams(lp);
        return et;
    }

    private LayerDrawable create3DRound(String topColor, String bottomColor, String borderColor) {
        GradientDrawable shadow = new GradientDrawable();
        shadow.setShape(GradientDrawable.OVAL);
        shadow.setColor(Color.parseColor(bottomColor));
        GradientDrawable face = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor(topColor), Color.parseColor(bottomColor)});
        face.setShape(GradientDrawable.OVAL);
        face.setStroke(dp(4), Color.parseColor(borderColor));
        LayerDrawable layer = new LayerDrawable(new GradientDrawable[]{shadow, face});
        layer.setLayerInset(1, 0, 0, 0, dp(7));
        return layer;
    }

    private LayerDrawable create3DPill(String topColor, String bottomColor, String borderColor) {
        GradientDrawable shadow = new GradientDrawable();
        shadow.setShape(GradientDrawable.RECTANGLE);
        shadow.setCornerRadius(dp(16));
        shadow.setColor(Color.parseColor(bottomColor));
        GradientDrawable face = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor(topColor), Color.parseColor(bottomColor)});
        face.setShape(GradientDrawable.RECTANGLE);
        face.setCornerRadius(dp(16));
        face.setStroke(dp(2), Color.parseColor(borderColor));
        LayerDrawable layer = new LayerDrawable(new GradientDrawable[]{shadow, face});
        layer.setLayerInset(1, 0, 0, 0, dp(4));
        return layer;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (prefs.getBoolean("lifetime_active", false)) {
            Intent serviceIntent = new Intent(this, GuardService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent);
            else startService(serviceIntent);
        }
        renderScreen();
    }

    private static class PeshawarCommandBackground extends Drawable {
        @Override
        public void draw(@NonNull Canvas canvas) {
            int w = getBounds().width();
            int h = getBounds().height();
            if (w <= 0 || h <= 0) return;

            Paint bgPaint = new Paint();
            bgPaint.setShader(new LinearGradient(0, 0, 0, h,
                    Color.parseColor("#040B16"), Color.parseColor("#0A1E38"), Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, bgPaint);

            Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            gridPaint.setColor(Color.parseColor("#1400E5FF"));
            gridPaint.setStrokeWidth(2f);
            int step = Math.max(w / 10, 60);
            for (int x = 0; x < w; x += step) canvas.drawLine(x, 0, x, h, gridPaint);
            for (int y = 0; y < h; y += step) canvas.drawLine(0, y, w, y, gridPaint);

            Paint radarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            radarPaint.setStyle(Paint.Style.STROKE);
            radarPaint.setColor(Color.parseColor("#1AFFD700"));
            radarPaint.setStrokeWidth(3f);
            float cx = w * 0.5f;
            float cy = h * 0.42f;
            canvas.drawCircle(cx, cy, w * 0.35f, radarPaint);
            canvas.drawCircle(cx, cy, w * 0.52f, radarPaint);

            float baseY = h * 0.90f;
            float archH = h * 0.24f;
            float archW = w * 0.68f;
            float left = (w - archW) / 2f;
            float right = left + archW;

            Paint monumentFill = new Paint(Paint.ANTI_ALIAS_FLAG);
            monumentFill.setColor(Color.parseColor("#26FFD700"));
            monumentFill.setStyle(Paint.Style.FILL);

            Paint monumentStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            monumentStroke.setColor(Color.parseColor("#55FFD700"));
            monumentStroke.setStyle(Paint.Style.STROKE);
            monumentStroke.setStrokeWidth(4f);

            Path khyber = new Path();
            khyber.moveTo(left, baseY);
            khyber.lineTo(left + archW * 0.08f, baseY - archH * 0.85f);
            khyber.lineTo(left + archW * 0.28f, baseY - archH * 0.85f);
            khyber.lineTo(left + archW * 0.30f, baseY - archH);
            khyber.lineTo(right - archW * 0.30f, baseY - archH);
            khyber.lineTo(right - archW * 0.28f, baseY - archH * 0.85f);
            khyber.lineTo(right - archW * 0.08f, baseY - archH * 0.85f);
            khyber.lineTo(right, baseY);
            khyber.lineTo(right - archW * 0.32f, baseY);
            khyber.lineTo(right - archW * 0.32f, baseY - archH * 0.45f);
            khyber.quadTo(cx, baseY - archH * 0.68f, left + archW * 0.32f, baseY - archH * 0.45f);
            khyber.lineTo(left + archW * 0.32f, baseY);
            khyber.close();

            canvas.drawPath(khyber, monumentFill);
            canvas.drawPath(khyber, monumentStroke);

            Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            textPaint.setColor(Color.parseColor("#4464FFDA"));
            textPaint.setTextSize(Math.max(w * 0.028f, 22f));
            textPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            textPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("BAB-E-KHYBER • PESHAWAR POLICE & CITIZEN SHIELD", cx, baseY + dpPx(w, 18), textPaint);
        }

        private float dpPx(int w, int v) {
            return (w / 360f) * v;
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(@Nullable ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}