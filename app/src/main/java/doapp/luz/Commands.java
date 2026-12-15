package doapp.luz;

import java.text.Normalizer;
import java.util.Locale;
import java.util.AbstractList;
import java.util.Arrays;
import java.util.List;

final class Commands {
    enum Action { BACK, HOME, GOSPEL, OPUS, LETTERS, BOOKS, VIDEOS, SAVED, NEXT, PREV,
        PLAY, PAUSE, SAVE, HELP, REPEAT, RESTART, FASTER, SLOWER, RESUME, UNKNOWN }

    static String clean(String raw) {
        return Normalizer.normalize(raw.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replaceAll("[^a-z0-9]+", " ").trim();
    }

    static Action parse(String raw) {
        String s = clean(raw).replaceAll("^(?:luz |por favor |quiero |quisiera |oir |escuchar |escucha |leer |lee |abre |abrir |pon |ver |los |las |el |la |mis )+", "")
                .replaceFirst(" por favor$", "");
        if (s.matches("atras|volver|volver a la lista|volver al listado|lista")) return Action.BACK;
        if (s.matches("inicio|casa|menu( principal)?|salir|ir al inicio")) return Action.HOME;
        if (s.matches("evangelio( de(l dia| hoy))?")) return Action.GOSPEL;
        if (s.matches("opus ?dei|opus|obra|articulos( de la obra| del opus dei)?|noticias|textos( de la obra)?")) return Action.OPUS;
        if (s.matches("enciclicas?|cartas del papa")) return Action.LETTERS;
        if (s.matches("libros|audiolibros?|audio libros?|google (play )?libros|play libros|biblioteca")) return Action.BOOKS;
        if (s.matches("meditacion(es)?|you ?tube|videos")) return Action.VIDEOS;
        if (s.matches("guardad[oa]s|descargas|descargados|sin conexion")) return Action.SAVED;
        if (s.matches("siguiente( articulo| parrafo)?|adelante|avanza|otro|otra")) return Action.NEXT;
        if (s.matches("anterior( articulo| parrafo)?|retrocede")) return Action.PREV;
        if (s.matches("escuchar|escucha|leer|lee|oir|reproduce|reproducir|play|empezar|ponlo|abre|abrir")) return Action.PLAY;
        if (s.matches("para|pausa(r)?|parar|deten(te|er)?|silencio")) return Action.PAUSE;
        if (s.matches("guard(a|ar|alo)|descarg(a|ar|alo)( para despues)?")) return Action.SAVE;
        if (s.matches("ayuda|opciones|que puedo (decir|hacer)")) return Action.HELP;
        if (s.matches("repite|repetir|otra vez")) return Action.REPEAT;
        if (s.matches("desde el principio|reiniciar|volver a empezar|empieza de nuevo")) return Action.RESTART;
        if (s.matches("mas rapido|rapido")) return Action.FASTER;
        if (s.matches("mas lento|mas despacio|despacio")) return Action.SLOWER;
        if (s.matches("seguir|continua(r)?|reanuda(r)?|sigue|continuar leyendo|seguir leyendo")) return Action.RESUME;
        return Action.UNKNOWN;
    }

    static List<String> split(String body) { return new Parts(body); }

    // Keep offsets and materialize only the passage about to be spoken.
    private static final class Parts extends AbstractList<String> {
        private final String text;
        private int[] bounds;
        private int count;
        Parts(String s) {
            text=s;
            bounds=new int[16+s.length()/100];
            for(int p=0;p<s.length();){
                int limit=p;
                while(limit<s.length() && s.charAt(limit)!='\r' && s.charAt(limit)!='\n')limit++;
                int start=p;
                p=limit+1;
                while(start<limit && s.charAt(start)<=' ')start++;
                while(limit>start && s.charAt(limit-1)<=' ')limit--;
                while(start<limit){
                    int end=Math.min(start+350,limit);
                    if(end<limit){
                        int space=-1,stop=-1;
                        for(int k=end;k>start;k--){
                            if(s.charAt(k)!=' ')continue;
                            if(space<0)space=k;
                            if(k>start+61 && s.charAt(k-1)=='.'){stop=k;break;}
                        }
                        if(stop>0)end=stop;
                        else if(space>0)end=Math.min(space+1,end);
                        else if(Character.isHighSurrogate(s.charAt(end-1)))end--;
                    }
                    int a=start,b=end;
                    while(a<b && s.charAt(a)<=' ')a++;
                    while(b>a && s.charAt(b-1)<=' ')b--;
                    if(a<b){
                        if(count+2>bounds.length)bounds=Arrays.copyOf(bounds,bounds.length*2);
                        bounds[count++]=a;
                        bounds[count++]=b;
                    }
                    start=end;
                }
            }
        }
        @Override public int size(){return count/2;}
        @Override public String get(int i){
            if(i<0||i>=size())throw new IndexOutOfBoundsException();
            return text.substring(bounds[2*i],bounds[2*i+1]);
        }
    }
}
