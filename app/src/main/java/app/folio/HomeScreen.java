package app.folio;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.Build;
import android.view.*;
import android.widget.*;
import java.util.Set;
import static app.folio.Reader.*;

/** Full-size, scrollable home destination. No nested pop-up is needed to find common tasks. */
final class HomeScreen extends LinearLayout {
    final Reader r;
    final LinearLayout content;
    ScrollView scroll;
    TextView book,position,continueButton,listenButton;
    FrameLayout cover;
    String coverId="";
    LinearLayout mini;
    TextView miniTitle,miniPlay;
    private String previousTitle="",previousProgress="";
    HomeScreen(Reader r){
        super(r);this.r=r;setOrientation(VERTICAL);setBackground(GlassUI.backdrop(r));
        LinearLayout header=r.box(false);r.pad(header,20,12);addView(header,-1,-2);
        TextView brand=r.label("Folio",38,GlassUI.deep(),true);brand.setTypeface(r.display);r.flex(header,brand);
        TextView back=r.actionButton(tr("Reader","Lector","Cititor","Lecture"),r::openReader,false);header.addView(back);
        scroll=new ScrollView(r);scroll.setFillViewport(true);addView(scroll,new LayoutParams(-1,0,1));
        content=r.box(true);content.setGravity(Gravity.TOP);r.pad(content,20,4);scroll.addView(content,-1,-2);
        TextView welcome=r.label(tr("Read, listen, discover","Lee, escucha, descubre","Citește, ascultă, descoperă","Lire, écouter, découvrir"),24,INK,true);
        welcome.setTypeface(r.display);if(Build.VERSION.SDK_INT>=28)welcome.setAccessibilityHeading(true);content.addView(welcome,-1,-2);
        VisualAssets.Item decoration=VisualAssets.get(Ui.prefs().getString("visualArt",""));
        if(decoration!=null&&!decoration.paper){
            android.graphics.Bitmap image=VisualAssets.bitmap(r,decoration);
            if(image!=null){
                space(content,10);ImageView art=new ImageView(r);art.setImageBitmap(image);art.setScaleType(ImageView.ScaleType.CENTER_CROP);
                art.setBackground(GlassUI.solid(r,Color.WHITE,22));art.setClipToOutline(true);art.setContentDescription(decoration.name+" · "+decoration.credit);art.setOnClickListener(v->r.visuals());content.addView(art,-1,r.dp(130));
                TextView credit=r.label(decoration.credit+" · "+decoration.license,12,MUTED,false);content.addView(credit,-1,-2);
            }
        }
        space(content,12);
        LinearLayout search=r.box(false);r.pad(search,10,3);search.setBackground(GlassUI.ripple(r,r.round(Color.WHITE,28)));search.setMinimumHeight(r.dp(52));
        Icons magnifier=new Icons(r,"Search",GlassUI.accent());magnifier.setFocusable(false);magnifier.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);search.addView(magnifier,r.dp(32),r.dp(32));
        String searchText=tr("Search books, features or help","Buscar libros, funciones o ayuda","Caută cărți, funcții sau ajutor","Chercher livres, fonctions ou aide");
        TextView hint=r.label(searchText,16,MUTED,false);hint.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);r.flex(search,hint);search.setContentDescription(searchText);search.setFocusable(true);search.setOnClickListener(v->r.help());content.addView(search,-1,-2);
        space(content,14);
        LinearLayout resume=r.box(true);GlassUI.raised(r,resume,30);r.pad(resume,16,16);content.addView(resume,-1,-2);
        TextView recent=r.label(tr("CONTINUE READING","SEGUIR LEYENDO","CONTINUĂ LECTURA","CONTINUER LA LECTURE"),12,GlassUI.deep(),true);recent.setLetterSpacing(.09f);resume.addView(recent);
        space(resume,12);LinearLayout hero=r.box(false);resume.addView(hero,-1,-2);
        cover=new FrameLayout(r);cover.setBackground(GlassUI.solid(r,GlassUI.tint(),12));cover.setClipToOutline(true);hero.addView(cover,r.dp(74),r.dp(104));hero.addView(new Space(r),r.dp(14),1);
        LinearLayout info=r.box(true);r.flex(hero,info);book=r.label("",23,INK,true);book.setTypeface(r.display);r.pad(book,0,4);info.addView(book,-1,-2);
        position=r.label("",15,MUTED,false);info.addView(position,-1,-2);
        space(resume,12);
        continueButton=r.actionButton(tr("Continue reading","Seguir leyendo","Continuă lectura","Continuer la lecture"),r::openReader,true);
        LinearLayout resumeActions=r.box(false);resume.addView(resumeActions,-1,-2);
        continueButton.setTextColor(Color.WHITE);r.flex(resumeActions,continueButton);resumeActions.addView(new Space(r),r.dp(8),1);
        listenButton=r.actionButton(tr("Listen","Escuchar","Ascultă","Écouter"),r::listenNow,false);listenButton.setBackground(GlassUI.ripple(r,GlassUI.solid(r,GlassUI.tint(),GlassUI.radius(Themes.current(),22))));r.flex(resumeActions,listenButton);
        if(Ui.prefs().getBoolean("simpleHome",false)){
            for(String title:new String[]{"My library","Find books","Explore all features","Settings","Switch to full mode"}){
                Runnable action=title.equals("My library")?r::library:title.equals("Find books")?()->r.discover(""):title.equals("Explore all features")?r::help:title.equals("Settings")?r::tools:r::interfaceMode;
                space(content,10);TextView button=r.actionButton(title,action,false);button.setTextSize(21);button.setMinHeight(r.dp(76));content.addView(button,-1,-2);
            }
            footer();refresh();return;
        }

        Set<String> shortcuts=Ui.prefs().getStringSet("homeShortcuts",java.util.Collections.emptySet());
        if(!shortcuts.isEmpty()){heading("My shortcuts");for(FeatureGuide.Feature f:FeatureGuide.features(r))if(shortcuts.contains(f.id))content.addView(r.actionButton(f.title,()->{if(r.n!=null&&!r.n.loading&&!r.n.making)f.action.run();},false),-1,-2);}
        content.addView(r.actionButton("Customize home shortcuts",r::customizeShortcuts,false),-1,-2);
        space(content,12);
        content.addView(r.actionButton(tr("Downloads","Descargas","Descărcări","Téléchargements"),r::downloads,false),-1,-2);
        space(content,8);
        content.addView(r.actionButton(tr("Language resources","Recursos de idiomas","Resurse lingvistice","Ressources linguistiques")+" · "+Ui.phone().getDisplayLanguage(Ui.locale()),r::languageResources,false),-1,-2);
        heading(tr("Books and documents","Libros y documentos","Cărți și documente","Livres et documents"));
        pair(tile("Library",tr("My library","Mi biblioteca","Biblioteca mea","Ma bibliothèque"),tr("Open a saved book","Abre un libro guardado","Deschide o carte salvată","Ouvrir un livre enregistré"),r::library),
            tile("Search",tr("Find books","Buscar libros","Caută cărți","Chercher des livres"),tr("Search and download","Busca y descarga","Caută și descarcă","Rechercher et télécharger"),()->r.discover("")));
        pair(tile("Add document",tr("Open a file","Abrir un archivo","Deschide un fișier","Ouvrir un fichier"),tr("PDF, EPUB or document","PDF, EPUB o documento","PDF, EPUB sau document","PDF, EPUB ou document"),r::pickFile),
            tile("Article",tr("Scientific articles","Artículos científicos","Articole științifice","Articles scientifiques"),tr("Find open research","Busca investigación abierta","Caută cercetare deschisă","Chercher des études libres"),r::articles));
        heading(tr("Reading and listening","Leer y escuchar","Lectură și ascultare","Lire et écouter"));
        pair(tile("Voice",tr("Choose a voice","Elegir una voz","Alege o voce","Choisir une voix"),tr("Listen to samples","Escucha muestras","Ascultă mostre","Écouter des extraits"),r::voices),
            tile("Translate",tr("Translate text","Traducir texto","Tradu textul","Traduire le texte"),tr("Read in another language","Lee en otro idioma","Citește în altă limbă","Lire dans une autre langue"),r::translate));
        pair(tile("Text",tr("Text size & style","Tamaño y estilo","Mărime și stil","Taille et style"),tr("Fonts, paper and size","Letras, papel y tamaño","Fonturi, hârtie și mărime","Polices, papier et taille"),r::appearance),
            tile("Saved audio",tr("Saved audiobooks","Audiolibros guardados","Cărți audio salvate","Livres audio enregistrés"),tr("Play saved recordings","Escucha grabaciones","Ascultă înregistrări","Écouter les enregistrements"),r::audioLibrary));
        heading(tr("More","Más","Mai multe","Plus"));
        content.addView(r.actionButton(tr("Theme studio","Estudio de temas","Studio de teme","Atelier de thèmes"),r::interfaceStyle,false),-1,-2);space(content,8);
        pair(tile("Note",Ui.s(R.string.notes),tr("Notes and highlights","Notas y resaltados","Notițe și evidențieri","Notes et surlignages"),()->r.notes.open(Notebook.LIST)),
            tile("Reading tools",tr("All tools","Todas las herramientas","Toate instrumentele","Tous les outils"),tr("More features and settings","Más funciones y ajustes","Alte funcții și setări","Autres fonctions et réglages"),r::allTools));
        pair(tile("Search",tr("Search book & notes","Buscar libro y notas","Caută carte și notițe","Chercher livre et notes"),tr("Find words in your notes","Encuentra palabras en tus notas","Găsește cuvinte în notițe","Trouver des mots dans vos notes"),()->{r.openReader();new ReadingTools(r).find();}),
            tile("Library",tr("Dictionary","Diccionario","Dicționar","Dictionnaire"),"English · Español",()->r.dictionary("")));
        space(content,10);
        content.addView(r.actionButton(tr("How to use Folio","Cómo usar Folio","Cum folosești Folio","Comment utiliser Folio"),r::help,false),-1,-2);
        if(!Ui.prefs().getBoolean("guideSeen",false))content.addView(r.actionButton("New to Folio? Take the tutorial",r::tutorial,false),-1,-2);
        space(content,22);
        footer();refresh();
    }
    void footer(){
        LinearLayout footer=r.box(true);addView(footer,-1,-2);
        mini=r.box(false);r.pad(mini,8,4);GlassUI.floatBar(r,mini);footer.addView(mini,-1,-2);
        miniTitle=r.label("",15,INK,true);miniTitle.setMaxLines(2);r.flex(mini,miniTitle);miniTitle.setOnClickListener(v->r.openReader());
        miniPlay=r.actionButton("Pause",()->{if(r.n!=null){if(r.n.playing)r.n.pause();else r.listenNow();}},false);mini.addView(miniPlay);mini.setVisibility(View.GONE);
        footer.addView(r.mainNavigation(0,()->{}),-1,-2);LiquidSurface.mount(r,this,scroll,footer);
    }
    void refresh(){
        boolean ready=r.n!=null&&r.n.id!=null&&!r.n.loading;
        continueButton.setEnabled(ready);listenButton.setEnabled(ready);
        if(mini!=null){mini.setVisibility(ready&&r.n.playing?View.VISIBLE:View.GONE);if(ready){miniTitle.setText(r.n.title);miniPlay.setText(r.n.playing?"Pause":"Play");}}
        if(!ready){book.setText(Ui.s(R.string.ui_opening));previousTitle="";return;}
        if(cover!=null&&!r.n.id.equals(coverId)){coverId=r.n.id;cover.removeAllViews();cover.addView(new Artwork(r,coverId),new FrameLayout.LayoutParams(-1,-1));}
        String title=r.n.title==null?"":r.n.title;
        int total=r.n.lines.size(),pct=total<=1?0:Math.round(100f*r.n.pos/(total-1));
        String progress=tr("Progress: ","Progreso: ","Progres: ","Progression : ")+pct+"%";
        if(r.n.playing)progress+=" · "+tr("Playing","Reproduciendo","Redare","Lecture en cours");
        if(!title.equals(previousTitle)){book.setText(title);previousTitle=title;}
        if(!progress.equals(previousProgress)){position.setText(progress);previousProgress=progress;}
    }
    private void space(LinearLayout root,int height){root.addView(new Space(r),1,r.dp(height));}
    private void heading(String title){
        space(content,22);TextView h=r.label(title,20,INK,true);if(Build.VERSION.SDK_INT>=28)h.setAccessibilityHeading(true);content.addView(h,-1,-2);space(content,10);
    }
    private void pair(View first,View second){
        boolean single=r.getResources().getConfiguration().screenWidthDp<360||r.getResources().getConfiguration().fontScale>1.25f;
        if(single){content.addView(first,-1,-2);space(content,10);content.addView(second,-1,-2);}
        else{
            LinearLayout row=r.box(false);row.setGravity(Gravity.TOP);
            row.addView(first,new LayoutParams(0,-1,1));row.addView(new Space(r),r.dp(10),1);
            row.addView(second,new LayoutParams(0,-1,1));content.addView(row,-1,-2);
        }
        space(content,10);
    }
    private View tile(String icon,String title,String detail,Runnable action){
        LinearLayout card=r.box(true);card.setGravity(Gravity.TOP);r.pad(card,14,GlassUI.compact()?8:14);card.setMinimumHeight(r.dp(GlassUI.compact()?88:116));
        GradientDrawable bg=GlassUI.tile(r,icon);if(GlassUI.shadows())card.setElevation(r.dp(2));
        card.setBackground(new RippleDrawable(ColorStateList.valueOf(0x20708098),bg,null));
        Icons symbol=new Icons(r,icon,GlassUI.accent());symbol.setFocusable(false);symbol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(symbol,r.dp(GlassUI.compact()?28:36),r.dp(GlassUI.compact()?28:36));
        TextView name=r.label(title,19,INK,true);r.pad(name,0,3);card.addView(name,-1,-2);
        TextView desc=r.label(detail,14,MUTED,false);card.addView(desc,-1,-2);
        name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);desc.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.setContentDescription(title+". "+detail);card.setFocusable(true);card.setOnClickListener(v->{if(r.n==null||r.n.loading){Ui.notifyUser(Ui.s(R.string.ui_opening));return;}action.run();});
        GlassUI.pressMotion(card);return card;
    }
}
