package app.folio;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.*;
import android.widget.*;
import java.util.*;
import static app.folio.Reader.tr;

/** A short, book-specific menu. App management belongs on Home / Settings. */
final class BookToolsMenu {
    final Reader r;
    final String book;
    final boolean source;
    final ReadingTools tools;
    final int ink,muted,accent,tile,line;
    FolioSheet sheet;
    LinearLayout panel;
    BookToolsMenu(Reader r){
        this.r=r;book=r.n.id;source=r.n.archive==null;tools=new ReadingTools(r);
        Themes.Theme theme=Themes.current();
        int background=Themes.neutral(theme)?0xfffcfcfc:theme.glass?0xffffffff:theme.surface;
        boolean dark=Color.luminance(background)<.35;
        ink=dark?0xfffaf3e9:0xff171717;muted=dark?0xffcec2b5:0xff626262;
        accent=dark?Themes.lightEnough(theme.accent):Themes.darkEnough(theme.accent);
        tile=Themes.mix(background,accent,dark?.14f:.08f);line=Themes.mix(background,ink,.14f);
    }
    String t(String en,String es,String ro,String fr){return tr(en,es,ro,fr);}
    boolean valid(){return r.n!=null&&book.equals(r.n.id)&&!r.n.loading&&!r.isFinishing()&&!r.isDestroyed()&&!r.n.making;}
    void open(int category){
        if(!valid())return;
        panel=r.box(true);
        ScrollView scroll=new ScrollView(r);scroll.setFillViewport(false);scroll.addView(panel,-1,-2);
        String[] titles={t("Tools","Herramientas","Instrumente","Outils"),t("Reading & display","Lectura y pantalla","Lectură și afișare","Lecture et affichage"),t("Listen & audio","Escuchar y audio","Ascultare și audio","Écoute et audio"),t("Notes & study","Notas y estudio","Notițe și studiu","Notes et étude"),t("Language & editions","Idioma y ediciones","Limbă și ediții","Langue et éditions"),t("Navigation","Navegación","Navigare","Navigation")};
        TextView title=r.label(titles[category],26,ink,true);title.setTypeface(r.display);r.pad(title,4,7);panel.addView(title,-1,-2);
        if(category==0){
            TextView subtitle=r.label(r.n.title,14,muted,false);subtitle.setMaxLines(2);subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);r.pad(subtitle,4,3);panel.addView(subtitle,-1,-2);
            section(t("Reading tools","Herramientas de lectura","Instrumente de lectură","Outils de lecture"));
            if(OriginalPdf.available(r,source?book:r.n.archive.book))row("Article",t("Original PDF","PDF original","PDF original","PDF original"),r.pdfCoverage(),r::originalPdf);
            int reviewPage=source?r.n.prefs.getInt("pdfReview."+book,-1):-1;
            if(reviewPage>=0&&OriginalPdf.available(r,book))row("Article",
                t("Review scanned text","Revisar texto escaneado","Verifică textul scanat","Vérifier le texte numérisé"),
                t("Page ","Página ","Pagina ","Page ")+(reviewPage+1),()->r.reviewPdfPage(reviewPage));
            if(source&&OriginalPdf.available(r,book))row("Article",
                t("Rescan saved PDF","Reescanear PDF guardado","Rescanează PDF-ul salvat","Renumériser le PDF enregistré"),null,r::repairPdf);
            if(!r.n.chapters.isEmpty())row("Book",t("Chapters / sections","Capítulos / secciones","Capitole / secțiuni","Chapitres / sections"),null,r::sections);
            row("Search",t("Search this book","Buscar en el libro","Caută în carte","Rechercher dans le livre"),null,tools::find);
            row("Bookmark",t("Bookmarks","Marcadores","Semne de carte","Signets"),null,tools::bookmarks);

            row("Note",titles[3],null,()->open(3));
            row("Translate",titles[4],null,()->open(4));
            row("Search",t("Go to sentence","Ir a una frase","Mergi la propoziție","Aller à une phrase"),null,tools::go);
            row("Clock",Ui.t("Reading history"),null,r::readingHistoryMenu);
            section(t("Appearance","Apariencia","Aspect","Apparence"));
            row("Text",titles[1],null,()->open(1));
            row("Appearance",Ui.t("Theme"),null,r::interfaceStyle);
            section(t("Playback","Reproducción","Redare","Lecture audio"));
            row("Saved audio",Ui.t("Audio player"),null,r::audioMode);
            if(source)row("Brand",t("Generate audiobook","Generar audiolibro","Generează audiobook","Générer le livre audio"),null,r::qwenBookMenu);
            row("Sound",t("Background sounds","Sonidos del entorno","Sunete ambientale","Sons ambiants"),null,tools::soundscape);
            row("Clock",t("Sleep timer","Temporizador","Temporizator","Minuterie"),null,tools::timer);
            tools.toggle(panel,Ui.s(R.string.ui_repeat_book),"repeat",false);
            tools.toggle(panel,Ui.s(R.string.ui_keep_display_on_while_reading),"awake",true);
            section(Ui.t("Voices"));
            if(source)row("Voice",t("Narrator voice","Voz del narrador","Voce narator","Voix du narrateur"),null,r::voiceHub);
            row("Download",Ui.t("Downloads"),null,r::downloads);
            row("Voice",Ui.t("All voices"),null,r::allVoices);
            row("Settings",Ui.s(R.string.settings),null,r::moreMenu);
            row("Home",t("Overview","Resumen","Prezentare","Aperçu"),null,r::homeMenu);
        }else if(category==1){
            if(source)row("Book",t("Reading layout","Diseño de lectura","Aspect lectură","Mise en page"),r.layoutName(),r::readingLayout);
            row("Text",t("Text and paper","Texto y papel","Text și hârtie","Texte et papier"),null,r::appearance);
            row("Focus",t("Focus reading","Lectura enfocada","Lectură concentrată","Lecture concentrée"),null,r::focusReading);
            row("Reading tools",t("Reading preferences","Preferencias de lectura","Preferințe de lectură","Préférences de lecture"),null,tools::show);
        }else if(category==3){
            row("Note",t("Notes and highlights","Notas y resaltados","Notițe și evidențieri","Notes et surlignages"),null,()->r.notes.open(Notebook.LIST));
            row("Note",t("Add a note","Añadir nota","Adaugă o notiță","Ajouter une note"),null,()->r.notes.open(r.n.pos));
            if(source){row("Draw",t("Draw on page","Dibujar en página","Desenează pe pagină","Dessiner sur la page"),null,()->r.ink.setDrawing(true));row("Draw",t("Saved drawings","Dibujos guardados","Desene salvate","Dessins enregistrés"),null,r::drawings);}
            row("Note","Vocabulary",null,r::vocabulary);
            row("Book",t("Study this book","Estudiar este libro","Studiază cartea","Étudier ce livre"),null,()->new StudyScreen(r).show());
        }else if(category==4){
            row("Book",t("Dictionary","Diccionario","Dicționar","Dictionnaire"),null,()->r.dictionary(""));
            if(source){
                row("Translate","Reading language",null,r::bookLanguages);
                row("Translate",t("Translate book","Traducir libro","Tradu cartea","Traduire le livre"),null,r::translate);
                row("Translate",t("Compare translations","Comparar traducciones","Compară traduceri","Comparer les traductions"),null,r::compareTranslation);
                row("Translate",t("Other language editions","Otras ediciones","Alte ediții","Autres éditions"),null,()->Discover.editions(r,r.n.books.getString(r.n.family(book),r.n.title)));
            }
        }
        sheet=new FolioSheet.Builder(r).setView(scroll).setNegativeButton(category==0?Ui.s(R.string.ui_close):t("Back to tools","Volver a herramientas","Înapoi la instrumente","Retour aux outils"),category==0?null:(d,i)->open(0)).create();
        sheet.show();
    }
    void section(String title){TextView v=r.label(title,11,accent,true);v.setLetterSpacing(.09f);r.pad(v,4,9);panel.addView(v,-1,-2);}
    void row(String icon,String title,String detail,Runnable action){
        LinearLayout row=r.box(false);row.setGravity(Gravity.CENTER_VERTICAL);r.pad(row,7,7);row.setMinimumHeight(r.dp(53));
        GradientDrawable bg=new GradientDrawable();bg.setColor(Color.TRANSPARENT);bg.setCornerRadius(r.dp(12));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22777777),bg,null));
        Icons glyph=new Icons(r,icon,accent);glyph.setFocusable(false);glyph.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        GradientDrawable iconBg=new GradientDrawable();iconBg.setColor(tile);iconBg.setCornerRadius(r.dp(12));glyph.setBackground(iconBg);
        row.addView(glyph,r.dp(38),r.dp(38));row.addView(new Space(r),r.dp(12),1);
        LinearLayout words=r.box(true);r.flex(row,words);words.addView(r.label(title,16,ink,true),-1,-2);
        if(detail!=null&&!detail.isEmpty()){TextView sub=r.label(detail,12,muted,false);words.addView(sub,-1,-2);}
        TextView arrow=r.label("›",22,muted,false);r.pad(arrow,4,0);row.addView(arrow);
        row.setFocusable(true);row.setContentDescription(title+(detail==null?"":", "+detail));row.setOnClickListener(v->{sheet.dismiss();if(valid())action.run();});
        panel.addView(row,-1,-2);
        View divider=new View(r);divider.setBackgroundColor(line);panel.addView(divider,-1,r.dp(1));
    }
}
