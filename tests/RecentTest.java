package doapp.luz;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.json.JSONObject;

final class RecentTest {
    private static void expect(boolean ok, String name){
        if (!ok) throw new AssertionError(name);
    }
    private static String link(int n){return "https://opusdei.org/es-do/article/post-"+n+"/";}
    private static String page(int start,int end){
        StringBuilder out=new StringBuilder("<main id='content'>");
        for(int n=start;n>=end;n--){
            String a="<a href='"+link(n)+"'>Publicación "+n+"</a>";
            out.append(a).append(a);
        }
        return out.append("</main>").toString();
    }
    public static void main(String[] args) throws Exception {
        File base=Files.createTempDirectory(Paths.get("build"),"recent-test-").toFile();
        Recent cache=new Recent(new File(base,"recent"));
        List<Item> yesterday=Recent.select(Sources.front(page(30,1)),Collections.emptyList());
        long now=System.currentTimeMillis();
        cache.publish(yesterday,now-86400000L,false);
        for(Item item:yesterday)cache.keep(item,"Artículo guardado");
        File saved=new File(base,yesterday.get(29).id+".txt");
        Files.write(saved.toPath(),"Copia personal".getBytes("UTF-8"));
        Recent.Reader absent=url->{throw new IOException("Simulación sin red");};
        Recent.Reader unexpected=url->{throw new AssertionError("Carga no prevista "+url);};
        JSONObject stale=cache.refresh(absent,unexpected);
        expect(!Recent.current(stale)&&Recent.rows(stale).get(29).url.equals(link(1)),"fallo conserva colección previa");
        expect(cache.available(yesterday.get(29)),"fallo conserva textos");
        cache=new Recent(cache.dir);
        cache.refresh(url->page(34,29),unexpected);
        expect(cache.available(yesterday.get(29)),"lista parcial no sustituye el índice");
        cache=new Recent(cache.dir);
        JSONObject fresh=cache.refresh(url->page(32,1),absent);
        List<Item> today=Recent.rows(fresh);
        expect(Recent.current(fresh)&&today.size()==30,"cambio de día y límite");
        for(int n=0;n<30;n++)expect(today.get(n).url.equals(link(32-n)),"orden y deduplicación");
        expect(!cache.available(yesterday.get(29))&&!cache.available(yesterday.get(28)),"recorte de los dos más antiguos");
        expect(saved.isFile(),"la copia guardada por el usuario sobrevive");
        expect(cache.available(today.get(29)),"se mantiene el artículo 30");
        cache.refresh(unexpected,unexpected);
        int[] downloads={0};
        cache.download(url->{
            downloads[0]++;
            if(url.equals(link(32)))throw new IOException("Fallo aislado");
            return "<article><p>"+String.join("",Collections.nCopies(10,"Texto original. "))+"</p></article>";
        });
        expect(downloads[0]==2 && cache.available(today.get(1)),"solo descarga novedades y tolera un fallo aislado");
        cache.download(url->{downloads[0]++;return "<article><p>"+String.join("",Collections.nCopies(10,"Lectura final. "))+"</p></article>";});
        expect(downloads[0]==3 && cache.available(today.get(0)),"recuperación del pendiente");
        cache.download(unexpected);
        long midnight=java.time.Instant.parse("2026-12-13T04:00:00Z").toEpochMilli();
        expect(Recent.day(midnight-1).equals("2026-12-12")&&Recent.day(midnight).equals("2026-12-13"),"medianoche dominicana");
        String target=link(1).replace("/es-do/","/es/");
        expect(Sources.samePage(link(1),target),"redirección al mismo artículo en español");
        expect(!Sources.samePage(link(2),target)&&!Sources.samePage(link(1),target.replace("opusdei.org","example.org")),"otras rutas y dominios");
        System.out.println("Daily collection, recovery, caching, saved items and redirects passed");
    }
}
