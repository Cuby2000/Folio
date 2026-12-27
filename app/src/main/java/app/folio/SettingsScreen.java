package app.folio;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import static app.folio.Reader.tr;

/** A compact settings sheet with direct actions, ordered by frequency of use. */
final class SettingsScreen extends Dialog {
    final Reader r;
    LinearLayout content,group;
    final int background,surface,ink,muted,accent,tile,line;
    SettingsScreen(Reader r){
        super(r,R.style.FolioSheet);this.r=r;
        Themes.Theme t=Themes.current();
        background=Themes.neutral(t)?0xfffcfbf9:t.surface|0xff000000;
        boolean dark=Color.luminance(background)<.35f;
        ink=dark?0xfffaf3e9:0xff211b17;muted=dark?0xffc9beb2:0xff62574e;
        accent=dark?0xffe9c79b:Themes.darkEnough(t.accent);
        surface=Themes.mix(background,ink,dark?.045f:.025f);
        tile=Themes.mix(background,accent,.14f);line=Themes.mix(background,ink,.13f);
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        Window w=getWindow();w.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        w.setBackgroundDrawable(GlassUI.solid(r,background,25));
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.4f);
        w.setWindowAnimations(FolioMotion.enabled()?R.style.FolioSheetMotion:0);
        LinearLayout root=r.box(true);r.pad(root,16,14);
        TextView title=r.label(tr("Settings","Ajustes","Setări","Paramètres"),29,ink,true);title.setTypeface(r.display);r.pad(title,5,7);root.addView(title,-1,-2);
        ScrollView scroll=new ScrollView(r);scroll.setFillViewport(false);scroll.setClipToPadding(false);
        content=r.box(true);scroll.addView(content,-1,-2);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        section(tr("Everyday","Uso diario","Zilnic","Au quotidien"));
        row("People",tr("Test character voices","Probar voces de personajes","Testează vocile personajelor","Tester les voix des personnages"),
            "English · Español",()->r.testCast("es".equals(Ui.locale().getLanguage())?"es":"en"));
        new ReadingTools(r).toggle(group,tr("Automatic voice selection","Selección automática de voz","Selecție automată a vocii","Sélection automatique de la voix"),"autoVoice",true);
        row("Appearance",tr("Appearance","Apariencia","Aspect","Apparence"),tr("Theme, colors and visual style","Tema, colores y estilo visual","Temă, culori și stil vizual","Thème, couleurs et style visuel"),r::interfaceStyle);
        row("Translate",tr("App language","Idioma de la aplicación","Limba aplicației","Langue de l’application"),Ui.locale().getDisplayLanguage(Ui.locale()),()->Ui.languages(r));
        row("Voice",tr("Default voice","Voz predeterminada","Voce implicită","Voix par défaut"),r.n==null||r.n.defaultSpeaker()<0?tr("Automatic narrator","Narrador automático","Narator automat","Narrateur automatique"):Neural.name(r.n.defaultSpeaker()),r::defaultVoiceMenu);
        row("Book",tr("Reading language","Idioma de lectura","Limba de lectură","Langue de lecture"),Ui.preferred().getDisplayLanguage(Ui.preferred()),()->r.languageSetup(false));
        row("Download",tr("Offline languages","Idiomas sin conexión","Limbi offline","Langues hors ligne"),tr("Dictionaries, translator and voice packs","Diccionarios, traductor y voces","Dicționare, traducător și voci","Dictionnaires, traduction et voix"),r::languageResources);

        section(tr("Library & audio","Biblioteca y audio","Bibliotecă și audio","Bibliothèque et audio"));
        row("Book","Library layout",LibraryArrangement.LABELS[LibraryArrangement.index(LibraryLayoutSwitch.selected())],r::libraryLayout);
        row("Download",tr("Downloads","Descargas","Descărcări","Téléchargements"),tr("Books, voices and resources","Libros, voces y recursos","Cărți, voci și resurse","Livres, voix et ressources"),r::downloads);
        row("Storage",tr("Manage storage","Gestionar almacenamiento","Gestionează stocarea","Gérer le stockage"),tr("Space used and removable resources","Espacio usado y recursos eliminables","Spațiu și resurse detașabile","Espace et ressources supprimables"),()->sub(tr("Manage storage","Gestionar almacenamiento","Gestionează stocarea","Gérer le stockage"),new String[]{"Storage overview","Manage language packs","Voice downloads","Manage books and saved audio"},new Runnable[]{r::storageSummary,r::languageResources,r::voices,r::manageStorage}));
        row("Voice","All voices","Browse standard and Ultra Natural Voices",r::allVoices);
        row("Saved audio",Ui.t("Voice test / playback help"),null,r::voiceTestMenu);
        row("Note",tr("Vocabulary","Vocabulario","Vocabular","Vocabulaire"),tr("Saved words and definitions","Palabras y definiciones guardadas","Cuvinte și definiții salvate","Mots et définitions enregistrés"),r::vocabulary);

        section(tr("Advanced","Avanzado","Avansat","Avancé"));
        row("Motion",tr("Motion & animations","Movimiento y animaciones","Mișcare și animații","Mouvement et animations"),tr("Reduce visual effects","Reducir efectos visuales","Redu efectele vizuale","Réduire les effets visuels"),this::motion);
        row("Backup",tr("Backup & restore","Copia y restauración","Copie și restaurare","Sauvegarde et restauration"),tr("Save or import your data","Guardar o importar tus datos","Salvează sau importă datele","Sauvegarder ou importer vos données"),r::backup);
        row("Info",tr("Diagnostics","Diagnóstico","Diagnosticare","Diagnostic"),tr("Troubleshooting and technical info","Solución de problemas e información","Depanare și informații tehnice","Dépannage et informations techniques"),()->Diagnostics.show(r));
        row("Info",tr("Credits and licenses","Créditos y licencias","Credite și licențe","Crédits et licences"),null,this::credits);
        TextView close=r.label(Ui.s(R.string.ui_close),16,ink,true);close.setGravity(Gravity.CENTER);close.setMinHeight(r.dp(50));
        GradientDrawable outline=GlassUI.solid(r,surface,13);outline.setStroke(r.dp(1),line);
        close.setBackground(GlassUI.ripple(r,outline));close.setOnClickListener(v->dismiss());close.setFocusable(true);
        root.addView(new Space(r),1,r.dp(10));root.addView(close,-1,-2);
        setContentView(root);
    }
    @Override protected void onStart(){
        super.onStart();
        android.content.res.Configuration cfg=r.getResources().getConfiguration();
        getWindow().setLayout(r.dp(Math.min(540,Math.max(1,cfg.screenWidthDp-24))),r.dp(Math.max(180,(int)(cfg.screenHeightDp*.9f))));
    }
    void credits(){
        String[] files={"Voice-Credits.txt","studio-licenses.txt","studio/Qwen-NOTICE.txt","studio/Qwen-LICENSE.txt","ONNX-License.txt","Apache-2.0.txt","GPL-3.txt","BouncyCastle.txt"};
        new FolioSheet.Builder(r).setTitle("Folio").setItems(files,(d,i)->{
            try(java.util.Scanner in=new java.util.Scanner(r.getAssets().open(files[i]),"UTF-8")){
                new FolioSheet.Builder(r).setTitle(files[i]).setMessage(in.useDelimiter("\\A").next()).setPositiveButton(Ui.t("Close"),null).show();
            }catch(Exception e){Ui.notifyUser(files[i]+" · "+e.getMessage());}
        }).show();
    }
    void section(String title){
        LinearLayout heading=r.box(false);heading.setGravity(Gravity.CENTER_VERTICAL);r.pad(heading,5,12);
        TextView label=r.label(title.toUpperCase(Ui.locale()),12,accent,true);label.setLetterSpacing(.09f);heading.addView(label,-2,-2);
        heading.addView(new Space(r),r.dp(12),1);
        View rule=new View(r);rule.setBackgroundColor(line);heading.addView(rule,new LinearLayout.LayoutParams(0,r.dp(1),1));
        content.addView(heading,-1,-2);
        group=r.box(true);group.setBackground(GlassUI.solid(r,surface,16));group.setClipToOutline(true);content.addView(group,-1,-2);
    }
    void row(String icon,String title,String detail,Runnable run){
        if(group.getChildCount()>0){View rule=new View(r);rule.setBackgroundColor(line);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,r.dp(1));lp.leftMargin=r.dp(57);lp.rightMargin=r.dp(10);group.addView(rule,lp);}
        LinearLayout row=r.box(false);row.setGravity(Gravity.CENTER_VERTICAL);r.pad(row,10,7);row.setMinimumHeight(r.dp(61));
        row.setBackground(GlassUI.ripple(r,GlassUI.solid(r,Color.TRANSPARENT,12)));
        Icons glyph=new Icons(r,icon,accent);glyph.setBackground(GlassUI.solid(r,tile,12));glyph.setFocusable(false);glyph.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(glyph,r.dp(38),r.dp(38));
        row.addView(new Space(r),r.dp(11),1);
        LinearLayout words=r.box(true);r.flex(row,words);
        TextView main=r.label(title,16,ink,true);words.addView(main,-1,-2);
        if(detail!=null&&!detail.isEmpty()){TextView description=r.label(detail,12,muted,false);words.addView(description,-1,-2);}
        TextView arrow=r.label("›",22,muted,false);r.pad(arrow,4,0);arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(arrow);
        row.setContentDescription(title+(detail==null?"":", "+detail));row.setFocusable(true);
        row.setOnClickListener(v->{dismiss();if(!r.isFinishing()&&!r.isDestroyed())run.run();});group.addView(row,-1,-2);
    }
    void sub(String title,String[] labels,Runnable[] actions){
        new FolioSheet.Builder(r).setTitle(title).setItems(labels,(d,i)->actions[i].run()).setNegativeButton("Back to settings",(d,i)->r.moreMenu()).show();
    }
    void motion(){
        LinearLayout panel=r.box(true);
        TextView explanation=r.label("Reduce Folio's menu transitions and button animations. Android's own animation preferences still apply.",15,Reader.MUTED,false);r.pad(explanation,4,10);panel.addView(explanation,-1,-2);
        Switch toggle=new Switch(r);toggle.setText("Reduce motion");toggle.setTextSize(16);toggle.setChecked(Ui.prefs().getBoolean("reduceMotion",false));panel.addView(toggle,-1,-2);
        toggle.setOnCheckedChangeListener((v,on)->Ui.prefs().edit().putBoolean("reduceMotion",on).apply());
        new FolioSheet.Builder(r).setTitle("Motion & animations").setView(panel).setNegativeButton("Back to settings",(d,i)->r.moreMenu()).show();
    }
}
