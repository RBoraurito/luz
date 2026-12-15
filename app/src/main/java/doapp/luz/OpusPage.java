package doapp.luz;

import android.content.Context;
import android.os.*;
import android.webkit.*;
import org.json.JSONTokener;
import java.io.IOException;
import java.util.concurrent.*;

final class OpusPage {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Context app;
    private final CountDownLatch finished=new CountDownLatch(1);
    private WebView view;
    private String html;
    private volatile boolean cancelled;
    boolean cancelled(){return cancelled;}

    OpusPage(Context context) { app=context.getApplicationContext(); }

    // Called on the worker thread. Only the main thread touches the WebView.
    String read(String url) throws IOException {
        if (!url.equals(Recent.URL) && !url.matches("https://opusdei[.]org/es-do/article/[a-zA-Z0-9_-]+/"))
            throw new IOException("Enlace no admitido");
        main.post(()->open(url));
        try {
            if (finished.await(14,TimeUnit.SECONDS) && html!=null) return html;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally { dispose(); }
        throw new IOException("No se pudo abrir el contenido de Opus Dei");
    }

    private void open(String url) {
        if (finished.getCount()==0) return;
        try {
            view=new WebView(app);
            WebSettings settings=view.getSettings();
            settings.setBlockNetworkImage(true);
            settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setMediaPlaybackRequiresUserGesture(true);
            settings.setDomStorageEnabled(true);
            settings.setJavaScriptEnabled(true);
            view.setWebViewClient(new WebViewClient(){
                @Override public boolean shouldOverrideUrlLoading(WebView browser,String target) {
                    return !Sources.samePage(url,target);
                }
                @Override public void onPageFinished(WebView browser,String target) {
                    if (view!=browser || !Sources.samePage(url,target) || !Sources.samePage(url,browser.getUrl())) return;
                    browser.evaluateJavascript("(function(){var c=document.querySelector('main#content');return c?c.outerHTML:''})()",value->{
                        if (view!=browser || value==null || value.length()>4000000 || !Sources.samePage(url,browser.getUrl())) return;
                        try {
                            Object result=new JSONTokener(value).nextValue();
                            if (result instanceof String && !((String)result).isEmpty()) {
                                html=(String)result;
                                finished.countDown();
                            }
                        } catch (org.json.JSONException ignored) {}
                    });
                }
            });
            view.loadUrl(url);
        } catch (RuntimeException unavailable) { finished.countDown(); }
    }
    void cancel() { cancelled=true;dispose(); }
    private void dispose() {
        finished.countDown();
        main.post(()->{
            if(view!=null) {
                WebView old=view;
                view=null;
                old.stopLoading();
                old.destroy();
            }
        });
    }
}
