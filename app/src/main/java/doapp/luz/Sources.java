package doapp.luz;

import java.net.*;
import java.io.*;
import java.util.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import org.jsoup.parser.Parser;

final class Sources {
    static final String FRONT = "https://opusdei.org/es-do/";
    static final String FEED = "https://opusdei.org/es-do/lastarticles.xml";

    static String read(InputStream input, int limit) throws IOException {
        try (InputStream in = input) {
            int size=in instanceof FileInputStream ? Math.min(limit,in.available()) : 8192;
            ByteArrayOutputStream out=new ByteArrayOutputStream(size);
            byte[] buf = new byte[Math.max(64,Math.min(size,8192))];
            for (int n; (n = in.read(buf)) != -1;) {
                if (out.size() + n > limit) throw new IOException("Archivo demasiado grande");
                out.write(buf,0,n);
            }
            return out.toString("UTF-8");
        }
    }

    static String fetch(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection)new URL(url).openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(9000);
            c.setReadTimeout(12000);
            c.setRequestProperty("User-Agent","Luz/0.3 (Android; lector accesible)");
            int status = c.getResponseCode();
            if (status != 200) throw new IOException("HTTP " + status);
            return read(c.getInputStream(), 3000000);
        } finally { c.disconnect(); }
    }

    static boolean samePage(String requested,String target) {
        return requested.equals(target) || (requested.startsWith(FRONT+"article/") &&
                requested.replace("/es-do/article/","/es/article/").equals(target));
    }

    static List<Item> front(String html) throws IOException {
        Document page = Jsoup.parse(html,FRONT);
        Map<String,Item> items=new LinkedHashMap<>();
        for (Element a:page.select("main#content h2 a[href],main#content a[href*=/article/]")) {
            String url=a.absUrl("href");
            if (!url.matches("https://opusdei[.]org/es-do/article/[^/?#]+/") || a.text().isEmpty()) continue;
            if (a.text().length()>250 || items.containsKey(url)) continue;
            items.put(url,new Item("obra",a.text(),url,"",""));
        }
        if (items.isEmpty()) throw new IOException("No se encontró la portada");
        return new ArrayList<>(items.values());
    }

    static List<Item> merge(List<Item> front,List<Item> feed) {
        Map<String,Item> entries=new LinkedHashMap<>();
        for (Item i:front) entries.put(i.url,i);
        for (Item i:feed) {
            Item original=entries.get(i.url);
            entries.put(i.url,original==null ? i : new Item("obra",original.title,i.url,"",i.summary));
        }
        return new ArrayList<>(entries.values());
    }

    static List<Item> feed(String xml) throws IOException {
        ArrayList<Item> items = new ArrayList<>();
        for (Element e : Jsoup.parse(xml, FEED, Parser.xmlParser()).select("entry")) {
            try {
                items.add(new Item("obra", e.select("title").text(), e.select("link[rel=alternate]").attr("href"),
                        "", Jsoup.parseBodyFragment(e.select("summary").text()).text()));
            } catch (IllegalArgumentException ignored) {}
            if (items.size() == 30) break;
        }
        if (items.isEmpty()) throw new IOException("Sin novedades");
        return items;
    }

    static List<Item> videos(String xml) throws IOException {
        ArrayList<Item> items = new ArrayList<>();
        for (Element e : Jsoup.parse(xml, "", Parser.xmlParser()).select("entry")) {
            String title = e.selectFirst("title") == null ? "" : e.selectFirst("title").text();
            String url = e.select("link[rel=alternate]").attr("href");
            if (!url.matches("https://www[.]youtube[.]com/watch[?]v=[a-zA-Z0-9_-]{11}")) continue;
            title = title.split("[|]", 2)[0].replaceAll("(?i) de hoy ", " del ").trim();
            if (!title.isEmpty()) items.add(new Item("meditaciones", title, url,"",""));
            if (items.size() == 7) break;
        }
        if (items.isEmpty()) throw new IOException("Canal sin vídeos");
        return items;
    }

    static String extract(String group, String html) throws IOException {
        Document doc = Jsoup.parse(html);
        doc.select("script,style,iframe,aside,footer,nav,form,.share,.related,.newsletter").remove();
        Element body = null;
        if ("evangelio".equals(group)) {
            for (Element h : doc.select("section h2")) {
                if (Commands.clean(h.text()).equals("evangelio del dia")) {
                    body = h.closest("section").selectFirst(".section__content");
                    break;
                }
            }
        } else if ("enciclicas".equals(group)) {
            for (Element e : doc.select(".vaticanrichtext")) {
                if (body == null || e.text().length() > body.text().length()) body = e;
            }
        } else if ("obra".equals(group)) {
            for (String sel : new String[]{"[itemprop=articleBody]", ".imperavi-body", ".article-body", ".article__body", ".article-content", "article"}) {
                body = doc.selectFirst(sel);
                if (body != null) break;
            }
        }
        if (body == null) throw new IOException("No se encontró la lectura");
        StringBuilder out = new StringBuilder();
        for (Element e : body.select("p,h2,h3,h4,li,blockquote")) {
            if ((e.is("li") || e.is("blockquote")) && e.selectFirst("p,li li")!=null) continue;
            String line = e.text().trim();
            if (!line.isEmpty()) out.append(line).append('\n');
        }
        if (out.length() < 100 || out.length() > 450000) throw new IOException("Lectura no válida");
        return out.toString().trim();
    }
}
