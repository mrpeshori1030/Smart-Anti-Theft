private void showMainDashboard(String gmail, String username, String pin) {
        boolean isLifetimeOn = prefs.getBoolean("lifetime_active", false);
        boolean active = isLifetimeOn && dpm.isAdminActive(adminComponent);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int circleSize = Math.min(dm.widthPixels / 2, dp(185));

        Button roundMasterBtn = new Button(this);
        roundMasterBtn.setBackground(create3DRound(
                active ? "#00E676" : "#FF1744",
                active ? "#004D40" : "#7F0000",
                active ? "#64FFDA" : "#FFD700"
        ));
        roundMasterBtn.setText(active ? "SHIELD ON\n5-MIN PIN\nACTIVE" : "TAP TO\nACTIVATE\nSHIELD");
        roundMasterBtn.setTextColor(Color.WHITE);
        roundMasterBtn.setTextSize(16);
        roundMasterBtn.setTypeface(null, Typeface.BOLD);
        roundMasterBtn.setElevation(22f);
        LinearLayout.LayoutParams roundLp = new LinearLayout.LayoutParams(circleSize, circleSize);
        roundLp.setMargins(0, dp(4), 0, dp(16));
        roundMasterBtn.setLayoutParams(roundLp);

        roundMasterBtn.setOnClickListener(v -> {
            if (!active) {
                activateLifetimeSystem();
            } else {
                Toast.makeText(this, "Auto 5-Min GPS Pin Active on " + gmail, Toast.LENGTH_SHORT).show();
            }
        });
        rootLayout.addView(roundMasterBtn);

        Button btnTray = new Button(this);
        btnTray.setBackground(create3DPill("#FFC107", "#E65100", "#FFF9C4"));
        btnTray.setText("SIM TRAY EJECT (OPEN KUNDI)");
        btnTray.setTextColor(Color.parseColor("#060D1A"));
        btnTray.setTextSize(13);
        btnTray.setTypeface(null, Typeface.BOLD);
        btnTray.setElevation(14f);
        LinearLayout.LayoutParams trayLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        trayLp.setMargins(0, 0, 0, dp(12));
        btnTray.setLayoutParams(trayLp);
        btnTray.setOnClickListener(v -> showTrayEjectDialog(pin));
        rootLayout.addView(btnTray);

        TextView infoBox = new TextView(this);
        infoBox.setText(
                "● USER: " + username + "  |  SHIELD: " + (active ? "24/7 ON" : "OFF") + "\n" +
                "● AUTO 5-MIN MAP PIN: " + gmail
        );
        infoBox.setTextColor(Color.parseColor("#E6F1FF"));
        infoBox.setTextSize(11);
        infoBox.setPadding(dp(14), dp(10), dp(14), dp(10));
        infoBox.setBackground(create3DPill("#0F2342", "#071224", "#00E5FF"));
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        infoBox.setLayoutParams(infoLp);
        rootLayout.addView(infoBox);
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }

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
                    if (input.getText().toString().equals(savedPin)) {
                        triggerNitinolPulse();
                    } else {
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
        LinearLayout.LayoutParams adLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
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
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        card.setLayoutParams(lp);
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
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        lp.setMargins(0, dp(4), 0, dp(6));
        et.setLayoutParams(lp);
        return et;
    }

    private LayerDrawable create3DRound(String topColor, String bottomColor, String borderColor) {
        GradientDrawable shadow = new GradientDrawable();
        shadow.setShape(GradientDrawable.OVAL);
        shadow.setColor(Color.parseColor(bottomColor));

        GradientDrawable face = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor(topColor), Color.parseColor(bottomColor)}
        );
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
                new int[]{Color.parseColor(topColor), Color.parseColor(bottomColor)}
        );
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
        }
        renderScreen();
    }
}
