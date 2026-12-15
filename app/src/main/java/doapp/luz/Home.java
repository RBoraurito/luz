package doapp.luz;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

import static doapp.luz.Commands.Action.*;

public final class Home extends Activity {
    private static final int TALK=1, IMPORT=2, TEXT=3;
    private static final int NAVY=0xff091627, BLUE=0xff1c3859, GOLD=0xffffdb63, WHITE=0xffffffff;
    private final ExecutorService worker = Executors.newFixedThreadPool(2);
    private Voice voice;
    private Library library;
    private Future<Library> catalogTask;
    private boolean dictating,refreshView;
    private OpusPage webPage;
    private Recent recent;
    private SavedStore saved;
    private Future<?> maintenance;
    private String updated="";
    private SharedPreferences prefs;
    private LinearLayout body;
    private TextView note;
    private Button playButton;
    private boolean held;
    private float originX, originY;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable holdToTalk=()->{
        if (!hasWindowFocus()) return;
        held=true;
        View view=getWindow().getDecorView();
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        long now=SystemClock.uptimeMillis();
        MotionEvent cancel=MotionEvent.obtain(now,now,MotionEvent.ACTION_CANCEL,originX,originY,0);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
        listen();
    };

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        int action=event.getActionMasked();
        if (action==MotionEvent.ACTION_DOWN) {
            held=false;
            originX=event.getX(); originY=event.getY();
            handler.removeCallbacks(holdToTalk);
            handler.postDelayed(holdToTalk,800);
        } else if (action!=MotionEvent.ACTION_MOVE ||
                Math.hypot(event.getX()-originX,event.getY()-originY)>dp(24)) {
            handler.removeCallbacks(holdToTalk);
        }
        return held || super.dispatchTouchEvent(event);
    }
    @Override protected void onPause() {
        handler.removeCallbacks(holdToTalk);
        super.onPause();
    }
    private List<Item> list = new ArrayList<>();
    private List<String> chunks;
    private String section = "";
    private int index, part, job;
    private boolean playing, loading, transientSummary;
    private String message = "";
    private Item current() { return list.isEmpty() ? null : list.get(index); }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        prefs = getSharedPreferences("luz",MODE_PRIVATE);
        catalogTask=worker.submit(()->new Library(getApplicationContext()));
        recent=OpusJob.collection(this);
        saved=OpusJob.saved(this);
        maintenance=worker.submit(()->OpusJob.maintain(getApplicationContext()));
        worker.execute(()->OpusJob.schedule(getApplicationContext()));
        voice = new Voice(this, () -> {
            pause();
            status("Instala una voz en español en los ajustes de la tablet.");
        });
        voice.rate = prefs.getFloat("rate",0.9f);
        if (!shared(getIntent())) home();
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (!shared(intent)) home();
    }
    private boolean shared(Intent i) {
        if (!Intent.ACTION_SEND.equals(i.getAction())) return false;
        home();
        String s = i.getStringExtra(Intent.EXTRA_TEXT);
        if (s == null) return true;
        s = s.trim();
        try {
            Item item = new Item("obra","Artículo compartido",s,"","");
            showOne(item);
        } catch (Exception e) { confirmText(s,"Lectura compartida"); }
        return true;
    }
    @Override protected void onDestroy() {
        ++job;
        if(webPage!=null) webPage.cancel();
        worker.shutdownNow();
        if (voice != null) voice.close();
        super.onDestroy();
    }
    @Override protected void onStart() {
        super.onStart();
        if(refreshView){refreshView=false;render();}
    }
    @Override protected void onStop() {
        super.onStop();
        if (voice != null) cancel();
        if(!dictating && !transientSummary && chunks!=null){
            chunks=null;
            refreshView=true;
        }
    }
    @Override public void onBackPressed() {
        if (chunks != null && !list.isEmpty()) { cancel(); chunks=null; render(); announce(); }
        else if (!section.isEmpty()) home();
        else if (isTaskRoot() && Intent.ACTION_MAIN.equals(getIntent().getAction()) &&
                getIntent().hasCategory(Intent.CATEGORY_HOME)) help();
        else super.onBackPressed();
    }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private LinearLayout row(LinearLayout parent) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER);
        parent.addView(r,-1,-2);
        return r;
    }
    private Button button(LinearLayout p, String label, int icon, int color, int size, int height, Runnable action) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setTextSize(size);
        b.setTextColor(color==GOLD?NAVY:WHITE);
        b.setText(label);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setMinimumWidth(0);
        b.setMinimumHeight(dp(height));
        b.setPadding(dp(6),dp(8),dp(6),dp(8));
        if (icon!=0) {
            if (icon==R.drawable.mic) b.setCompoundDrawablesWithIntrinsicBounds(icon,0,0,0);
            else b.setCompoundDrawablesWithIntrinsicBounds(0,icon,0,0);
            b.setCompoundDrawablePadding(dp(5));
        }
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(18));
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x5595bffe),shape,null));
        b.setOnClickListener(v -> { v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); action.run(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,-1,1);
        lp.setMargins(dp(5),dp(5),dp(5),dp(5));
        p.addView(b,lp);
        return b;
    }
    private TextView line(LinearLayout p, String label, int size, int color) {
        TextView t = new TextView(this);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setText(label);
        t.setPadding(dp(8),dp(6),dp(8),dp(6));
        p.addView(t,-1,-2);
        return t;
    }
    private void render() {
        playButton=null;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(10),dp(4),dp(10),dp(6));
        boolean start = section.isEmpty();
        LinearLayout bar = row(root);
        if (start) button(bar,"Luz",R.drawable.sun,NAVY,20,54,this::home);
        else button(bar,"Inicio",0,BLUE,22,54,this::home);
        button(bar,"Ayuda",0,NAVY,20,54,this::help);
        button(bar,"Ajustes",0,NAVY,19,54,this::settings);
        button(row(root),"Hablar",R.drawable.mic,GOLD,38,103,this::listen);
        ScrollView sc = new ScrollView(this);
        root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        sc.addView(body,-1,-2);
        note=line(body,message,20,0xffcfe4ff);
        if (start) {
            int h=Math.max(102,Math.min(155,(getResources().getConfiguration().screenHeightDp-315)/3));
            LinearLayout r = row(body);
            button(r,"Evangelio",R.drawable.gospel,BLUE,25,h,()->run(GOSPEL));
            button(r,"Meditaciones",R.drawable.meditate,BLUE,25,h,()->run(VIDEOS));
            r=row(body);
            button(r,"Opus Dei",R.drawable.obra,BLUE,25,h,()->run(OPUS));
            button(r,"Encíclicas",R.drawable.letters,BLUE,25,h,()->run(LETTERS));
            r=row(body);
            button(r,"Audiolibros",R.drawable.books,BLUE,25,h,()->run(BOOKS));
            button(r,"Guardados",R.drawable.saved,BLUE,25,h,()->run(SAVED));
            if (!prefs.getString("last","").isEmpty())
                button(row(body),"Seguir leyendo",0,BLUE,24,72,()->run(RESUME));
        } else if (current()!=null) {
            line(body, section+"   ·   "+(index+1)+" / "+list.size(),21,GOLD);
            TextView title=line(body,current().title,32,WHITE);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            boolean opus=current().group.equals("obra") && !current().url.isEmpty();
            if (opus) line(body,"opusdei.org/es-do"+(section.equals("Opus Dei") ? updated : ""),20,0xffcfe4ff);
            if (section.equals("Opus Dei") && chunks==null && !library.group("obra").isEmpty())
                button(row(body),"Mi selección",0,BLUE,20,60,()->show("Mi selección",library.group("obra")));
            if (chunks!=null) {
                line(body,transientSummary?"Solo resumen":opus?"Texto completo":"Lectura",20,GOLD);
                LinearLayout speed=row(body);
                button(speed,"Más lento",0,BLUE,20,64,()->run(SLOWER));
                button(speed,"Más rápido",0,BLUE,20,64,()->run(FASTER));
                button(row(body),"Desde el principio",0,BLUE,21,64,()->run(RESTART));
            } else if (!current().video()) {
                if (saved.available(current())) line(body,"Disponible sin conexión",20,GOLD);
                else if(opus && recent.available(current())){
                    line(body,"Disponible sin conexión",20,GOLD);
                    button(row(body),"Guardar en mi biblioteca",R.drawable.saved,BLUE,22,86,()->run(SAVE));
                } else button(row(body),archived()?"Volver a descargar":"Descargar",R.drawable.saved,BLUE,22,86,()->run(SAVE));
                if (!current().url.isEmpty()) button(row(body),"Abrir en navegador",0,BLUE,20,62,()->openWeb(current().url));
                if (!current().summary.isEmpty()) button(row(body),"Oír el resumen",0,BLUE,20,62,this::summary);
            }
            LinearLayout controls=row(root);
            button(controls,"Anterior",R.drawable.prev,BLUE,19,97,()->run(PREV));
            playButton=button(controls,playing?"Pausa":current().video()?"Abrir":"Escuchar",
                    playing?R.drawable.pause:R.drawable.play,GOLD,21,97,()->run(playing?PAUSE:PLAY));
            button(controls,"Siguiente",R.drawable.next,BLUE,19,97,()->run(NEXT));
        }
        setContentView(root);
    }

    private void status(String text) {
        message=text;
        if (note!=null) note.setText(text);
    }
    private void tell(String text) { status(text); voice.say(text); }
    private void home() {
        cancel();
        section=""; chunks=null; list.clear(); index=0;
        message="Mantén pulsada la pantalla para hablar";
        render();
        voice.say("Luz. Mantén un dedo un segundo en la pantalla y suéltalo. Luego di Evangelio, meditaciones, Opus Dei, encíclicas, audiolibros, guardados o ayuda.");
    }
    private void help() {
        cancel();
        tell(section.isEmpty() ? "Mantén pulsada la pantalla para hablar. Di Evangelio, meditaciones, Opus Dei, encíclicas, audiolibros, guardados o seguir leyendo."
                : chunks==null ? "Di siguiente, anterior, escuchar o inicio. Puedes descargar las lecturas."
                : "Di pausa, seguir, más lento, más rápido, siguiente, anterior, desde el principio, volver a la lista o inicio.");
    }
    private boolean waitForCatalog(Runnable next){
        if(library!=null)return false;
        if(catalogTask.isDone()){
            try { library=catalogTask.get();return false; }
            catch(Exception ex){tell("No se pudo abrir el catálogo.");return true;}
        }
        async("Abriendo catálogo",()->catalogTask.get(),ready->{
            library=ready;
            next.run();
        },()->tell("No se pudo abrir el catálogo."));
        return true;
    }
    private void listen() {
        if(waitForCatalog(this::listen))return;
        cancel();
        dictating=Voice.listen(this,TALK);
        if (!dictating) tell("No hay dictado instalado. Puedes usar los botones.");
    }
    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code,result,data);
        if(waitForCatalog(()->handleResult(code,result,data)))return;
        handleResult(code,result,data);
    }
    private void handleResult(int code,int result,Intent data){
        if (code==TALK) {
            dictating=false;
            String raw=Voice.result(data);
            if (result!=RESULT_OK || raw.isEmpty()) { tell("No te oí. Toca hablar para intentarlo de nuevo."); return; }
            Commands.Action action=Commands.parse(raw);
            if (action==UNKNOWN) {
                if (Commands.clean(raw).matches("(mi )?seleccion")) { show("Mi selección",library.group("obra")); return; }
                if (Commands.clean(raw).matches("(oir |escuchar )?(el )?resumen") && current()!=null && !current().summary.isEmpty()) {
                    summary(); return;
                }
                String wanted=Commands.clean(raw).replaceFirst("^(escuchar|leer|pon|abre) ","");
                if (wanted.matches("(don )?jose (brage|braje)|meditacion de (hoy|don jose (brage|braje))|meditacion del dia")) { videos(true); return; }
                if (section.isEmpty() && wanted.length()>=4) {
                    for (String group : new String[]{"enciclicas","obra","meditaciones"}) {
                        for (Item item : library.group(group)) {
                            if (Commands.clean(item.title).equals(wanted)) { showOne(item); play(false); return; }
                        }
                    }
                }
                if (wanted.length()>=4) for (int k=0;k<list.size();k++) {
                    if (Commands.clean(list.get(k).title).contains(wanted)) {
                        cancel(); index=k; chunks=null; play(false); return;
                    }
                }
            }
            run(action);
        } else if (result==RESULT_OK && data!=null && data.getData()!=null) {
            Uri uri=data.getData();
            if (!"content".equals(uri.getScheme())) { tell("Archivo no válido."); return; }
            if(code==TEXT)async("Abriendo archivo",()->Sources.read(getContentResolver().openInputStream(uri),1600000),
                    text->confirmText(text,"Mi lectura"),()->tell("No pude abrir el archivo."));
            else async("Abriendo catálogo",()->{
                String json=Sources.read(getContentResolver().openInputStream(uri),4000000);
                return new Library.Import(json);
            },this::confirmCatalog,()->tell("No pude abrir el catálogo. Sigue activo el anterior."));
        }
    }
    private void run(Commands.Action action) {
        if((action==OPUS || action==LETTERS || action==VIDEOS) && waitForCatalog(()->run(action)))return;
        switch(action) {
            case BACK: if (chunks!=null) onBackPressed(); else home(); break;
            case HOME: home(); break;
            case GOSPEL: showOne(Item.today()); play(false); break;
            case OPUS: articles(); break;
            case LETTERS: show("Encíclicas",library.group("enciclicas")); break;
            case VIDEOS: videos(false); break;
            case BOOKS: books(); break;
            case SAVED: async("Buscando tus lecturas",()->{maintenance.get();return saved.downloads();},l->show("Guardados",l),()->tell("No pude abrir tus lecturas.")); break;
            case NEXT: case PREV:
                int d=action==NEXT?1:-1;
                cancel();
                if (chunks!=null) { part=Math.max(0,Math.min(chunks.size()-1,part+d)); speakPart(); }
                else if (current()!=null) { index=(index+d+list.size())%list.size(); render(); announce(); }
                else help();
                break;
            case PAUSE: cancel(); tell("En pausa."); break;
            case PLAY: case RESUME:
                if (chunks!=null) speakPart();
                else if (current()!=null) play(false);
                else {
                    async("Buscando la última lectura",()->saved.find(prefs.getString("last","")),last->{
                        if(last==null)tell("Todavía no hay una lectura para continuar.");
                        else { showOne(last); play(false); }
                    },()->tell("No pude abrir la última lectura."));
                }
                break;
            case SAVE:
                if (current()==null || current().video()) tell("Elige primero una lectura.");
                else if (chunks!=null && !transientSummary) { pause(); tell("Ya está guardada."); }
                else play(true);
                break;
            case REPEAT: if (chunks!=null) speakPart(); else if (current()!=null) announce(); else help(); break;
            case RESTART: if (chunks!=null) { part=0; speakPart(); } else help(); break;
            case FASTER: case SLOWER:
                voice.rate=Math.max(.55f,Math.min(1.5f,voice.rate+(action==FASTER?.1f:-.1f)));
                prefs.edit().putFloat("rate",voice.rate).apply();
                if (chunks!=null) speakPart(); else tell("Velocidad ajustada.");
                break;
            case HELP: help(); break;
            default: tell("No entendí. Toca hablar y di ayuda.");
        }
    }
    private interface Result<T> { void done(T value); }
    private <T> void async(String label, Callable<T> work, Result<T> result, Runnable error) {
        cancel();
        int token=job;
        loading=true;
        tell(label);
        worker.execute(()->{
            try {
                T value=work.call();
                runOnUiThread(()->{
                    if (job==token) { loading=false; result.done(value); }
                });
            } catch (Exception ex) {
                runOnUiThread(()->{ if (job==token) { loading=false; error.run(); } });
            }
        });
    }
    private void articles() {
        async("Buscando publicaciones recientes del Opus Dei",()->{
            org.json.JSONObject local=recent.load();
            if(!local.has("items"))return recent.refresh(url->new OpusPage(this).read(url));
            if(!Recent.current(local))worker.execute(()->recent.refresh(url->new OpusPage(this).read(url)));
            return local;
        },data->{
            List<Item> articles=Recent.rows(data);
            if(articles.isEmpty()) {
                show("Mi selección",library.group("obra"));
                tell("No pude actualizar el sitio. Mostrando tu selección.");
                return;
            }
            java.text.SimpleDateFormat date=new java.text.SimpleDateFormat("dd/MM/yyyy",Locale.US);
            date.setTimeZone(TimeZone.getTimeZone("America/Santo_Domingo"));
            updated=" · "+date.format(new Date(data.optLong("time")));
            show("Opus Dei",articles);
            if(!Recent.current(data))status("Última lista disponible"+updated);
        },()->show("Mi selección",library.group("obra")));
    }
    private void videos(boolean latest) {
        List<Item> fixed=library.group("meditaciones");
        for (Item i : fixed) {
            String prefix="https://www.youtube.com/channel/";
            if (!i.url.startsWith(prefix)) continue;
            String id=i.url.substring(prefix.length());
            if (!id.matches("UC[0-9A-Za-z_-]{22}")) continue;
            async("Buscando meditaciones",()->Sources.videos(Sources.fetch("https://www.youtube.com/feeds/videos.xml?channel_id="+id)),recent->{
                recent.addAll(fixed);
                show("Meditaciones",recent);
                if (latest) play(false);
            },()->show("Meditaciones",fixed));
            return;
        }
        show("Meditaciones",fixed);
    }
    private void showOne(Item i) { show("Lectura",new ArrayList<>(Collections.singletonList(i))); }
    private void show(String name, List<Item> items) {
        cancel();
        list=items; section=name; index=0; chunks=null;
        message="Di siguiente o escuchar";
        render();
        if (items.isEmpty()) tell(name+". No hay contenido disponible. Di inicio.");
        else announce();
    }
    private boolean archived() {
        return current()!=null && !current().url.isEmpty() && saved.known(current()) && !saved.available(current());
    }
    private void announce() {
        status("Di siguiente o escuchar");
        voice.say(section+". "+(index+1)+" de "+list.size()+". "+current().title+(archived()?". Necesita conexión para volver a descargarla.":"." )+" Di escuchar o siguiente.");
    }

    private void play(boolean saveOnly) {
        cancel();
        Item item=current();
        if (item.video()) { render(); openWeb(item.url); return; }
        if(chunks!=null){chunks=null;render();}
        boolean opus=item.group.equals("obra") && !item.url.isEmpty();
        OpusPage page=opus ? new OpusPage(this) : null;
        String label=archived()?"Volviendo a descargar la lectura":saveOnly?"Guardando lectura":"Preparando lectura";
        async(label,()->{
            String text=saved.open(item,System.currentTimeMillis());
            if(text==null){
                if(!item.text.isEmpty())text=item.text;
                else if(item.url.isEmpty())throw new java.io.IOException("Falta el texto importado");
                else if(opus){
                    text=recent.text(item);
                    if(text==null){
                        try { text=Sources.extract("obra",page.read(item.url)); }
                        catch(java.io.IOException unavailable) {
                            if(page.cancelled())throw unavailable;
                            text=Sources.extract("obra",Sources.fetch(item.url));
                        }
                    }
                } else text=Sources.extract(item.group,Sources.fetch(item.url));
                saved.save(item,text,System.currentTimeMillis());
                if(opus)recent.removeDuplicate(item);
            }
            return saveOnly ? Collections.<String>emptyList() : Commands.split(text);
        },prepared->{
            webPage=null;
            if (saveOnly) { render(); tell("Guardada. La encontrarás en guardados."); }
            else {
                transientSummary=false;
                if(prepared.isEmpty()){tell("La lectura está vacía.");return;}
                prefs.edit().putString("last",item.id).apply();
                chunks=prepared;
                part=Math.min(prefs.getInt(item.id,0),chunks.size()-1);
                render(); speakPart();
            }
        },()->{
            webPage=null;
            if(archived())tell("No pude descargar la lectura. Sigue en guardados. Revisa la conexión e inténtalo de nuevo.");
            else if (!item.summary.isEmpty()) tell("No pude descargar el artículo completo. Di resumen para oír solo el resumen o escuchar para reintentar.");
            else tell("No pude descargar la lectura. Revisa la conexión o pide ayuda para importar el texto.");
        });
        webPage=page;
    }
    private void summary() {
        cancel();
        transientSummary=true;
        chunks=Commands.split("Resumen. "+current().summary);
        part=0;
        render(); speakPart();
    }
    private void speakPart() {
        if (part>=chunks.size()) {
            pause(); part=0;
            if (!transientSummary) prefs.edit().remove(current().id).apply();
            tell("Fin de la lectura. Di lista o inicio para volver.");
            return;
        }
        if (!transientSummary && part%5==0) prefs.edit().putInt(current().id,part).apply();
        playing=true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        playButton.setText("Pausa");
        playButton.setCompoundDrawablesWithIntrinsicBounds(0,R.drawable.pause,0,0);
        status("Fragmento "+(part+1)+" de "+chunks.size());
        voice.say(chunks.get(part),()->{ if (playing) { part++; speakPart(); } });
    }
    private void pause() {
        if(playing && chunks!=null && !transientSummary && part<chunks.size())
            prefs.edit().putInt(current().id,part).apply();
        playing=false;
        voice.stop();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (playButton!=null && chunks!=null) {
            playButton.setText("Escuchar");
            playButton.setCompoundDrawablesWithIntrinsicBounds(0,R.drawable.play,0,0);
        }
    }
    private void cancel() {
        job++;
        if (webPage!=null) { webPage.cancel(); webPage=null; }
        if (loading) status("En pausa");
        loading=false;
        pause();
    }
    private void openWeb(String url) {
        cancel();
        Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(url));
        if (current()!=null && current().video()) i.setPackage("com.google.android.youtube");
        try { startActivity(i); }
        catch (ActivityNotFoundException ex) {
            i.setPackage(null);
            try { startActivity(i); } catch (ActivityNotFoundException e) { tell("No hay una aplicación para este enlace."); }
        }
    }
    private void books() {
        cancel();
        Intent intent=getPackageManager().getLaunchIntentForPackage(Books.PACKAGE);
        if (intent==null) { tell("Google Play Libros no está instalado o está desactivado."); return; }
        if (Build.VERSION.SDK_INT<22) {
            new AlertDialog.Builder(this).setMessage("En Android 5.0 Play Libros se abre sin el botón de voz.")
                    .setPositiveButton("Abrir",(d,w)->startActivity(intent)).setNegativeButton("Cancelar",null).show();
        }
        else if (Books.active()!=null) startActivity(intent);
        else {
            tell("El control por voz en Play Libros necesita configuración. Pide ayuda para activarlo.");
            new AlertDialog.Builder(this).setTitle("Control de Play Libros")
                .setMessage("Para navegar por voz, activa «Luz en Play Libros» en Accesibilidad. Luz lee las etiquetas de esa aplicación y pulsa los controles que pidas. El dictado lo procesa el servicio de voz de Android. Puedes usar Play Libros sin esta función.")
                .setPositiveButton("Accesibilidad",(d,w)->system(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                .setNeutralButton("Solo abrir",(d,w)->startActivity(intent)).setNegativeButton("Volver",null).show();
        }
    }
    private void system(String action) {
        try { startActivity(new Intent(action)); }
        catch (ActivityNotFoundException e) { tell("Esta opción no está disponible en tu tablet."); }
    }
    private void settings() {
        if(waitForCatalog(this::settings))return;
        cancel();
        String[] names={"Importar catálogo de Luz","Añadir texto (.txt)","Accesibilidad de Play Libros",
                "Voz de lectura","Pantalla de inicio","Otras aplicaciones","Ajustes de Android","Restaurar catálogo inicial"};
        new AlertDialog.Builder(this).setTitle("Ajustes de Luz").setItems(names,(d,w)->{
            switch (w) {
                case 0: case 1:
                    try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE).setType(w==0?"*/*":"text/plain"),w==0?IMPORT:TEXT); }
                    catch (ActivityNotFoundException ex) { tell("No hay selector de archivos."); }
                    break;
                case 2: system(Settings.ACTION_ACCESSIBILITY_SETTINGS); break;
                case 3: system("com.android.settings.TTS_SETTINGS"); break;
                case 4: system(Settings.ACTION_HOME_SETTINGS); break;
                case 5: apps(); break;
                case 6: system(Settings.ACTION_SETTINGS); break;
                case 7:
                    new AlertDialog.Builder(this).setMessage("¿Restaurar el catálogo original? Se conservarán los guardados.")
                            .setPositiveButton("Restaurar",(x,y)->{
                                async("Restaurando catálogo",()->{library.reset();return true;},
                                        ok->{home();tell("Catálogo restaurado.");},()->tell("No se pudo restaurar."));
                            }).setNegativeButton("Cancelar",null).show();
            }
        }).show();
    }
    private void apps() {
        android.content.pm.PackageManager pm=getPackageManager();
        List<android.content.pm.ResolveInfo> apps=pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0);
        Collections.sort(apps,new android.content.pm.ResolveInfo.DisplayNameComparator(pm));
        String[] names=new String[apps.size()];
        for (int n=0;n<apps.size();n++) names[n]=apps.get(n).loadLabel(pm).toString();
        new AlertDialog.Builder(this).setTitle("Aplicaciones").setItems(names,(d,w)->{
            android.content.pm.ActivityInfo a=apps.get(w).activityInfo;
            try { startActivity(Intent.makeMainActivity(new ComponentName(a.packageName,a.name))); }
            catch (RuntimeException e) { tell("No pude abrir la aplicación."); }
        }).show();
    }
    private void confirmText(String raw,String title) {
        String text=raw.trim();
        if (text.isEmpty() || text.length()>450000) { tell("El texto está vacío o supera los 450 mil caracteres."); return; }
        EditText field=new EditText(this);
        field.setText(title);
        field.selectAll();
        new AlertDialog.Builder(this).setTitle("Nombre de la lectura").setView(field)
                .setPositiveButton("Guardar",(d,w)->{
                    try { showOne(new Item("obra",field.getText().toString(),"",text,"")); play(true); }
                    catch (IllegalArgumentException e) { tell("Revisa el título."); }
                }).setNegativeButton("Cancelar",null).show();
    }
    private void confirmCatalog(Library.Import next) {
        new AlertDialog.Builder(this).setTitle("Importar "+next.items.size()+" contenidos")
                .setMessage("Este catálogo sustituye al actual. Se conservan los textos guardados.")
                .setPositiveButton("Importar",(d,w)->async("Guardando catálogo",()->{
                    library.replace(next);
                    return true;
                },ok->{home();tell("Catálogo importado.");},()->tell("No se pudo guardar el catálogo.")))
                .setNegativeButton("Cancelar",null).show();
    }
}
