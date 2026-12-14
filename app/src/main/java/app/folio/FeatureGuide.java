package app.folio;

import android.os.Bundle;
import android.content.SharedPreferences;
import android.view.*;
import android.widget.*;
import java.util.*;
import static app.folio.Reader.*;

/** One searchable catalog of real actions, also used by the walkthrough and offline help. */
final class FeatureGuide extends FolioScreen {
    static final class Feature {
        final String id,group,title,description,keywords;final Runnable action;
        Feature(String id,String group,String title,String description,String keywords,Runnable action){this.id=id;this.group=group;this.title=title;this.description=description;this.keywords=keywords;this.action=action;}
        boolean matches(String q){String hay=BookSource.norm(title+" "+group+" "+description+" "+keywords);for(String word:q.split("\\s+"))if(!hay.contains(word))return false;return true;}
    }
    final Reader r;final boolean intro;LinearLayout rows;EditText search;int step;
    FeatureGuide(Reader r,boolean intro){super(r);this.r=r;this.intro=intro;}
    static List<Feature> features(Reader r){
        List<Feature> a=new ArrayList<>();
        a.add(new Feature("read","Reading","Continue reading","Return to the current book at your saved position.","resume page book",r::openReader));
        a.add(new Feature("library","Books","My library","Find saved books, favorites, and recent titles. Tap a book to open it.","downloaded collection shelves",r::library));
        a.add(new Feature("online-library","Books","Online library","Open Library → Online library to browse and download from supported sources. Load more results as needed.","catalog gutenberg wikisource standard ebooks arxiv research sources",r::catalog));
        a.add(new Feature("discover","Books","Discover books","Browse categories or search titles and authors. Choose a language and download an available edition.","find genre author free",()->r.discover("")));
        a.add(new Feature("research","Books","Scientific articles","Search open-access research and download readable articles.","paper study science",r::articles));
        a.add(new Feature("file","Books","Open a file","Import a PDF, EPUB or supported document from your phone.","upload pdf epub document",r::pickFile));
        a.add(new Feature("import","Books","Import several files","Choose a folder or several documents to add to your library.","bulk folder import",()->Imports.prompt(r)));
        a.add(new Feature("paste","Books","Paste text","Create a readable document from copied text.","clipboard",r::pasteText));
        a.add(new Feature("listen","Listening","Listen to a book","Open a book and tap Play. Change the narrator and speed using the controls.","audio speak read aloud",r::listenNow));
        a.add(new Feature("voices","Listening","Choose a voice","Filter by language, preview narrators and select a downloaded voice. New voice packs are optional.","accent gender narrator voice download",r::voices));
        a.add(new Feature("audio","Listening","Saved audiobooks","Open saved recordings to listen again without regenerating them.","recordings offline audio",r::audioLibrary));
        a.add(new Feature("timer","Listening","Sleep timer","Choose when listening should stop.","sleep stop time",()->new ReadingTools(r).timer()));
        a.add(new Feature("translate","Languages","Translate a book","Select the source and target languages, then Translate & read. The original stays in your library.","spanish english language original",r::translate));
        a.add(new Feature("editions","Languages","Find another language edition","Search for published editions of the current book in another language.","translated title editions",()->Discover.editions(r,r.n.books.getString(r.n.family(r.n.id),r.n.title))));
        a.add(new Feature("dictionary","Languages","Dictionary","Press and hold a word in the reader, adjust the selection handles and tap Dictionary. A definition opens over your book. Download supported offline dictionaries separately.","meaning definition word vocabulary",()->r.dictionary("")));
        a.add(new Feature("resources","Languages","Language resources","Choose optional voices, handwriting models, dictionaries and translation packs. Your phone language is recommended first.","offline download language",r::languageResources));
        a.add(new Feature("notes","Notes","Notes and highlights","Tap Notes inside the reader or select text and choose Note / highlight. Add a note or choose a highlight color. Notes save automatically.","annotation highlight handwriting",()->r.notes.open(Notebook.LIST)));
        a.add(new Feature("ink","Notes","Draw directly on the book","Open the reader, tap Tools, then Draw on page. Use your finger or pen to write, highlight or sketch over a sentence or original PDF page. Ink saves automatically. Tap Done / scroll to navigate.","draw ink scribble finger pen handwriting page annotation",()->{r.openReader();if(r.n.archive==null)r.ink.setDrawing(true);}));
        a.add(new Feature("ink-list","Notes","Saved page drawings","Find locations with saved ink in the current book. Drawings stay separate from typed notes and original files.","saved drawings handwritten ink",r::drawings));
        a.add(new Feature("write","Notes","Handwriting recognition","Open a note and choose Write by hand. Download a model, write a line, convert and correct it before adding it to the note.","pen stylus letters handwriting",()->r.notes.open(r.n.pos)));
        a.add(new Feature("search","Reading","Search book and notes","Find a word in the current book and saved notes. Select a result to open it.","search words notes",()->{r.openReader();new ReadingTools(r).find();}));
        a.add(new Feature("marks","Reading","Bookmarks","Mark a sentence and return to it later.","save location bookmark",()->{r.openReader();new ReadingTools(r).bookmarks();}));
        a.add(new Feature("sections","Reading","Jump to a section","Go to another reading section or sentence without scrolling through the entire book.","chapter page location",r::sections));
        a.add(new Feature("style","Reading","Text and paper","Tap Aa in the reader, then Font to select an installed font and preview it. Text size and paper are in the same menu.","font sepia dark large text",r::appearance));
        a.add(new Feature("focus","Reading","Distraction-free reading","Hide the toolbar and playback panel. Tap the page or use Show controls to restore them.","focus full screen",r::focusReading));
        a.add(new Feature("downloads","Offline","Downloads","Check progress, cancel or retry downloads. Completed books appear in your library.","background download failed retry",r::downloads));
        a.add(new Feature("settings","Settings","Settings","Change the app language, appearance, downloads and backups. Reading options are inside the book.","settings interface language",r::moreMenu));
        a.add(new Feature("visuals","Settings","Art & textures","Download openly licensed paper textures and book-themed artwork. Apply downloaded textures to reading pages or an artwork to Home.","art image texture paper wallpaper",r::visuals));
        a.add(new Feature("glass","Settings","Theme studio","Choose from ready-made interface designs or create, preview and save your own colors, shapes and glass effects. Reading paper styles are independent.","glass theme appearance contrast reduce transparency",r::interfaceStyle));
        a.add(new Feature("storage","Offline","Storage","Review local storage used by Folio resources.","space memory storage",r::storageSummary));
        a.add(new Feature("vocabulary","Languages","Vocabulary notebook","Review words saved from the dictionary.","saved vocabulary definitions",r::vocabulary));
        a.add(new Feature("compare","Languages","Compare language versions","Read original and translated copies next to each other. Section alignment is approximate.","side by side compare original translation",r::compareTranslation));
        a.add(new Feature("trash","Books","Recently removed books","Restore a removed book from the library trash.","undo deleted restore book",r::bookTrash));
        a.add(new Feature("trouble-download","Troubleshooting","Downloads not working?","Open Downloads, check your connection and free storage, then retry a failed item. Android may pause background work.","download error stuck failed network",r::downloads));
        a.add(new Feature("trouble-audio","Troubleshooting","Cannot hear a book?","Check media volume, choose an installed narrator and tap Play. Phone voices depend on Android speech settings.","sound audio not working voice",r::voices));
        a.add(new Feature("trouble-translate","Troubleshooting","Translation is not ready?","Check the source and target languages and download models from Language resources. Reopen the translation screen to resume interrupted translation.","translation error failed offline",r::languageResources));
        a.add(new Feature("pdf","Reading","Original PDF","View original pages with figures and formulas for PDFs imported with the updated app.","pdf diagrams original pages",r::originalPdf));
        a.add(new Feature("study","Study","Study this book","Search passages, extract key sentences and practice recall. Results quote the source text rather than generating an answer.","research summary study quiz questions",()->new StudyScreen(r).show()));
        a.add(new Feature("diagnostics","Settings","Diagnostics","Copy a local diagnostic report when something fails.","crash report error",()->Diagnostics.show(r)));
        a.add(new Feature("backup","Settings","Backup and restore","Export books, notes and vocabulary or import missing items from a backup without overwriting existing content.","backup export save files",r::backup));
        return a;
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);setCanceledOnTouchOutside(false);
        if(intro){tutorial();return;}
        LinearLayout root=base("Explore all features");search=Controls.input(r);search.setSingleLine(true);search.setHint("Ask Folio or search features…");root.addView(search,-1,-2);
        root.addView(r.label("Offline help · type a question or browse a topic",15,MUTED,false));
        root.addView(r.actionButton("Getting started tutorial",()->{dismiss();r.tutorial();},false),-1,-2);
        root.addView(r.actionButton("What's new",this::whatsNew,false),-1,-2);
        ScrollView sc=new ScrollView(r);rows=r.box(true);rows.setGravity(Gravity.TOP);sc.addView(rows,-1,-2);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        Notebook.watch(search,this::render);render();root.setFocusableInTouchMode(true);root.requestFocus();
    }
    LinearLayout base(String title){
        LinearLayout root=r.box(true);root.setBackgroundColor(PAPER);r.pad(root,18,12);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime());v.setPadding(i.left+r.dp(18),i.top+r.dp(12),i.right+r.dp(18),i.bottom+r.dp(12));return in;});
        LinearLayout head=r.box(false);root.addView(head,-1,-2);r.flex(head,r.label(title,25,INK,true));head.addView(r.actionButton(intro?"Skip":"Back",()->{if(intro)Ui.prefs().edit().putBoolean("guideSeen",true).apply();dismiss();},false));setContentView(root);return root;
    }
    void render(){
        rows.removeAllViews();String q=BookSource.norm(search.getText().toString().trim()).replaceAll("[^\\p{L}\\p{N} ]"," ");
        Set<String> stop=new HashSet<>(Arrays.asList("how","can","i","do","to","a","the","my","is","in","of","what","where","please","me","want","app","folio"));
        ArrayList<String> terms=new ArrayList<>();for(String term:q.split("\\s+"))if(!term.isEmpty()&&!stop.contains(term))terms.add(term);
        List<Feature> found=new ArrayList<>();List<Feature> catalog=features(r);
        for(Feature f:catalog)if(terms.isEmpty()||f.matches(String.join(" ",terms)))found.add(f);
        if(found.isEmpty())for(Feature f:catalog)for(String term:terms)if(f.matches(term)){found.add(f);break;}
        if(!q.isEmpty()&&r.n!=null){
            for(String key:r.n.books.getAll().keySet()){String title=r.n.books.getString(key,"");if(BookSource.norm(title).contains(q))found.add(new Feature("book:"+key,"Your library",title,"Open this saved book.","",()->{r.openReader();r.n.open(key);}));}
            if(r.notes!=null&&r.notes.ready)for(NoteStore.Entry note:r.notes.entries)if(note.matches(q))found.add(new Feature("note:"+note.key(),"Your notes",r.notes.title(note),note.text.isEmpty()?note.quote:note.text.substring(0,Math.min(160,note.text.length())),"",()->{r.notes.open(Notebook.LIST);if(r.notes.isShowing())r.notes.edit(note,true);}));
            String word=search.getText().toString().trim();
            if(word.length()<=80)found.add(new Feature("define-query","Dictionary","Define "+word,"Look up this word in your selected dictionary.","",()->r.dictionary(word)));
            found.add(new Feature("discover-query","Discover","Search catalogs for "+word,"Search book titles and authors online.","",()->r.discover(word)));
            found.add(new Feature("voice-query","Voices","Search voices for "+word,"Filter the narrator catalog by name, region or language.","",()->r.findVoices(word)));
        }
        if(found.isEmpty()){rows.addView(r.label("No matching feature. Try a word such as download, voice, notes or translate.",16,MUTED,false));return;}
        Set<String> tried=Ui.prefs().getStringSet("featuresTried",Collections.emptySet());
        for(Feature f:found){
            LinearLayout card=r.box(true);r.pad(card,14,12);card.setBackground(r.round(android.graphics.Color.WHITE,15));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=r.dp(9);rows.addView(card,lp);
            card.addView(r.label(f.group+(tried.contains(f.id)?" · Opened":" · Not tried yet"),13,MUTED,false));card.addView(r.label(f.title,20,INK,true));card.addView(r.label(f.description,16,INK,false));
            LinearLayout actions=r.box(false);card.addView(actions,-1,-2);r.flex(actions,r.actionButton("Try it now",()->launch(f),false));r.flex(actions,r.actionButton("Read aloud",()->r.pronounceInLanguage(f.title+". "+f.description,Locale.ENGLISH),false));
        }
    }
    void launch(Feature f){
        if(r.n==null||r.n.loading||r.n.making||r.busy){Ui.notifyUser("Please wait until the current book is ready.");return;}
        Set<String> tried=new HashSet<>(Ui.prefs().getStringSet("featuresTried",Collections.emptySet()));tried.add(f.id);Ui.prefs().edit().putStringSet("featuresTried",tried).apply();dismiss();f.action.run();
    }
    void tutorial(){
        LinearLayout root=base("Getting started");
        List<Feature> a=features(r);String[] ids={"library","discover","listen","translate","notes","dictionary","resources","downloads"};
        Feature chosen=a.get(0);for(Feature f:a)if(f.id.equals(ids[step]))chosen=f;final Feature f=chosen;
        root.addView(r.label((step+1)+" / "+ids.length,16,MUTED,true));
        root.addView(r.label(f.title,29,INK,true));TextView description=r.label(f.description,21,INK,false);r.pad(description,0,18);root.addView(description,-1,-2);
        root.addView(r.actionButton("Read instructions aloud",()->r.pronounceInLanguage(f.title+". "+f.description,Locale.ENGLISH),false),-1,-2);
        root.addView(r.actionButton("Try it now",()->launch(f),false),-1,-2);
        LinearLayout buttons=r.box(false);root.addView(buttons,-1,-2);
        TextView back=r.actionButton("Previous",()->{step--;tutorial();},false);back.setEnabled(step>0);r.flex(buttons,back);
        r.flex(buttons,r.actionButton(step==ids.length-1?"Finish":"Next",()->{if(step==ids.length-1){Ui.prefs().edit().putBoolean("guideSeen",true).apply();dismiss();}else{step++;tutorial();}},true));
    }
    void whatsNew(){new FolioSheet.Builder(r).setTitle("What's new in this update").setMessage("Home navigation and simple mode\n\nBackground downloads\n\nOptional language resources\n\nSearchable handwritten notes\n\nDictionary and vocabulary\n\nMore book categories\n\nPaper reading styles and feature guide").setPositiveButton(Ui.s(R.string.ui_done),null).show();}
}
