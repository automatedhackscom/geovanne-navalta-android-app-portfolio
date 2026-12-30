package com.geonavalta.appshare;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.*;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.text.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    static volatile boolean visible;
    private static final int BG=0xff101823,PANEL=0xff192636,LINE=0xff2c4053,
        TEXT=0xffedf6ff,MUTED=0xffa6b9cd,ACCENT=0xff4ce2c1,INK=0xff0d2928;
    private static final int OPEN=100, SAVE=101, NOTIF=102;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Set<String> selected=new LinkedHashSet<>();
    private List<AppArchive.App> apps=new ArrayList<>(),shown=new ArrayList<>();
    private LinearLayout root,body,nav;private TextView selectionLabel,statusLabel,transferState,linkLabel,metrics;
    private ProgressBar progress;
    private AppAdapter adapter;
    private boolean busy=false,showSystem=false,descending=false,alive=true;
    private String query="",sort="Name";
    private int tab=0,minutes=15;
    private File pendingSave;
    private final Runnable poll=new Runnable(){
        @Override public void run(){
            if(!alive)return;
            if(tab==1)updateTransfer();
            ui.postDelayed(this,1000);
        }
    };
    interface Task<T>{T run()throws Exception;}
    interface Done<T>{void run(T value)throws Exception;}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,i)->{
                android.graphics.Insets bars=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                android.graphics.Insets ime=i.getInsets(WindowInsets.Type.ime());
                v.setPadding(bars.left,bars.top,bars.right,Math.max(bars.bottom,ime.bottom));return i;
            });
        }
        setContentView(root);
        LinearLayout head=vertical();head.setPadding(dp(20),dp(16),dp(20),dp(12));
        LinearLayout brand=row();brand.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.ic_app);
        brand.addView(logo,new LinearLayout.LayoutParams(dp(46),dp(46)));
        LinearLayout words=vertical();words.setPadding(dp(12),0,0,0);
        words.addView(title("Geo AppShare",24));words.addView(label("Local app transfer • No account needed"));
        brand.addView(words,new LinearLayout.LayoutParams(0,-2,1));head.addView(brand);
        root.addView(head);
        nav=row();nav.setPadding(dp(12),0,dp(12),dp(8));root.addView(nav);
        statusLabel=label("Ready");statusLabel.setPadding(dp(20),dp(3),dp(20),dp(4));root.addView(statusLabel);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setVisibility(View.GONE);root.addView(progress,new LinearLayout.LayoutParams(-1,dp(4)));
        body=vertical();root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        refreshTabs();renderApps();loadApps(); ui.post(poll);
        handleIncoming(getIntent());
    }
    @Override protected void onResume(){super.onResume();visible=true;if(tab==1)updateTransfer();}
    @Override protected void onPause(){visible=false;super.onPause();}
    @Override protected void onDestroy(){alive=false;ui.removeCallbacks(poll);worker.shutdownNow();super.onDestroy();}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);handleIncoming(intent);}
    private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private LinearLayout vertical(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.VERTICAL);return x;}
    private LinearLayout row(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.HORIZONTAL);return x;}
    private TextView text(String content,int sp,int color,boolean bold){
        TextView t=new TextView(this);t.setText(content);t.setTextSize(sp);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private TextView title(String s,int sp){return text(s,sp,TEXT,true);}
    private TextView label(String s){return text(s,13,MUTED,false);}
    private TextView para(String s){TextView t=text(s,15,TEXT,false);t.setLineSpacing(dp(2),1.05f);return t;}
    private Button button(String s,boolean primary,Runnable action){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(13);b.setTextColor(primary?INK:TEXT);
        b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setMinHeight(dp(46));b.setMinimumHeight(dp(46));
        b.setPadding(dp(12),dp(9),dp(12),dp(9));b.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x33ffffff),shape(primary?ACCENT:PANEL,12),null));
        b.setOnClickListener(v->action.run());return b;
    }
    private void addButton(LinearLayout parent,String label,boolean primary,Runnable action){
        Button b=button(label,primary,action);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(8);parent.addView(b,p);
    }
    private void addEqual(LinearLayout parent,String label,boolean primary,Runnable action){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),dp(3),dp(3),dp(3));
        parent.addView(button(label,primary,action),p);
    }
    private LinearLayout card(LinearLayout parent){
        LinearLayout c=vertical();c.setBackground(shape(PANEL,16));c.setPadding(dp(16),dp(16),dp(16),dp(16));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);parent.addView(c,p);return c;
    }
    private LinearLayout scroller(){
        ScrollView s=new ScrollView(this);s.setFillViewport(false);LinearLayout inner=vertical();inner.setPadding(dp(16),dp(6),dp(16),dp(20));
        s.addView(inner,new ScrollView.LayoutParams(-1,-2));body.addView(s,new LinearLayout.LayoutParams(-1,-1));return inner;
    }
    private void refreshTabs(){
        nav.removeAllViews();
        String[] tabs={"Apps","Wi-Fi","Vault","History"};
        for(int i=0;i<tabs.length;i++){final int ix=i;addEqual(nav,tabs[i],i==tab,()->switchTab(ix));}
    }
    private void switchTab(int t){
        tab=t;refreshTabs();body.removeAllViews();
        if(t==0)renderApps();else if(t==1)renderTransfer();else if(t==2)renderVault();else renderHistory();
    }
    private void state(String s){statusLabel.setText(s);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void error(Exception e){String s=e.getMessage()==null?e.toString():e.getMessage();state("Error: "+s);new AlertDialog.Builder(this).setTitle("Could not finish").setMessage(s).setPositiveButton("OK",null).show();}
    private <T> void run(String label,Task<T> task,Done<T> done){
        if(busy){toast("Please wait for the current operation");return;}
        busy=true;state(label);progress.setIndeterminate(true);progress.setVisibility(View.VISIBLE);
        worker.execute(()->{
            try{
                T value=task.run();
                ui.post(()->{
                    if(!alive)return;busy=false;progress.setVisibility(View.GONE);state("Ready");
                    try{done.run(value);}catch(Exception e){error(e);}
                });
            }catch(Exception e){ui.post(()->{if(!alive)return;busy=false;progress.setVisibility(View.GONE);error(e);});}
        });
    }
    private void loadApps(){
        run("Scanning installed apps…",()->AppArchive.list(this),list->{
            apps=list;Set<String> installed=new HashSet<>();for(AppArchive.App a:apps)installed.add(a.pkg);selected.retainAll(installed);
            if(tab==0)filter();state(apps.size()+" installed packages found");
        });
    }
    private void renderApps(){
        body.removeAllViews();LinearLayout controls=vertical();controls.setPadding(dp(16),0,dp(16),dp(4));
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextSize(15);search.setHint("Search apps or package names");
        search.setText(query);controls.addView(search,new LinearLayout.LayoutParams(-1,dp(52)));
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){query=s.toString();filter();}
            public void afterTextChanged(Editable e){}
        });
        LinearLayout filters=row();CheckBox sys=new CheckBox(this);sys.setText("System apps");sys.setTextSize(13);sys.setChecked(showSystem);
        filters.addView(sys,new LinearLayout.LayoutParams(0,dp(46),1));
        sys.setOnCheckedChangeListener((v,on)->{showSystem=on;filter();});
        Button sortBtn=button("Sort: "+sort+(descending?" ↓":" ↑"),false,()->{
            String[] choices={"Name ascending","Name descending","Size ascending","Size descending","Package ascending"};
            new AlertDialog.Builder(this).setTitle("Sort apps").setItems(choices,(d,i)->{
                sort=i<2?"Name":i<4?"Size":"Package";descending=i==1||i==3;renderApps();
            }).show();
        });filters.addView(sortBtn,new LinearLayout.LayoutParams(0,dp(46),1));
        controls.addView(filters);body.addView(controls);
        LinearLayout select=row();select.setPadding(dp(13),0,dp(13),0);
        addEqual(select,"Select visible",false,()->{for(AppArchive.App a:shown){if(selected.size()>=100)break;selected.add(a.pkg);}filter();});
        addEqual(select,"Clear",false,()->{selected.clear();filter();});
        addEqual(select,"Refresh",false,this::loadApps);body.addView(select);
        ListView list=new ListView(this);list.setDivider(new android.graphics.drawable.ColorDrawable(LINE));list.setDividerHeight(dp(1));
        list.setPadding(dp(12),dp(3),dp(12),dp(3));list.setClipToPadding(false);
        adapter=new AppAdapter();list.setAdapter(adapter);body.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bottom=vertical();bottom.setPadding(dp(13),dp(7),dp(13),dp(10));
        selectionLabel=title("",15);bottom.addView(selectionLabel);
        LinearLayout buttons=row();addEqual(buttons,"Pair & install",true,()->prepare("direct"));addEqual(buttons,"Bluetooth",false,()->prepare("bluetooth"));
        addEqual(buttons,"Save",false,()->prepare("save"));bottom.addView(buttons);
        LinearLayout exports=row();addEqual(exports,"Extract to vault",false,()->prepare("vault"));addEqual(exports,"Legacy Wi-Fi export",false,()->prepare("wifi"));bottom.addView(exports);body.addView(bottom);filter();
    }
    private void filter(){
        String q=query.trim().toLowerCase(Locale.ROOT);ArrayList<AppArchive.App> list=new ArrayList<>();
        for(AppArchive.App a:apps)if((showSystem||!a.system)&&(a.label.toLowerCase(Locale.ROOT).contains(q)||a.pkg.toLowerCase(Locale.ROOT).contains(q)))list.add(a);
        Comparator<AppArchive.App> cmp;
        if(sort.equals("Size"))cmp=Comparator.comparingLong(a->a.bytes);
        else if(sort.equals("Package"))cmp=Comparator.comparing(a->a.pkg,String.CASE_INSENSITIVE_ORDER);
        else cmp=Comparator.comparing(a->a.label,String.CASE_INSENSITIVE_ORDER);
        if(descending)cmp=cmp.reversed();list.sort(cmp.thenComparing(a->a.pkg));shown=list;
        if(adapter!=null)adapter.notifyDataSetChanged();
        if(selectionLabel!=null){long bytes=0;for(AppArchive.App a:apps)if(selected.contains(a.pkg))bytes+=a.bytes;
            selectionLabel.setText(selected.size()+" selected  •  "+FilesUtil.human(bytes)+"  •  "+shown.size()+" visible");}
    }
    private void toggle(AppArchive.App a){
        if(!selected.remove(a.pkg)){
            if(selected.size()>=100){toast("Maximum 100 apps in one batch");return;}
            selected.add(a.pkg);
        }filter();
    }
    private class AppAdapter extends BaseAdapter{
        public int getCount(){return shown.size();} public Object getItem(int p){return shown.get(p);}public long getItemId(int p){return p;}
        public View getView(int position,View old,android.view.ViewGroup parent){
            AppArchive.App a=shown.get(position);LinearLayout r=row();r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(8),dp(9),dp(8),dp(9));r.setBackground(shape(selected.contains(a.pkg)?0xff1d3b40:BG,10));
            ImageView icon=new ImageView(MainActivity.this);
            try{icon.setImageDrawable(a.info.loadIcon(getPackageManager()));}catch(Exception e){icon.setImageResource(R.drawable.ic_app);}
            r.addView(icon,new LinearLayout.LayoutParams(dp(46),dp(46)));
            LinearLayout labels=vertical();labels.setPadding(dp(10),0,dp(5),0);
            TextView name=title(a.label,16);name.setMaxLines(1);name.setEllipsize(TextUtils.TruncateAt.END);labels.addView(name);
            TextView pkg=label(a.pkg);pkg.setMaxLines(1);pkg.setEllipsize(TextUtils.TruncateAt.END);labels.addView(pkg);
            labels.addView(label(FilesUtil.human(a.bytes)+"  •  "+(a.split()?"Split APK":"APK")+(a.system?"  •  System":"")));
            r.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            CheckBox c=new CheckBox(MainActivity.this);c.setContentDescription("Select "+a.label);c.setChecked(selected.contains(a.pkg));
            c.setOnClickListener(v->toggle(a));r.addView(c);
            labels.setOnClickListener(v->details(a));icon.setOnClickListener(v->details(a));r.setOnClickListener(v->toggle(a));return r;
        }
    }
    private void details(AppArchive.App a){
        new AlertDialog.Builder(this).setTitle(a.label).setMessage("Package: "+a.pkg+"\nVersion: "+a.version+" ("+a.code+")\nCode size: "+FilesUtil.human(a.bytes)+
            "\nFormat: "+(a.split()?"Split APK set":"Single APK")+"\nType: "+(a.system?"System":"User app")+
            "\n\nOnly installation files are shared, not private data.")
            .setPositiveButton(selected.contains(a.pkg)?"Deselect":"Select",(d,w)->toggle(a)).setNegativeButton("Close",null).show();
    }
    private List<AppArchive.App> selection(){
        ArrayList<AppArchive.App> list=new ArrayList<>();for(AppArchive.App a:apps)if(selected.contains(a.pkg))list.add(a);return list;
    }
    private void prepare(String mode){
        if(busy){toast("Please wait for the current operation");return;}
        List<AppArchive.App> list=selection();if(list.isEmpty()){toast("Select at least one app");return;}
        if(mode.equals("wifi")||mode.equals("direct")){
            if(ShareService.starting||ShareService.current!=null||ShareService.direct!=null){toast("Stop the active Wi-Fi session first");switchTab(1);return;}
            chooseAddress(ip->{if(mode.equals("direct"))startDirect(list,ip);else prepareFiles(list,mode,ip);});
        }else prepareFiles(list,mode,null);
    }
    private void prepareFiles(List<AppArchive.App> list,String mode,String ip){
        run("Extracting "+list.size()+" app(s)…",()->{
            File job=AppArchive.job(this);List<File> files=new ArrayList<>();long total=0;
            try{
                for(AppArchive.App a:list){if(a.bytes>FilesUtil.MAX_BYTES-total)throw new IOException("Batch exceeds 4 GiB");total+=a.bytes;}
                if(job.getUsableSpace()<total+32L*1024*1024)throw new IOException("Not enough storage");
                for(AppArchive.App a:list)files.add(AppArchive.extract(a,job));
                return files;
            }catch(Exception e){FilesUtil.delete(job);throw e;}
        },files->{
            record(this,"Extracted "+files.size()+" installed app(s)");
            if(mode.equals("wifi"))startWifi(files.get(0).getParentFile(),ip);
            else if(mode.equals("bluetooth"))bundleAndShare(files,true);
            else if(mode.equals("save")){
                if(files.size()==1)saveFile(files.get(0));else bundleAndShare(files,false);
            }else{switchTab(2);toast("APK files saved to vault");}
        });
    }
    interface AddressChoice{void chosen(String ip);}
    private List<String> addresses(){
        LinkedHashSet<String> list=new LinkedHashSet<>();
        try{
            ConnectivityManager cm=getSystemService(ConnectivityManager.class);
            for(Network n:cm.getAllNetworks()){
                NetworkCapabilities cap=cm.getNetworkCapabilities(n);
                if(cap==null||!cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))continue;
                LinkProperties lp=cm.getLinkProperties(n);if(lp!=null)for(LinkAddress la:lp.getLinkAddresses()){
                    String s=la.getAddress().getHostAddress();if(FilesUtil.localIpv4(s))list.add(s);
                }
            }
            Enumeration<NetworkInterface> ni=NetworkInterface.getNetworkInterfaces();
            while(ni.hasMoreElements()){
                NetworkInterface net=ni.nextElement();String name=net.getName().toLowerCase(Locale.ROOT);
                if(!net.isUp()||!(name.contains("wlan")||name.contains("wifi")||name.startsWith("ap")||name.contains("softap")))continue;
                for(InetAddress a:Collections.list(net.getInetAddresses()))if(FilesUtil.localIpv4(a.getHostAddress()))list.add(a.getHostAddress());
            }
        }catch(Exception ignored){}
        return new ArrayList<>(list);
    }
    private void chooseAddress(AddressChoice choice){
        List<String> ips=addresses();
        if(ips.isEmpty()){
            new AlertDialog.Builder(this).setTitle("Connect to Wi-Fi or hotspot")
                .setMessage("Connect both phones to the same Wi-Fi network, or enable a phone hotspot and connect the other device. Then try again. Some hotspot implementations do not expose their local IP.")
                .setPositiveButton("Wi-Fi settings",(d,w)->startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS))).setNegativeButton("Cancel",null).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Choose Wi-Fi / hotspot address")
            .setItems(ips.toArray(new String[0]),(d,w)->choice.chosen(ips.get(w))).setNegativeButton("Cancel",null).show();
    }
    private void startDirect(List<AppArchive.App> apps,String ip){
        ArrayList<String> packages=new ArrayList<>();
        for(AppArchive.App a:apps)packages.add(a.pkg);
        Intent in=new Intent(this,ShareService.class).putExtra("ip",ip).putStringArrayListExtra("directPackages",packages).putExtra("minutes",minutes);
        try{
            ShareService.starting=true;ShareService.status="Preparing direct pairing…";
            startForegroundService(in);record(this,"Started direct pairing for "+packages.size()+" app(s)");switchTab(1);
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIF);
        }catch(Exception e){ShareService.starting=false;error(e);}
    }
    private String activeLink(){
        DirectServer direct=ShareService.direct;
        if(direct!=null&&direct.active())return direct.code();
        TransferServer legacy=ShareService.current;
        return legacy!=null&&legacy.active()?legacy.url():null;
    }
    private void startWifi(File folder,String ip){
        Intent in=new Intent(this,ShareService.class).putExtra("ip",ip).putExtra("folder",folder.getName()).putExtra("minutes",minutes);
        try{
            ShareService.starting=true;ShareService.status="Starting foreground Wi-Fi service…";
            startForegroundService(in);record(this,"Started Wi-Fi share session for "+minutes+" min");switchTab(1);
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIF);
        }catch(Exception e){ShareService.starting=false;error(e);}
    }
    private void renderTransfer(){
        LinearLayout pane=scroller();LinearLayout session=card(pane);session.addView(title("Pair devices over Wi-Fi",21));
        session.addView(label("Direct installation streams installed package parts without exporting APK or ZIP files."));
        transferState=label("");session.addView(transferState);
        linkLabel=para("");linkLabel.setTextIsSelectable(true);linkLabel.setPadding(0,dp(12),0,dp(12));session.addView(linkLabel);
        metrics=label("");session.addView(metrics);
        LinearLayout action=row();
        addEqual(action,"Copy code",true,()->{
            String code=activeLink();if(code==null){toast("No active pairing code");return;}
            ClipData clip=ClipData.newPlainText("AppShare pairing",code);
            if(Build.VERSION.SDK_INT>=33){android.os.PersistableBundle extras=new android.os.PersistableBundle();extras.putBoolean("android.content.extra.IS_SENSITIVE",true);clip.getDescription().setExtras(extras);}
            getSystemService(android.content.ClipboardManager.class).setPrimaryClip(clip);toast("Pairing code copied");
        });
        addEqual(action,"Share code",false,()->{
            String code=activeLink();if(code==null){toast("No active pairing code");return;}
            new AlertDialog.Builder(this).setTitle("Share with trusted receiver only")
                .setMessage("Anyone with this temporary code can receive the selected apps until the session ends. Send it privately.")
                .setPositiveButton("Share code",(d,w)->startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,code),"Share pairing code")))
                .setNegativeButton("Cancel",null).show();
        });session.addView(action);
        addButton(session,"Stop sharing",false,()->{stopService(new Intent(this,ShareService.class));ShareService.status="Wi-Fi session stopped";updateTransfer();record(this,"Stopped Wi-Fi sharing");});
        Button ttl=button("Link expiry: "+minutes+" min",false,()->{
            String[] values={"5 minutes","15 minutes","30 minutes","60 minutes"};int[] times={5,15,30,60};
            new AlertDialog.Builder(this).setTitle("New session duration").setItems(values,(d,w)->{minutes=times[w];body.removeAllViews();renderTransfer();}).show();
        });LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-1,-2);tp.topMargin=dp(8);session.addView(ttl,tp);
        addButton(session,"Select apps to share",true,()->switchTab(0));
        LinearLayout recv=card(pane);recv.addView(title("Receive from another phone",20));
        recv.addView(label("Paste the private pairing code from the sender. Both phones must have Geo AppShare installed and be on the same network."));
        EditText url=new EditText(this);url.setSingleLine(false);url.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);
        url.setHint("geoappshare://pair/…");recv.addView(url,new LinearLayout.LayoutParams(-1,-2));
        addButton(recv,"Pair and choose app",true,()->{
            String code=url.getText().toString().trim();
            if(code.startsWith("geoappshare://"))receiveDirect(code);
            else if(code.startsWith("http://"))new AlertDialog.Builder(this).setTitle("Legacy download")
                .setMessage("This is an unencrypted legacy file-download link. It saves packages to the vault. Use only on trusted Wi-Fi.")
                .setPositiveButton("Continue",(d,w)->receive(code)).setNegativeButton("Cancel",null).show();
            else toast("Paste the full Geo AppShare pairing code");
        });
        addButton(recv,"Import Bluetooth / downloaded file",false,this::openImport);
        LinearLayout help=card(pane);help.addView(title("Connection tips",18));
        help.addView(para("1. Connect both devices to the same Wi-Fi or hotspot.\n2. Select apps and tap Pair & install on the sender.\n3. Copy the pairing code to the receiving Geo AppShare.\n4. Choose an app, then approve installation in Android when prompted. No file is saved to Downloads or vault."));
        help.addView(label("Direct pairing uses encrypted TLS and a pinned certificate. Android security, app compatibility and signing rules still apply. Legacy Wi-Fi export uses unencrypted HTTP."));
        updateTransfer();
    }
    private void updateTransfer(){
        if(transferState==null||linkLabel==null||metrics==null)return;
        TransferServer s=ShareService.current;
        transferState.setText(ShareService.status);
        DirectServer d=ShareService.direct;
        if(d!=null&&d.active()){
            long seconds=Math.max(0,(d.expiresAt-System.currentTimeMillis())/1000);
            linkLabel.setText(d.code());metrics.setText(d.itemCount()+" apps • "+d.completed.get()+" completed streams\n"+
                FilesUtil.human(d.sentBytes.get())+" sent • "+String.format(Locale.US,"%02d:%02d",seconds/60,seconds%60)+" remaining");
            return;
        }
        if(s==null||!s.active()){
            linkLabel.setText(ShareService.starting?"Preparing…":"No active link");
            metrics.setText("Select apps to start a new session");
        }else{
            long seconds=Math.max(0,(s.expiresAt-System.currentTimeMillis())/1000);
            linkLabel.setText(s.url());metrics.setText(s.itemCount()+" apps • "+s.completed.get()+" completed downloads\n"+
                FilesUtil.human(s.sentBytes.get())+" sent • "+String.format(Locale.US,"%02d:%02d",seconds/60,seconds%60)+" remaining");
        }
    }
    private void receiveDirect(String code){
        run("Pairing securely…",()->DirectInstall.catalog(this,code),catalog->{
            record(this,"Paired with a direct app sender");
            chooseDirect(catalog);
        });
    }
    private void chooseDirect(DirectInstall.Catalog catalog){
        String[] labels=new String[catalog.items.size()];
        for(int i=0;i<labels.length;i++)labels[i]=catalog.items.get(i).summary();
        new AlertDialog.Builder(this).setTitle("Choose an app to install")
            .setItems(labels,(d,w)->reviewDirect(catalog,w)).setNegativeButton("Close",null).show();
    }
    private void reviewDirect(DirectInstall.Catalog catalog,int index){
        DirectWire.Item item=catalog.items.get(index);
        if(!getPackageManager().canRequestPackageInstalls()){
            new AlertDialog.Builder(this).setTitle("Android installation permission")
                .setMessage("Allow installation from Geo AppShare if permitted by your device policy. Return, pair again and choose the app. This cannot override Android security restrictions.")
                .setPositiveButton("Open settings",(d,w)->startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName()))))
                .setNegativeButton("Cancel",null).show();return;
        }
        new AlertDialog.Builder(this).setTitle("Review direct installation")
            .setMessage(item.summary()+"\n\nInstall from this trusted paired sender? Android validates the package and may ask you to confirm. No standalone file will be saved.")
            .setPositiveButton("Stream & install",(d,w)->run("Streaming to Android installer…",()->{
                try{DirectInstall.install(this,catalog,index,(name,n,total)->ui.post(()->{
                    if(!alive)return;state("Staging "+name+" • "+FilesUtil.human(n)+" / "+FilesUtil.human(total));
                    progress.setIndeterminate(false);progress.setMax(100);progress.setProgress((int)(n*100/total));
                }));}catch(Exception ex){record(this,"Direct transfer or staging failed: "+item.pkg);throw ex;}return item;
            },app->{record(this,"Submitted direct install: "+app.pkg);toast("Package verified. Follow Android installation confirmation.");}))
            .setNegativeButton("Cancel",null).show();
    }
    private void receive(String raw){
        run("Connecting to sender…",()->{
            URL url=TransferClient.base(raw);
            return new AbstractMap.SimpleImmutableEntry<>(url,TransferClient.catalog(this,url));
        },entry->{
            List<TransferClient.Item> items=entry.getValue();String[] labels=new String[items.size()];boolean[] checks=new boolean[items.size()];
            for(int i=0;i<items.size();i++){labels[i]=items.get(i).toString();checks[i]=true;}
            new AlertDialog.Builder(this).setTitle("Choose apps to download")
                .setMultiChoiceItems(labels,checks,(d,w,on)->checks[w]=on)
                .setPositiveButton("Download",(d,w)->{
                    List<TransferClient.Item> chosen=new ArrayList<>();for(int i=0;i<checks.length;i++)if(checks[i])chosen.add(items.get(i));
                    if(chosen.isEmpty()){toast("Select at least one app");return;}
                    run("Downloading…",()->TransferClient.receive(this,entry.getKey(),chosen,(name,n,total)->ui.post(()->{
                        if(!alive)return;state("Receiving "+name+" • "+FilesUtil.human(n)+" / "+FilesUtil.human(total));
                        progress.setIndeterminate(false);progress.setMax(100);progress.setProgress((int)(n*100/total));
                    })),files->{record(this,"Received "+files.size()+" app(s) with SHA-256 verification");switchTab(2);toast("Download verified and saved");});
                }).setNegativeButton("Cancel",null).show();
        });
    }
    private void bundleAndShare(List<File> files,boolean bluetooth){
        run("Creating portable ZIP…",()->{
            File dir=AppArchive.job(this);File out=new File(dir,"AppShare_bundle.zip");List<String> names=new ArrayList<>();
            for(File f:files)names.add(f.getName());
            try{FilesUtil.zip(out,files,names);return out;}catch(Exception e){FilesUtil.delete(dir);throw e;}
        },archive->{if(bluetooth)shareBluetooth(archive);else saveFile(archive);});
    }
    private void shareBluetooth(File archive){
        Uri uri=ShareProvider.uri(this,archive);
        Intent send=new Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM,uri);
        send.setClipData(ClipData.newRawUri("AppShare ZIP",uri));send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivity(Intent.createChooser(send,"Choose Bluetooth (if available)"));record(this,"Prepared Bluetooth ZIP; waiting for system share");}
        catch(Exception e){error(new IOException("No compatible system sharing app. Save ZIP instead.",e));}
    }
    private void saveFile(File f){
        pendingSave=f;
        Intent in=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(f.getName().endsWith(".apk")?"application/vnd.android.package-archive":"application/zip")
            .putExtra(Intent.EXTRA_TITLE,f.getName());
        try{startActivityForResult(in,SAVE);}catch(Exception e){pendingSave=null;error(e);}
    }
    private void openImport(){
        Intent in=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE)
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        try{startActivityForResult(in,OPEN);}catch(Exception e){error(e);}
    }
    private void importUris(List<Uri> uris){
        if(uris.isEmpty())return;
        if(uris.size()>100){toast("Maximum 100 files per import");return;}
        run("Importing app packages…",()->{
            List<File> files=new ArrayList<>();
            for(Uri u:uris)files.addAll(AppArchive.importUri(this,u));
            return files;
        },files->{record(this,"Imported "+files.size()+" app package(s)");switchTab(2);toast("Imported to vault");});
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null){if(request==SAVE)pendingSave=null;return;}
        if(request==OPEN){
            List<Uri> uris=new ArrayList<>();if(data.getClipData()!=null){ClipData c=data.getClipData();for(int i=0;i<c.getItemCount();i++)uris.add(c.getItemAt(i).getUri());}
            else if(data.getData()!=null)uris.add(data.getData());importUris(uris);
        }else if(request==SAVE&&pendingSave!=null&&data.getData()!=null){
            File f=pendingSave;pendingSave=null;Uri dest=data.getData();
            run("Saving archive…",()->{
                try(InputStream in=new FileInputStream(f);OutputStream out=getContentResolver().openOutputStream(dest,"w")){
                    if(out==null)throw new IOException("Cannot open destination");
                    FilesUtil.copy(in,out,FilesUtil.MAX_BYTES);
                }return f;
            },file->{record(this,"Saved "+file.getName()+" to chosen location");toast("File saved successfully");});
        }
    }
    private void handleIncoming(Intent in){
        if(in==null)return;String action=in.getAction();List<Uri> list=new ArrayList<>();
        if(Intent.ACTION_SEND.equals(action)){
            Uri u=Build.VERSION.SDK_INT>=33?in.getParcelableExtra(Intent.EXTRA_STREAM,Uri.class):in.getParcelableExtra(Intent.EXTRA_STREAM);
            if(u!=null)list.add(u);
        }else if(Intent.ACTION_SEND_MULTIPLE.equals(action)){
            ArrayList<Uri> u=Build.VERSION.SDK_INT>=33?in.getParcelableArrayListExtra(Intent.EXTRA_STREAM,Uri.class):in.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if(u!=null)list.addAll(u);
        }
        if(!list.isEmpty()){
            setIntent(new Intent(this,MainActivity.class));
            new AlertDialog.Builder(this).setTitle("Import shared file(s)?").setMessage("Only import Android packages from senders you trust.")
                .setPositiveButton("Import",(d,w)->importUris(list)).setNegativeButton("Cancel",null).show();
        }
    }
    private void renderVault(){
        LinearLayout pane=scroller(),header=card(pane);
        header.addView(title("APK vault",21));header.addView(label("Extracted and received packages • tap any file for actions"));
        LinearLayout actions=row();addEqual(actions,"Import",true,this::openImport);addEqual(actions,"Clean vault",false,this::clean);header.addView(actions);
        try{
            List<File> files=AppArchive.all(this);long total=0;for(File f:files)total+=f.length();
            header.addView(label(files.size()+" packages • "+FilesUtil.human(total)));
            if(files.isEmpty())pane.addView(label("No packages yet. Extract or receive an app to get started."));
            for(File f:files){
                LinearLayout c=card(pane);TextView name=title(f.getName(),15);name.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);c.addView(name);
                c.addView(label(FilesUtil.human(f.length())+"  •  "+(f.getName().endsWith(".apk")?"APK":"Split package")));
                LinearLayout r=row();addEqual(r,"Install",true,()->install(f));addEqual(r,"Actions",false,()->fileMenu(f));c.addView(r);
            }
        }catch(Exception e){error(e);}
    }
    private void fileMenu(File f){
        String[] actions={"Share through Bluetooth / system","Save file to device","Calculate SHA-256","Delete from vault"};
        new AlertDialog.Builder(this).setTitle(f.getName()).setItems(actions,(d,w)->{
            if(w==0)bundleAndShare(Collections.singletonList(f),true);
            if(w==1)saveFile(f);
            if(w==2)run("Calculating SHA-256…",()->FilesUtil.sha(f),hash->new AlertDialog.Builder(this).setTitle("SHA-256").setMessage(hash)
                .setPositiveButton("Copy",(a,b)->getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("SHA-256",hash)))
                .setNegativeButton("Close",null).show());
            if(w==3){
                if(busy||ShareService.starting||ShareService.current!=null){toast("Stop Wi-Fi sharing and finish other operations first");return;}
                new AlertDialog.Builder(this).setTitle("Delete package?").setMessage("This removes only the saved copy, not the installed app.")
                    .setPositiveButton("Delete",(a,b)->{
                        if(f.delete()){record(this,"Deleted "+f.getName());switchTab(2);}else toast("Cannot delete file");
                    }).setNegativeButton("Cancel",null).show();
            }
        }).show();
    }
    private void clean(){
        if(busy||ShareService.starting||ShareService.current!=null){toast("Stop sharing and finish other operations first");return;}
        new AlertDialog.Builder(this).setTitle("Clear the vault?")
            .setMessage("All saved app archives and Bluetooth bundles will be removed. Installed apps and files exported elsewhere are unaffected. Wait until any Bluetooth send is complete.")
            .setPositiveButton("Clear",(d,w)->run("Cleaning vault…",()->{File root=AppArchive.vault(this);File[] files=root.listFiles();if(files!=null)for(File f:files)FilesUtil.delete(f);return root;},
                r->{record(this,"Cleared app vault");switchTab(2);toast("Vault cleaned");})).setNegativeButton("Cancel",null).show();
    }
    private void install(File f){
        if(busy){toast("Finish the current operation first");return;}
        if(!getPackageManager().canRequestPackageInstalls()){
            new AlertDialog.Builder(this).setTitle("Allow app installation")
                .setMessage("Android requires permission to install packages from Geo AppShare. Enable it on the next screen, return here, and tap Install again.")
                .setPositiveButton("Open settings",(d,w)->startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName()))))
                .setNegativeButton("Cancel",null).show();return;
        }
        new AlertDialog.Builder(this).setTitle("Review installation").setMessage("Install "+f.getName()+" using Android's package installer? Only install trusted apps. Split packages may not match this device.")
            .setPositiveButton("Continue",(d,w)->run("Staging package…",()->{InstallManager.install(this,f);return f;},
                file->{record(this,"Submitted install session: "+file.getName());toast("Follow Android's installation confirmation");}))
            .setNegativeButton("Cancel",null).show();
    }
    static synchronized void record(Context c,String event){
        android.content.SharedPreferences p=c.getSharedPreferences("history",MODE_PRIVATE);
        String stamp=new SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.US).format(new Date());
        String[] lines=(stamp+"  •  "+event.replace('\n',' ')+"\n"+p.getString("entries","")).split("\\n");
        StringBuilder b=new StringBuilder();for(int i=0;i<Math.min(100,lines.length);i++)b.append(lines[i]).append('\n');
        p.edit().putString("entries",b.toString()).apply();
    }
    private void renderHistory(){
        LinearLayout pane=scroller(),head=card(pane);head.addView(title("Transfer activity",21));
        head.addView(label("Local device history • latest 100 events"));
        addButton(head,"Clear history",false,()->new AlertDialog.Builder(this).setTitle("Clear activity history?")
            .setPositiveButton("Clear",(d,w)->{getSharedPreferences("history",MODE_PRIVATE).edit().remove("entries").apply();switchTab(3);})
            .setNegativeButton("Cancel",null).show());
        String logs=getSharedPreferences("history",MODE_PRIVATE).getString("entries","");
        if(logs.isEmpty())pane.addView(label("No activity recorded yet."));
        else for(String line:logs.split("\\n"))if(!line.isEmpty()){LinearLayout c=card(pane);c.addView(para(line));}
        LinearLayout info=card(pane);info.addView(title("About Geo AppShare",18));
        info.addView(para("Version 2.0.0 • Android 8.0+\nShares APK installation files only. No accounts, private app data, contacts or passwords are collected."));
    }
}
