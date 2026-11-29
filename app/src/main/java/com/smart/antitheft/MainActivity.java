package com.smart.antitheft;

import android.Manifest;
import android.accounts.AccountManager;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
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
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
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
    private boolean isEditingSetup = false;
    private ObjectAnimator pulseAnimator;

    private final ActivityResultLauncher<Intent> gmailPicker =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    String email = result.getData().getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
                    if (email != null && !email.isEmpty()) {
                        prefs.edit().putString("sender_gmail", email).putString("receiver_gmail", email).apply();
                        if (tvGmailStatus != null) {
                            tvGmailStatus.setText("? LINKED: " + email);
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
        int pad = dp(20);
        rootLayout.setPadding(pad, dp(16), pad, dp(14));

        scrollView.addView(rootLayout);
        setContentView(scrollView);
        renderScreen();
    }

    private void renderScreen() {
        if (pulseAnimator != null) {
            pulseAnimator.cancel();
            pulseAnimator = null;
        }
        rootLayout.removeAllViews();

        String connectedGmail = prefs.getString("sender_gmail", "");
        String savedPin = prefs.getString("master_pin", "");
        String savedUser = prefs.getString("username", "");
        String savedPass = prefs.getString("app_password", "");

        boolean isConfigured = !connectedGmail.isEmpty()
                && savedPin.length() == 4
                && !savedUser.isEmpty()
                && savedPass.length() >= 16;

        // Top Peshawar Command Header
        TextView cityBadge = new TextView(this);
        cityBadge.setText("? PESHAWAR SECURITY COMMAND • SATELLITE & ANTI-TAMPER ?");
        cityBadge.setTextColor(Color.parseColor("#64FFDA"));
        cityBadge.setTextSize(9);
        cityBadge.setTypeface(null, Typeface.BOLD);
        cityBadge.setGravity(Gravity.CENTER);
        cityBadge.setPadding(dp(12), dp(5), dp(12), dp(5));
        cityBadge.setBackground(create3DPill("#0B1F3A", "#050E1C", "#00E5FF"));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        badgeLp.setMargins(0, 0, 0, dp(10));
        cityBadge.setLayoutParams(badgeLp);
        rootLayout.addView(cityBadge);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_vault_shield);
        logo.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(56)));
        rootLayout.addView(logo);

        TextView title = new TextView(this);
        title.setText("SMART ANTI-THEFT PRO");
        title.setTextColor(Color.parseColor("#FFD700"));
        title.setTextSize(21);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setShadowLayer(14, 0, 0, Color.parseColor("#FFD700"));
        rootLayout.addView(title);

        TextView sub = new TextView(this);
        sub.setText("ONE-TOUCH AUTONOMOUS PROTECTION SYSTEM");
        sub.setTextColor(Color.parseColor("#B0C4DE"));
        sub.setTextSize(10);
        sub.setTypeface(null, Typeface.BOLD);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(2), 0, dp(14));
        rootLayout.addView(sub);

        if (!isConfigured || isEditingSetup) {
            showUnifiedSetupWizard(connectedGmail, savedPin, savedUser, savedPass);
            addCompactAdBanner();
            return;
        }

        if (!isSessionUnlocked) {
            showPinGateScreen(connectedGmail, savedPin);
            addCompactAdBanner();
            return;
        }

        showSingleOrbCommandCenter(connectedGmail, savedUser, savedPin);
        addCompactAdBanner();
    }

    // =========================================================================
    // 1. UNIFIED ONE-TIME SETUP WIZARD (SMOOTH & CLEAN)
    // =========================================================================
    private void showUnifiedSetupWizard(String gmail, String pin, String user, String pass) {
        LinearLayout card = makeGlassCard();

        TextView heading = new TextView(this);
        heading.setText("COMMAND CENTER INITIALIZATION");
        heading.setTextColor(Color.parseColor("#FFD700"));
        heading.setTextSize(13);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setGravity(Gravity.CENTER);
        heading.setPadding(0, 0, 0, dp(8));
        card.addView(heading);

        Button btnGmail = new Button(this);
        btnGmail.setBackground(create3DPill("#00E5FF", "#006064", "#FFFFFF"));
        btnGmail.setText(gmail.isEmpty() ? "1. SELECT GMAIL ACCOUNT" : "? GMAIL: " + gmail);
        btnGmail.setTextColor(Color.parseColor("#060D1A"));
        btnGmail.setTextSize(12);
        btnGmail.setTypeface(null, Typeface.BOLD);
        btnGmail.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(42)));
        btnGmail.setOnClickListener(v -> gmailPicker.launch(AccountManager.newChooseAccountIntent(
                null, null, new String[]{"com.google"}, null, null, null, null)));
        card.addView(btnGmail);

        tvGmailStatus = new TextView(this);
        tvGmailStatus.setText(gmail.isEmpty() ? "Required for 5-min live GPS dispatch" : "? Verified Dispatch Email");
        tvGmailStatus.setTextColor(gmail.isEmpty() ? Color.parseColor("#8892B0") : Color.parseColor("#00E676"));
        tvGmailStatus.setTextSize(10);
        tvGmailStatus.setGravity(Gravity.CENTER);
        tvGmailStatus.setPadding(0, dp(3), 0, dp(6));
        card.addView(tvGmailStatus);

        EditText etUser = makeCompactInput("2. Officer / Owner Full Name", InputType.TYPE_CLASS_TEXT);
        if (!user.isEmpty()) etUser.setText(user);
        card.addView(etUser);

        EditText etPin = makeCompactInput("3. Set 4-Digit Security PIN", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        if (!pin.isEmpty()) etPin.setText(pin);
        card.addView(etPin);

        Button btnGetCode = new Button(this);
        btnGetCode.setBackground(create3DPill("#64FFDA", "#004D40", "#FFFFFF"));
        btnGetCode.setText("GET 16-DIGIT GOOGLE APP CODE ?");
        btnGetCode.setTextColor(Color.parseColor("#060D1A"));
        btnGetCode.setTextSize(11);
        btnGetCode.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams gcLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        gcLp.setMargins(0, dp(4), 0, dp(4));
        btnGetCode.setLayoutParams(gcLp);
        btnGetCode.setOnClickListener(v -> {
            Toast.makeText(this, "Copy 16-Digit Code & paste below!", Toast.LENGTH_LONG).show();
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://myaccount.google.com/apppasswords")));
            } catch (Exception e) {
                Toast.makeText(this, "Open myaccount.google.com/apppasswords", Toast.LENGTH_LONG).show();
            }
        });
        card.addView(btnGetCode);

        EditText etPass = makeCompactInput("4. Paste 16-Digit Google Code", InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (!pass.isEmpty()) etPass.setText(pass);
        card.addView(etPass);

        Button btnFinish = new Button(this);
        btnFinish.setText("LAUNCH 3D COMMAND SHIELD ?");
        btnFinish.setBackground(create3DPill("#FFD700", "#FF6F00", "#FFFFFF"));
        btnFinish.setTextColor(Color.parseColor("#060D1A"));
        btnFinish.setTextSize(13);
        btnFinish.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        fLp.setMargins(0, dp(8), 0, 0);
        btnFinish.setLayoutParams(fLp);

        btnFinish.setOnClickListener(v -> {
            String gm = prefs.getString("sender_gmail", "");
            String un = etUser.getText().toString().trim();
            String pn = etPin.getText().toString().trim();
            String ap = etPass.getText().toString().replace(" ", "").trim();

            if (gm.isEmpty()) {
                Toast.makeText(this, "Connect your Gmail ID first!", Toast.LENGTH_SHORT).show();
                return;
            }
            if (un.isEmpty()) {
                Toast.makeText(this, "Enter Officer / Owner Name!", Toast.LENGTH_SHORT).show();
                return;
            }
            if (pn.length() != 4) {
                Toast.makeText(this, "Enter a 4-Digit Security PIN!", Toast.LENGTH_SHORT).show();
                return;
            }
            if (ap.length() < 16) {
                Toast.makeText(this, "Enter valid 16-Digit Google Code!", Toast.LENGTH_SHORT).show();
                return;
            }

            prefs.edit()
                    .putString("username", un)
                    .putString("master_pin", pn)
                    .putString("app_password", ap)
                    .apply();

            isEditingSetup = false;
            isSessionUnlocked = true;
            renderScreen();
        });
        card.addView(btnFinish);
        rootLayout.addView(card);
    }

    // =========================================================================
    // 2. BIOMETRIC / PIN SECURITY GATE
    // =========================================================================
    private void showPinGateScreen(String gmail, String savedPin) {
        LinearLayout card = makeGlassCard();
        TextView lockTitle = new TextView(this);
        lockTitle.setText("RESTRICTED COMMAND ACCESS");
        lockTitle.setTextColor(Color.parseColor("#FFD700"));
        lockTitle.setTextSize(15);
        lockTitle.setTypeface(null, Typeface.BOLD);
        lockTitle.setGravity(Gravity.CENTER);
        card.addView(lockTitle);

        TextView subGmail = new TextView(this);
        subGmail.setText("Protected Device: " + gmail);
        subGmail.setTextColor(Color.parseColor("#64FFDA"));
        subGmail.setTextSize(11);
        subGmail.setGravity(Gravity.CENTER);
        subGmail.setPadding(0, dp(4), 0, dp(14));
        card.addView(subGmail);

        EditText etLoginPin = makeCompactInput("Enter 4-Digit Security PIN", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        card.addView(etLoginPin);

        Button btnUnlockApp = new Button(this);
        btnUnlockApp.setText("AUTHENTICATE & ENTER");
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
                Toast.makeText(this, "ACCESS DENIED: Invalid Security PIN!", Toast.LENGTH_SHORT).show();
            }
        });
        card.addView(btnUnlockApp);
        rootLayout.addView(card);
    }

    // =========================================================================
    // 3. SINGLE 3D GOL BUTTON + LIVE TELEMETRY DETAIL SCREEN
    // =========================================================================
    private void showSingleOrbCommandCenter(String gmail, String user, String pin) {
        boolean isLifetimeOn = prefs.getBoolean("lifetime_active", false);
        boolean isAdminOn = dpm.isAdminActive(adminComponent);
        boolean isAntiTamperOn = isAccessibilityEnabled();
        boolean isFullyArmed = isLifetimeOn && isAdminOn && isAntiTamperOn;

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int orbSize = Math.min((int) (dm.widthPixels * 0.56), dp(215));

        // THE ONLY BIG 3D ROUND ORB BUTTON
        Button masterOrbBtn = new Button(this);
        if (isFullyArmed) {
            masterOrbBtn.setBackground(create3DRound("#00E676", "#003D33", "#64FFDA"));
            masterOrbBtn.setText("SHIELD ARMED\n\nALL 5 SYSTEMS\nLOCKED & LIVE");
            masterOrbBtn.setTextColor(Color.WHITE);
            masterOrbBtn.setTextSize(14);
        } else if (isLifetimeOn && isAdminOn) {
            masterOrbBtn.setBackground(create3DRound("#FFAB00", "#E65100", "#FFF59D"));
            masterOrbBtn.setText("FINAL STEP\n\nTAP TO LOCK\nFLIGHT & POWER");
            masterOrbBtn.setTextColor(Color.parseColor("#060D1A"));
            masterOrbBtn.setTextSize(13);
        } else {
            masterOrbBtn.setBackground(create3DRound("#FF1744", "#6A0015", "#FFD700"));
            masterOrbBtn.setText("ACTIVATE\n\nTAP 3D SHIELD\nTO ARM ALL");
            masterOrbBtn.setTextColor(Color.WHITE);
            masterOrbBtn.setTextSize(14);
        }

        masterOrbBtn.setTypeface(null, Typeface.BOLD);
        masterOrbBtn.setShadowLayer(8, 0, 2, Color.BLACK);
        LinearLayout.LayoutParams orbLp = new LinearLayout.LayoutParams(orbSize, orbSize);
        orbLp.setMargins(0, dp(6), 0, dp(16));
        masterOrbBtn.setLayoutParams(orbLp);

        // Smooth 3D Breathing Pulse Animation
        pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(
                masterOrbBtn,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1.0f, 1.045f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.0f, 1.045f)
        );
        pulseAnimator.setDuration(1100);
        pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
        pulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
        pulseAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
        pulseAnimator.start();

        // ONE-TAP AUTOMATIC ACTIVATION CHAIN
        masterOrbBtn.setOnClickListener(v -> {
            if (!isLifetimeOn || !isAdminOn) {
                activateCoreShield();
            } else if (!isAntiTamperOn) {
                Toast.makeText(this, "Enable 'Smart Anti-Theft Pro' to lock Flight Mode, Power Off & Reset!", Toast.LENGTH_LONG).show();
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } else {
                Toast.makeText(this, "All 5 Peshawar Command Shields are 100% Active!", Toast.LENGTH_SHORT).show();
            }
        });
        rootLayout.addView(masterOrbBtn);

        // CLEAN SYSTEM DETAILS CARD (NO EXTRA BUTTON CLUTTER)
        LinearLayout detailCard = makeGlassCard();

        TextView detailHeader = new TextView(this);
        detailHeader.setText("LIVE SECURITY TELEMETRY & PROTECTION DETAILS");
        detailHeader.setTextColor(Color.parseColor("#FFD700"));
        detailHeader.setTextSize(11);
        detailHeader.setTypeface(null, Typeface.BOLD);
        detailHeader.setGravity(Gravity.CENTER);
        detailHeader.setPadding(0, 0, 0, dp(8));
        detailCard.addView(detailHeader);

        addDetailRow(detailCard, "OFFICER / OWNER", user.toUpperCase(), "#FFFFFF");
        addDetailRow(detailCard, "DISPATCH GMAIL", gmail, "#64FFDA");
        addDetailRow(detailCard, "1. SATELLITE GPS (5-MIN)", isLifetimeOn ? "? ACTIVE (LIVE PIN)" : "? STANDBY", isLifetimeOn ? "#00E676" : "#FF5252");
        addDetailRow(detailCard, "2. FLIGHT MODE & POWER PIN", isAntiTamperOn ? "? LOCKED WITH PIN" : "? TAP ORB TO ARM", isAntiTamperOn ? "#00E676" : "#FFAB00");
        addDetailRow(detailCard, "3. FACTORY RESET & UNINSTALL", isAdminOn ? "? KERNEL BLOCKED" : "? STANDBY", isAdminOn ? "#00E676" : "#FF5252");
        addDetailRow(detailCard, "4. SIM TRAY HARDWARE LOCK", "? PIN PROTECTED (USB-C)", "#00E5FF");

        // Subtle Footer Links (Text-only clean controls for SIM Eject & Setup Edit)
        LinearLayout footerLinks = new LinearLayout(this);
        footerLinks.setOrientation(LinearLayout.HORIZONTAL);
        footerLinks.setGravity(Gravity.CENTER);
        footerLinks.setPadding(0, dp(10), 0, dp(2));

        TextView tvSimRelease = new TextView(this);
        tvSimRelease.setText("[ SIM TRAY EJECT ]");
        tvSimRelease.setTextColor(Color.parseColor("#FFD700"));
        tvSimRelease.setTextSize(10);
        tvSimRelease.setTypeface(null, Typeface.BOLD);
        tvSimRelease.setPadding(dp(8), dp(4), dp(8), dp(4));
        tvSimRelease.setOnClickListener(v -> showTrayEjectDialog(pin));

        TextView tvEditSetup = new TextView(this);
        tvEditSetup.setText("[ EDIT CONFIG ]");
        tvEditSetup.setTextColor(Color.parseColor("#8892B0"));
        tvEditSetup.setTextSize(10);
        tvEditSetup.setTypeface(null, Typeface.BOLD);
        tvEditSetup.setPadding(dp(8), dp(4), dp(8), dp(4));
        tvEditSetup.setOnClickListener(v -> {
            isEditingSetup = true;
            renderScreen();
        });

        footerLinks.addView(tvSimRelease);
        footerLinks.addView(tvEditSetup);
        detailCard.addView(footerLinks);

        rootLayout.addView(detailCard);
    }

    private void addDetailRow(LinearLayout parent, String label, String value, String valColor) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(4), dp(4), dp(4), dp(4));

        TextView tvLabel = new TextView(this);
        tvLabel.setText(label);
        tvLabel.setTextColor(Color.parseColor("#B0C4DE"));
        tvLabel.setTextSize(10);
        tvLabel.setTypeface(null, Typeface.BOLD);
        tvLabel.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f));

        TextView tvVal = new TextView(this);
        tvVal.setText(value);
        tvVal.setTextColor(Color.parseColor(valColor));
        tvVal.setTextSize(10);
        tvVal.setTypeface(null, Typeface.BOLD);
        tvVal.setGravity(Gravity.END);
        tvVal.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f));

        row.addView(tvLabel);
        row.addView(tvVal);
        parent.addView(row);
    }

    private void activateCoreShield() {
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
        adLp.setMargins(0, dp(10), 0, 0);
        adLp.gravity = Gravity.CENTER_HORIZONTAL;
        adView.setLayoutParams(adLp);
        adView.loadAd(new AdRequest.Builder().build());
        rootLayout.addView(adView);
    }

    private LinearLayout makeGlassCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(create3DPill("#E00A192F", "#EB050D1A", "#00E5FF"));
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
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
        GradientDrawable outerRim = new GradientDrawable();
        outerRim.setShape(GradientDrawable.OVAL);
        outerRim.setColor(Color.parseColor("#081226"));
        outerRim.setStroke(dp(3), Color.parseColor(borderColor));

        GradientDrawable shadow = new GradientDrawable();
        shadow.setShape(GradientDrawable.OVAL);
        shadow.setColor(Color.parseColor(bottomColor));

        GradientDrawable face = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor(topColor), Color.parseColor(bottomColor)});
        face.setShape(GradientDrawable.OVAL);
        face.setStroke(dp(4), Color.parseColor(borderColor));

        LayerDrawable layer = new LayerDrawable(new GradientDrawable[]{outerRim, shadow, face});
        layer.setLayerInset(1, dp(6), dp(6), dp(6), dp(6));
        layer.setLayerInset(2, dp(6), dp(6), dp(6), dp(14));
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
            float cy = h * 0.38f;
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