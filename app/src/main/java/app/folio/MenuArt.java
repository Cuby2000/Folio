package app.folio;
import java.util.Locale;
import java.text.Normalizer;
import android.widget.TextView;
/** Small native vector marks. No image assets or emoji fonts needed. */
final class MenuArt {
    static String type(String label){
        String t=Normalizer.normalize(label.toLowerCase(Locale.ROOT),Normalizer.Form.NFD).replaceAll("\\p{M}+","");
        if(t.startsWith("qwen"))return t.contains("single narrator")?"Person":t.contains("character voices")?"Characters":"Wave";
        if(t.startsWith("translate")||t.startsWith("traducir")||t.startsWith("tradu")||t.startsWith("compare translat")||t.startsWith("other language"))return "Translate";
        if(t.startsWith("character")||t.startsWith("voces de personajes")||t.startsWith("voci de personaje")||t.startsWith("voix des personnages")||t.startsWith("enable english cast")||t.startsWith("enable spanish cast")||t.startsWith("activar voces"))return "Characters";
        if(t.startsWith("single narrator")||t.startsWith("turn off")||t.startsWith("desactivar"))return "Person";
        if(t.startsWith("home")||t.equals("inicio")||t.equals("acasa")||t.equals("accueil"))return "Home";
        if(t.startsWith("notes")||t.startsWith("notas")||t.startsWith("notite")||t.startsWith("vocabulary"))return "Note";
        if(t.startsWith("saved audiobook")||t.startsWith("saved audio")||t.startsWith("listen")||t.startsWith("escuchar")||t.startsWith("asculta")||t.startsWith("ecouter"))return "Saved audio";
        if(t.startsWith("download")||t.startsWith("descarga")||t.startsWith("descarc")||t.startsWith("telecharg"))return "Download";
        if(t.startsWith("my library")||t.startsWith("library")||t.startsWith("bibliot"))return "Library";
        if(t.startsWith("discover")||t.startsWith("search")||t.startsWith("find")||t.startsWith("explor"))return "Search";
        if(t.startsWith("settings")||t.startsWith("reading settings")||t.startsWith("ajustes")||t.startsWith("setari")||t.startsWith("reglages"))return "Settings";
        if(t.startsWith("tools")||t.startsWith("herramientas")||t.startsWith("instrumente")||t.startsWith("outils"))return "Reading tools";
        if(t.startsWith("chapters")||t.startsWith("bookmark")||t.startsWith("word highlighting")||t.startsWith("enable word"))return "Bookmark";
        if(t.startsWith("add a book")||t.startsWith("anadir un libro")||t.startsWith("adauga o carte")||t.startsWith("ajouter un livre")||t.startsWith("import book"))return "Add document";
        if(t.startsWith("continue reading")||t.startsWith("seguir leyendo")||t.startsWith("continua lectura")||t.startsWith("continuer la lecture")||t.startsWith("reading layout")||t.startsWith("open book")||t.startsWith("single page")||t.startsWith("dictionary")||t.startsWith("study this book")||t.startsWith("open english demo")||t.startsWith("open spanish demo"))return "Book";
        if(t.startsWith("voice")||t.startsWith("voz")||t.startsWith("voce"))return "Voice";
        if(t.startsWith("focus")||t.startsWith("enfoque")||t.startsWith("focalizare")||t.equals("lecture"))return "Focus";
        if(t.startsWith("reading history")||t.startsWith("sleep timer"))return "Clock";
        if(t.startsWith("draw")||t.startsWith("saved drawing"))return "Pen";
        if(t.startsWith("generate")||t.startsWith("audiobook generation"))return "Wave";
        if(t.startsWith("stop"))return "Stop";
        if(t.startsWith("test now")||t.startsWith("probar ahora")||t.startsWith("play sample"))return "Play";
        if(t.equals("aa"))return "Text";
        return null;
    }
    static void attach(Reader r,TextView v,String icon,int color){
        if(icon==null)return;
        v.setCompoundDrawablesRelative(Icons.drawable(icon,color,r.dp(22)),null,null,null);
        v.setCompoundDrawablePadding(r.dp(6));
    }
}
