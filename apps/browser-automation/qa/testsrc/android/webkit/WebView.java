package android.webkit;
import java.util.function.Consumer;
public class WebView {
 public String response="{\"ok\":true,\"value\":true}";
 public String getUrl(){return "https://example.com";}
 public void evaluateJavascript(String js,Consumer<String> callback){callback.accept(response);}
}
