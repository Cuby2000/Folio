package app.folio;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.Build;
import android.view.*;
import android.widget.*;
import static app.folio.Reader.*;

/** Full-size, scrollable home destination. No nested pop-up is needed to find common tasks. */
final class HomeScreen extends LinearLayout {
    final Reader r;
    final LinearLayout content;
    ScrollView scroll;
    TextView book,position,continueButton,listenButton,downloadButton,downloadSummary;
    View progressFill;
    FrameLayout cover;
    String coverId="";
    LinearLayout mini;
    TextView miniTitle,miniPlay;
    private String previousTitle="",previousProgress="";
    HomeScreen(Reader r){
        super(r);this.r=r;setOrientation(VERTICAL);setBackground(GlassUI.backdrop(r));
        LinearLayout header=r.box(false);r.pad(header,20,12);addView(header,-1,-2);
        TextView brand=r.label("Folio",38,INK,true);brand.setTypeface(r.display);r.flex(header,brand);
        TextView settings=Editorial.quiet(r,tr("Settings","Ajustes","Setări","Réglages"),r::moreMenu);header.addView(settings);
        scroll=new ScrollView(r);scroll.setFillViewport(true);addView(scroll,new LayoutParams(-1,0,1));
        content=r.box(true);content.setGravity(Gravity.TOP);r.pad(content,20,4);scroll.addView(content,-1,-2);
        space(content,12);
        LinearLayout resume=r.box(true);r.pad(resume,0,6);content.addView(resume,-1,-2);
        TextView recent=Editorial.section(r,tr("Continue reading","Seguir leyendo","Continuă lectura","Continuer la lecture"));resume.addView(recent);
        space(resume,12);LinearLayout hero=r.box(false);resume.addView(hero,-1,-2);
        cover=new FrameLayout(r);cover.setBackground(GlassUI.solid(r,GlassUI.tint(),12));cover.setClipToOutline(true);hero.addView(cover,r.dp(108),r.dp(156));hero.addView(new Space(r),r.dp(14),1);
        LinearLayout info=r.box(true);r.flex(hero,info);book=r.label("",25,INK,true);book.setTypeface(r.display);r.pad(book,0,4);info.addView(book,-1,-2);
        position=r.label("",14,MUTED,false);info.addView(position,-1,-2);
        space(info,12);FrameLayout meter=new FrameLayout(r);meter.setBackground(GlassUI.solid(r,GlassUI.tint(),3));info.addView(meter,-1,r.dp(4));progressFill=new View(r);progressFill.setBackground(GlassUI.solid(r,GlassUI.accent(),3));progressFill.setPivotX(0);progressFill.setScaleX(0);meter.addView(progressFill,-1,-1);
        space(resume,12);
        continueButton=r.actionButton(tr("Read","Leer","Citește","Lire"),r::openReader,true);
        LinearLayout resumeActions=r.box(false);resume.addView(resumeActions,-1,-2);
        continueButton.setTextColor(Color.WHITE);r.flex(resumeActions,continueButton);resumeActions.addView(new Space(r),r.dp(8),1);
        listenButton=r.actionButton(tr("Listen","Escuchar","Ascultă","Écouter"),r::listenNow,false);listenButton.setBackground(GlassUI.ripple(r,GlassUI.solid(r,GlassUI.tint(),GlassUI.radius(Themes.current(),22))));listenButton.setTextColor(GlassUI.accent());r.flex(resumeActions,listenButton);
        space(content,22);Editorial.rule(r,content);space(content,10);
        content.addView(Editorial.section(r,tr("Find your next book","Encuentra tu próximo libro","Găsește următoarea carte","Trouvez votre prochain livre")));
        content.addView(Editorial.row(r,"Search",tr("Explore free books","Explorar libros gratis","Descoperă cărți gratuite","Explorer les livres gratuits"),"Popular titles and all catalogs",r::catalog),-1,-2);
        Editorial.rule(r,content);
        content.addView(Editorial.row(r,"Add document",tr("Add a book","Añadir un libro","Adaugă o carte","Ajouter un livre"),"Import a file or paste text",r::add),-1,-2);
        space(content,20);content.addView(Editorial.section(r,"Listening & downloads"));
        LinearLayout demo=Editorial.row(r,"Saved audio","Character voices","Try a narrated conversation",r::castMenu);content.addView(demo,-1,-2);
        Editorial.rule(r,content);
        LinearLayout downloadRow=Editorial.row(r,"Download",r.downloadsLabel(),"",r::downloads);content.addView(downloadRow,-1,-2);
        LinearLayout words=(LinearLayout)downloadRow.getChildAt(2);downloadButton=(TextView)words.getChildAt(0);
        downloadSummary=r.label("",13,MUTED,false);words.addView(downloadSummary,-1,-2);refreshDownloads();
        space(content,14);
        // Optional artwork is decorative, never another navigation entry.
        VisualAssets.Item decoration=VisualAssets.get(Ui.prefs().getString("visualArt",""));
        if(decoration!=null&&!decoration.paper){
            android.graphics.Bitmap image=VisualAssets.bitmap(r,decoration);
            if(image!=null){ImageView art=new ImageView(r);art.setImageBitmap(image);art.setScaleType(ImageView.ScaleType.CENTER_CROP);art.setBackground(GlassUI.solid(r,Color.WHITE,20));art.setClipToOutline(true);art.setContentDescription(decoration.name+" · "+decoration.credit);content.addView(art,-1,r.dp(108));content.addView(r.label(decoration.credit+" · "+decoration.license,12,MUTED,false));}
        }
        space(content,16);
        footer();refresh();
    }
    void refreshDownloads(){if(downloadButton==null)return;downloadButton.setText(r.downloadsLabel());downloadSummary.setText((r.runningDownloads+r.queuedDownloads==0?"No active downloads":r.runningDownloads+" downloading · "+r.queuedDownloads+" queued")+"\n"+DownloadWork.startupVoiceStatus(r));}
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
        if(cover!=null&&!r.n.id.equals(coverId)){coverId=r.n.id;cover.removeAllViews();cover.addView(CoverArt.saved(r,coverId),new FrameLayout.LayoutParams(-1,-1));}
        String title=r.n.title==null?"":r.n.title;
        int total=r.n.lines.size(),pct=total<=1?0:Math.round(100f*r.n.pos/(total-1));
        String progress=tr("Progress: ","Progreso: ","Progres: ","Progression : ")+pct+"%";
        if(r.n.playing)progress+=" · "+tr("Playing","Reproduciendo","Redare","Lecture en cours");
        if(!title.equals(previousTitle)){book.setText(title);previousTitle=title;}
        if(!progress.equals(previousProgress)){position.setText(progress);previousProgress=progress;}
        if(progressFill!=null)progressFill.setScaleX(Math.max(0,Math.min(1,pct/100f)));
    }
    private void space(LinearLayout root,int height){root.addView(new Space(r),1,r.dp(height));}
}
