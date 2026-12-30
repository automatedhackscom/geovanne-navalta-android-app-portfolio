package com.geo.automation;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.util.*;

/** Backward-compatible workflow format. Validation is local and never executes scripts. */
final class Workflow {
    static final int MAX_STEPS = 1000;
    static final String[] ACTIONS = {
        "goto","reload","back","forward","newPage","switchPage","closePage",
        "click","doubleClick","fill","type","press","waitForSelector","waitForHidden",
        "textContent","innerText","html","inputValue","isVisible","isEnabled","count",
        "check","uncheck","focus","scrollIntoView","selectOption","getAttribute",
        "assertText","assertVisible","assertCount","title","url","scroll","wait",
        "screenshot","evaluate","extractTable","extractLinks","setVariable","assertVariable"
    };
    static final Set<String> SUPPORTED = new LinkedHashSet<>(Arrays.asList(ACTIONS));
    static final Set<String> SELECTOR = new HashSet<>(Arrays.asList(
        "click","doubleClick","fill","type","press","waitForSelector","waitForHidden",
        "textContent","innerText","html","inputValue","isVisible","isEnabled","count",
        "check","uncheck","focus","scrollIntoView","selectOption","getAttribute",
        "assertText","assertVisible","assertCount","extractTable"));
    static final Set<String> VALUE = new HashSet<>(Arrays.asList(
        "fill","type","press","selectOption","assertText","assertCount","setVariable","assertVariable"));
    static final Set<String> NAV = new HashSet<>(Arrays.asList("goto","reload","back","forward"));
    static String sample() {
        return "[\n  {\"action\":\"goto\",\"url\":\"https://example.com\"},\n"
            + "  {\"action\":\"waitForSelector\",\"selector\":\"h1\"},\n"
            + "  {\"action\":\"assertText\",\"selector\":\"h1\",\"value\":\"Example Domain\"},\n"
            + "  {\"action\":\"textContent\",\"selector\":\"h1\",\"saveAs\":\"heading\"},\n"
            + "  {\"action\":\"screenshot\"}\n]";
    }
    static JSONArray parse(String source) throws JSONException {
        if(source.length()>2_000_000) throw new JSONException("Workflow exceeds 2 MB");
        JSONArray a = new JSONArray(source);
        if(a.length() < 1 || a.length() > MAX_STEPS)
            throw new JSONException("Workflow must contain 1–1000 steps");
        for(int i=0;i<a.length();i++) {
            try { validate(a.getJSONObject(i)); }
            catch(Exception e) { throw new JSONException("Step "+(i+1)+": "+e.getMessage()); }
        }
        return a;
    }
    static void validate(JSONObject o) throws Exception {
        String a = o.getString("action");
        if(!SUPPORTED.contains(a)) throw new IllegalArgumentException("Unknown action: "+a);
        if(SELECTOR.contains(a)) required(o,"selector");
        if(VALUE.contains(a) && !o.has("valueFrom") && !o.has("value"))
            throw new IllegalArgumentException("value or valueFrom is required");
        if(o.has("saveAs")) variable(required(o,"saveAs"));
        if(o.has("valueFrom")) variable(required(o,"valueFrom"));
        if(o.has("timeoutMs")) range(o.getLong("timeoutMs"),250,120_000,"timeoutMs");
        if(o.has("delayMs")) range(o.getLong("delayMs"),0,60_000,"delayMs");
        switch(a) {
            case "goto":
                String u=required(o,"url");
                if(!u.contains("${") && !secureUrl(u))
                    throw new IllegalArgumentException("HTTPS URL required");
                break;
            case "switchPage": range(o.getInt("index"),0,7,"index"); break;
            case "wait": range(o.optLong("ms",1000),0,60_000,"ms"); break;
            case "scroll": range(o.optInt("y",500),-100_000,100_000,"y"); break;
            case "evaluate": required(o,"code"); break;
            case "getAttribute": required(o,"name"); break;
            case "setVariable": case "assertVariable": variable(required(o,"name")); break;
        }
    }
    static boolean secureUrl(String s) {
        try {
            java.net.URI u=new java.net.URI(s.trim());
            return "https".equalsIgnoreCase(u.getScheme()) && u.getHost()!=null && u.getUserInfo()==null;
        } catch(Exception e) { return false; }
    }
    static String required(JSONObject o,String key) throws JSONException {
        String v=o.getString(key);
        if(v.trim().isEmpty()) throw new IllegalArgumentException(key+" is required");
        return v;
    }
    static void variable(String key) {
        if(!key.matches("[A-Za-z_][A-Za-z0-9_.-]{0,63}")) throw new IllegalArgumentException("Invalid variable name");
    }
    static void range(long v,long min,long max,String key) {
        if(v<min||v>max) throw new IllegalArgumentException(key+" must be "+min+"–"+max);
    }
    static String resolve(String text, JSONObject vars) throws JSONException {
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("\\$\\{([A-Za-z_][A-Za-z0-9_.-]{0,63})}").matcher(text);
        StringBuffer b=new StringBuffer();
        while(m.find()) {
            if(!vars.has(m.group(1))) throw new JSONException("Missing variable: "+m.group(1));
            m.appendReplacement(b,java.util.regex.Matcher.quoteReplacement(vars.getString(m.group(1))));
        }
        m.appendTail(b);
        return b.toString();
    }
    static String value(JSONObject o,JSONObject vars) throws JSONException {
        if(o.has("valueFrom")) return vars.getString(o.getString("valueFrom"));
        return resolve(o.optString("value"),vars);
    }
    static String summary(JSONObject o) {
        String a=o.optString("action","?");
        String detail=o.optString("selector",o.optString("url",o.optString("name","")));
        if(detail.length()>65) detail=detail.substring(0,65)+"…";
        return a+(detail.isEmpty()?"":"  •  "+detail);
    }
    static String q(String s) { return JSONObject.quote(s); }
    /** All externally supplied strings use JSON quoting. JS evaluates solely in the current WebView. */
    static String javascript(JSONObject o,JSONObject vars) throws Exception {
        String a=o.getString("action"),sel=q(resolve(o.optString("selector"),vars));
        String val=q(value(o,vars)),body;
        boolean needs=SELECTOR.contains(a) && !Arrays.asList("count","assertCount","waitForHidden","isVisible","isEnabled").contains(a);
        switch(a) {
            case "count": body="return document.querySelectorAll("+sel+").length;"; break;
            case "assertCount": body="let n=document.querySelectorAll("+sel+").length;if(n!==Number("+val+"))throw Error('Count assertion failed: '+n);return n;";break;
            case "title": body="return document.title;";break;
            case "url": body="return location.href;";break;
            case "html": body="return e.outerHTML.slice(0,200000);";break;
            case "innerText": body="return e.innerText;";break;
            case "textContent": body="return e.textContent;";break;
            case "inputValue": body="if(e.type==='password')throw Error('Password extraction disabled');return e.value;";break;
            case "isVisible": body="return visible(document.querySelector("+sel+"));";break;
            case "isEnabled": body="let x=document.querySelector("+sel+");return !!x&&!x.disabled&&x.getAttribute('aria-disabled')!=='true';";break;
            case "waitForHidden": body="return visible(document.querySelector("+sel+"))?{retry:true}:true;";break;
            case "waitForSelector": body="return true;";break;
            case "assertVisible": body="if(!visible(e))throw Error('Not visible');return true;";break;
            case "assertText": body="if(!(e.textContent||'').includes("+val+"))throw Error('Text assertion failed');return true;";break;
            case "getAttribute": body="return e.getAttribute("+q(o.getString("name"))+");";break;
            case "check": body="if(!e.checked)e.click();if(!e.checked)throw Error('Not checked');return true;";break;
            case "uncheck": body="if(e.checked)e.click();if(e.checked)throw Error('Still checked');return true;";break;
            case "selectOption": body="e.value="+val+";e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}));return e.value;";break;
            case "focus": body="e.focus();return true;";break;
            case "scrollIntoView": body="e.scrollIntoView({block:'center'});return true;";break;
            case "click": body="if(!visible(e)||e.disabled)return {retry:true};e.scrollIntoView({block:'center'});e.click();return true;";break;
            case "doubleClick": body="if(!visible(e)||e.disabled)return {retry:true};e.scrollIntoView({block:'center'});e.click();e.click();e.dispatchEvent(new MouseEvent('dblclick',{bubbles:true}));return true;";break;
            case "fill": body="if(e.disabled||e.readOnly)return {retry:true};assign(e,"+val+");return true;";break;
            case "type": body="if(e.disabled||e.readOnly)return {retry:true};assign(e,(e.isContentEditable?e.textContent:e.value||'')+"+val+");return true;";break;
            case "press": body="e.focus();for(const type of ['keydown','keyup'])e.dispatchEvent(new KeyboardEvent(type,{key:"+val+",bubbles:true,cancelable:true}));return true;";break;
            case "scroll": body="window.scrollBy(0,"+o.optInt("y",500)+");return true;";break;
            case "extractTable": body="return Array.from(e.querySelectorAll('tr')).slice(0,500).map(r=>Array.from(r.querySelectorAll('th,td')).slice(0,100).map(c=>c.innerText.slice(0,1000)));";break;
            case "extractLinks": body="return Array.from(document.querySelectorAll('a[href]')).slice(0,500).map(a=>({text:(a.innerText||'').slice(0,200),href:a.href}));";break;
            case "evaluate": body="const Geo={title:()=>document.title,locator:s=>({textContent:()=>document.querySelector(s).textContent,count:()=>document.querySelectorAll(s).length,click:()=>document.querySelector(s).click(),fill:v=>assign(document.querySelector(s),v)})};let v=eval("+q(o.getString("code"))+");if(v&&typeof v.then==='function')throw Error('Only synchronous JavaScript is supported');return v;";break;
            default: throw new IllegalArgumentException("Not a JavaScript action: "+a);
        }
        return "(()=>{try{const visible=e=>!!(e&&e.getClientRects().length&&getComputedStyle(e).visibility!=='hidden'&&getComputedStyle(e).display!=='none');"+
            "const assign=(e,v)=>{if(!e)throw Error('Element missing');e.focus();if(e.isContentEditable)e.textContent=v;else{const p=e.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:e.tagName==='INPUT'?HTMLInputElement.prototype:null;const s=p&&Object.getOwnPropertyDescriptor(p,'value');if(s&&s.set)s.set.call(e,v);else e.value=v;}e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}));};"+
            (needs?"const e=document.querySelector("+sel+");if(!e)return {missing:true};":"")+
            "const value=(()=>{"+body+"})();return {ok:true,value:value===undefined?null:value};}catch(e){return {error:String(e)};}})()";
    }
}
