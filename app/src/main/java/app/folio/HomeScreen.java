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
    FrameLayout cover;
    String coverId="";
    LinearLayout mini,recentBooks;
    TextView renderStatus,renderStop;
    String recentSignature="";
    TextView miniTitle,miniPlay;
    private String previousTitle="",previousProgress="";
    HomeScreen(Reader r){
        super(r);this.r=r;setOrientation(VERTICAL);setBackground(GlassUI.backdrop(r));
        LinearLayout header=r.box(false);r.pad(header,20,12);addView(header,-1,-2);
        TextView brand=r.label("Folio",38,INK,true);brand.setTypeface(r.display);r.flex(header,brand);
        TextView settings=r.actionButton(tr("Settings","Ajustes","Setări","Réglages"),r::moreMenu,false);header.addView(settings);
        scroll=new ScrollView(r);scroll.setFillViewport(true);addView(scroll,new LayoutParams(-1,0,1));
        content=r.box(true);content.setGravity(Gravity.TOP);r.pad(content,20,4);scroll.addView(content,-1,-2);
        space(content,12);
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
        space(content,16);
        LinearLayout generation=r.box(true);GlassUI.raised(r,generation,18);r.pad(generation,12,10);content.addView(generation,-1,-2);
        generation.addView(r.label("Audiobook generation",18,INK,true));
        renderStatus=r.label("No active generation",14,MUTED,false);r.pad(renderStatus,0,8);generation.addView(renderStatus,-1,-2);
        renderStop=r.actionButton("Stop generation",()->{if(r.n!=null)r.n.stopQwenRender();},false);generation.addView(renderStop,-1,-2);renderStop.setVisibility(View.GONE);
        space(content,16);
        content.addView(r.actionButton("My library",r::library,true),-1,-2);
        recentBooks=r.box(true);content.addView(recentBooks,-1,-2);
        content.addView(r.actionButton("Saved audiobooks",r::audioLibrary,false),-1,-2);
        content.addView(r.actionButton("Discover books",r::catalog,false),-1,-2);
        space(content,12);
        content.addView(r.actionButton(tr("Add a book","Añadir un libro","Adaugă o carte","Ajouter un livre"),r::add,false),-1,-2);
        space(content,12);
        content.addView(r.actionButton(tr("Character voices · Demo","Voces de personajes · Demo","Voci de personaje · Demo","Voix des personnages · Démo"),r::castMenu,false),-1,-2);
        space(content,12);
        LinearLayout downloads=r.box(true);GlassUI.raised(r,downloads,18);r.pad(downloads,12,10);content.addView(downloads,-1,-2);
        downloadButton=r.actionButton(r.downloadsLabel(),r::downloads,true);downloads.addView(downloadButton,-1,-2);
        downloadSummary=r.label("",14,MUTED,false);r.pad(downloadSummary,6,6);downloads.addView(downloadSummary,-1,-2);refreshDownloads();
        space(content,12);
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
        if(r.n!=null){String status=r.n.renderStatus();renderStatus.setText(status.isEmpty()?"No active generation":status);renderStop.setVisibility(r.n.rendering()?View.VISIBLE:View.GONE);if(ready)refreshRecent();}
        if(mini!=null){mini.setVisibility(ready&&r.n.playing?View.VISIBLE:View.GONE);if(ready){miniTitle.setText(r.n.title);miniPlay.setText(r.n.playing?"Pause":"Play");}}
        if(!ready){book.setText(Ui.s(R.string.ui_opening));previousTitle="";return;}
        if(cover!=null&&!r.n.id.equals(coverId)){coverId=r.n.id;cover.removeAllViews();cover.addView(CoverArt.saved(r,coverId),new FrameLayout.LayoutParams(-1,-1));}
        String title=r.n.title==null?"":r.n.title;
        int total=r.n.lines.size(),pct=total<=1?0:Math.round(100f*r.n.pos/(total-1));
        String progress=tr("Progress: ","Progreso: ","Progres: ","Progression : ")+pct+"%";
        if(r.n.playing)progress+=" · "+tr("Playing","Reproduciendo","Redare","Lecture en cours");
        if(!title.equals(previousTitle)){book.setText(title);previousTitle=title;}
        if(!progress.equals(previousProgress)){position.setText(progress);previousProgress=progress;}
    }
    private void refreshRecent(){
        java.util.ArrayList<String> ids=new java.util.ArrayList<>(r.n.books.getAll().keySet());
        ids.removeIf(id->Cast.demo(id)||r.n.prefs.getLong("recent."+id,0)==0);
        ids.sort(java.util.Comparator.comparingLong((String id)->r.n.prefs.getLong("recent."+id,0)).reversed());
        if(ids.size()>6)ids.subList(6,ids.size()).clear();
        StringBuilder signature=new StringBuilder();
        for(String id:ids)signature.append(id).append(r.n.books.getString(id,"")).append(r.n.prefs.getInt(id,0)).append(r.n.prefs.getInt("count."+id,0)).append('|');
        if(signature.toString().equals(recentSignature))return;recentSignature=signature.toString();recentBooks.removeAllViews();
        if(ids.isEmpty())return;
        TextView heading=r.label("Recent books",17,INK,true);r.pad(heading,2,12);recentBooks.addView(heading);
        for(String id:ids){
            int count=r.n.prefs.getInt("count."+id,0),pos=r.n.prefs.getInt(id,0);
            String progress=count>1?Math.round(100f*pos/(count-1))+"% · sentence "+(pos+1):"Not started";
            recentBooks.addView(r.actionButton(r.n.books.getString(id,"Book")+"\n"+progress,()->{r.openReader();r.n.open(id);},false),-1,-2);
            space(recentBooks,6);
        }
    }
    private void space(LinearLayout root,int height){root.addView(new Space(r),1,r.dp(height));}
}
