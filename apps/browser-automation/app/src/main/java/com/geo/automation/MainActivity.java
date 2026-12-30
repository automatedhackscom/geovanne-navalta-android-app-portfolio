package com.geo.automation;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.net.http.SslError;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Native Android automation workspace. No privileged WebView bridge, root access,
 * remote controller, or background stealth. All actions are user initiated.
 */
public class MainActivity extends Activity implements Runner.Host {
    private static final int BG=0xff0b1220, CARD=0xff142033, FIELD=0xff1d2b40,
        INK=0xfff1f6ff, MUTED=0xff95a8c2, ACCENT=0xff37d6ba, DANGER=0xffff8294;
    private static final int IMPORT=10, EXPORT_FLOW=11, EXPORT_LOG=12, EXPORT_VARS=13,
        EXPORT_CAPTURE=14, EXPORT_REPORT=15, EXPORT_NETWORK=16;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ArrayList<WebView> tabs=new ArrayList<>();
    private final Map<WebView,Boolean> loadStates=new IdentityHashMap<>();
    private final ArrayList<String> network=new ArrayList<>();
    private final ArrayList<String> logs=new ArrayList<>();
    private WebView browser;
    private LinearLayout browserHost, browserPage, workflowPage, activityPage;
    private FrameLayout workspace;
    private EditText address, script;
    private TextView status, progressText, pageTitle, tabCount, stepCount, logView, runHistory, recordBadge;
    private ProgressBar runProgress, webProgress;
    private Button runButton,pauseButton,stopButton,recordButton;
    private final ArrayList<Button> navButtons=new ArrayList<>();
    private Runner runner;
    private SharedPreferences prefs;
    private JSONObject lastReport=new JSONObject();
    private File exportCapture;
    private boolean recording=false, destroyed=false, renderSteps=false;
    private int recordSession=0, currentPage=0;
    private LinearLayout stepPreview;
    private String pendingExport;
    private int repeats=1, defaultTimeout=30000, stepDelay=300;
    private boolean desktop=false, consoleLogging=false;
    private String searchProvider="https://www.google.com/search?q=";

    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private GradientDrawable rounded(int color,float radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private GradientDrawable framed(int color,int stroke,float radius){GradientDrawable d=rounded(color,radius);d.setStroke(dp(1),stroke);return d;}
    private TextView label(String s,float size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return v;
    }
    private void spacing(LinearLayout l,int px){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(-1,dp(px)));}
    private void pad(View v,int a){v.setPadding(dp(a),dp(a),dp(a),dp(a));}
    private LinearLayout card(){LinearLayout l=column();l.setBackground(framed(CARD,0xff22334b,16));pad(l,12);return l;}
    private Button action(String text, boolean primary,Runnable listener){
        Button b=new Button(this);b.setAllCaps(false);b.setText(text);b.setTextSize(12);
        b.setTextColor(primary?BG:INK);b.setMinHeight(dp(42));b.setMinimumHeight(dp(42));
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(6),0,dp(6),0);
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x337fffff),
            rounded(primary?ACCENT:FIELD,10),rounded(-1,10)));
        b.setOnClickListener(v->listener.run());return b;
    }
    private Button addButton(LinearLayout parent,String text,boolean primary,Runnable r){
        Button b=action(text,primary,r);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(44),1);
        p.setMargins(dp(3),dp(3),dp(3),dp(3));parent.addView(b,p);return b;
    }
    private EditText field(String hint,boolean multiline){
        EditText e=new EditText(this);e.setHint(hint);e.setTextColor(INK);e.setHintTextColor(MUTED);
        e.setTextSize(14);e.setBackground(framed(FIELD,0xff2c405b,10));pad(e,10);
        if(multiline){e.setGravity(Gravity.TOP);e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);}
        else{e.setSingleLine(true);e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);}
        return e;
    }
    private ScrollView scroll(LinearLayout content){ScrollView s=new ScrollView(this);s.setFillViewport(false);s.addView(content);return s;}
    private void hideKeyboard(){View v=getCurrentFocus();if(v!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(),0);}
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    private void alert(String title,String message){new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("OK",null).show();}
    private String time(){return new SimpleDateFormat("HH:mm:ss",Locale.US).format(new Date());}
    private String stamp(){return new SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.US).format(new Date());}

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("geo_settings",MODE_PRIVATE);
        repeats=prefs.getInt("repeats",1);defaultTimeout=prefs.getInt("timeout",30000);
        stepDelay=prefs.getInt("delay",300);desktop=prefs.getBoolean("desktop",false);
        consoleLogging=prefs.getBoolean("console",false);
        try{lastReport=new JSONObject(prefs.getString("report","{}"));}catch(Exception ignored){}
        runner=new Runner(this);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        LinearLayout root=column();root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,i)->{
            if(Build.VERSION.SDK_INT>=30){
                android.graphics.Insets edges=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(edges.left+dp(10),edges.top+dp(7),edges.right+dp(10),edges.bottom+dp(6));
            }else{
                v.setPadding(i.getSystemWindowInsetLeft()+dp(10),i.getSystemWindowInsetTop()+dp(7),
                    i.getSystemWindowInsetRight()+dp(10),i.getSystemWindowInsetBottom()+dp(6));
            }
            return i;});
        setContentView(root);

        LinearLayout heading=row();
        TextView logo=label("G",24,BG,true);logo.setGravity(Gravity.CENTER);logo.setBackground(rounded(ACCENT,12));
        heading.addView(logo,new LinearLayout.LayoutParams(dp(44),dp(44)));
        LinearLayout brand=column();brand.setPadding(dp(10),0,0,0);
        brand.addView(label("Geo Automation",20,INK,true));brand.addView(label("Browser workspace  •  v3.0",11,MUTED,false));
        heading.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        Button settings=action("Settings",false,this::settings);heading.addView(settings,new LinearLayout.LayoutParams(dp(83),dp(42)));
        root.addView(heading);spacing(root,8);

        LinearLayout execution=card();LinearLayout stats=row();
        status=label("●  Ready",13,ACCENT,true);
        progressText=label("No active run",12,MUTED,false);progressText.setGravity(Gravity.END);
        stats.addView(status,new LinearLayout.LayoutParams(0,-2,1));stats.addView(progressText,new LinearLayout.LayoutParams(-2,-2));execution.addView(stats);
        runProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        runProgress.setMax(1000);runProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        execution.addView(runProgress,new LinearLayout.LayoutParams(-1,dp(5)));spacing(execution,4);
        LinearLayout controls=row();
        runButton=addButton(controls,"▶  Run",true,()->launchRun(false));
        pauseButton=addButton(controls,"Pause",false,()->{if(runner.paused())runner.resume(false);else runner.pause();});
        addButton(controls,"Step",false,()->{if(runner.active()){if(runner.paused())runner.resume(true);else runner.pause();}else launchRun(true);});
        stopButton=addButton(controls,"Stop",false,()->runner.stop());
        execution.addView(controls);root.addView(execution);spacing(root,8);

        workspace=new FrameLayout(this);root.addView(workspace,new LinearLayout.LayoutParams(-1,0,1));
        createBrowserPage();createWorkflowPage();createActivityPage();
        LinearLayout nav=row();nav.setBackground(rounded(CARD,16));
        navButtons.add(addButton(nav,"Browser",true,()->showPage(0)));
        navButtons.add(addButton(nav,"Workflow",false,()->showPage(1)));
        navButtons.add(addButton(nav,"Activity",false,()->showPage(2)));
        root.addView(nav);showPage(0);
        browser=createWebView();tabs.add(browser);attachBrowser();
        state("Ready",0,0,0,0);
        log("Ready. HTTPS navigation, local execution.");
        navigate(prefs.getString("home","https://example.com"));
    }
    private void createBrowserPage(){
        browserPage=column();
        LinearLayout addressRow=row();address=field("Enter HTTPS URL or search",false);
        address.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);address.setSelectAllOnFocus(true);
        address.setOnEditorActionListener((v,a,e)->{if(a==EditorInfo.IME_ACTION_GO){openAddress();return true;}return false;});
        addressRow.addView(address,new LinearLayout.LayoutParams(0,dp(48),1));
        Button go=action("Go",true,this::openAddress);LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(dp(54),dp(48));gp.leftMargin=dp(6);addressRow.addView(go,gp);
        browserPage.addView(addressRow);
        LinearLayout toolbar=row();
        addButton(toolbar,"‹ Back",false,()->manualNav("back"));
        addButton(toolbar,"Forward ›",false,()->manualNav("forward"));
        addButton(toolbar,"Reload",false,()->manualNav("reload"));
        addButton(toolbar,"Tabs",false,this::tabMenu);
        addButton(toolbar,"More",false,this::browserMenu);
        browserPage.addView(toolbar);
        LinearLayout meta=row();pageTitle=label("New tab",12,MUTED,true);pageTitle.setSingleLine(true);pageTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tabCount=label("1 tab",11,ACCENT,false);
        meta.addView(pageTitle,new LinearLayout.LayoutParams(0,-2,1));meta.addView(tabCount);browserPage.addView(meta);
        webProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);webProgress.setMax(100);
        webProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(ACCENT));browserPage.addView(webProgress,new LinearLayout.LayoutParams(-1,dp(3)));
        spacing(browserPage,3);
        browserHost=column();browserHost.setBackground(rounded(-1,10));browserPage.addView(browserHost,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout browserTools=row();addButton(browserTools,"Inspect",false,this::inspect);
        recordButton=addButton(browserTools,"Record",false,this::toggleRecord);
        addButton(browserTools,"Capture",false,()->{try{capture();}catch(Exception e){toast(e.getMessage());}});
        addButton(browserTools,"Bookmark",false,this::bookmark);
        browserPage.addView(browserTools);
        recordBadge=label("",11,DANGER,true);recordBadge.setVisibility(View.GONE);browserPage.addView(recordBadge);
        workspace.addView(browserPage,new FrameLayout.LayoutParams(-1,-1));
    }
    private void createWorkflowPage(){
        workflowPage=column();LinearLayout top=row();
        TextView label=label("Workflow builder",19,INK,true);
        top.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        Button library=action("Library",false,this::libraryMenu);top.addView(library,new LinearLayout.LayoutParams(dp(92),dp(44)));workflowPage.addView(top);
        stepCount=label("JSON workflow",12,MUTED,false);workflowPage.addView(stepCount);
        LinearLayout tools=row();
        addButton(tools,"+ Action",true,()->editStep(-1));
        addButton(tools,"Validate",false,this::validateFlow);
        addButton(tools,"Format",false,this::formatFlow);
        addButton(tools,"Save",false,this::saveCurrent);
        workflowPage.addView(tools);
        LinearLayout body=column();script=field("Workflow JSON",true);script.setTypeface(Typeface.MONOSPACE);script.setTextSize(12);
        // Import legacy v2 Activity preferences without changing the existing key.
        script.setText(getPreferences(0).getString("workflow",Workflow.sample()));
        body.addView(script,new LinearLayout.LayoutParams(-1,dp(240)));
        LinearLayout fileRow=row();
        addButton(fileRow,"Import",false,()->importFile());
        addButton(fileRow,"Export",false,()->exportDocument(EXPORT_FLOW,"workflow.json","application/json",script.getText().toString()));
        addButton(fileRow,"Templates",false,this::templates);
        addButton(fileRow,"Actions",false,()->{renderSteps=!renderSteps;refreshSteps();});
        body.addView(fileRow);spacing(body,6);
        stepPreview=column();body.addView(stepPreview);
        workflowPage.addView(scroll(body),new LinearLayout.LayoutParams(-1,0,1));
        script.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int st,int b,int c){updateStepCount();}
            public void afterTextChanged(android.text.Editable e){}
        });updateStepCount();
        workspace.addView(workflowPage,new FrameLayout.LayoutParams(-1,-1));
    }
    private void createActivityPage(){
        activityPage=column();
        activityPage.addView(label("Activity & evidence",19,INK,true));spacing(activityPage,4);
        runHistory=label("No completed run",12,MUTED,false);activityPage.addView(runHistory);updateReportText();
        LinearLayout tools=row();addButton(tools,"Variables",false,this::showVariables);
        addButton(tools,"Network",false,this::showNetwork);
        addButton(tools,"Captures",false,this::captures);
        addButton(tools,"Export",false,this::exportMenu);
        activityPage.addView(tools);
        LinearLayout logsCard=card();LinearLayout top=row();top.addView(label("Execution log",14,INK,true),new LinearLayout.LayoutParams(0,-2,1));
        Button clear=action("Clear",false,()->{logs.clear();refreshLog();});top.addView(clear,new LinearLayout.LayoutParams(dp(70),dp(39)));logsCard.addView(top);
        logView=label("",12,0xffbce8d9,false);logView.setTypeface(Typeface.MONOSPACE);logView.setTextIsSelectable(true);
        ScrollView logScroll=new ScrollView(this);logScroll.addView(logView);logsCard.addView(logScroll,new LinearLayout.LayoutParams(-1,0,1));
        activityPage.addView(logsCard,new LinearLayout.LayoutParams(-1,0,1));
        Button reports=action("Run history  •  view / export",false,this::showRunHistory);activityPage.addView(reports,new LinearLayout.LayoutParams(-1,dp(46)));
        workspace.addView(activityPage,new FrameLayout.LayoutParams(-1,-1));
    }
    private void showPage(int n){
        currentPage=n;hideKeyboard();
        // Keep the browser laid out behind panels, so workflow execution and captures
        // do not depend on the selected UI screen.
        browserPage.setVisibility(n==0?View.VISIBLE:View.INVISIBLE);
        workflowPage.setVisibility(n==1?View.VISIBLE:View.GONE);
        activityPage.setVisibility(n==2?View.VISIBLE:View.GONE);
        for(int i=0;i<navButtons.size();i++){
            Button v=navButtons.get(i);v.setTextColor(i==n?BG:INK);
            v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x337fffff),rounded(i==n?ACCENT:FIELD,10),null));
        }
        if(n==1){updateStepCount();if(renderSteps)refreshSteps();}
        if(n==2){refreshLog();updateReportText();}
    }

    // ----- Secure browser and tab operations -----
    private WebView createWebView(){
        WebView w=new WebView(this);WebSettings s=w.getSettings();
        w.setBackgroundColor(-1);s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
        w.setOnTouchListener((v,event)->{
            if(runner!=null&&runner.active()&&!runner.paused()){
                if(event.getAction()==android.view.MotionEvent.ACTION_DOWN)toast("Pause or stop the workflow to interact with the page");
                return true;
            }
            return false;
        });
        s.setAllowFileAccess(false);s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setJavaScriptCanOpenWindowsAutomatically(false);s.setSupportMultipleWindows(false);
        s.setSafeBrowsingEnabled(true);s.setBuiltInZoomControls(true);s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(true);s.setLoadWithOverviewMode(true);s.setUseWideViewPort(true);
        s.setUserAgentString(null);applyDesktop(w);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w,false);
        loadStates.put(w,false);
        w.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                synchronized(network){
                    Uri u=r.getUrl();network.add(r.getMethod()+" "+u.getScheme()+"://"+u.getHost()+u.getPath());
                    if(network.size()>600)network.remove(0);
                }return null;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
                if(!Workflow.secureUrl(r.getUrl().toString())){
                    if(r.isForMainFrame()){log("Blocked non-HTTPS or invalid navigation");if(v==browser){loadStates.put(v,false);runner.error("Blocked navigation");}}
                    return true;
                }
                return false;
            }
            @Override public void onPageStarted(WebView v,String u,Bitmap icon){
                loadStates.put(v,true);if(v==browser){address.setText(u);pageTitle.setText("Loading…");}
            }
            @Override public void onPageFinished(WebView v,String u){
                loadStates.put(v,false);
                if(v==browser){
                    updateBrowserInfo();recordVisit(u);
                    if(recording)installRecorder();
                }
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){
                if(r.isForMainFrame()){loadStates.put(v,false);if(v==browser){log("Navigation error: "+e.getDescription());runner.error("Navigation failed");}}
            }
            @Override public void onReceivedHttpError(WebView v,WebResourceRequest r,WebResourceResponse response){
                if(r.isForMainFrame()&&v==browser){log("HTTP "+response.getStatusCode());}
            }
            @Override public void onReceivedSslError(WebView v,SslErrorHandler handler,SslError error){
                handler.cancel();loadStates.put(v,false);
                if(v==browser){log("TLS certificate rejected");runner.error("TLS validation failed");}
            }
        });
        w.setWebChromeClient(new WebChromeClient(){
            @Override public void onProgressChanged(WebView v,int p){if(v==browser){webProgress.setProgress(p);webProgress.setVisibility(p==100?View.INVISIBLE:View.VISIBLE);}}
            @Override public void onReceivedTitle(WebView v,String title){if(v==browser)pageTitle.setText(title);}
            @Override public boolean onConsoleMessage(ConsoleMessage m){if(consoleLogging&&w==browser)log("JS "+m.messageLevel()+": "+m.message());return true;}
            @Override public void onPermissionRequest(PermissionRequest request){request.deny();}
            @Override public void onGeolocationPermissionsShowPrompt(String origin,GeolocationPermissions.Callback callback){callback.invoke(origin,false,false);}
        });
        return w;
    }
    private void applyDesktop(WebView w){
        WebSettings s=w.getSettings();
        if(desktop){String ua=WebSettings.getDefaultUserAgent(this);s.setUserAgentString(ua.replace("Mobile","").replace("; wv",""));}
        else s.setUserAgentString(null);
    }
    private void attachBrowser(){
        browserHost.removeAllViews();browserHost.addView(browser,new LinearLayout.LayoutParams(-1,-1));updateBrowserInfo();
    }
    private void updateBrowserInfo(){
        if(browser==null)return;String u=browser.getUrl(),t=browser.getTitle();
        address.setText(u==null?"":u);pageTitle.setText(t==null?"New tab":t);
        tabCount.setText(tabs.size()+" tab"+(tabs.size()==1?"":"s"));
        webProgress.setProgress(browser.getProgress());webProgress.setVisibility(browser.getProgress()==100?View.INVISIBLE:View.VISIBLE);
    }
    @Override public WebView web(){return browser;}
    @Override public boolean loading(){return Boolean.TRUE.equals(loadStates.get(browser));}
    @Override public boolean navigate(String url){
        if(!Workflow.secureUrl(url))return false;
        loadStates.put(browser,true);address.setText(url.trim());browser.loadUrl(url.trim());return true;
    }
    private void openAddress(){
        manualStop();hideKeyboard();String input=address.getText().toString().trim();
        if(input.isEmpty())return;
        if(!input.contains("://")&&!input.contains(" ")&&input.contains("."))input="https://"+input;
        else if(!input.contains("://"))input=searchProvider+Uri.encode(input);
        if(!navigate(input))toast("Only valid HTTPS URLs are allowed");
    }
    private void manualStop(){if(runner.active())runner.stop();if(recording)stopRecorder();}
    @Override public boolean navigation(String action){
        if(action.equals("back")&&!browser.canGoBack())return false;
        if(action.equals("forward")&&!browser.canGoForward())return false;
        if(browser.getUrl()==null)return false;
        loadStates.put(browser,true);
        switch(action){case "back":browser.goBack();break;case "forward":browser.goForward();break;case "reload":browser.reload();break;default:loadStates.put(browser,false);return false;}
        return true;
    }
    private void manualNav(String action){manualStop();if(!navigation(action))toast("Navigation unavailable");}
    @Override public boolean tabAction(String action,int n){
        if(recording)stopRecorder();
        switch(action){
            case "newPage":
                if(tabs.size()>=8)return false;
                browser=createWebView();tabs.add(browser);attachBrowser();return true;
            case "switchPage":
                if(n<0||n>=tabs.size())return false;
                browser=tabs.get(n);attachBrowser();return true;
            case "closePage":
                if(tabs.size()<=1)return false;
                WebView old=browser;int idx=tabs.indexOf(old);tabs.remove(old);
                browser=tabs.get(Math.max(0,idx-1));attachBrowser();loadStates.remove(old);old.destroy();return true;
            default:return false;
        }
    }
    private void tabMenu(){
        ArrayList<String> options=new ArrayList<>();
        for(int i=0;i<tabs.size();i++){
            WebView w=tabs.get(i);options.add((w==browser?"●  ":"    ")+(i+1)+". "+(w.getTitle()==null?"New tab":w.getTitle()));
        }
        int size=tabs.size();options.add("+ New tab");options.add("× Close current tab");
        new AlertDialog.Builder(this).setTitle("Tabs · shared cookie session").setItems(options.toArray(new String[0]),(d,n)->{
            manualStop();
            boolean ok=n<size?tabAction("switchPage",n):n==size?tabAction("newPage",-1):tabAction("closePage",-1);
            if(!ok)toast("Tab limit or last tab");else if(n==size)navigate("https://example.com");
        }).show();
    }
    private JSONArray storedArray(String key){try{return new JSONArray(prefs.getString(key,"[]"));}catch(Exception e){return new JSONArray();}}
    private void recordVisit(String u){
        if(!Workflow.secureUrl(u))return;
        JSONArray a=storedArray("history"),next=new JSONArray();
        try{next.put(new JSONObject().put("url",u).put("title",browser.getTitle()==null?u:browser.getTitle()));
            for(int i=0;i<a.length()&&next.length()<100;i++){JSONObject x=a.optJSONObject(i);if(x!=null&&!u.equals(x.optString("url")))next.put(x);}
            prefs.edit().putString("history",next.toString()).apply();
        }catch(Exception ignored){}
    }
    private void bookmark(){
        String u=browser.getUrl();if(u==null||!Workflow.secureUrl(u)){toast("Open a page first");return;}
        JSONArray a=storedArray("bookmarks");
        for(int i=0;i<a.length();i++)if(u.equals(a.optJSONObject(i).optString("url"))){toast("Already bookmarked");return;}
        try{a.put(new JSONObject().put("url",u).put("title",browser.getTitle()==null?u:browser.getTitle()));
            prefs.edit().putString("bookmarks",a.toString()).apply();toast("Bookmark saved");
        }catch(Exception e){toast(e.getMessage());}
    }
    private void savedPages(String key){
        JSONArray a=storedArray(key);
        if(a.length()==0){toast("No "+key);return;}
        String[] list=new String[a.length()];for(int i=0;i<list.length;i++)list[i]=a.optJSONObject(i).optString("title");
        new AlertDialog.Builder(this).setTitle(key.equals("history")?"Browsing history":"Bookmarks")
            .setItems(list,(d,n)->{manualStop();navigate(a.optJSONObject(n).optString("url"));showPage(0);})
            .setNeutralButton("Clear all",(d,n)->new AlertDialog.Builder(this).setTitle("Clear "+key+"?")
                .setPositiveButton("Clear",(x,y)->prefs.edit().remove(key).apply()).setNegativeButton("Cancel",null).show()).show();
    }
    private void browserMenu(){
        String[] opts={"Home","Bookmarks","History","Find on page","Desktop layout toggle","Stop loading","Clear site data","Share current URL"};
        new AlertDialog.Builder(this).setTitle("Browser tools").setItems(opts,(d,n)->{
            switch(n){
                case 0:manualStop();navigate(prefs.getString("home","https://example.com"));break;
                case 1:savedPages("bookmarks");break;case 2:savedPages("history");break;
                case 3:EditText f=field("Text to find",false);new AlertDialog.Builder(this).setTitle("Find on page").setView(f)
                    .setPositiveButton("Find",(x,y)->{browser.findAllAsync(f.getText().toString());})
                    .setNeutralButton("Clear",(x,y)->browser.clearMatches()).setNegativeButton("Cancel",null).show();break;
                case 4:manualStop();desktop=!desktop;for(WebView w:tabs)applyDesktop(w);prefs.edit().putBoolean("desktop",desktop).apply();navigation("reload");toast(desktop?"Desktop layout enabled":"Mobile layout enabled");break;
                case 5:manualStop();browser.stopLoading();loadStates.put(browser,false);updateBrowserInfo();break;
                case 6:clearSiteData();break;
                case 7:if(browser.getUrl()!=null)startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,browser.getUrl()),"Share URL"));break;
            }
        }).show();
    }
    private void clearSiteData(){
        new AlertDialog.Builder(this).setTitle("Clear site data?")
            .setMessage("Cookies, WebView cache and DOM storage for all tabs will be removed. You may be signed out.")
            .setPositiveButton("Clear",(d,n)->{manualStop();CookieManager.getInstance().removeAllCookies(ok->{CookieManager.getInstance().flush();});
                WebStorage.getInstance().deleteAllData();for(WebView w:tabs){w.clearCache(true);w.clearHistory();}log("Cookie/cache/storage clear requested");})
            .setNegativeButton("Cancel",null).show();
    }

    // ----- Workflow builder, storage and execution -----
    private JSONArray editableArray() throws JSONException{return new JSONArray(script.getText().toString());}
    private void updateStepCount(){
        try{stepCount.setText(editableArray().length()+" actions  •  JSON editor");}catch(Exception e){stepCount.setText("Invalid JSON  •  correct before running");}
    }
    private void applyWorkflow(JSONArray a){script.setText(a.toString());formatFlow();if(renderSteps)refreshSteps();}
    private void formatFlow(){try{script.setText(editableArray().toString(2));}catch(Exception e){toast("Invalid JSON");}}
    private void validateFlow(){try{JSONArray a=Workflow.parse(script.getText().toString());alert("Validation passed",a.length()+" valid actions. No webpage actions executed.");}catch(Exception e){alert("Validation error",e.getMessage());}}
    private void saveCurrent(){
        try{Workflow.parse(script.getText().toString());getPreferences(0).edit().putString("workflow",script.getText().toString()).apply();toast("Current workflow saved");}
        catch(Exception e){alert("Cannot save",e.getMessage());}
    }
    private void launchRun(boolean single){
        if(runner.active()){toast("A workflow is already active");return;}
        try{
            JSONArray a=Workflow.parse(script.getText().toString());
            boolean hasCode=false;for(int i=0;i<a.length();i++)if(a.getJSONObject(i).getString("action").equals("evaluate"))hasCode=true;
            Runnable start=()->{if(recording)stopRecorder();hideKeyboard();showPage(0);runner.start(a,repeats,defaultTimeout,stepDelay,single);};
            if(hasCode)new AlertDialog.Builder(this).setTitle("Run custom JavaScript?")
                .setMessage("This workflow includes evaluate. Only run JavaScript you trust on pages you are authorized to automate.")
                .setPositiveButton("Run", (d,n)->start.run()).setNegativeButton("Cancel",null).show();
            else start.run();
        }catch(Exception e){alert("Invalid workflow",e.getMessage());}
    }
    @Override public void state(String state,int complete,int total,int iteration,int repeat){
        status.setText("●  "+state);status.setTextColor(state.equals("Failed")?DANGER:ACCENT);
        progressText.setText(total==0?"No active run":complete+"/"+total+"   •   "+iteration+"/"+repeat+" run");
        runProgress.setProgress(total==0?0:(int)(complete*1000L/total));
        boolean active=runner.active();if(active&&!runner.paused())getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);runButton.setEnabled(!active);runButton.setAlpha(active?.45f:1f);
        pauseButton.setEnabled(active);pauseButton.setAlpha(active?1:.45f);pauseButton.setText(runner.paused()?"Resume":"Pause");
        stopButton.setEnabled(active);stopButton.setAlpha(active?1:.45f);
    }
    @Override public void finished(String state,int done,int total,long elapsed,JSONObject vars){
        try{
            lastReport=new JSONObject().put("status",state).put("completed",done).put("total",total).put("elapsedMs",elapsed)
                .put("finishedAt",new Date().toString()).put("variableCount",vars.length());
            JSONArray old=storedArray("run_history"),history=new JSONArray();history.put(lastReport);
            for(int i=0;i<old.length()&&history.length()<30;i++){JSONObject report=old.optJSONObject(i);if(report!=null)history.put(report);}
            prefs.edit().putString("report",lastReport.toString()).putString("run_history",history.toString()).apply();updateReportText();
        }catch(Exception ignored){}
    }
    private void showRunHistory(){
        JSONArray history=storedArray("run_history");
        if(history.length()==0&&lastReport.length()>0)history.put(lastReport);
        if(history.length()==0){toast("No run history");return;}
        String[] names=new String[history.length()];
        for(int i=0;i<names.length;i++){JSONObject r=history.optJSONObject(i);names[i]=r.optString("status")+" · "+r.optInt("completed")+"/"+r.optInt("total")+" · "+r.optString("finishedAt");}
        new AlertDialog.Builder(this).setTitle("Recent runs").setItems(names,(d,n)->{
            JSONObject r=history.optJSONObject(n);
            new AlertDialog.Builder(this).setTitle("Run details").setMessage(r.toString())
                .setPositiveButton("Close",null).setNeutralButton("Export",(x,y)->exportDocument(EXPORT_REPORT,"run_"+stamp()+".json","application/json",r.toString())).show();
        }).setNeutralButton("Clear history",(d,n)->new AlertDialog.Builder(this).setTitle("Clear run history?")
            .setPositiveButton("Clear",(x,y)->{prefs.edit().remove("run_history").remove("report").apply();lastReport=new JSONObject();runHistory.setText("No completed run");})
            .setNegativeButton("Cancel",null).show()).setPositiveButton("Close",null).show();
    }
    private void updateReportText(){
        if(runHistory==null)return;
        if(lastReport.length()>0)runHistory.setText(lastReport.optString("status")+"  •  "+lastReport.optInt("completed")+"/"+lastReport.optInt("total")+" steps  •  "+String.format(Locale.US,"%.1fs",lastReport.optLong("elapsedMs")/1000.0));
    }
    private void refreshSteps(){
        stepPreview.removeAllViews();if(!renderSteps)return;
        try{
            JSONArray a=editableArray();
            for(int i=0;i<Math.min(100,a.length());i++){
                int pos=i;JSONObject o=a.optJSONObject(i);
                if(o==null)continue;
                LinearLayout c=card();c.addView(label((i+1)+". "+Workflow.summary(o),13,INK,true));
                LinearLayout r=row();
                addButton(r,"Edit",false,()->editStep(pos));addButton(r,"↑",false,()->moveStep(pos,-1));
                addButton(r,"↓",false,()->moveStep(pos,1));addButton(r,"Duplicate",false,()->duplicateStep(pos));
                addButton(r,"Delete",false,()->deleteStep(pos));c.addView(r);stepPreview.addView(c);spacing(stepPreview,5);
            }
            if(a.length()>100)stepPreview.addView(label("First 100 actions shown; all remain editable in JSON.",12,MUTED,false));
        }catch(Exception e){stepPreview.addView(label("Fix invalid JSON to build actions.",13,DANGER,false));}
    }
    private void moveStep(int pos,int dir){
        try{JSONArray a=editableArray();int target=pos+dir;if(target<0||target>=a.length())return;
            Object x=a.get(pos);a.put(pos,a.get(target));a.put(target,x);applyWorkflow(a);
        }catch(Exception e){toast(e.getMessage());}
    }
    private void duplicateStep(int pos){
        try{JSONArray a=editableArray(),b=new JSONArray();if(a.length()>=Workflow.MAX_STEPS)throw new Exception("Step limit");
            for(int i=0;i<a.length();i++){b.put(a.get(i));if(i==pos)b.put(a.get(i));}applyWorkflow(b);
        }catch(Exception e){toast(e.getMessage());}
    }
    private void deleteStep(int pos){try{JSONArray a=editableArray();a.remove(pos);applyWorkflow(a);}catch(Exception e){toast(e.getMessage());}}
    private void editStep(int pos){
        if(pos<0)new AlertDialog.Builder(this).setTitle("Add automation action").setItems(Workflow.ACTIONS,(d,n)->stepForm(pos,Workflow.ACTIONS[n],new JSONObject())).show();
        else try{JSONObject o=editableArray().getJSONObject(pos);stepForm(pos,o.getString("action"),o);}catch(Exception e){toast(e.getMessage());}
    }
    private void stepForm(int pos,String action,JSONObject original){
        LinearLayout form=column();pad(form,14);LinkedHashMap<String,EditText> inputs=new LinkedHashMap<>();
        if(Workflow.SELECTOR.contains(action))formField(form,inputs,"selector","CSS selector",original.optString("selector"));
        if(Workflow.VALUE.contains(action)){
            formField(form,inputs,"value","Value (or use variable below)",original.optString("value"));
            formField(form,inputs,"valueFrom","Variable name (optional)",original.optString("valueFrom"));
        }
        switch(action){
            case "goto": formField(form,inputs,"url","HTTPS URL",original.optString("url","https://example.com"));break;
            case "switchPage": formField(form,inputs,"index","Tab index (0–7)",original.optString("index","0"));break;
            case "wait": formField(form,inputs,"ms","Milliseconds",original.optString("ms","1000"));break;
            case "scroll":formField(form,inputs,"y","Vertical pixels",original.optString("y","500"));break;
            case "evaluate":formField(form,inputs,"code","Synchronous JavaScript",original.optString("code","document.title"));break;
            case "getAttribute":formField(form,inputs,"name","Attribute name",original.optString("name","href"));break;
            case "setVariable":case "assertVariable":formField(form,inputs,"name","Variable name",original.optString("name"));break;
        }
        formField(form,inputs,"saveAs","Save result as (optional)",original.optString("saveAs"));
        formField(form,inputs,"timeoutMs","Timeout ms (optional)",original.optString("timeoutMs"));
        formField(form,inputs,"delayMs","Delay after action ms (optional)",original.optString("delayMs"));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(action).setView(scroll(form)).setPositiveButton("Save action",null).setNegativeButton("Cancel",null).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(btn->{
            try{
                JSONObject o=new JSONObject(original.toString());o.put("action",action);
                for(Map.Entry<String,EditText> entry:inputs.entrySet()){
                    String k=entry.getKey(),value=entry.getValue().getText().toString();
                    if(Arrays.asList("index","ms","y","timeoutMs","delayMs").contains(k)){
                        if(value.trim().isEmpty())o.remove(k);else o.put(k,Long.parseLong(value.trim()));
                    }else if(value.isEmpty()&&!k.equals("value"))o.remove(k);else o.put(k,value);
                }
                if(o.has("valueFrom"))o.remove("value");
                Workflow.validate(o);JSONArray a=editableArray();
                if(pos<0){if(a.length()>=Workflow.MAX_STEPS)throw new Exception("Step limit");a.put(o);}else a.put(pos,o);
                applyWorkflow(a);dialog.dismiss();
            }catch(Exception e){toast(e.getMessage());}
        }));dialog.show();
    }
    private void formField(LinearLayout target,Map<String,EditText> fields,String key,String hint,String value){
        target.addView(label(hint,12,MUTED,true));EditText e=field(hint,key.equals("code"));e.setText(value);
        fields.put(key,e);target.addView(e,new LinearLayout.LayoutParams(-1,dp(key.equals("code")?100:48)));spacing(target,7);
    }
    private JSONObject storedFlows(){try{return new JSONObject(prefs.getString("flows","{}"));}catch(Exception e){return new JSONObject();}}
    private void libraryMenu(){
        ArrayList<String> list=new ArrayList<>();list.add("+ Save named workflow");
        JSONObject flows=storedFlows();ArrayList<String> names=new ArrayList<>();Iterator<String> it=flows.keys();
        while(it.hasNext())names.add(it.next());Collections.sort(names);list.addAll(names);
        new AlertDialog.Builder(this).setTitle("Local workflow library").setItems(list.toArray(new String[0]),(d,n)->{
            if(n==0){saveNamed();return;}String name=names.get(n-1);
            new AlertDialog.Builder(this).setTitle(name).setItems(new String[]{"Open","Delete"},(x,i)->{
                if(i==0)new AlertDialog.Builder(this).setTitle("Replace editor contents?").setPositiveButton("Open",(a,b)->{
                    try{applyWorkflow(new JSONArray(flows.getString(name)));}catch(Exception e){toast(e.getMessage());}
                }).setNegativeButton("Cancel",null).show();
                else new AlertDialog.Builder(this).setTitle("Delete "+name+"?").setPositiveButton("Delete",(a,b)->{flows.remove(name);prefs.edit().putString("flows",flows.toString()).apply();}).setNegativeButton("Cancel",null).show();
            }).show();
        }).show();
    }
    private void saveNamed(){
        try{Workflow.parse(script.getText().toString());}catch(Exception e){alert("Invalid workflow",e.getMessage());return;}
        EditText e=field("Workflow name",false);
        new AlertDialog.Builder(this).setTitle("Save workflow to library").setView(e).setPositiveButton("Save",(d,n)->{
            String name=e.getText().toString().trim();if(name.isEmpty()||name.length()>80){toast("Enter a name (1–80 characters)");return;}
            JSONObject flows=storedFlows();Runnable save=()->{
                try{flows.put(name,script.getText().toString());prefs.edit().putString("flows",flows.toString()).apply();toast("Saved "+name);}catch(Exception err){toast(err.getMessage());}
            };
            if(flows.has(name))new AlertDialog.Builder(this).setTitle("Replace existing workflow?").setPositiveButton("Replace",(x,y)->save.run()).setNegativeButton("Cancel",null).show();
            else if(flows.length()>=50)toast("Library limit: 50 workflows");else save.run();
        }).setNegativeButton("Cancel",null).show();
    }
    private void templates(){
        String[] names={"Website smoke test","DOM extraction","Multi-tab comparison","Empty workflow"};
        new AlertDialog.Builder(this).setTitle("Templates").setItems(names,(d,n)->new AlertDialog.Builder(this).setTitle("Replace current editor contents?")
            .setPositiveButton("Replace",(x,y)->{
                String value=n==0?Workflow.sample():n==1?
                    "[{\"action\":\"goto\",\"url\":\"https://example.com\"},{\"action\":\"extractLinks\",\"saveAs\":\"links\"},{\"action\":\"textContent\",\"selector\":\"h1\",\"saveAs\":\"heading\"}]":n==2?
                    "[{\"action\":\"goto\",\"url\":\"https://example.com\"},{\"action\":\"title\",\"saveAs\":\"first\"},{\"action\":\"newPage\"},{\"action\":\"goto\",\"url\":\"https://example.org\"},{\"action\":\"title\",\"saveAs\":\"second\"}]":"[]";
                try{applyWorkflow(new JSONArray(value));}catch(Exception ignored){}
            }).setNegativeButton("Cancel",null).show()).show();
    }

    // ----- Recorder and page inspector -----
    // No JavaScript interface; page content cannot invoke Android methods.
    private static final String CSS_PATH="const path=t=>{let p=[];while(t&&t.nodeType===1){if(t.id){p.unshift('#'+CSS.escape(t.id));break;}let i=1,x=t;while((x=x.previousElementSibling))if(x.tagName===t.tagName)i++;p.unshift(t.tagName.toLowerCase()+':nth-of-type('+i+')');t=t.parentElement;}return p.join(' > ');};";
    private void toggleRecord(){
        if(recording){stopRecorder();return;}
        if(runner.active()){toast("Stop workflow first");return;}
        try{editableArray();}catch(Exception e){toast("Correct workflow JSON before recording");return;}
        recording=true;recordSession++;recordBadge.setText("● Recording click selectors only");recordBadge.setVisibility(View.VISIBLE);recordButton.setText("Stop rec");
        installRecorder();pollRecorder(recordSession);log("Recorder started; no typed values collected");
    }
    private void installRecorder(){
        if(!recording||browser==null)return;
        String js="(()=>{"+CSS_PATH+"if(!window.__geoRecorder){const state={events:[],active:true};state.listener=e=>{if(!state.active||!e.isTrusted||!(e.target instanceof Element))return;if(state.events.length<100)state.events.push({action:'click',selector:path(e.target)});};document.addEventListener('click',state.listener,true);window.__geoRecorder=state;}else{window.__geoRecorder.events=[];window.__geoRecorder.active=true;}})()";
        browser.evaluateJavascript(js,null);
    }
    private void pollRecorder(int r){
        if(!recording||r!=recordSession||destroyed)return;
        WebView w=browser;
        w.evaluateJavascript("JSON.stringify(window.__geoRecorder?window.__geoRecorder.events.splice(0):[])",result->{
            if(!recording||r!=recordSession||w!=browser)return;
            appendRecorded(result);
        });
        ui.postDelayed(()->pollRecorder(r),350);
    }
    private void appendRecorded(String result){
        try{
            JSONArray events=new JSONArray(String.valueOf(new JSONTokener(result).nextValue())),a=editableArray();
            for(int i=0;i<events.length()&&a.length()<Workflow.MAX_STEPS;i++){
                JSONObject o=events.optJSONObject(i);if(o!=null&&"click".equals(o.optString("action"))){
                    String sel=o.optString("selector");if(!sel.isEmpty()&&sel.length()<2000)a.put(new JSONObject().put("action","click").put("selector",sel));
                }
            }
            if(events.length()>0)applyWorkflow(a);
        }catch(Exception e){log("Recorder could not append actions: "+e.getMessage());}
    }
    private void stopRecorder(){
        if(!recording)return;
        recording=false;recordSession++;recordBadge.setVisibility(View.GONE);recordButton.setText("Record");
        WebView w=browser; // stop immediately; queued events are discarded to avoid overwriting a new workflow.
        w.evaluateJavascript("(()=>{const r=window.__geoRecorder;if(r){document.removeEventListener('click',r.listener,true);delete window.__geoRecorder;}})()",null);
        log("Recorder stopped");
    }
    private void inspect(){
        if(runner.active()){toast("Pause is not sufficient; stop the run before editing page state");return;}
        if(browser.getUrl()==null){toast("Open a page first");return;}
        WebView w=browser;
        String js="(()=>{"+CSS_PATH+"return Array.from(document.querySelectorAll('a,button,input,textarea,select,h1,h2,[role=button]')).slice(0,150).map(e=>({selector:path(e),tag:e.tagName,text:e.type==='password'?'':(e.innerText||e.getAttribute('aria-label')||e.name||'').slice(0,100)}));})()";
        w.evaluateJavascript(js,r->{
            if(w!=browser||destroyed)return;
            try{
                JSONArray a=new JSONArray(r);String[] items=new String[a.length()];
                for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i);items[i]=o.optString("tag")+"  "+o.optString("text")+"\n"+o.optString("selector");}
                new AlertDialog.Builder(this).setTitle("DOM inspector · "+a.length()+" elements").setItems(items,(d,n)->{
                    String selector=a.optJSONObject(n).optString("selector");
                    new AlertDialog.Builder(this).setTitle("Selected element").setMessage(selector)
                        .setItems(new String[]{"Copy selector","Highlight element","Add click step","Add text extraction step"},(x,i)->{
                            if(i==0){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("CSS selector",selector));toast("Selector copied");}
                            else if(i==1){
                                if(w!=browser||runner.active())return;
                                w.evaluateJavascript("(()=>{let e=document.querySelector("+JSONObject.quote(selector)+");if(!e)return;e.scrollIntoView({block:'center'});const previous=e.style.outline;e.style.outline='3px solid #37d6ba';setTimeout(()=>e.style.outline=previous,2200);})()",null);
                            }else{
                                try{JSONArray steps=editableArray();if(steps.length()>=1000)throw new Exception("Step limit");steps.put(new JSONObject().put("action",i==2?"click":"textContent").put("selector",selector));applyWorkflow(steps);toast("Action added");}catch(Exception e){toast(e.getMessage());}
                            }
                        }).show();
                }).setPositiveButton("Close",null).show();
            }catch(Exception e){toast("Unable to inspect this page");}
        });
    }

    // ----- Evidence and document picker -----
    @Override public void log(String msg){
        if(destroyed)return;
        logs.add(time()+"  "+(msg==null?"Unknown error":msg));
        if(logs.size()>1200)logs.remove(0);
        if(currentPage==2)refreshLog();
    }
    private String logText(){return String.join("\n",logs);}
    private void refreshLog(){if(logView!=null)logView.setText(logText());}
    private String networkText(){synchronized(network){return String.join("\n",network);}}
    private void showNetwork(){
        String content=networkText();
        new AlertDialog.Builder(this).setTitle("Observed WebView requests")
            .setMessage(content.isEmpty()?"No requests recorded":content)
            .setPositiveButton("Close",null).setNeutralButton("Clear",(d,n)->{synchronized(network){network.clear();}})
            .setNegativeButton("Export",(d,n)->exportDocument(EXPORT_NETWORK,"network_"+stamp()+".txt","text/plain",content)).show();
    }
    private File captureDirectory(){return new File(getFilesDir(),"screenshots");}
    @Override public void capture() throws Exception{
        int width=browser.getWidth(),height=browser.getHeight();
        if(width<1||height<1)throw new IOException("Browser viewport not ready");
        // Bound memory usage while retaining viewport aspect ratio.
        float scale=Math.min(1f,Math.min(2160f/width,2160f/height));
        Bitmap b=Bitmap.createBitmap(Math.max(1,(int)(width*scale)),Math.max(1,(int)(height*scale)),Bitmap.Config.ARGB_8888);
        try{
            Canvas c=new Canvas(b);c.scale(scale,scale);browser.draw(c);
            File dir=captureDirectory();if(!dir.exists()&&!dir.mkdirs())throw new IOException("Cannot create capture directory");
            File f=new File(dir,"capture_"+stamp()+".png");
            try(FileOutputStream out=new FileOutputStream(f)){if(!b.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("PNG encoding failed");}
            log("Screenshot saved: "+f.getName());if(!runner.active())toast("Capture saved");
        }finally{b.recycle();}
    }
    private void captures(){
        ArrayList<File> all=new ArrayList<>();
        File[] current=captureDirectory().listFiles((dir,name)->name.endsWith(".png"));
        if(current!=null)Collections.addAll(all,current);
        File external=getExternalFilesDir(null);
        if(external!=null){
            File[] legacy=new File(external,"screenshots").listFiles((dir,name)->name.endsWith(".png"));
            if(legacy!=null)Collections.addAll(all,legacy);
        }
        File[] files=all.toArray(new File[0]);
        if(files.length==0){toast("No screenshots");return;}
        Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
        String[] names=new String[files.length];for(int i=0;i<files.length;i++)names[i]=files[i].getName()+"  ("+files[i].length()/1024+" KB)";
        new AlertDialog.Builder(this).setTitle("Private captures").setItems(names,(d,n)->{
            File f=files[n];new AlertDialog.Builder(this).setTitle(f.getName()).setItems(new String[]{"Preview","Export PNG","Delete"},(x,i)->{
                if(i==0){ImageView iv=new ImageView(this);iv.setAdjustViewBounds(true);iv.setImageBitmap(BitmapFactory.decodeFile(f.getAbsolutePath()));new AlertDialog.Builder(this).setView(iv).setPositiveButton("Close",null).show();}
                else if(i==1){exportCapture=f;exportDocument(EXPORT_CAPTURE,f.getName(),"image/png",null);}
                else new AlertDialog.Builder(this).setTitle("Delete screenshot?").setPositiveButton("Delete",(a,b)->toast(f.delete()?"Deleted":"Cannot delete")).setNegativeButton("Cancel",null).show();
            }).show();
        }).show();
    }
    private void showVariables(){
        String text=runner.variables().toString();
        new AlertDialog.Builder(this).setTitle("Current run variables").setMessage(text.length()>15000?text.substring(0,15000)+"…":text)
            .setPositiveButton("Close",null).setNeutralButton("Export",(d,n)->exportDocument(EXPORT_VARS,"variables_"+stamp()+".json","application/json",text)).show();
    }
    private void exportMenu(){
        new AlertDialog.Builder(this).setTitle("Export evidence").setItems(new String[]{"Execution log","Latest report","Run variables","Observed network log"},(d,n)->{
            if(n==0)exportDocument(EXPORT_LOG,"execution_"+stamp()+".txt","text/plain",logText());
            else if(n==1)exportDocument(EXPORT_REPORT,"run_"+stamp()+".json","application/json",lastReport.toString());
            else if(n==2)exportDocument(EXPORT_VARS,"variables_"+stamp()+".json","application/json",runner.variables().toString());
            else exportDocument(EXPORT_NETWORK,"network_"+stamp()+".txt","text/plain",networkText());
        }).show();
    }
    private void importFile(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i,IMPORT);
    }
    private void exportDocument(int request,String name,String type,String contents){
        pendingExport=contents;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType(type);i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,name);
        startActivityForResult(i,request);
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null){pendingExport=null;exportCapture=null;return;}
        try{
            if(req==IMPORT){
                String source;
                try(InputStream in=getContentResolver().openInputStream(data.getData());ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    if(in==null)throw new IOException("Cannot open document");
                    byte[] buf=new byte[8192];int n;
                    while((n=in.read(buf))!=-1){out.write(buf,0,n);if(out.size()>2_000_000)throw new IOException("File exceeds 2 MB");}
                    source=out.toString("UTF-8");
                }
                JSONArray a=Workflow.parse(source);
                new AlertDialog.Builder(this).setTitle("Import "+a.length()+" actions?").setMessage("Review imported actions, especially JavaScript, before running.")
                    .setPositiveButton("Import",(d,n)->{applyWorkflow(a);showPage(1);log("Workflow imported");}).setNegativeButton("Cancel",null).show();
            } else {
                try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"w")){
                    if(out==null)throw new IOException("Cannot open output");
                    if(req==EXPORT_CAPTURE){
                        if(exportCapture==null)throw new IOException("Capture unavailable");
                        try(InputStream in=new FileInputStream(exportCapture)){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}
                    }else{
                        if(pendingExport==null)throw new IOException("Export unavailable");
                        out.write(pendingExport.getBytes(StandardCharsets.UTF_8));
                    }
                }toast("Export saved");log("Document export completed");
            }
        }catch(Exception e){alert("File operation error",e.getMessage());}
        finally{pendingExport=null;exportCapture=null;}
    }

    // ----- Preferences, lifecycle -----
    private void settings(){
        LinearLayout form=column();pad(form,15);LinkedHashMap<String,EditText> fields=new LinkedHashMap<>();
        formField(form,fields,"repeats","Run repetitions (1–100)",String.valueOf(repeats));
        formField(form,fields,"timeout","Default action timeout (ms)",String.valueOf(defaultTimeout));
        formField(form,fields,"delay","Delay between actions (ms)",String.valueOf(stepDelay));
        formField(form,fields,"home","Home page (HTTPS)",prefs.getString("home","https://example.com"));
        CheckBox desktopBox=new CheckBox(this);desktopBox.setText("Desktop layout");desktopBox.setChecked(desktop);form.addView(desktopBox);
        CheckBox consoleBox=new CheckBox(this);consoleBox.setText("Capture JavaScript console messages (may contain private data)");consoleBox.setChecked(consoleLogging);form.addView(consoleBox);
        form.addView(label("Actions run in the foreground. Cookies are shared between tabs. Use only websites you are authorized to automate.",12,MUTED,false));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Workspace settings").setView(scroll(form)).setPositiveButton("Save",null).setNegativeButton("Cancel",null).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(btn->{
            try{
                int rep=Integer.parseInt(fields.get("repeats").getText().toString()),timeout=Integer.parseInt(fields.get("timeout").getText().toString()),delay=Integer.parseInt(fields.get("delay").getText().toString());
                String home=fields.get("home").getText().toString();Workflow.range(rep,1,100,"Repetitions");Workflow.range(timeout,250,120000,"Timeout");Workflow.range(delay,0,60000,"Delay");
                if(!Workflow.secureUrl(home))throw new Exception("HTTPS home page required");
                repeats=rep;defaultTimeout=timeout;stepDelay=delay;desktop=desktopBox.isChecked();consoleLogging=consoleBox.isChecked();
                prefs.edit().putInt("repeats",rep).putInt("timeout",timeout).putInt("delay",delay).putString("home",home).putBoolean("desktop",desktop).putBoolean("console",consoleLogging).apply();
                for(WebView w:tabs)applyDesktop(w);toast("Settings saved");dialog.dismiss();
            }catch(Exception e){toast(e.getMessage());}
        }));dialog.show();
    }
    @Override public void onBackPressed(){
        if(currentPage!=0){showPage(0);return;}
        if(browser!=null&&browser.canGoBack()){manualNav("back");return;}
        new AlertDialog.Builder(this).setTitle("Close Geo Automation?").setPositiveButton("Close",(d,n)->finish()).setNegativeButton("Cancel",null).show();
    }
    @Override protected void onStop(){
        super.onStop();
        if(runner!=null&&runner.active()&&!runner.paused())runner.pause();
        if(recording)stopRecorder();
    }
    @Override protected void onDestroy(){
        destroyed=true;if(runner!=null)runner.destroy();ui.removeCallbacksAndMessages(null);
        if(browserHost!=null)browserHost.removeAllViews();for(WebView w:tabs)w.destroy();tabs.clear();loadStates.clear();
        super.onDestroy();
    }
}
