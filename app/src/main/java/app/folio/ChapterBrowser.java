package app.folio;

import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static app.folio.Reader.*;

/** A projection of the existing index. Folding never changes reading order. */
final class ChapterBrowser extends FolioScreen {
    private final Reader r;
    private final String book,key;
    private final List<Chapters.Entry> entries;
    private final List<Integer> visible=new ArrayList<>();
    private final BitSet expanded=new BitSet();
    private final int[] parent,depth;
    private final String[] paths,keywords;
    private int current=-1;
    private boolean grouped;
    private final boolean bible;
    private int scriptureBook=-1;
    private TextView title,reviewGap;
    private EditText search;
    private String query="";
    private ListView list;
    private final Rows rows=new Rows();

    ChapterBrowser(Reader reader,List<Chapters.Entry> entries){
        super(reader);
        r=reader;this.entries=entries;book=r.n.id;
        key="chapterTree."+(r.n.archive==null?book:r.n.archive.book);
        grouped=r.n.prefs.getBoolean(key,true);
        bible=entries.get(0).bible;
        int count=entries.size();
        parent=new int[count];depth=new int[count];paths=new String[count];keywords=new String[count];
        for(int i=0;i<count;i++){
            Chapters.Entry e=entries.get(i);
            int p=i-1;
            while(p>=0&&entries.get(p).level>=e.level)p=parent[p];
            parent[i]=p;
            depth[i]=p<0?0:depth[p]+1;
            paths[i]=(p<0?"":paths[p]+" › ")+e.title;
            String normalized=Chapters.norm(paths[i]);
            keywords[i]=normalized+"|"+normalized.replaceAll(" (chapter|chapitre|capitulo|capitolul) "," ");
            if(bible&&e.level==3)keywords[i]+="|"+Chapters.norm(chapterLabel(e.title));
            if(e.position>=0&&e.position<=r.n.pos&&(current<0||e.position>=entries.get(current).position))current=i;
        }
        for(int i=current;i>=0;i=parent[i])expanded.set(i);
    }

    protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout root=r.box(true);root.setBackgroundColor(PAPER);r.pad(root,14,6);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left+r.dp(14),i.top,i.right+r.dp(14),i.bottom);return in;
        });
        setContentView(root);
        LinearLayout top=r.box(false);root.addView(top,-1,-2);
        r.icon(top,"Left",48,0,INK,this::onBackPressed).setContentDescription(tr("Back","Atrás","Înapoi","Retour"));
        title=r.label(Ui.t("Chapters"),21,INK,true);
        r.flex(top,title);
        for(int d:depth)if(!bible&&d>0){
            CheckBox tree=new CheckBox(r);
            tree.setText(tr("Outline","Esquema","Structură","Plan"));tree.setTextColor(INK);
            tree.setMinHeight(r.dp(48));tree.setChecked(grouped);
            tree.setOnCheckedChangeListener((v,on)->{
                grouped=on;r.n.prefs.edit().putBoolean(key,on).apply();refresh();
            });
            top.addView(tree);break;
        }
        search=new EditText(r);
        search.setHint(tr("Find a chapter or section","Buscar capítulo o sección","Caută un capitol sau o secțiune","Chercher un chapitre ou une section"));
        search.setTextColor(INK);search.setHintTextColor(MUTED);search.setSingleLine();search.setMinHeight(r.dp(48));
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){query=Chapters.norm(s.toString());refresh();}
        });
        root.addView(search,-1,-2);
        reviewGap=r.actionButton("",()->{},false);
        reviewGap.setVisibility(View.GONE);
        root.addView(reviewGap,-1,-2);
        list=new ListView(r);list.setTag("chapter-results");list.setAdapter(rows);list.setDividerHeight(0);
        root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        TextView empty=r.label(tr("No matching sections","Sin resultados","Nicio secțiune găsită","Aucune section trouvée"),16,MUTED,false);
        root.addView(empty,-1,-2);list.setEmptyView(empty);
        refresh();
    }

    @Override public void onBackPressed(){
        if(scriptureBook>=0){openScriptureBook(-1);return;}
        super.onBackPressed();
    }

    private void openScriptureBook(int index){
        scriptureBook=index;
        search.setText("");
        refresh();
    }

    private String chapterLabel(String number){
        return tr("Chapter ","Capítulo ","Capitolul ","Chapitre ")+number;
    }

    private void refresh(){
        visible.clear();
        if(bible){
            title.setText(scriptureBook>=0?entries.get(scriptureBook).title:
                tr("Bible books","Libros de la Biblia","Cărțile Bibliei","Livres de la Bible"));
            for(int i=0;i<entries.size();i++){
                boolean isBook=entries.get(i).level==2;
                if(scriptureBook>=0&&(isBook||parent[i]!=scriptureBook))continue;
                if(scriptureBook<0&&query.isEmpty()&&!isBook)continue;
                if(entries.get(i).level<2||!keywords[i].contains(query))continue;
                visible.add(i);
            }
            updateGap();
            rows.notifyDataSetChanged();
            list.setSelection(0);
            return;
        }
        int hiddenBelow=-1;
        for(int i=0;i<entries.size();i++){
            if(!query.isEmpty()){
                if(!keywords[i].contains(query))continue;
            }else if(grouped){
                if(hiddenBelow>=0&&depth[i]>hiddenBelow)continue;
                hiddenBelow=expanded.get(i)?-1:depth[i];
            }
            visible.add(i);
        }
        rows.notifyDataSetChanged();
        list.setSelection(query.isEmpty()?Math.max(0,visible.indexOf(current)-1):0);
    }

    private void updateGap(){
        reviewGap.setVisibility(View.GONE);
        if(scriptureBook<0||r.n==null||r.n.pdfPages.total==0)return;
        String source=r.n.archive==null?book:r.n.archive.book;
        if(!OriginalPdf.available(r,source))return;
        int previous=0,page=-1;
        for(int i=scriptureBook+1;i<entries.size()&&parent[i]==scriptureBook;i++){
            Chapters.Entry entry=entries.get(i);
            int chapter=Integer.parseInt(entry.title);
            int currentPage=entry.pdfPage>=0?entry.pdfPage:r.pageNumber(entry.position)-1;
            if(chapter>previous+1){
                int nearby=page>=0?page:Math.max(0,currentPage-1);
                reviewGap.setText(tr("Review missing chapter ","Revisar capítulo faltante ",
                    "Verifică capitolul lipsă ","Vérifier le chapitre manquant ")+(previous+1));
                reviewGap.setOnClickListener(v->r.reviewPdfPage(nearby));
                reviewGap.setVisibility(View.VISIBLE);
                return;
            }
            previous=chapter;
            page=currentPage;
        }
    }

    private void go(int i){
        if(r.n==null||!book.equals(r.n.id)||r.n.loading||r.n.making)return;
        int at=entries.get(i).position;
        if(at<0&&entries.get(i).pdfPage>=0){
            Chapters.Entry entry=entries.get(i);
            dismiss();r.openPdfDestination(entry);return;
        }
        if(at<0||at>=r.n.lines.size())return;
        dismiss();r.jumpChapter(entries.get(i));
    }

    private final class Rows extends BaseAdapter {
        public int getCount(){return visible.size();}
        public Integer getItem(int pos){return visible.get(pos);}
        public long getItemId(int pos){return getItem(pos);}
        public View getView(int pos,View recycled,ViewGroup container){
            int i=getItem(pos);
            boolean tree=!bible&&grouped&&query.isEmpty(),branch=i+1<parent.length&&parent[i+1]==i;
            LinearLayout line=r.box(false);
            line.setPadding(r.dp(tree?Math.min(depth[i],4)*14:0),0,0,0);
            if(current==i)line.setBackground(r.round(GlassUI.tint(),12));
            if(tree&&branch){
                String action=expanded.get(i)?tr("Collapse","Contraer","Restrânge","Réduire"):tr("Expand","Expandir","Extinde","Développer");
                TextView fold=r.chip(expanded.get(i)?"−":"+",()->{
                    int y=list.getChildAt(0).getTop(),first=list.getFirstVisiblePosition();
                    expanded.flip(i);refresh();list.setSelectionFromTop(first,y);
                });
                fold.setContentDescription(action+" · "+entries.get(i).title);
                line.addView(fold,r.dp(48),r.dp(48));
            }
            String title=tree?entries.get(i).title:paths[i];
            if(bible){
                if(entries.get(i).level==2)title=entries.get(i).title+"  ›";
                else title=(scriptureBook<0&&parent[i]>=0?entries.get(parent[i]).title+" · ":"")+chapterLabel(entries.get(i).title);
            }
            if(current==i)title+="\n"+Ui.t("Current chapter");
            TextView label=r.label(title,16,INK,current==i||branch);
            label.setMinHeight(r.dp(52));label.setGravity(Gravity.CENTER_VERTICAL);r.pad(label,12,10);
            label.setOnClickListener(v->{if(bible&&entries.get(i).level==2)openScriptureBook(i);else go(i);});r.flex(line,label);
            return line;
        }
    }
}
