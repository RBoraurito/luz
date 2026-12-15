package doapp.luz;

final class BookRules {
    static boolean control(String name) {
        return name.matches("biblioteca|mi biblioteca|audiolibros|audio libros|reproducir|reproducir audiolibro|pausa|pausar|reanudar|capitulo siguiente|capitulo anterior|siguiente capitulo|anterior capitulo|avanzar 30 segundos|retroceder 30 segundos");
    }
    static String target(String phrase) {
        switch(phrase) {
            case "mi biblioteca": return "biblioteca";
            case "audio libros": return "audiolibros";
            case "reproducir audiolibro": case "escuchar": case "seguir": case "continua":
            case "reproduce": case "reanuda": case "reanudar": return "reproducir";
            case "pausar": case "para": return "pausa";
            case "siguiente capitulo": return "capitulo siguiente";
            case "anterior capitulo": return "capitulo anterior";
            default: return phrase;
        }
    }
    static boolean blocked(String s) {
        return s.matches(".*\\b(comprar|compra|precio|oferta|pago|pagar|carrito|suscribirme|suscripcion|eliminar|borrar|quitar|alquilar|prueba|muestra|confirmar|aceptar|cancelar|compartir|mas opciones|ajustes|cuenta|tienda|buscar|explorar|menu|filtro|descargar|descarga|play store|buy|purchase|delete|remove|shop|sign in|subscribe|usd|eur|dop)\\b.*");
    }
    static boolean title(String raw) {
        String s=Commands.clean(raw);
        return !control(s) && !blocked(s) && !raw.matches("(?s).*[$€£¥].*")
                && s.length()>=4 && s.length()<=220 && s.matches(".*[a-z].*");
    }
}
