package app.folio;

import android.view.*;
import android.widget.*;
import android.text.*;
import java.util.*;
import static app.folio.Reader.*;

final class HomeScreen extends LinearLayout {
    final Reader r;
    TextView shelfTitle;
    final ArrayList<BookSource> included=new ArrayList<>();
    final LinearLayout content, shelf, generation, filters, antiqueShelf;
    final TextView book,author,position,renderStatus,renderStop,recordedInfo;
    final FrameLayout cover;
    final Controls.Meter progress;
    final ActivityPulse generationPulse;
    final EditText search;
    final Icons play;
    TextView downloadButton,downloadSummary;
    String coverId="",signature;
    int filter;
    HomeScreen(Reader r){
        super(r);this.r=r;setOrientation(VERTICAL);setBackground(GlassUI.backdrop(r));
        ScrollView scroll=new ScrollView(r);scroll.setVerticalScrollBarEnabled(false);
        addView(scroll,new LayoutParams(-1,0,1));
        content=r.box(true);r.pad(content,18,12);scroll.addView(content,-1,-2);
        LinearLayout head=r.box(false);content.addView(head,-1,-2);
        r.icon(head,"Book",39,0,INK,r::library);
        r.flex(head,title(tr("Audiobooks","Audiolibros","Audiocărți","Livres audio"),26));
        r.icon(head,"Download",36,0,INK,r::downloads);
        r.icon(head,"Add document",36,0,INK,r::add);
        space(content,14);
        search=Controls.input(r);search.setSingleLine();search.setTextSize(14);search.setMinHeight(r.dp(44));r.pad(search,14,8);
        search.setHint(Ui.t("Search books or authors"));MenuArt.attach(r,search,"Search",MUTED);
        content.addView(search,-1,-2);space(content,16);
        filters=strip();String[] labels={"For You","In progress","Favorites","Unread","Finished"};
        for(int i=0;i<labels.length;i++){
            final int index=i;
            TextView item=r.chip(Ui.t(labels[i]),()->{selectFilter(index);});
            item.setMinHeight(r.dp(35));r.pad(item,14,6);
            LayoutParams lp=new LayoutParams(-2,-2);lp.rightMargin=r.dp(7);filters.addView(item,lp);
        }
        space(content,22);
        heading(tr("Continue Listening","Seguir escuchando","Continuă audiția","Reprendre l’écoute"),r::audioMode);
        LinearLayout card=r.box(false);GlassUI.raised(r,card,20);r.pad(card,10,10);
        content.addView(card,-1,-2);card.setOnClickListener(v->{if(r.n!=null&&r.n.id!=null){if(r.n.archive!=null)r.openReader();else r.selectBook(r.n.id,false);}});GlassUI.pressMotion(card);
        cover=new FrameLayout(r);rounded(cover);card.addView(cover,r.dp(72),r.dp(88));
        LinearLayout info=r.box(true);r.pad(info,12,0);r.flex(card,info);
        book=title("",18);book.setMaxLines(2);info.addView(book,-1,-2);
        author=r.label("",13,MUTED,false);single(author);info.addView(author);
        recordedInfo=r.label("",12,GlassUI.accent(),true);info.addView(recordedInfo);
        space(info,7);LinearLayout stats=r.box(false);info.addView(stats,-1,-2);
        progress=new Controls.Meter(r,Themes.dark());stats.addView(progress,new LayoutParams(0,r.dp(5),1));
        position=r.label("",12,MUTED,false);stats.addView(position);
        play=r.icon(card,"Play",40,0,GlassUI.onAccent(),()->{
            r.audioMode();if(r.n!=null&&!r.n.playing)r.listenNow();else if(r.n!=null)r.n.pause();
        });
        play.setBackground(GlassUI.ripple(r,r.round(GlassUI.accent(),40)));
        try(java.io.BufferedReader in=new java.io.BufferedReader(new java.io.InputStreamReader(r.getAssets().open("books/included.tsv"),java.nio.charset.StandardCharsets.UTF_8))){
            for(String line;(line=in.readLine())!=null;){
                String[] fields=line.split("\t");
                if(fields.length==4)included.add(new BookSource(fields[0],fields[1],fields[2],fields[3]));
            }
        }catch(java.io.IOException ignored){}
        space(content,22);heading(tr("Your Library","Tu biblioteca","Biblioteca ta","Votre bibliothèque"),r::library);
        shelf=strip();
        antiqueShelf=r.box(true);content.addView(antiqueShelf,-1,-2);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){populate();}
        });
        generation=r.box(true);content.addView(generation,-1,-2);
        LinearLayout renderRow=r.box(false);renderRow.setGravity(Gravity.CENTER_VERTICAL);generation.addView(renderRow,-1,-2);
        generationPulse=new ActivityPulse(r);renderRow.addView(generationPulse,r.dp(32),r.dp(20));
        renderStatus=r.label("",14,MUTED,false);r.pad(renderStatus,0,8);r.flex(renderRow,renderStatus);
        renderStop=r.actionButton(Ui.t("Stop generation"),()->{if(r.n.translating())r.n.pauseTranslation();else r.n.stopQwenRender();},false);generation.addView(renderStop);
        space(content,18);
        LinearLayout quick=r.box(false);content.addView(quick,-1,-2);
        r.flex(quick,r.actionButton(Ui.t("Saved audio"),r::audioLibrary,false));
        quick.addView(new Space(r),r.dp(8),1);

        space(content,12);
        r.flex(quick,r.actionButton(tr("Add a book","Añadir un libro","Adaugă o carte","Ajouter un livre"),r::add,false));
        space(content,12);
        content.addView(r.actionButton(tr("Character voices · Demo","Voces de personajes · Demo","Voci de personaje · Demo","Voix des personnages · Démo"),r::castMenu,false),-1,-2);
        space(content,12);
        content.addView(r.actionButton("All voices",r::allVoices,false),-1,-2);
        space(content,12);
        LinearLayout downloads=r.box(true);GlassUI.raised(r,downloads,18);r.pad(downloads,12,10);content.addView(downloads,-1,-2);
        downloadButton=r.actionButton(r.downloadsLabel(),r::downloads,true);downloads.addView(downloadButton,-1,-2);
        downloadSummary=r.label("",14,MUTED,false);r.pad(downloadSummary,6,6);downloads.addView(downloadSummary,-1,-2);refreshDownloads();
        space(content,12);
        // Optional artwork is decorative, never another navigation entry.
        VisualAssets.Item decoration=VisualAssets.get(Ui.prefs().getString("visualArt",""));
        if(decoration!=null&&!decoration.paper){
            android.graphics.Bitmap image=VisualAssets.bitmap(r,decoration);
            if(image!=null){ImageView art=new ImageView(r);art.setImageBitmap(image);art.setScaleType(ImageView.ScaleType.CENTER_CROP);art.setBackground(GlassUI.solid(r,MINT,20));art.setClipToOutline(true);art.setContentDescription(decoration.name+" · "+decoration.credit);content.addView(art,-1,r.dp(108));content.addView(r.label(decoration.credit+" · "+decoration.license,12,MUTED,false));}
        }
        space(content,16);

        addView(r.mainNavigation(0,()->scroll.smoothScrollTo(0,0)),-1,-2);
        refresh();
    }
    private TextView title(String value,int size){
        TextView t=r.label(value,size,INK,false);t.setTypeface(r.display);
        t.setMaxLines(2);t.setEllipsize(TextUtils.TruncateAt.END);return t;
    }
    private void heading(String text,Runnable action){
        LinearLayout row=r.box(false);content.addView(row,-1,-2);
        shelfTitle=title(text,21);r.flex(row,shelfTitle);r.icon(row,"Right",29,0,INK,action);
        row.setOnClickListener(v->action.run());space(content,10);
    }
    private LinearLayout strip(){
        HorizontalScrollView h=new HorizontalScrollView(r);h.setHorizontalScrollBarEnabled(false);
        content.addView(h,-1,-2);LinearLayout row=r.box(false);row.setGravity(Gravity.TOP);h.addView(row);return row;
    }
    private void rounded(View v){v.setBackground(GlassUI.solid(r,MINT,9));v.setClipToOutline(true);v.setElevation(r.dp(2));}
    private void single(TextView t){t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);}
    private void selectFilter(int index){if(filter!=index){filter=index;populate();FolioMotion.reveal(shelf,0,6);}}
    void refreshLibrary(){populate();}
    private void populate(){
        for(int i=0;i<filters.getChildCount();i++){
            TextView t=(TextView)filters.getChildAt(i);t.setSelected(i==filter);
            t.setBackground(GlassUI.ripple(r,r.round(i==filter?GlassUI.accent():MINT,20)));
            t.setTextColor(i==filter?GlassUI.onAccent():INK);
        }
        if(r.n==null)return;
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        Narrator n=r.n;List<String> ids=BookEditions.groups(n,false);
        ids.removeIf(id->{
            List<String> editions=BookEditions.members(n,id);
            boolean done=editions.stream().anyMatch(k->n.prefs.getBoolean("done."+k,false));
            boolean started=editions.stream().anyMatch(k->n.prefs.getInt(k,0)>0);
            boolean starred=editions.stream().anyMatch(k->n.prefs.getBoolean("star."+k,false));
            return !BookEditions.matches(n,id,q)||filter==1&&(!started||done)||filter==2&&!starred||filter==3&&(started||done)||filter==4&&!done;
        });
        ids.sort(Comparator.comparingLong((String id)->BookEditions.recentTime(n,id)).reversed());
        shelf.removeAllViews();((HorizontalScrollView)shelf.getParent()).scrollTo(0,0);
        antiqueShelf.removeAllViews();boolean antique=Ui.prefs().getBoolean("antiqueShelf",false)&&!ids.isEmpty();
        ((View)shelf.getParent()).setVisibility(antique?GONE:VISIBLE);antiqueShelf.setVisibility(antique?VISIBLE:GONE);
        shelfTitle.setText(tr("Your Library","Tu biblioteca","Biblioteca ta","Votre bibliothèque"));
        if(ids.isEmpty()&&filter==0){
            for(BookSource b:included){
                if(!(b.title+" "+b.author).toLowerCase(Locale.ROOT).contains(q))continue;
                LinearLayout tile=r.box(true);LayoutParams lp=new LayoutParams(r.dp(110),-2);lp.rightMargin=r.dp(14);shelf.addView(tile,lp);
                View art=CoverArt.view(r,b.id,b.coverUrl());rounded(art);tile.addView(art,-1,r.dp(150));space(tile,7);
                tile.addView(title(b.title,15),-1,-2);
                TextView by=r.label(b.author,12,MUTED,false);single(by);tile.addView(by,-1,-2);
                GlassUI.pressMotion(tile);tile.setOnClickListener(v->{
                    String key=Ui.prefs().getString("catalog."+b.id,null);
                    if(key!=null&&n.books.contains(key)){r.selectBook(key,false);}
                    else{DownloadWork.book(r,b);r.downloads();}
                });
            }
            if(shelf.getChildCount()>0){shelfTitle.setText(Ui.t("Included with Folio"));return;}
        }
        if(ids.isEmpty())shelf.addView(r.actionButton(q.isEmpty()&&filter==0?"Add a book":"No matches · Discover books",q.isEmpty()&&filter==0?r::add:r::catalog,false));
        if(antique){
            int width=content.getWidth()>r.dp(36)?content.getWidth()-r.dp(36):r.getResources().getDisplayMetrics().widthPixels-r.dp(36);
            LibraryShelf.fill(r,antiqueShelf,ids,width,id->BookEditions.title(n,id),id->BookEditions.members(n,id).stream().anyMatch(k->n.prefs.getBoolean("star."+k,false)),BookEditions.representative(n,n.id),id->r.selectBook(id,false),id->r.library());
        }else append(ids,0);
    }
    private void append(List<String> ids,int start){
        int end=Math.min(ids.size(),start+16);
        for(String id:ids.subList(start,end)){
            LinearLayout tile=r.box(true);LayoutParams lp=new LayoutParams(r.dp(110),-2);lp.rightMargin=r.dp(14);shelf.addView(tile,lp);
            View art=CoverArt.saved(r,id);rounded(art);tile.addView(art,-1,r.dp(150));space(tile,7);
            tile.addView(title(BookEditions.title(r.n,id),15),-1,-2);
            if(BookEditions.members(r.n,id).size()>1){TextView languages=r.label(BookEditions.languages(r.n,id),11,GlassUI.accent(),true);languages.setMaxLines(2);tile.addView(languages,-1,-2);}
            TextView saved=r.label("",11,GlassUI.accent(),true);tile.addView(saved,-1,-2);r.recorded.bind(saved,id);
            String by=CoverArt.author(id);
            if(!by.isEmpty()){TextView t=r.label(by,12,MUTED,false);single(t);tile.addView(t,-1,-2);}
            GlassUI.pressMotion(tile);tile.setOnClickListener(v->{if(r.n==null||r.n.loading)return;r.selectBook(id,false);});
        }
        if(end<ids.size()){
            TextView more=r.chip(Ui.t("More"),()->{shelf.removeViewAt(shelf.getChildCount()-1);append(ids,end);});
            shelf.addView(more);
        }
    }
    void refresh(){
        Narrator n=r.n;
        if(n==null||n.id==null||n.loading){book.setText(Ui.s(R.string.ui_opening));return;}
        String id=n.archive==null?n.id:n.archive.book;
        if(!coverId.equals(id)){
            coverId=id;r.recorded.bind(recordedInfo,id);cover.removeAllViews();cover.addView(CoverArt.saved(r,id),-1,-1);FolioMotion.cover(cover);
            author.setText(CoverArt.author(id));author.setVisibility(author.length()==0?GONE:VISIBLE);
        }
        book.setText(n.title);Reader.playIcon(play,n.playing);
        int pct=Math.round(100f*n.pos/Math.max(1,n.lines.size()-1));
        progress.setProgress(pct);position.setText("   "+pct+"%");
        generation.setVisibility(n.renderStatus().isEmpty()&&!n.translating()?GONE:VISIBLE);
        renderStatus.setText(n.translating()?n.translationTitle+" · "+n.translationStatus:n.renderStatus());
        renderStop.setText(n.translating()?"Pause translation":"Stop generation");
        renderStop.setVisibility(n.rendering()||n.translating()?VISIBLE:GONE);generationPulse.active(n.rendering()||n.translating());
        String key=n.id+"|"+n.books.getAll().hashCode();
        if(!key.equals(signature)){signature=key;populate();}
    }
    void refreshDownloads(){if(downloadButton==null)return;downloadButton.setText(r.downloadsLabel());downloadSummary.setText((r.runningDownloads+r.queuedDownloads==0?"No active downloads":r.runningDownloads+" downloading · "+r.queuedDownloads+" queued")+"\n"+DownloadWork.startupVoiceStatus(r));}
    private void space(LinearLayout root,int height){root.addView(new Space(r),1,r.dp(height));}
}
