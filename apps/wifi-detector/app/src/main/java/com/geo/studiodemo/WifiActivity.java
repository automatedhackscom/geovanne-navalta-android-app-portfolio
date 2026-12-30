package com.geo.studiodemo;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.LocationManager;
import android.net.Uri;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.SupplicantState;
import android.net.DhcpInfo;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.widget.CheckBox;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Map;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.AdapterView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Foreground Wi-Fi scanner. Uses only Android's public Wi-Fi APIs. */
@SuppressWarnings("deprecation")
public class WifiActivity extends Activity {
    private static final int BG = Color.rgb(11,18,32), PANEL = Color.rgb(23,38,58);
    private static final int TEXT = Color.WHITE, MUTED = Color.rgb(185,201,222);
    private static final int ACCENT = Color.rgb(85,214,190), WARN = Color.rgb(250,191,95);
    private static final int REQ_LOCATION = 201, REQ_EXPORT = 202;
    private final WifiInsights.Session insights = new WifiInsights.Session();
    private final Set<String> favorites = new HashSet<>();
    private boolean favoritesOnly, autoScan, resumed;
    private long lastRequest = -60000L;
    private Button autoButton;
    private final Runnable autoTick = new Runnable() {
        @Override public void run() {
            if (!autoScan || !resumed || !active) return;
            if (!scanning && SystemClock.elapsedRealtime()-lastRequest >= 60000L && ready(false)) requestScan();
            handler.postDelayed(this, 60000L);
        }
    };
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<ScanResult> results = new ArrayList<>();
    private WifiManager wifi;
    private TextView status, summary, ageLabel;
    private EditText query;
    private Spinner bandFilter, sortFilter;
    private Button scanButton;
    private ProgressBar spinner;
    private LinearLayout cards;
    private boolean registered, scanning, active, attemptedPermission;
    private String origin = "No scan results yet";
    private final Runnable timeout = () -> {
        if (!scanning || !active) return;
        stopWaiting();
        if (ready(false) && readResults("Cached results (scan timed out)"))
            message("No new scan notification received. Android may limit scans. Try again later.", true);
    };
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!active || !WifiManager.SCAN_RESULTS_AVAILABLE_ACTION.equals(intent.getAction())) return;
            if (!ready(false)) { stopWaiting(); return; }
            boolean updated = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false);
            stopWaiting();
            if (readResults(updated ? "Scan results updated" : "Cached results (scan not updated)")) {
                if (updated) insights.accept(observations());
                message(updated ? "Scan results received. Tap a network for full details." : "Android did not update the scan. Showing available cached results.", !updated);
            }
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        wifi = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        favorites.addAll(getPreferences(MODE_PRIVATE).getStringSet("favorite_bssids",new HashSet<>()));
        buildUi();
        render();
    }

    @Override protected void onStart() {
        super.onStart();
        active = true;
        IntentFilter filter = new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
        if (wifi != null && !registered) {
            try {
                // System broadcasts can originate in privileged framework components.
                if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
                else registerReceiver(receiver, filter);
                registered = true;
            } catch (RuntimeException e) { message("Live scan receiver unavailable. Try reopening the app.", true); }
        }
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        scheduleAuto();
        if (!scanning && ready(false)) {
            if (readResults("Available cached results")) message("Ready. Tap Scan nearby Wi-Fi to request a fresh scan.", false);
        }
    }

    @Override protected void onPause() {
        resumed = false;
        handler.removeCallbacks(autoTick);
        super.onPause();
    }

    @Override protected void onStop() {
        active = false;
        stopWaiting();
        if (registered) { unregisterReceiver(receiver); registered = false; }
        super.onStop();
    }

    private boolean permitted() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean locationEnabled() {
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (lm == null) return false;
        try {
            if (Build.VERSION.SDK_INT >= 28) return lm.isLocationEnabled();
            return lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (RuntimeException e) { return false; }
    }

    private boolean ready(boolean interactive) {
        if (wifi == null || !getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI)) {
            clearResults("Wi-Fi hardware unavailable"); message("This device does not expose a Wi-Fi adapter.", true); return false;
        }
        if (!permitted()) {
            clearResults("Permission required");
            message("Allow precise location while using this app to view nearby Wi-Fi networks.", true);
            if (interactive) {
                if (attemptedPermission && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
                    // The permission may have been blocked or approximate-only. Offer settings.
                    new AlertDialog.Builder(this).setTitle("Precise location permission")
                        .setMessage("In App permissions > Location, allow while using the app and enable precise location if available.")
                        .setPositiveButton("App settings", (d,w) -> openSetting(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))))
                        .setNegativeButton("Cancel", null).show();
                } else {
                    attemptedPermission = true;
                    requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
                }
            }
            return false;
        }
        if (!wifi.isWifiEnabled()) {
            clearResults("Wi-Fi is off"); message("Turn on Wi-Fi, then return to the app and scan.", true);
            if (interactive) openSetting(new Intent(Settings.ACTION_WIFI_SETTINGS));
            return false;
        }
        if (!locationEnabled()) {
            clearResults("Device Location is off"); message("Turn on device Location (GPS setting) to enable Wi-Fi scans.", true);
            if (interactive) openSetting(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
            return false;
        }
        return true;
    }

    private void openSetting(Intent i) {
        try { startActivity(i); } catch (RuntimeException e) { message("Open the relevant setting manually in Android Settings.", true); }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode == REQ_LOCATION) {
            if (permitted()) requestScan();
            else message("Precise location is required. Tap Scan to retry or open App settings.", true);
        }
    }

    private void requestScan() {
        if (scanning || !active || !ready(true)) return;
        if (!registered) { readResults("Available cached results"); message("Scan listener not available. Reopen the app.", true); return; }
        try {
            lastRequest = SystemClock.elapsedRealtime();
            scanning = true;
            scanButton.setEnabled(false);
            spinner.setVisibility(View.VISIBLE);
            message("Requesting a fresh Wi-Fi scan…", false);
            if (wifi.startScan()) handler.postDelayed(timeout, 25000);
            else {
                stopWaiting();
                if (readResults("Cached results (request not accepted)")) message("Scan request not accepted. Android may be throttling scans; cached results shown. Try later.", true);
            }
        } catch (RuntimeException e) {
            stopWaiting();
            message("Scan unavailable: " + e.getClass().getSimpleName() + ". Check permissions and device settings.", true);
        }
    }

    private void stopWaiting() {
        handler.removeCallbacks(timeout);
        scanning = false;
        if (scanButton != null) scanButton.setEnabled(true);
        if (spinner != null) spinner.setVisibility(View.GONE);
    }

    private boolean readResults(String label) {
        try {
            List<ScanResult> source = wifi.getScanResults();
            results.clear();
            if (source != null) for (ScanResult r : source) if (r != null) results.add(r);
            origin = label;
            render();
            return true;
        } catch (RuntimeException e) {
            clearResults("Unable to read results");
            message("Cannot read Wi-Fi results. Check precise location and Wi-Fi permissions.", true);
            return false;
        }
    }

    private void clearResults(String label) { results.clear(); origin = label; render(); }
    private void message(String value, boolean warning) { status.setText(value); status.setTextColor(warning ? WARN : ACCENT); }
    private int dp(float x) { return Math.round(x * getResources().getDisplayMetrics().density); }
    private GradientDrawable background(int color, float radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private LinearLayout vertical() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private TextView label(String value, float size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }
    private void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,-2); p.topMargin = dp(top); parent.addView(child,p);
    }
    private Button button(String value, boolean primary) {
        Button b = new Button(this); b.setText(value); b.setAllCaps(false); b.setMinHeight(dp(48));
        b.setBackgroundTintList(ColorStateList.valueOf(primary ? ACCENT : PANEL)); b.setTextColor(primary ? BG : TEXT); return b;
    }
    private Spinner dropdown(String[] items) {
        Spinner s = new Spinner(this);
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); s.setAdapter(a); return s;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        LinearLayout root = vertical(); root.setPadding(dp(20), dp(20), dp(20), dp(30)); scroll.addView(root);
        add(root,label("GEO NETWORK TOOLS  /  V1.2",12,ACCENT,true),0);
        add(root,label("WiFi Detector",32,TEXT,true),6);
        add(root,label("Discover nearby access points and inspect their broadcast details. No connection required.",15,MUTED,false),6);
        scanButton = button("Scan nearby Wi-Fi",true); add(root,scanButton,18); scanButton.setOnClickListener(v -> requestScan());
        spinner = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal); spinner.setIndeterminate(true); spinner.setVisibility(View.GONE); add(root,spinner,6);
        status = label("Ready to scan.",14,ACCENT,false); status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); add(root,status,8);
        LinearLayout actions = new LinearLayout(this); actions.setOrientation(LinearLayout.HORIZONTAL);
        Button wifiSettings = button("Wi-Fi settings",false), locationSettings = button("Location settings",false);
        actions.addView(wifiSettings,new LinearLayout.LayoutParams(0,-2,1)); actions.addView(locationSettings,new LinearLayout.LayoutParams(0,-2,1));
        wifiSettings.setOnClickListener(v -> openSetting(new Intent(Settings.ACTION_WIFI_SETTINGS)));
        locationSettings.setOnClickListener(v -> openSetting(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))); add(root,actions,8);
        Button tools = button("Network analysis tools",true); add(root,tools,10); tools.setOnClickListener(v -> toolsMenu());
        autoButton = button("Auto scan: OFF (60 s)",false); add(root,autoButton,4); autoButton.setOnClickListener(v -> {
            autoScan = !autoScan; autoButton.setText(autoScan ? "Auto scan: ON (60 s)" : "Auto scan: OFF (60 s)");
            scheduleAuto();
        });
        summary = label("0 access points",21,TEXT,true); add(root,summary,16);
        ageLabel = label("",12,MUTED,false); add(root,ageLabel,4);
        query = new EditText(this); query.setSingleLine(true); query.setHint("Search SSID or BSSID"); query.setTextColor(TEXT); query.setHintTextColor(MUTED);
        query.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        query.setPadding(dp(12),dp(10),dp(12),dp(10)); query.setBackground(background(PANEL,12)); add(root,query,12);
        add(root,label("Frequency band / sort order",12,MUTED,false),12);
        LinearLayout filters = new LinearLayout(this); filters.setOrientation(LinearLayout.HORIZONTAL);
        bandFilter = dropdown(new String[]{"All bands","2.4 GHz","5 GHz","6 GHz","60 GHz","Other"});
        sortFilter = dropdown(new String[]{"Strongest first","SSID A–Z","Channel"});
        filters.addView(bandFilter,new LinearLayout.LayoutParams(0,dp(48),1)); filters.addView(sortFilter,new LinearLayout.LayoutParams(0,dp(48),1)); add(root,filters,2);
        CheckBox saved = new CheckBox(this); saved.setText("Favorites only"); saved.setTextColor(TEXT); saved.setButtonTintList(ColorStateList.valueOf(ACCENT));
        add(root,saved,4); saved.setOnCheckedChangeListener((v,checked) -> { favoritesOnly=checked; render(); });
        cards = vertical(); add(root,cards,10);
        add(root,label("Signal quality is an estimate, not internet speed. Network details stay on this device.",12,MUTED,false),18);
        Button demo = button("Open original counter demo",false); add(root,demo,8); demo.setOnClickListener(v -> startActivity(new Intent(this,MainActivity.class)));
        setContentView(scroll);
        query.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count) { render(); }
            @Override public void afterTextChanged(Editable e) {}
        });
        AdapterView.OnItemSelectedListener listener = new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p,View v,int pos,long id) { render(); }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        };
        bandFilter.setOnItemSelectedListener(listener); sortFilter.setOnItemSelectedListener(listener);
    }

    private String ssid(ScanResult r) { return r.SSID == null || r.SSID.isEmpty() || "<unknown ssid>".equals(r.SSID) ? "(Hidden / unknown SSID)" : r.SSID; }
    private String bssid(ScanResult r) { return r.BSSID == null || r.BSSID.isEmpty() ? "Unknown" : r.BSSID; }
    private int channel(ScanResult r) {
        if (Build.VERSION.SDK_INT >= 31) {
            int c = ScanResult.convertFrequencyMhzToChannelIfSupported(r.frequency);
            if (c > 0) return c;
        }
        return WifiDetails.channel(r.frequency);
    }
    private String channelText(ScanResult r) { int c = channel(r); return c > 0 ? String.valueOf(c) : "Unknown"; }
    private String standard(ScanResult r) { return Build.VERSION.SDK_INT >= 30 ? WifiDetails.standard(r.getWifiStandard()) : "Unavailable on this Android version"; }
    private String age(ScanResult r) {
        if (r.timestamp <= 0) return "Unknown";
        long seconds = Math.max(0, (SystemClock.elapsedRealtimeNanos()/1000L - r.timestamp)/1000000L);
        if (seconds < 60) return seconds + " s ago";
        if (seconds < 3600) return seconds/60 + " min ago";
        return seconds/3600 + " h ago";
    }
    private int signalColor(int level) { return level >= -70 ? ACCENT : level >= -80 ? WARN : Color.rgb(255,130,140); }

    private void render() {
        if (cards == null || query == null || bandFilter == null || sortFilter == null) return;
        String q = query.getText().toString().trim().toLowerCase(Locale.ROOT);
        String selected = String.valueOf(bandFilter.getSelectedItem());
        List<ScanResult> filtered = new ArrayList<>();
        Set<String> names = new HashSet<>();
        long newest = 0L;
        for (ScanResult r : results) {
            if (r.SSID != null && !r.SSID.isEmpty() && !"<unknown ssid>".equals(r.SSID)) names.add(r.SSID);
            newest = Math.max(newest,r.timestamp);
            if (favoritesOnly && !isFavorite(r)) continue;
            if (bandFilter.getSelectedItemPosition() > 0 && !selected.equals(WifiDetails.band(r.frequency))) continue;
            if (!q.isEmpty() && !ssid(r).toLowerCase(Locale.ROOT).contains(q) && !bssid(r).toLowerCase(Locale.ROOT).contains(q)) continue;
            filtered.add(r);
        }
        int sort = sortFilter.getSelectedItemPosition();
        Comparator<ScanResult> strength = Comparator.comparingInt((ScanResult r) -> r.level).reversed();
        if (sort == 1) filtered.sort(Comparator.comparing((ScanResult r) -> ssid(r),String.CASE_INSENSITIVE_ORDER).thenComparing(strength));
        else if (sort == 2) filtered.sort(Comparator.comparingInt((ScanResult r) -> r.frequency).thenComparing(strength));
        else filtered.sort(strength);
        summary.setText(results.size() + " access points • " + names.size() + " named SSIDs");
        long seconds = newest > 0 ? Math.max(0,(SystemClock.elapsedRealtimeNanos()/1000L-newest)/1000000L) : -1;
        ageLabel.setText(origin + " • Showing " + filtered.size() + (seconds >= 0 ? " • Newest seen " + seconds + " s ago" : ""));
        cards.removeAllViews();
        if (filtered.isEmpty()) {
            TextView empty = label(results.isEmpty() ? "No networks available. Enable Wi-Fi and Location, grant permission, then tap Scan." : "No networks match the selected filters.",15,MUTED,false);
            empty.setPadding(dp(16),dp(16),dp(16),dp(16)); empty.setBackground(background(PANEL,14)); add(cards,empty,6); return;
        }
        for (ScanResult r : filtered) add(cards,networkCard(r),10);
    }

    private View networkCard(ScanResult r) {
        LinearLayout card = vertical(); card.setPadding(dp(16),dp(14),dp(16),dp(14)); card.setBackground(background(PANEL,18));
        LinearLayout line = new LinearLayout(this); line.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = label((isFavorite(r) ? "★ " : "") + ssid(r),18,TEXT,true); line.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        TextView dbm = label(r.level + " dBm",17,signalColor(r.level),true); line.addView(dbm); add(card,line,0);
        add(card,label(WifiDetails.band(r.frequency) + "  •  Ch " + channelText(r) + "  •  " + r.frequency + " MHz",13,MUTED,false),7);
        add(card,label(WifiDetails.security(r.capabilities) + "  •  " + WifiDetails.width(r.channelWidth),13,MUTED,false),4);
        ProgressBar p = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal); p.setMax(100); p.setProgress(WifiDetails.signalPercent(r.level));
        p.setProgressTintList(ColorStateList.valueOf(signalColor(r.level))); add(card,p,7);
        add(card,label(WifiDetails.quality(r.level) + "  •  " + WifiDetails.signalPercent(r.level) + "% estimated  •  " + age(r),12,signalColor(r.level),false),4);
        add(card,label("BSSID: " + bssid(r),12,MUTED,false),7);
        add(card,label("Tap for full technical details ›",12,ACCENT,true),8);
        card.setClickable(true); card.setFocusable(true); card.setOnClickListener(v -> showDetails(r));
        return card;
    }

    private void showDetails(ScanResult r) {
        String details = "SSID: " + ssid(r) + "\n\nBSSID: " + bssid(r) + "\n\nSignal (RSSI): " + r.level + " dBm\nQuality: " + WifiDetails.quality(r.level) + "\nEstimated strength: " + WifiDetails.signalPercent(r.level) + "%\n\nBand: " + WifiDetails.band(r.frequency) + "\nFrequency: " + r.frequency + " MHz\nPrimary channel: " + channelText(r) + "\nChannel width: " + WifiDetails.width(r.channelWidth) + "\nCenter frequency 0: " + (r.centerFreq0 > 0 ? r.centerFreq0 + " MHz" : "Not reported") + "\nCenter frequency 1: " + (r.centerFreq1 > 0 ? r.centerFreq1 + " MHz" : "Not reported") + "\n\nWi-Fi standard: " + standard(r) + "\nSecurity (advertised): " + WifiDetails.security(r.capabilities) + "\nPasspoint: " + (r.isPasspointNetwork() ? "Yes" : "No") + "\nLast seen: " + age(r) + "\n\nRaw capabilities:\n" + (r.capabilities == null ? "Not reported" : r.capabilities);
        new AlertDialog.Builder(this).setTitle(ssid(r)).setMessage(details)
            .setPositiveButton("Close",null)
            .setNegativeButton(isFavorite(r)?"Remove star":"Favorite",(d,w) -> toggleFavorite(r))
            .setNeutralButton("Copy details",(d,w) -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) { cm.setPrimaryClip(ClipData.newPlainText("Wi-Fi details",details)); Toast.makeText(this,"Details copied",Toast.LENGTH_SHORT).show(); }
            }).show();
    }

    private void scheduleAuto() {
        handler.removeCallbacks(autoTick);
        if (autoScan && resumed && active) handler.postDelayed(autoTick,60000L);
    }
    private List<WifiInsights.Reading> observations() {
        List<WifiInsights.Reading> out=new ArrayList<>();
        for(ScanResult r:results) out.add(new WifiInsights.Reading(r.BSSID,ssid(r),WifiDetails.security(r.capabilities),r.frequency,channel(r),r.level,r.channelWidth,r.centerFreq0,r.timestamp));
        return out;
    }
    private String favoriteKey(ScanResult r) {
        WifiInsights.Reading row=new WifiInsights.Reading(r.BSSID,ssid(r),"",r.frequency,0,r.level,0,0,r.timestamp);
        return row.identified()?row.key():null;
    }
    private boolean isFavorite(ScanResult r) { String k=favoriteKey(r);return k!=null && favorites.contains(k); }
    private void toggleFavorite(ScanResult r) {
        String k=favoriteKey(r); if(k==null){Toast.makeText(this,"No usable BSSID for this access point.",Toast.LENGTH_SHORT).show();return;}
        boolean added=favorites.add(k);if(!added)favorites.remove(k);
        getPreferences(MODE_PRIVATE).edit().putStringSet("favorite_bssids",new HashSet<>(favorites)).apply();
        render();Toast.makeText(this,added?"Saved to favorites":"Removed from favorites",Toast.LENGTH_SHORT).show();
    }
    private void toolsMenu() {
        String[] menu={"Scan dashboard","Channel occupancy","2.4 GHz channel suggestion","Signal history graph","Security overview","Connected Wi-Fi details","Compare recent scans","Export CSV","Manage favorites"};
        new AlertDialog.Builder(this).setTitle("Network analysis tools").setItems(menu,(d,i)->{
            if(i==8){manageFavorites();return;}
            if(!ready(true))return;
            switch(i){case 0: dashboard();break;case 1: occupancy();break;case 2: recommendation();break;case 3: historyPicker();break;case 4: securityOverview();break;case 5: connectedDetails();break;case 6: compareScans();break;case 7: exportCsv();break;}
        }).setNegativeButton("Close",null).show();
    }
    private void info(String title,String text) {new AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton("Close",null).show();}
    private boolean hasResults(){if(!results.isEmpty())return true;info("No scan results","Request a Wi-Fi scan first. Cached results are not available.");return false;}
    private String sourceNote(){return "\n\nSource: "+origin+". Counts describe detected access points, not clients or actual traffic.";}
    private void dashboard(){
        if(!hasResults())return;
        List<WifiInsights.Reading> rows=observations();StringBuilder b=new StringBuilder("Detected access points: "+rows.size()+"\n");
        int strong=0,weak=0,hidden=0,min=100,max=-200;long sum=0;Set<String> names=new HashSet<>();
        for(ScanResult r:results){if(r.level>=-60)strong++;if(r.level<-80)weak++;if(ssid(r).equals("(Hidden / unknown SSID)"))hidden++;else names.add(ssid(r));min=Math.min(min,r.level);max=Math.max(max,r.level);sum+=r.level;}
        b.append("Unique named SSIDs: ").append(names.size()).append("\nHidden / unknown: ").append(hidden).append("\nStrong (≥ -60 dBm): ").append(strong).append("\nWeak (< -80 dBm): ").append(weak).append("\nStrongest: ").append(max).append(" dBm\nWeakest: ").append(min).append(" dBm\nMean RSSI: ").append(String.format(Locale.US,"%.1f",(double)sum/rows.size())).append(" dBm\n\nFrequency bands:\n");
        for(Map.Entry<String,Integer> e:WifiInsights.bands(rows).entrySet())b.append(e.getKey()).append(": ").append(e.getValue()).append("\n");
        info("Scan dashboard",b+sourceNote());
    }
    private void occupancy(){
        if(!hasResults())return;
        ScrollView sc=new ScrollView(this);LinearLayout layout=vertical();layout.setPadding(dp(20),dp(12),dp(20),dp(12));sc.addView(layout);
        add(layout,label("Primary channel counts (not measured channel utilization)."+sourceNote(),13,MUTED,false),0);
        Map<String,Integer> counts=WifiInsights.channels(observations());int max=1;for(int n:counts.values())max=Math.max(max,n);
        for(Map.Entry<String,Integer> e:counts.entrySet()){
            add(layout,label(e.getKey()+" • "+e.getValue()+" AP(s)",13,TEXT,true),12);
            ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(max);bar.setProgress(e.getValue());bar.setProgressTintList(ColorStateList.valueOf(ACCENT));add(layout,bar,3);
        }
        new AlertDialog.Builder(this).setTitle("Channel occupancy").setView(sc).setPositiveButton("Close",null).show();
    }
    private void recommendation(){
        if(!hasResults())return;List<WifiInsights.Reading> rows=observations();int best=WifiInsights.recommended(rows);
        if(best<0){info("2.4 GHz channel suggestion","No observed 2.4 GHz access points. Cannot estimate channel overlap.");return;}
        StringBuilder b=new StringBuilder("Lowest estimated overlap: channel "+best+"\n\n");
        for(int c:new int[]{1,6,11})b.append("Ch ").append(c).append(": ").append(String.format(Locale.US,"%.3f",WifiInsights.score(rows,c))).append(" relative score\n");
        b.append("\nLower is better. Scores use received signal power and estimated spectral overlap with a 20 MHz channel; they do not measure actual airtime, noise or internet speed. Ties favor the lower channel. Apply only to your own router and follow its regional channel settings.");
        info("2.4 GHz channel suggestion",b+sourceNote());
    }
    private void historyPicker(){
        if(insights.tracks.isEmpty()){info("Signal history","Run a fresh scan first. The graph records distinct scan timestamps during the current app session (up to 60 samples per access point). Cached duplicates are excluded.");return;}
        List<String> keys=new ArrayList<>(insights.tracks.keySet());List<String> titles=new ArrayList<>();
        for(String k:keys){WifiInsights.Track t=insights.tracks.get(k);titles.add(t.name+" • "+k+" • "+t.samples.size()+" samples");}
        new AlertDialog.Builder(this).setTitle("Choose access point").setItems(titles.toArray(new String[0]),(d,i)->showHistory(keys.get(i))).setNegativeButton("Close",null).show();
    }
    private void showHistory(String key){
        WifiInsights.Track t=insights.tracks.get(key);if(t==null||t.samples.isEmpty())return;
        List<WifiInsights.Sample> points=new ArrayList<>(t.samples);int min=200,max=-200;long sum=0;for(WifiInsights.Sample p:points){min=Math.min(min,p.dbm);max=Math.max(max,p.dbm);sum+=p.dbm;}
        LinearLayout layout=vertical();layout.setPadding(dp(16),dp(8),dp(16),dp(12));
        add(layout,label(key+"\n"+points.size()+" samples • Current session\nLatest: "+points.get(points.size()-1).dbm+" dBm • Best: "+max+" dBm\nLowest: "+min+" dBm • Mean: "+String.format(Locale.US,"%.1f",(double)sum/points.size())+" dBm",14,TEXT,false),0);
        layout.addView(new SignalPlot(points),new LinearLayout.LayoutParams(-1,dp(220)));
        add(layout,label("Horizontal axis: elapsed sample time. Vertical axis: RSSI (dBm). Missing samples are not interpolated as measurements.",12,MUTED,false),4);
        new AlertDialog.Builder(this).setTitle(t.name).setView(layout).setPositiveButton("Close",null).show();
    }
    private final class SignalPlot extends View {
        final List<WifiInsights.Sample> data;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        SignalPlot(List<WifiInsights.Sample> data){super(WifiActivity.this);this.data=data;setContentDescription("RSSI history graph; summary values are above.");}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float l=dp(42),r=getWidth()-dp(12),top=dp(16),bottom=getHeight()-dp(28);if(r<=l||bottom<=top)return;
            p.setTextSize(dp(10));p.setStrokeWidth(dp(1));for(int db=-100;db<=-20;db+=20){float y=bottom-(db+100)/80f*(bottom-top);p.setColor(PANEL);c.drawLine(l,y,r,y,p);p.setColor(MUTED);c.drawText(String.valueOf(db),dp(3),y+dp(4),p);}
            long first=data.get(0).time,last=data.get(data.size()-1).time;float prevX=0,prevY=0;boolean previous=false;p.setColor(ACCENT);p.setStrokeWidth(dp(2));
            for(WifiInsights.Sample s:data){float x=last==first?(l+r)/2:l+(float)((double)(s.time-first)/(last-first))*(r-l);float y=bottom-(Math.max(-100,Math.min(-20,s.dbm))+100)/80f*(bottom-top);if(previous)c.drawLine(prevX,prevY,x,y,p);c.drawCircle(x,y,dp(3),p);prevX=x;prevY=y;previous=true;}
            p.setColor(MUTED);p.setTextSize(dp(10));c.drawText("0 s",l,getHeight()-dp(8),p);String end=((last-first)/1000000L)+" s";c.drawText(end,r-p.measureText(end),getHeight()-dp(8),p);
        }
    }
    private void securityOverview(){
        if(!hasResults())return;Map<String,Integer> counts=new java.util.LinkedHashMap<>();StringBuilder flagged=new StringBuilder();
        for(WifiInsights.Reading r:observations()){String kind=WifiInsights.risk(r.security);counts.put(kind,counts.getOrDefault(kind,0)+1);if(!kind.equals("Other advertised protection"))flagged.append("• ").append(r.name).append(" ( ").append(r.security).append(" )\n");}
        StringBuilder b=new StringBuilder();for(Map.Entry<String,Integer> e:counts.entrySet())b.append(e.getKey()).append(": ").append(e.getValue()).append("\n");
        if(flagged.length()>0)b.append("\nNetworks to review:\n").append(flagged);
        b.append("\nBased solely on broadcast capabilities. This does not test passwords, router configuration or actual network security.");info("Security overview",b+sourceNote());
    }
    private String ipv4(int value){return value==0?"Not reported":(value&255)+"."+((value>>>8)&255)+"."+((value>>>16)&255)+"."+((value>>>24)&255);}
    private String mbps(int n){return n<0?"Not reported":n+" Mbps";}
    private void connectedDetails(){
        try{
            WifiInfo w=wifi.getConnectionInfo();if(w==null||w.getSupplicantState()!=SupplicantState.COMPLETED){info("Connected Wi-Fi","No completed Wi-Fi connection reported. Connect using Android Wi-Fi settings.");return;}
            String name=w.getSSID();if(name==null||"<unknown ssid>".equals(name))name="Not reported / redacted";
            String mac=w.getBSSID();if(mac==null||mac.equals("02:00:00:00:00:00"))mac="Not reported / redacted";
            StringBuilder b=new StringBuilder("SSID: "+name+"\nBSSID: "+mac+"\nRSSI: "+w.getRssi()+" dBm\nFrequency: "+w.getFrequency()+" MHz\nBand: "+WifiDetails.band(w.getFrequency())+"\nLink speed: "+mbps(w.getLinkSpeed())+"\nLocal IPv4: "+ipv4(w.getIpAddress()));
            if(Build.VERSION.SDK_INT>=29)b.append("\nTX link speed: ").append(mbps(w.getTxLinkSpeedMbps())).append("\nRX link speed: ").append(mbps(w.getRxLinkSpeedMbps()));
            if(Build.VERSION.SDK_INT>=30)b.append("\nWi-Fi standard: ").append(WifiDetails.standard(w.getWifiStandard()));
            DhcpInfo d=wifi.getDhcpInfo();if(d!=null)b.append("\nGateway (DHCP): ").append(ipv4(d.gateway)).append("\nDNS 1 (DHCP): ").append(ipv4(d.dns1)).append("\nDNS 2 (DHCP): ").append(ipv4(d.dns2));
            b.append("\n\nLink speed is the negotiated Wi-Fi rate, not internet speed. Android or the device may redact fields; DHCP fields may be absent or stale.");info("Connected Wi-Fi",b.toString());
        }catch(RuntimeException e){info("Connected Wi-Fi","Connection information unavailable: "+e.getClass().getSimpleName());}
    }
    private void compareScans(){
        if(!insights.compared){info("Scan comparison","At least two distinct updated scans with valid BSSIDs are needed. Cached or empty snapshots do not replace the comparison baseline.");return;}
        StringBuilder b=new StringBuilder("Fresh snapshots this session: "+insights.snapshots+"\nNewly seen: "+insights.added.size()+"\nNot seen in latest: "+insights.missing.size()+"\nSeen in both: "+insights.unchanged+"\n");
        for(String item:insights.added)b.append("\n+ ").append(item);for(String item:insights.missing)b.append("\n− ").append(item);
        b.append("\n\nComparison of two recent nonempty updated snapshots, excluding stale observations relative to the newest result. Not seen does not mean the router was switched off.");info("Scan comparison",b.toString());
    }
    private void manageFavorites(){
        if(favorites.isEmpty()){info("Saved favorites","Tap a network card, then Favorite to save its BSSID. Use Favorites only to filter the scan list.");return;}
        List<String> keys=new ArrayList<>(favorites);java.util.Collections.sort(keys);List<String> items=new ArrayList<>();for(String k:keys){String name="Not currently seen";for(ScanResult r:results)if(k.equals(favoriteKey(r))){name=ssid(r);break;}items.add(name+" • "+k);}
        new AlertDialog.Builder(this).setTitle("Saved favorites — tap to remove").setItems(items.toArray(new String[0]),(d,i)->new AlertDialog.Builder(this).setTitle("Remove favorite?").setMessage(keys.get(i)).setPositiveButton("Remove",(a,b)->{favorites.remove(keys.get(i));getPreferences(MODE_PRIVATE).edit().putStringSet("favorite_bssids",new HashSet<>(favorites)).apply();render();}).setNegativeButton("Cancel",null).show()).setNegativeButton("Close",null).show();
    }
    private File exportCache(){return new File(getCacheDir(),"wifi-export-pending.csv");}
    private void exportCsv(){
        if(!hasResults())return;
        new AlertDialog.Builder(this).setTitle("Export all scan results?").setMessage("CSV includes SSIDs, BSSIDs, signal, security and timestamps for all currently available results, including cached entries. Choose where to save it. Network identifiers can be sensitive.").setNegativeButton("Cancel",null).setPositiveButton("Choose location",(d,w)->prepareExport()).show();
    }
    private void prepareExport(){
        String date=new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss",Locale.US).format(new Date());
        try(Writer out=new OutputStreamWriter(new FileOutputStream(exportCache()),StandardCharsets.UTF_8)){
            out.write("SSID,BSSID,RSSI_dBm,Band,Channel,Frequency_MHz,Channel_width,Security,Age_seconds,Export_local_time,Source\r\n");
            long now=SystemClock.elapsedRealtimeNanos()/1000L;
            for(ScanResult r:results){String[] cells={ssid(r),bssid(r),Integer.toString(r.level),WifiDetails.band(r.frequency),channelText(r),Integer.toString(r.frequency),WifiDetails.width(r.channelWidth),WifiDetails.security(r.capabilities),r.timestamp>0?Long.toString(Math.max(0,(now-r.timestamp)/1000000L)):"",date,origin};
                for(int i=0;i<cells.length;i++){if(i>0)out.write(',');out.write(i==2?cells[i]:WifiInsights.csvCell(cells[i]));}out.write("\r\n");}
        }catch(IOException e){exportCache().delete();info("Export failed",e.getClass().getSimpleName());return;}
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("text/csv");i.putExtra(Intent.EXTRA_TITLE,"GeoWiFi_"+date+".csv");
        try{startActivityForResult(i,REQ_EXPORT);}catch(RuntimeException e){exportCache().delete();info("Export failed","No compatible file picker available.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(request!=REQ_EXPORT)return;File file=exportCache();
        if(result!=RESULT_OK||data==null||data.getData()==null){file.delete();return;}
        try(InputStream in=new FileInputStream(file);OutputStream out=getContentResolver().openOutputStream(data.getData(),"w")){
            if(out==null)throw new IOException("Cannot open output");byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);out.flush();Toast.makeText(this,"CSV exported",Toast.LENGTH_LONG).show();
        }catch(IOException|RuntimeException e){info("Export failed","Could not save CSV: "+e.getClass().getSimpleName());}finally{file.delete();}
    }

}
