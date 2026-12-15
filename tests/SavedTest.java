package doapp.luz;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.time.Instant;
import org.json.JSONObject;

final class SavedTest {
    static void check(boolean ok,String name){
        if(!ok)throw new AssertionError(name);
    }
    static Item post(int n){
        return new Item("obra","Lectura "+n,Sources.FRONT+"article/test-"+n+"/","","");
    }
    static File legacy(File dir,Item i,String value)throws Exception{
        JSONObject row=new JSONObject().put("title",i.title).put("group",i.group)
                .put("url",i.url).put("text",value);
        File original=new File(dir,i.id+".json");
        Files.write(original.toPath(),row.toString().getBytes("UTF-8"));
        return original;
    }
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory(Paths.get("build"),"saved-").toFile();
        SavedStore store=new SavedStore(dir);
        long day=86400000L, now=Instant.parse("2028-01-31T15:00:00Z").toEpochMilli();
        long month=Instant.parse("2028-02-29T15:00:00Z").toEpochMilli();
        Item a=post(1), b=post(2), local=new Item("obra","Original","","Un texto único","");
        File old=legacy(dir,a,"Texto de internet");
        old.setLastModified(now-100*day);
        legacy(dir,b,"Otro texto");
        legacy(dir,local,local.text);
        File damaged=legacy(dir,post(9),"Dato");
        Files.write(damaged.toPath(),new byte[]{123});
        File auto=new File(dir,"recent");
        Recent recent=new Recent(auto,store);
        List<Item> articles=new ArrayList<>();
        for(int n=1;n<=30;n++)articles.add(post(n));
        recent.publish(articles,System.currentTimeMillis(),false);
        for(Item i:articles)recent.keep(i,"Texto de internet");
        store.maintain(now);
        recent.cleanDuplicates();
        check(!old.exists()&&damaged.exists(),"migración y protección ante corrupción");
        check(!recent.available(a)&&store.available(a),"sin duplicar Opus Dei");
        check(store.downloads().size()==3,"fichas");
        for(Item item:store.downloads())check(item.text.isEmpty(),"la lista no arrastra textos");
        check(store.open(b,now+15*day).equals("Otro texto"),"uso sin red");
        store.maintain(month);
        check(store.available(a),"el día exacto del mes se conserva");
        store.downloads();
        store.find(a.id);
        store.maintain(month+1000);
        check(!store.available(a)&&store.available(b),"escuchar renueva, listar no");
        check(store.known(a)&&store.open(a,month+day)==null,"ficha sin cuerpo");
        recent.download(url->{throw new AssertionError("La tarea no debe reinstalar una copia caducada");});
        SavedStore reopened=new SavedStore(dir);
        Item ref=reopened.find(a.id);
        check(ref.id.equals(a.id)&&ref.url.equals(a.url)&&ref.title.equals(a.title),"identidad para reanudar");
        reopened.save(ref,"Restaurado",month+day);
        check(reopened.open(a,month+day).equals("Restaurado"),"recuperación bajo demanda");
        reopened.maintain(month+500*day);
        check(reopened.open(reopened.find(local.id),month+500*day).equals(local.text),"original único intacto");
        SavedStore tiny=new SavedStore(dir,12);
        tiny.save(a,"12345678",now);
        tiny.save(b,"12345678",now+day);
        check(tiny.known(a)&&!tiny.available(a)&&tiny.available(b)&&tiny.available(local),"límite por antigüedad");
        String large=String.join("",Collections.nCopies(45000,"123456789 "));
        tiny=new SavedStore(dir);
        tiny.save(b,large,now);
        long size=new File(dir,b.id+".ref").length();
        check(size<300 && tiny.find(b.id).text.isEmpty(),"lectura grande con ficha pequeña");
        System.out.println("Migration, calendar expiry, access, eviction, originals and recovery passed · "+large.length()+" characters, reference size "+size+" bytes");
    }
}
