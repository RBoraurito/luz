package doapp.luz;

import java.net.URI;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class Item {
    final String group, title, url, text, summary, id;

    Item(String group, String title, String url, String text, String summary) {
        this(group,title,url,text,summary,null);
    }

    static Item reference(String id,String group,String title,String url) {
        Item i=new Item(group,title,url,"","",url.isEmpty()?id:null);
        if(!i.id.equals(id))throw new IllegalArgumentException("Ficha incorrecta");
        return i;
    }

    private Item(String group,String title,String url,String text,String summary,String localId) {
        this.group = group;
        this.title = title.trim();
        this.url = url.trim();
        this.text = text.trim();
        this.summary = summary.trim();
        if (!group.matches("obra|enciclicas|meditaciones|evangelio") || this.title.isEmpty()
                || this.title.length() > 250 || this.text.length() > 450000
                || this.url.length() > 2048 || (localId==null && this.url.isEmpty() == this.text.isEmpty()))
            throw new IllegalArgumentException("Ficha incompleta");
        if (!this.url.isEmpty()) checkUrl(group, this.url);
        if(localId!=null){id=UUID.fromString(localId).toString();return;}
        String key = this.url.isEmpty() ? group + "\n" + this.title + "\n" + this.text : this.url;
        id = UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
    }

    static void checkUrl(String group, String url) {
        URI u = URI.create(url);
        String host = u.getHost();
        if (!"https".equals(u.getScheme()) || host == null || u.getUserInfo()!=null || u.getPort()!=-1)
            throw new IllegalArgumentException("Enlace no permitido");
        String path = u.getRawPath();
        switch (group) {
            case "obra":
                if (host.equals("opusdei.org") && path.startsWith("/es-do/article/")) return;
                break;
            case "enciclicas":
                if (host.equals("www.vatican.va") && path.startsWith("/content/") && path.contains("/encyclicals/")) return;
                break;
            case "meditaciones":
                if (host.matches("((www|m)\\.)?youtube\\.com|youtu\\.be") && path.length() > 1) return;
                break;
            case "evangelio":
                if (host.equals("www.vaticannews.va") && path.matches("/es/evangelio-de-hoy/\\d{4}/\\d{2}/\\d{2}\\.html")) return;
        }
        throw new IllegalArgumentException("Fuente no permitida");
    }

    boolean video() { return group.equals("meditaciones") && !url.isEmpty(); }

    static Item today() {
        Date now = new Date();
        return new Item("evangelio","Evangelio del " + new SimpleDateFormat("d 'de' MMMM 'de' yyyy",new Locale("es")).format(now),
                "https://www.vaticannews.va/es/evangelio-de-hoy/" + new SimpleDateFormat("yyyy/MM/dd",Locale.US).format(now) + ".html","","");
    }
}
