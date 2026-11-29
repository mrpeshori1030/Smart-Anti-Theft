package com.smart.antitheft;

import android.Manifest;
import android.accounts.AccountManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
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
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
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
                        Toast.makeText(this, "Account Connected: " + email, Toast.LENGTH_SHORT).show();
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

        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setGravity(Gravity.CENTER_HORIZONTAL);
        rootLayout.setBackgroundColor(Color.parseColor("#060D1A"));
        int pad = dp(18);
        rootLayout.setPadding(pad, dp(14), pad, dp(10));
        setContentView(rootLayout);
        renderScreen();
    }

    private void renderScreen() {
        rootLayout.removeAllViews();
        String connectedGmail = prefs.getString("sender_gmail", "");
        String savedUsername = prefs.getString("username", "");
        String savedPin = prefs.getString("master_pin", "");

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_vault_shield);
        logo.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(56)));
        rootLayout.addView(logo);

        TextView title = new TextView(this);
        title.setText("SMART ANTI-THEFT PRO");
        title.setTextColor(Color.parseColor("#FFD700"));
        title.setTextSize(19);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        rootLayout.addView(title);

        TextView sub = new TextView(this);
        sub.setText("GPS PIN & HARDWARE SECURITY SYSTEM");
        sub.setTextColor(Color.parseColor("#00E5FF"));
        sub.setTextSize(10);
        sub.setTypeface(null, Typeface.BOLD);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(2), 0, dp(12));
        rootLayout.addView(sub);

        if (connectedGmail.isEmpty() || savedUsername.isEmpty() || savedPin.isEmpty()) {
            showCreateAccountScreen(connectedGmail);
            addCompactAdBanner();
            return;
        }
        if (!isSessionUnlocked) {
            showLoginGateScreen(connectedGmail, savedUsername, savedPin);
            addCompactAdBanner();
            return;
        }
        showMainDashboard(connectedGmail, savedUsername, savedPin);
        addCompactAdBanner();
    }

    private void showCreateAccountScreen(String connectedGmail) {
        LinearLayout card = makeGlassCard();
        TextView heading = new TextView(this);
        heading.setText("CREATE SECURITY ACCOUNT");
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(14);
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
        btnGmail.setOnClickListener(v -> gmailPicker.launch(AccountManager.newChooseAccountIntent(null, null, new String[]{"com.google"}, null, null, null, null)));
        card.addView(btnGmail);

        tvGmailStatus = new TextView(this);
        tvGmailStatus.setText(connectedGmail.isEmpty() ? "Select Gmail to receive 5-min Map Pin" : "? " + connectedGmail);
        tvGmailStatus.setTextColor(connectedGmail.isEmpty() ? Color.parseColor("#8892B0") : Color.parseColor("#00E676"));
        tvGmailStatus.setTextSize(11);
        tvGmailStatus.setGravity(Gravity.CENTER);
        tvGmailStatus.setPadding(0, dp(4), 0, dp(10));
        card.addView(tvGmailStatus);

        EditText etUser = makeCompactInput("2. Create Username", InputType.TYPE_CLASS_TEXT);
        EditText etPass = makeCompactInput("3. Gmail 16-Digit App Password (For Auto Mail)", InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText etPin = makeCompactInput("4. Create 4-Digit Secret Code", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        card.addView(etUser);
        card.addView(etPass);
        card.addView(etPin);

        Button btnCreate = new Button(this);
        btnCreate.setText("CREATE & ACTIVATE ACCOUNT");
        btnCreate.setBackground(create3DPill("#FFD700", "#FF6F00", "#FFFFFF"));
        btnCreate.setTextColor(Color.parseColor("#060D1A"));
        btnCreate.setTextSize(13);
        btnCreate.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        cLp.setMargins(0, dp(8), 0, 0);
        btnCreate.setLayoutParams(cLp);

        btnCreate.setOnClickListener(v -> {
            String gm = prefs.getString("sender_gmail", "");
            String un = etUser.getText().toString().trim();
            String ap = etPass.getText().toString().replace(" ", "").trim();
            String pn = etPin.getText().toString().trim();
            if (gm.isEmpty() || un.isEmpty() || pn.length() != 4) {
                Toast.makeText(this, "Connect Gmail, enter Username & 4-Digit Code!", Toast.LENGTH_LONG).show();
                return;
            }
            prefs.edit().putString("username", un).putString("app_password", ap).putString("master_pin", pn).apply();
            isSessionUnlocked = true;
            renderScreen();
        });
        card.addView(btnCreate);
        rootLayout.addView(card);
    }

    private void showLoginGateScreen(String gmail, String savedUser, String savedPin) {
        LinearLayout card = makeGlassCard();
        TextView lockTitle = new TextView(this);
        lockTitle.setText("SECURITY ACCESS LOGIN");
        lockTitle.setTextColor(Color.parseColor("#FFD700"));
        lockTitle.setTextSize(15);
        lockTitle.setTypeface(null, Typeface.BOLD);
        lockTitle.setGravity(Gravity.CENTER);
        card.addView(lockTitle);

        TextView subGmail = new TextView(this);
        subGmail.setText("Linked ID: " + gmail);
        subGmail.setTextColor(Color.parseColor("#64FFDA"));
        subGmail.setTextSize(11);
        subGmail.setGravity(Gravity.CENTER);
        subGmail.setPadding(0, dp(4), 0, dp(14));
        card.addView(subGmail);

        EditText etLoginUser = makeCompactInput("Enter Username", InputType.TYPE_CLASS_TEXT);
        EditText etLoginPin = makeCompactInput("Enter 4-Digit Secret Code", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        card.addView(etLoginUser);
        card.addView(etLoginPin);

        Button btnUnlockApp = new Button(this);
        btnUnlockApp.setText("UNLOCK DASHBOARD");
        btnUnlockApp.setBackground(create3DPill("#00E676", "#00695C", "#FFFFFF"));
        btnUnlockApp.setTextColor(Color.WHITE);
        btnUnlockApp.setTextSize(14);
        btnUnlockApp.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        uLp.setMargins(0, dp(10), 0, 0);
        btnUnlockApp.setLayoutParams(uLp);

        btnUnlockApp.setOnClickListener(v -> {
            if (etLoginUser.getText().toString().trim().equalsIgnoreCase(savedUser) && etLoginPin.getText().toString().trim().equals(savedPin)) {
                isSessionUnlocked = true;
                renderScreen();
            } else {
                Toast.makeText(this, "Invalid Username or Code!", Toast.LENGTH_SHORT).show();
            }
        });
        card.addView(btnUnlockApp);
        rootLayout.addView(card);
    }

    private void showMainDashboard(String gmail, String username, String pin) {
        boolean isLifetimeOn = prefs.getBoolean("lifetime_active", false);
        boolean active = isLifetimeOn && dpm.isAdminActive(adminComponent);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int circleSize = Math.min(dm.widthPixels / 2, dp(185));

        Button roundMasterBtn = new Button(this);
        roundMasterBtn.setBackground(create3DRound(active ? "#00E676" : "#FF1744", active ? "#004D40" : "#7F0000", active ? "#64FFDA" : "#FFD700"));
        roundMasterBtn.setText(active ? "SHIELD ON\n5-MIN PIN\nACTIVE" : "TAP TO\nACTIVATE\nSHIELD");
        roundMasterBtn.setTextColor(Color.WHITE);
        roundMasterBtn.setTextSize(16);
        roundMasterBtn.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams roundLp = new LinearLayout.LayoutParams(circleSize, circleSize);
        roundLp.setMargins(0, dp(4), 0, dp(16));
        roundMasterBtn.setLayoutParams(roundLp);
        roundMasterBtn.setOnClickListener(v -> {
            if (!active) activateLifetimeSystem();
            else Toast.makeText(this, "Auto 5-Min GPS Pin Active on " + gmail, Toast.LENGTH_SHORT).show();
        });
        rootLayout.addView(roundMasterBtn);

        Button btnTray = new Button(this);
        btnTray.setBackground(create3DPill("#FFC107", "#E65100", "#FFF9C4"));
        btnTray.setText("SIM TRAY EJECT (OPEN KUNDI)");
        btnTray.setTextColor(Color.parseColor("#060D1A"));
        btnTray.setTextSize(13);
        btnTray.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams trayLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        trayLp.setMargins(0, 0, 0, dp(12));
        btnTray.setLayoutParams(trayLp);
        btnTray.setOnClickListener(v -> showTrayEjectDialog(pin));
        rootLayout.addView(btnTray);

        TextView infoBox = new TextView(this);
        infoBox.setText("? USER: " + username + "  |  SHIELD: " + (active ? "24/7 ON" : "OFF") + "\n? AUTO 5-MIN MAP PIN: " + gmail);
        infoBox.setTextColor(Color.parseColor("#E6F1FF"));
        infoBox.setTextSize(11);
        infoBox.setPadding(dp(14), dp(10), dp(14), dp(10));
        infoBox.setBackground(create3DPill("#0F2342", "#071224", "#00E5FF"));
        infoBox.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        rootLayout.addView(infoBox);
    }

    private void activateLifetimeSystem() {
        ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 101);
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
            intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Lifetime GPS Pin & Hardware Shield");
            startActivity(intent);
        }
        AdminReceiver.applyEnterpriseLocks(this);
        renderScreen();
    }

    private void showTrayEjectDialog(String savedPin) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setHint("Enter 4-Digit Code");
        new AlertDialog.Builder(this)
                .setTitle("SIM TRAY EJECT")
                .setMessage("Enter 4-Digit Secret Code to open SIM Tray Kundi:")
                .setView(input)
                .setPositiveButton("EJECT", (d, w) -> {
                    if (input.getText().toString().equals(savedPin)) triggerNitinolPulse();
                    else {
                        Toast.makeText(this, "WRONG CODE! Device Locked!", Toast.LENGTH_LONG).show();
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
            Toast.makeText(this, "CODE OK! Connect Nitinol Type-C Plug to open Tray.", Toast.LENGTH_LONG).show();
            return;
        }
        for (UsbDevice device : devices.values()) {
            if (usbManager.hasPermission(device)) {
                UsbDeviceConnection conn = usbManager.openDevice(device);
                if (conn != null) {
                    conn.controlTransfer(0x40, 0x01, 1, 0, null, 0, 1000);
                    new Handler(Looper.getMainLooper()).postDelayed(conn::close, 1000);
                    Toast.makeText(this, "5V PULSE SENT — SIM TRAY OPENED!", Toast.LENGTH_LONG).show();
                }
            }
        }
    }

    private void addCompactAdBanner() {
        AdView adView = new AdView(this);
        adView.setAdSize(AdSize.BANNER);
        adView.setAdUnitId("ca-app-pub-3940256099942544/6300978111");
        LinearLayout.LayoutParams adLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        adLp.setMargins(0, dp(12), 0, 0);
        adLp.gravity = Gravity.CENTER_HORIZONTAL;
        adView.setLayoutParams(adLp);
        adView.loadAd(new AdRequest.Builder().build());
        rootLayout.addView(adView);
    }

    private LinearLayout makeGlassCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(create3DPill("#0D1B33", "#071020", "#00E5FF"));
        card.setPadding(dp(16), dp(14), dp(16), dp(16));
        card.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return card;
    }

    private EditText makeCompactInput(String hint, int type) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(Color.parseColor("#8892B0"));
        et.setTextColor(Color.WHITE);
        et.setTextSize(13);
        et.setInputType(type);
        et.setPadding(dp(14), dp(10), dp(14), dp(10));
        et.setBackground(create3DPill("#13274A", "#0A1529", "#3B5998"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        lp.setMargins(0, dp(4), 0, dp(6));
        et.setLayoutParams(lp);
        return et;
    }

    private LayerDrawable create3DRound(String topColor, String bottomColor, String borderColor) {
        GradientDrawable shadow = new GradientDrawable();
        shadow.setShape(GradientDrawable.OVAL);
        shadow.setColor(Color.parseColor(bottomColor));
        GradientDrawable face = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Color.parseColor(topColor), Color.parseColor(bottomColor)});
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
        GradientDrawable face = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Color.parseColor(topColor), Color.parseColor(bottomColor)});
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
}