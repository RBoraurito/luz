package doapp.luz;

import java.io.*;
import java.util.*;
import java.text.SimpleDateFormat;
import org.json.*;

// This index tracks the automatic collection. Saved items have their own directory.
final class Recent {
    static final int LIMIT=30;
    static final String URL=Sources.FRONT+"page/publicaciones-recientes/";
    interface Reader { String read(String url) throws IOException; }
    final File dir,index;
    private final Object updateLock=new Object();
    private volatile long retryAfter;
    private final SavedStore saved;
    Recent(File dir) {this(dir,null);}
    Recent(File dir,SavedStore saved) {
        this.saved=saved;
        this.dir=dir;
        index=new File(dir,"index.json");
        dir.mkdirs();
    }
    static String day(long millis){
        SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("America/Santo_Domingo"));
        return fmt.format(new Date(millis));
    }
    static boolean current(JSONObject data){
        return day(System.currentTimeMillis()).equals(day(data.optLong("time",0))) && !data.optBoolean("fallback");
    }
    private static String readFile(File f) throws IOException {
        return Sources.read(new FileInputStream(f),3000000);
    }
    static void write(File file,String value) throws IOException {
        File tmp=File.createTempFile("pending-", ".tmp", file.getParentFile());
        try {
            try(FileOutputStream out=new FileOutputStream(tmp)){
                out.write(value.getBytes("UTF-8"));
                out.getFD().sync();
            }
            if(!tmp.renameTo(file))throw new IOException("Error guardando la colección");
        } finally {tmp.delete();}
    }
    JSONObject load(){
        try{return new JSONObject(readFile(index));}
        catch(Exception e){return new JSONObject();}
    }
    static List<Item> rows(JSONObject data){
        List<Item> result=new ArrayList<>();
        JSONArray arr=data.optJSONArray("items");
        if(arr!=null) for(int n=0;n<arr.length();n++){
            JSONObject r=arr.optJSONObject(n);
            if(r!=null) result.add(new Item("obra",r.optString("title"),r.optString("url"),"",r.optString("summary")));
        }
        return result;
    }
    static List<Item> select(List<Item> ordered,List<Item> feed) throws IOException {
        List<Item> list=Sources.merge(ordered,feed);
        if(list.size()<LIMIT)throw new IOException("Listado incompleto");
        return new ArrayList<>(list.subList(0,LIMIT));
    }
    synchronized JSONObject publish(List<Item> list,long now,boolean fallback) throws Exception {
        if(list.size()!=LIMIT)throw new IOException("Faltan artículos");
        Set<String> retain=new HashSet<>();
        JSONArray entries=new JSONArray();
        for(Item i:list){
            if(!retain.add(i.id+".txt"))throw new IOException("Artículo duplicado");
            entries.put(new JSONObject().put("title",i.title).put("summary",i.summary).put("url",i.url));
        }
        JSONObject next=new JSONObject().put("items",entries).put("time",now).put("fallback",fallback);
        write(index,next.toString());
        File[] files=dir.listFiles();
        if(files!=null)for(File file:files)
            if(file.getName().matches("[a-f0-9-]{36}[.]txt")&&!retain.contains(file.getName()))file.delete();
        return next;
    }
    JSONObject refresh(Reader reader) {
        return refresh(reader,Sources::fetch);
    }
    JSONObject refresh(Reader reader,Reader loadFeed) {
        synchronized(updateLock){
            JSONObject old=load();
            long now=System.currentTimeMillis();
            if(current(old)||now<retryAfter)return old;
            retryAfter=now+60*60*1000L;
            try {
                List<Item> recent=Collections.emptyList(),feed=Collections.emptyList();
                try {recent=Sources.front(reader.read(URL));}catch(IOException ignored){}
                if(Thread.currentThread().isInterrupted())return old;
                if(recent.size()<LIMIT && old.has("items"))return old;
                try {feed=Sources.feed(loadFeed.read(Sources.FEED));}catch(IOException ignored){}
                if(Thread.currentThread().isInterrupted())return old;
                boolean fallback=recent.size()<LIMIT;
                JSONObject result=publish(select(recent,feed),now,fallback);
                if(!fallback)retryAfter=0;
                return result;
            }catch(Exception e){return old;}
        }
    }
    boolean available(Item item) {return new File(dir,item.id+".txt").length()>0;}
    String text(Item i){
        try{return readFile(new File(dir,i.id+".txt"));}catch(IOException unavailable){return null;}
    }
    synchronized void removeDuplicate(Item item) {
        if(saved!=null && saved.known(item))new File(dir,item.id+".txt").delete();
    }
    synchronized void cleanDuplicates() {
        List<Item> items=rows(load());
        long bytes=cacheBytes();
        for(int n=items.size()-1;n>=0;n--){
            Item i=items.get(n);
            File file=new File(dir,i.id+".txt");
            long size=file.length();
            if((bytes>MAX_BYTES || (saved!=null && saved.known(i))) && file.delete())bytes-=size;
        }
    }
    synchronized void keep(Item item,String text) throws IOException {
        if(saved!=null && saved.known(item))return;
        for(Item active:rows(load()))if(item.id.equals(active.id)){
            if(cacheBytes()+text.getBytes("UTF-8").length<=MAX_BYTES)
                write(new File(dir,item.id+".txt"),text);
            break;
        }
    }
    String article(Item item,Reader reader) throws IOException {
        String text=text(item);
        if(text!=null)return text;
        text=Sources.extract("obra",reader.read(item.url));
        keep(item,text);
        return text;
    }
    private static final long MAX_BYTES=4L*1024*1024;
    private synchronized long cacheBytes(){
        long bytes=0;
        File[] files=dir.listFiles((d,name)->name.endsWith(".txt"));
        if(files!=null)for(File file:files)bytes+=file.length();
        return bytes;
    }
    void download(Reader reader) {
        int failed=0;
        for(Item item:rows(refresh(reader))){
            if(Thread.currentThread().isInterrupted())return;
            if(available(item)||(saved!=null && saved.known(item)))continue;
            if(cacheBytes()>=MAX_BYTES)return;
            try {article(item,reader);failed=0;if(!available(item))return;}
            catch(IOException e){if(++failed>=3)return;}
        }
    }
}
