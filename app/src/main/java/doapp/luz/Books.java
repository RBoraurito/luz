package doapp.luz;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.util.*;

public final class Books extends AccessibilityService {
    static final String PACKAGE="com.google.android.apps.books";
    private static Books instance;
    static Books active() { return instance; }

    private final Handler h=new Handler(Looper.getMainLooper());
    private WindowManager windows;
    private Button talk;
    private Voice voice;
    private boolean visible, listening;
    private int offset;

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        if (Build.VERSION.SDK_INT<22) return;
        instance=this;
        windows=(WindowManager)getSystemService(WINDOW_SERVICE);
        voice=new Voice(this,()->Toast.makeText(this,"Revisa la voz en español",Toast.LENGTH_LONG).show());
        talk=new Button(this);
        talk.setAllCaps(false);
        talk.setText("Hablar");
        talk.setTextSize(26);
        talk.setTextColor(0xff091627);
        talk.setBackgroundColor(0xffffdb63);
        talk.setOnClickListener(v->{
            if (listening || root()==null) return;
            voice.stop();
            listening=true;
            try { startActivity(new Intent(this,BookVoice.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (RuntimeException e) { listening=false; voice.say("No pude abrir el dictado."); }
        });
        talk.setOnLongClickListener(v->{ goHome(); return true; });
    }
    private AccessibilityNodeInfo root() {
        AccessibilityNodeInfo r=getRootInActiveWindow();
        return r!=null && PACKAGE.contentEquals(r.getPackageName()==null?"":r.getPackageName()) ? r : null;
    }
    private final Runnable watch=new Runnable() {
        @Override public void run() {
            if (root()==null) { hide(); voice.stop(); }
            else if (visible) h.postDelayed(this,350);
        }
    };
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (instance!=this || visible || listening || !PACKAGE.equals(String.valueOf(e.getPackageName())) || root()==null) return;
        int dp=(int)(getResources().getDisplayMetrics().density*76);
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(3*dp,dp,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;
        try { windows.addView(talk,p); } catch (RuntimeException failure) { return; }
        visible=true;
        h.postDelayed(watch,350);
        if (!returning) voice.say("Play Libros. Toca hablar arriba y di biblioteca, audiolibros, títulos o ayuda.");
    }
    private boolean returning;
    private void hide() {
        if (visible) { windows.removeView(talk); visible=false; }
        h.removeCallbacks(watch);
    }
    void afterVoice(String raw) {
        returning=true;
        listening=false;
        h.postDelayed(()->{
            returning=false;
            AccessibilityNodeInfo r=root();
            if (r==null) return;
            if (!visible) {
                AccessibilityEvent e=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
                e.setPackageName(PACKAGE);
                onAccessibilityEvent(e);
                e.recycle();
            }
            act(r,Commands.clean(raw));
        },600);
    }
    private void goHome() {
        hide();
        voice.stop();
        startActivity(new Intent(this,Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
    }

    private void collect(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out,int depth) {
        if (n==null || depth>22 || out.size()>=250 || !PACKAGE.equals(String.valueOf(n.getPackageName()))) return;
        if (n.isVisibleToUser() && n.isEnabled() && !n.isPassword() && !n.isEditable()) out.add(n);
        for (int k=0;k<n.getChildCount() && out.size()<250;k++) collect(n.getChild(k),out,depth+1);
    }
    private String label(AccessibilityNodeInfo node) {
        CharSequence s=node.getContentDescription();
        if (s==null || s.length()==0) s=node.getText();
        return s==null?"":s.toString().trim();
    }
    private AccessibilityNodeInfo clickable(AccessibilityNodeInfo node) {
        for (int k=0;k<4 && node!=null;k++,node=node.getParent()) {
            if (!PACKAGE.equals(String.valueOf(node.getPackageName())) || !node.isEnabled() || !node.isVisibleToUser()
                    || BookRules.blocked(Commands.clean(label(node))) || node.isEditable()) return null;
            if (node.isClickable()) return node;
        }
        return null;
    }
    private void act(AccessibilityNodeInfo root,String s) {
        if ("inicio".equals(s) || "volver a luz".equals(s)) { goHome(); return; }
        if ("atras".equals(s)) { performGlobalAction(GLOBAL_ACTION_BACK); return; }
        if ("sin dictado".equals(s)) { voice.say("No hay dictado instalado."); return; }
        List<AccessibilityNodeInfo> nodes=new ArrayList<>();
        collect(root,nodes,0);
        Map<String,AccessibilityNodeInfo> titles=new LinkedHashMap<>();
        String target=BookRules.target(s);
        boolean library=false;
        for (AccessibilityNodeInfo n : nodes) {
            String raw=label(n), name=Commands.clean(raw);
            if ("biblioteca".equals(BookRules.target(name)) || "audiolibros".equals(BookRules.target(name))) library=true;
            if (BookRules.control(name) && BookRules.target(name).equals(target)) {
                AccessibilityNodeInfo button=clickable(n);
                if (button!=null && button.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    offset=0;
                    if (!target.equals("reproducir")) voice.say(raw);
                    return;
                }
            }
            if (BookRules.title(raw) && clickable(n)!=null) titles.put(raw,n);
        }
        if (s.equals("siguiente pagina") || s.equals("pagina anterior")) {
            for (AccessibilityNodeInfo n : nodes) if (n.isScrollable() && n.performAction(
                    s.startsWith("siguiente")?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
                offset=0; voice.say("Di títulos."); return;
            }
        }
        if (s.equals("titulos") || s.equals("mas") || s.equals("opciones")) {
            if (titles.isEmpty()) { voice.say("No encuentro títulos visibles. Di biblioteca o audiolibros."); return; }
            List<String> names=new ArrayList<>(titles.keySet());
            offset=s.equals("mas")?(offset+3)%names.size():0;
            StringBuilder response=new StringBuilder("Opciones visibles. ");
            for (int k=offset;k<Math.min(offset+3,names.size());k++) response.append(names.get(k)).append(". ");
            voice.say(response+"Di abrir y el título, o más.");
            return;
        }
        if (s.startsWith("abrir ") || s.startsWith("abre ")) {
            String key=s.substring(s.indexOf(' ')+1);
            AccessibilityNodeInfo match=null;
            if (library && BookRules.title(key)) for (String title : titles.keySet()) {
                String normalized=Commands.clean(title);
                if (normalized.equals(key) || normalized.startsWith(key+" ")) {
                    if (match!=null) { voice.say("Hay más de una coincidencia. Di el título completo."); return; }
                    match=titles.get(title);
                }
            }
            if (match!=null) {
                AccessibilityNodeInfo b=clickable(match);
                if (b!=null && b.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return;
            }
            voice.say("No encuentro ese título en la biblioteca visible. Di títulos o siguiente página.");
            return;
        }
        voice.say("Di biblioteca, audiolibros, títulos, abrir y el nombre, reproducir, pausa, capítulo siguiente, atrás o inicio. Solo puedo usar controles visibles.");
    }
    @Override public void onInterrupt() { if (voice!=null) voice.stop(); }
    @Override public void onDestroy() {
        if (instance==this) instance=null;
        h.removeCallbacksAndMessages(null);
        hide();
        if (voice!=null) voice.close();
        super.onDestroy();
    }
}
