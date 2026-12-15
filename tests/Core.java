package doapp.luz;

import java.io.*;
import java.util.*;
import static doapp.luz.Commands.Action.*;

public class Core {
    private static int count;
    private static void check(boolean pass, String what) {
        if (!pass) throw new AssertionError(what);
        count++;
    }
    private static String read(String file) throws IOException {
        return Sources.read(new FileInputStream(file),4000000);
    }
    private static void reject(String group,String url) {
        try {new Item(group,"Prueba",url,"",""); throw new AssertionError(url);}
        catch (IllegalArgumentException expected) {count++;}
    }
    public static void main(String[] args) throws Exception {
        check(Commands.parse("Luz, quiero escuchar el Evangelio de hoy")==GOSPEL,"evangelio");
        check(Commands.parse("Lee las encíclicas")==LETTERS,"encíclicas");
        check(Commands.parse("Artículos de la Obra")==OPUS,"artículos");
        check(Commands.parse("Abre Google Play Libros")==BOOKS,"play libros");
        check(Commands.parse("Meditaciones")==VIDEOS,"meditaciones");
        check(Commands.parse("Oír mis guardados")==SAVED,"guardados");
        check(Commands.parse("Pausa")==PAUSE,"pausa");
        check(Commands.parse("Volver a la lista")==BACK,"volver");
        check(Commands.parse("Siguiente")==NEXT,"siguiente");
        check(Commands.parse("Escuchar")==PLAY,"escuchar");
        check(Commands.parse("Descargar para después")==SAVE,"guardar");
        check(Commands.parse("más rápido")==FASTER,"velocidad");
        check(Commands.parse("continuar")==RESUME,"reanudar");
        check(Commands.parse("compra un libro")==UNKNOWN,"rechazar");
        check(BookRules.title("El principito"),"título");
        check(!BookRules.title("Comprar el principito") && !BookRules.title("Oferta $19.95"),"excluir compras");
        check(!BookRules.title("Borrar libro") && BookRules.control("audiolibros"),"controles");
        String longLine=String.join("",Collections.nCopies(350,"Hola. Una frase para probar. "));
        List<String> parts=Commands.split(longLine);
        check(String.join(" ",parts).equals(longLine.trim()),"sin pérdida");
        check(Collections.max(parts,Comparator.comparingInt(String::length)).length()<=350,"fragmentos");
        check(Commands.split(" \n  ").isEmpty(),"vacío");
        String uninterrupted=String.join("",Collections.nCopies(89999,"á📖bc"));
        List<String> spans=Commands.split(uninterrupted);
        check(String.join("",spans).equals(uninterrupted),"lectura larga sin espacios");
        check(spans.stream().noneMatch(s->Character.isHighSurrogate(s.charAt(s.length()-1))),"caracteres completos");
        check(Commands.split("  Uno \r\n Dos\n\n tres  ").equals(Arrays.asList("Uno","Dos","tres")),"párrafos");
        reject("obra","https://opusdei.org.evil.example/es-do/article/1");
        reject("meditaciones","https://www.youtube.com@evil.example/watch?v=123");
        reject("enciclicas","file:///x");
        reject("meditaciones","http://www.youtube.com/channel/a");
        check(Item.today().url.endsWith(".html"),"fecha");
        List<Item> items=Catalog.parse(read("app/src/main/assets/catalog.json"));
        check(items.size()==6 && items.get(4).video(),"catálogo inicial");
        try { Catalog.parse("{\"version\":2,\"items\":[]}"); throw new AssertionError(); }
        catch (org.json.JSONException expected) {count++;}
        String body="<aside><p>Menú</p></aside><article><p>"+longLine+"</p></article><footer>Contacto</footer>";
        check(Sources.extract("obra",body).equals(longLine.trim()),"artículo");
        try { Sources.extract("obra","<title>Just a moment...</title>"); throw new AssertionError(); }
        catch (IOException expected) {count++;}
        if (args.length>0) {
            check(Catalog.parse(read("build/test.json")).size()==7,"catálogo del panel");
            check(Sources.feed(read(".local/test1.html")).size()>=10,"noticias");
            List<Item> recent=Sources.videos(read(".local/brage.xml"));
            check(recent.size()==7 && recent.get(0).url.endsWith("i8ORWl8JX8U"),"canal");
            String gospel=Sources.extract("evangelio",read(".local/reading1.html"));
            check(gospel.startsWith("Juan 1") && !gospel.contains("Tesalonicenses"),"Evangelio aislado");
            for(String file:new String[]{".local/page3.html",".local/test4.html"}) {
                String letter=Sources.extract("enciclicas",read(file));
                System.out.println(file+" · "+letter.length()+" characters · "+Commands.split(letter).size()+" passages");
                check(letter.length()>150000,"encíclica completa");
            }
        }
        System.out.println(count+" checks passed");
    }
}
