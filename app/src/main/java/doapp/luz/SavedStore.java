package doapp.luz;

import java.io.*;
import java.util.*;
import org.json.*;

// Keep a small reference even after removing the downloaded text.
// Only validated links can produce a .cache file.
final class SavedStore {
    private static final long LIMIT = 8L * 1024 * 1024;
    private final File dir;
    private final long budget;

    SavedStore(File dir) { this(dir,LIMIT); }
    SavedStore(File dir,long budget) {
        this.dir=dir;
        this.budget=budget;
        dir.mkdirs();
    }
    private File ref(String id) { return new File(dir,id+".ref"); }
    private File body(Item i) { return new File(dir,i.id+(i.url.isEmpty()?".txt":".cache")); }
    boolean known(Item i) { return ref(i.id).exists(); }
    boolean available(Item i) { return body(i).length()>0; }

    static boolean expired(long used,long now) {
        Calendar until=Calendar.getInstance(TimeZone.getTimeZone("America/Santo_Domingo"));
        until.setTimeInMillis(used);
        until.add(Calendar.MONTH,1);
        return now>until.getTimeInMillis();
    }

    private void put(Item i,String text,long now) throws Exception {
        if(text.trim().isEmpty())throw new IOException("Lectura vacía");
        File content=body(i);
        Recent.write(content,text);
        content.setLastModified(now);
        if(!known(i)){
            JSONObject row=new JSONObject().put("title",i.title).put("group",i.group).put("url",i.url);
            Recent.write(ref(i.id),row.toString());
        }
    }

    synchronized void save(Item i,String text,long now) throws Exception {
        put(i,text,now);
        if(!i.url.isEmpty())trim(now);
    }

    // Older versions did not track access time. Start the month at migration.
    // Write both files before removing the original in case the disk fills up.
    private void migrate(String id,long now) throws Exception {
        File old=new File(dir,id+".json"), backup=new File(dir,id+".json.bak");
        File source=backup.exists()?backup:old;
        if(!source.exists())return;
        JSONObject data=new JSONObject(Sources.read(new FileInputStream(source),3000000));
        String url=data.getString("url"),text=data.getString("text");
        Item item=new Item(data.getString("group"),data.getString("title"),url,url.isEmpty()?text:"","");
        if(!item.id.equals(id))throw new IOException("Identificador incorrecto");
        if(!known(item)||!available(item))put(item,text,now);
        if(old.exists()&&!old.delete())return;
        backup.delete();
    }

    synchronized Item find(String id) {
        if(!id.matches("[a-f0-9-]{36}"))return null;
        try {
            if(!ref(id).exists())migrate(id,System.currentTimeMillis());
            JSONObject row=new JSONObject(Sources.read(new FileInputStream(ref(id)),20000));
            return Item.reference(id,row.getString("group"),row.getString("title"),row.getString("url"));
        } catch(Exception e){return null;}
    }

    synchronized String open(Item item,long now) throws Exception {
        if(!known(item))migrate(item.id,now);
        File content=body(item);
        if(content.length()==0)return null;
        String text=Sources.read(new FileInputStream(content),3000000);
        if(!item.url.isEmpty())content.setLastModified(now);
        return text;
    }

    List<Item> downloads() {
        List<Item> items=new ArrayList<>();
        File[] files=dir.listFiles((d,name)->name.length()==40 && name.endsWith(".ref"));
        if(files==null)return items;
        Arrays.sort(files,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
        for(File file:files){
            Item i=find(file.getName().substring(0,36));
            if(i!=null)items.add(i);
        }
        return items;
    }

    void maintain(long now) {
        File[] old=dir.listFiles((d,name)->name.endsWith(".json")||name.endsWith(".json.bak"));
        if(old!=null)for(File file:old){
            String id=file.getName().split("[.]")[0];
            if(!id.matches("[a-f0-9-]{36}"))continue;
            try { synchronized(this){migrate(id,now);} }
            catch(Exception ignored){} // Preserve the original for the next attempt.
        }
        trim(now);
    }

    private synchronized void trim(long now) {
        File[] files=dir.listFiles((d,name)->name.endsWith(".cache"));
        if(files==null)return;
        long bytes=0;
        List<File> active=new ArrayList<>();
        for(File file:files){
            if(expired(file.lastModified(),now)&&file.delete())continue;
            active.add(file);
            bytes+=file.length();
        }
        if(bytes<=budget)return;
        Collections.sort(active,(a,b)->Long.compare(a.lastModified(),b.lastModified()));
        for(File file:active){
            if(bytes<=budget)break;
            long size=file.length();
            if(file.delete())bytes-=size;
        }
    }
}
