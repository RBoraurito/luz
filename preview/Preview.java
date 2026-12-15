package doapp.luz;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
import org.jsoup.Jsoup;
import org.jsoup.parser.Parser;

public final class Preview {
    static final String address = "127.0.0.1:8765";
    static final Map<String,String> files=Map.of(
        "/","preview/index.html","/preview.js","preview/preview.js","/preview.css","preview/preview.css",
        "/panel/","panel/index.html","/panel/style.css","panel/style.css",
        "/panel/initial.js","panel/initial.js","/panel/panel.js","panel/panel.js");
    static void send(HttpExchange x,int status,String type,String body) throws IOException {
        byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().set("Content-Type",type+"; charset=utf-8");
        x.getResponseHeaders().set("Cache-Control","no-store");
        x.getResponseHeaders().set("X-Frame-Options","DENY");
        x.getResponseHeaders().set("X-Content-Type-Options","nosniff");
        x.sendResponseHeaders(status,bytes.length);
        x.getResponseBody().write(bytes);
    }
    static String local(String name) throws IOException {return Files.readString(Path.of(".local",name));}
    static final Map<String,String> samples=new HashMap<>();
    static final String gospel="https://www.vaticannews.va/es/evangelio-de-hoy/2026/12/13.html";
    static JSONObject snapshot() throws Exception {
        JSONObject data=new JSONObject(),icons=new JSONObject(),texts=new JSONObject();
        for(String name:List.of("gospel","meditate","obra","letters","books","saved","mic","sun","play","pause","prev","next")) {
            String xml=Files.readString(Path.of("app/src/main/res/drawable/"+name+".xml"));
            JSONArray paths=new JSONArray();
            for(var path:Jsoup.parse(xml,"",Parser.xmlParser()).select("path"))
                paths.put(new JSONObject().put("d",path.attr("android:pathData")).put("width",path.attr("android:strokeWidth")));
            icons.put(name,paths);
        }
        JSONArray videos=new JSONArray();
        if(Files.exists(Path.of(".local/brage.xml")))
            for(Item i:Sources.videos(local("brage.xml")))
                videos.put(new JSONObject().put("title",i.title).put("url",i.url));
        if(Files.exists(Path.of(".local/reading1.html")))
            samples.put(gospel,"reading1.html");
        data.put("gospel",gospel);
        for(Item i:Catalog.parse(Files.readString(Path.of("app/src/main/assets/catalog.json")))) {
            if(!i.group.equals("enciclicas")) continue;
            String file=i.url.contains("laudato-si")?"page3.html":"test4.html";
            if(Files.exists(Path.of(".local",file))) samples.put(i.url,file);
        }
        for(String url:samples.keySet())texts.put(url,true);
        return data.put("icons",icons).put("texts",texts).put("videos",videos);
    }
    static String page(String url) throws IOException {
        if(!url.equals(Recent.URL) && !url.matches("https://opusdei[.]org/es-do/article/[a-zA-Z0-9_-]+/"))
            throw new IOException("Enlace no válido");
        if (!Files.isExecutable(Path.of(".local/OpusReader"))) return Sources.fetch(url);
        Process p=new ProcessBuilder(".local/OpusReader",url).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        try {
            String html=Sources.read(p.getInputStream(),3000000);
            if(html.isEmpty()) throw new IOException("Página no disponible");
            return html;
        } finally { p.destroy(); }
    }
    static final Recent recent=new Recent(new File(".local/opus"));
    static JSONObject news() {
        JSONObject data=recent.load();
        if(!data.has("items"))data=recent.refresh(Preview::page);
        int ready=0;
        for(Item i:Recent.rows(data))if(recent.available(i))ready++;
        return data.put("ready",ready).put("cached",!Recent.current(data));
    }
    static final Semaphore readers=new Semaphore(2);
    static void article(HttpExchange x) throws IOException {
        String url=new String(x.getRequestBody().readNBytes(2049),StandardCharsets.UTF_8);
        if(!samples.containsKey(url)&&!url.matches("https://opusdei[.]org/es-do/article/[a-zA-Z0-9_-]+/")){
            send(x,400,"application/json","{}");return;
        }
        if(!readers.tryAcquire()){send(x,429,"application/json","{}");return;}
        try {
            String text=samples.containsKey(url)
                    ? Sources.extract(url.equals(gospel)?"evangelio":"enciclicas",local(samples.get(url)))
                    : recent.article(new Item("obra","Artículo",url,"",""),Preview::page);
            send(x,200,"application/json",new JSONObject().put("text",text).toString());
        } catch(IOException unavailable) {
            send(x,502,"application/json","{}");
        } finally {readers.release();}
    }

    public static void main(String[] args) throws Exception {
        var data=snapshot().toString();
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",8765),0);
        server.setExecutor(Executors.newFixedThreadPool(6));
        server.createContext("/",x->{
            try(x) {
                String path=x.getRequestURI().getPath(),origin=x.getRequestHeaders().getFirst("Origin");
                if(!address.equals(x.getRequestHeaders().getFirst("Host")) || (origin!=null && !origin.equals("http://"+address))) {
                    send(x,403,"text/plain","Acceso local"); return;
                }
                if(path.equals("/command") && x.getRequestMethod().equals("POST")) {
                    String raw=new String(x.getRequestBody().readNBytes(1024),StandardCharsets.UTF_8);
                    send(x,200,"application/json",new JSONObject().put("action",Commands.parse(raw).name())
                            .put("words",Commands.clean(raw)).toString());
                } else if(path.equals("/opus") && x.getRequestMethod().equals("GET"))
                    send(x,200,"application/json",news().toString());
                else if(path.equals("/article") && x.getRequestMethod().equals("POST"))
                    article(x);
                else if(path.equals("/data")) send(x,200,"application/json",data);
                else if(files.containsKey(path)) {
                    String type=path.endsWith("js")?"text/javascript":path.endsWith("css")?"text/css":"text/html";
                    send(x,200,type,Files.readString(Path.of(files.get(path))));
                } else send(x,404,"text/plain","Sin recurso");
            }
        });
        server.start();
        Executors.newSingleThreadScheduledExecutor().scheduleWithFixedDelay(()->{
            try {recent.download(Preview::page);}
            catch(RuntimeException e){System.err.println("The Opus Dei refresh will retry later.");}
        },0,1,TimeUnit.HOURS);
        System.out.println("Luz · http://"+address+"/");
    }
}
