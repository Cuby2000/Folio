package app.folio;

import android.app.*;
import android.content.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static app.folio.Reader.*;

final class ReadingTools {
    final Reader r;
    final Narrator n;
    final SharedPreferences p;
    final String marks;
    ReadingTools(Reader r){this.r=r;n=r.n;p=n.prefs;marks="marks."+n.id;}
    void show(){
        LinearLayout panel=r.box(true);r.pad(panel,0,6);
        ScrollView scroll=new ScrollView(r);scroll.addView(panel,-1,-2);
        FolioSheet dialog=new FolioSheet.Builder(r).setTitle(Ui.s(R.string.settings)).setView(scroll)
            .setPositiveButton(Ui.s(R.string.ui_done),null).create();
        button(panel,Ui.s(R.string.language)+" · "+Ui.locale().getDisplayLanguage(Ui.locale()),()->{dialog.dismiss();Ui.languages(r);});
        button(panel,Ui.s(R.string.import_files),()->{dialog.dismiss();Imports.prompt(r);});
        heading(panel,Ui.s(R.string.ui_current_book));
        button(panel,Ui.s(R.string.notes),()->{dialog.dismiss();r.notes.open(Notebook.LIST);});
        button(panel,Ui.s(R.string.note_add),()->{dialog.dismiss();r.notes.open(n.pos);});
        if(n.archive==null)button(panel,Ui.s(R.string.ui_translate_listen),()->{dialog.dismiss();r.translate();});
        button(panel,Reader.tr("Search book and notes","Buscar libro y notas","Caută carte și notițe","Chercher livre et notes"),()->{dialog.dismiss();find();});
        button(panel,Reader.tr("Dictionary","Diccionario","Dicționar","Dictionnaire"),()->{dialog.dismiss();r.dictionary("");});
        button(panel,Ui.s(R.string.ui_bookmarks)+p.getStringSet(marks,Collections.emptySet()).size(),()->{dialog.dismiss();bookmarks();});
        String timer=n.afterSentence?Ui.s(R.string.ui_after_sentence):n.sleepAt==0?Ui.s(R.string.ui_off):Math.max(1,(n.sleepAt-SystemClock.elapsedRealtime()+59999)/60000)+Ui.s(R.string.ui_min_left);
        button(panel,Ui.s(R.string.ui_sleep_timer)+timer,()->{dialog.dismiss();timer();});
        button(panel,Ui.s(R.string.ui_go_to_sentence)+(n.pos+1)+" / "+n.lines.size(),()->{dialog.dismiss();go();});
        heading(panel,Ui.s(R.string.ui_voice));
        button(panel,Reader.tr("Language resources","Recursos de idiomas","Resurse lingvistice","Ressources linguistiques"),()->{dialog.dismiss();r.languageResources();});
        button(panel,Ui.voiceStatus(),()->{dialog.dismiss();r.voices();});
        TextView note=r.label(Ui.s(R.string.voice_note),13,MUTED,false);r.pad(note,12,6);panel.addView(note,-1,-2);
        heading(panel,"Downloads and privacy");
        toggle(panel,"New downloads on Wi-Fi only","wifiDownloads",false);
        toggle(panel,"Automatic local note backups","localBackup",true);
        button(panel,"Backup and restore",()->{dialog.dismiss();r.backup();});
        button(panel,"Diagnostics",()->{dialog.dismiss();Diagnostics.show(r);});
        button(panel,Reader.tr("Interface appearance","Apariencia de la interfaz","Aspectul interfeței","Apparence de l’interface"),()->{dialog.dismiss();r.interfaceStyle();});
        heading(panel,Ui.s(R.string.ui_playback));
        toggle(panel,Ui.s(R.string.ui_repeat_book),"repeat",false);
        toggle(panel,Ui.s(R.string.ui_keep_display_on_while_reading),"awake",true);
        heading(panel,Ui.s(R.string.ui_reading));
        TextView size=r.label("",16,INK,true);size.setGravity(Gravity.CENTER);
        LinearLayout font=r.box(false);panel.addView(font,-1,-2);
        font.addView(r.chip("A −",()->resize(-2,size)));r.flex(font,size);font.addView(r.chip("A +",()->resize(2,size)));
        size.setText(p.getInt("font",20)+" sp");
        button(panel,Reader.tr("Text and paper","Texto y papel","Text și hârtie","Texte et papier"),()->{dialog.dismiss();r.appearance();});
        toggle(panel,Ui.s(R.string.ui_extra_line_spacing),"spacing",false);
        toggle(panel,Ui.s(R.string.ui_dark_reading_page),"night",false);
        dialog.show();
    }
    void heading(LinearLayout box,String name){
        TextView t=r.label(name,12,MUTED,true);t.setLetterSpacing(.14f);r.pad(t,0,12);box.addView(t);
    }
    void button(LinearLayout box,String name,Runnable action){
        TextView t=r.chip(name,action);t.setBackgroundColor(android.graphics.Color.TRANSPARENT);t.setTextSize(15);t.setSingleLine(false);t.setMaxLines(2);t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);r.pad(t,14,13);
        LinearLayout line=r.box(false);r.flex(line,t);line.addView(r.label("›",21,MUTED,false));line.setOnClickListener(v->action.run());box.addView(line,-1,-2);View rule=new View(r);rule.setBackgroundColor(MINT);box.addView(rule,-1,r.dp(1));
    }
    void resize(int delta,TextView size){
        int value=Math.min(40,Math.max(14,p.getInt("font",20)+delta));
        p.edit().putInt("font",value).apply();size.setText(value+" sp");redraw();
    }
    void toggle(LinearLayout box,String title,String key,boolean initial){
        Switch sw=Controls.toggle(r);sw.setTypeface(r.regular);sw.setText(title);sw.setTextColor(INK);sw.setTextSize(15);sw.setChecked(p.getBoolean(key,initial));
        sw.setMinHeight(r.dp(48));box.addView(sw,-1,-2);
        sw.setOnCheckedChangeListener((v,b)->{p.edit().putBoolean(key,b).apply();redraw();});
    }
    void redraw(){r.shown=null;r.show();r.center();}
    void timer(){
        int[] choices={0,-1,5,10,15,20,30,45,60,90};
        String[] labels=new String[choices.length];labels[0]=Ui.s(R.string.ui_off);labels[1]=Ui.s(R.string.ui_after_this_sentence);
        for(int i=2;i<labels.length;i++)labels[i]=choices[i]+Ui.s(R.string.ui_minutes);
        new FolioSheet.Builder(r).setTitle(Ui.s(R.string.ui_stop_playback)).setItems(labels,(d,i)->{
            n.afterSentence=i==1;n.timer(Math.max(0,choices[i]));
            n.message(i==0?Ui.s(R.string.ui_sleep_timer_off):Ui.s(R.string.ui_stop_playback_107)+labels[i]);
        }).show();
    }
    void go(){
        EditText input=Controls.input(r);input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("1 – "+n.lines.size());
        new FolioSheet.Builder(r).setTitle(Ui.s(R.string.ui_go_to_sentence_109)).setView(input).setNegativeButton(Ui.s(R.string.ui_cancel),null)
            .setPositiveButton(Ui.s(R.string.ui_go),(d,i)->{
                try{int k=Integer.parseInt(input.getText().toString());
                    if(k>=1 && k<=n.lines.size()){r.jump(k-1);return;}
                }catch(NumberFormatException ignored){}
                n.message(Ui.s(R.string.ui_choose_a_number_between_1_and)+n.lines.size());
            }).show();
    }
    String excerpt(int index){
        String s=n.lines.get(index);return (index+1)+"  ·  "+(s.length()>90?s.substring(0,90)+"…":s);
    }
    void bookmarks(){
        Set<String> saved=new HashSet<>(p.getStringSet(marks,Collections.emptySet()));
        int here=n.pos;
        List<Integer> positions=new ArrayList<>();
        for(String v:saved)try{int index=Integer.parseInt(v);if(index>=0&&index<n.lines.size())positions.add(index);}catch(NumberFormatException ignored){}
        Collections.sort(positions);
        String[] choices=new String[positions.size()+1];
        choices[0]=(saved.contains(""+here)?Ui.s(R.string.ui_remove_bookmark_at):Ui.s(R.string.ui_bookmark_sentence))+(here+1);
        for(int i=0;i<positions.size();i++)choices[i+1]=excerpt(positions.get(i));
        new FolioSheet.Builder(r).setTitle(Ui.s(R.string.ui_bookmarks_114)).setItems(choices,(d,i)->{
            if(i>0){r.jump(positions.get(i-1));return;}
            if(!saved.remove(""+here))saved.add(""+here);
            p.edit().putStringSet(marks,saved).apply();r.show();
            n.message(saved.contains(""+here)?Ui.s(R.string.ui_bookmark_saved):Ui.s(R.string.ui_bookmark_removed));
        }).show();
    }
    void find(){
        EditText input=Controls.input(r);input.setSingleLine();input.setHint(Ui.s(R.string.ui_word_or_phrase));
        LinearLayout form=r.box(true);form.addView(input,-1,-2);
        CheckBox all=new CheckBox(r);all.setText(Reader.tr("Include notes from all books","Incluir notas de todos los libros","Include notițele tuturor cărților","Inclure les notes de tous les livres"));all.setTextSize(16);all.setChecked(true);form.addView(all,-1,-2);
        new FolioSheet.Builder(r).setTitle(Reader.tr("Search book and notes","Buscar libro y notas","Caută în carte și notițe","Chercher dans le livre et les notes")).setView(form).setNegativeButton(Ui.s(R.string.ui_cancel),null)
            .setPositiveButton(Ui.s(R.string.ui_find),(d,i)->{
                String raw=input.getText().toString().trim(),q=NoteStore.normalize(raw);
                if(q.isEmpty())return;
                List<String> lines=n.lines;String book=n.archive==null?n.id:n.archive.book;boolean every=all.isChecked();
                r.notes.flush();
                NoteStore.IO.execute(()->{
                    NoteStore.Result stored=r.notes.store.load();
                    ArrayList<NoteStore.Entry> matches=new ArrayList<>();
                    for(NoteStore.Entry e:stored.entries)if((every||e.book.equals(book))&&e.matches(raw)&&matches.size()<100)matches.add(e);
                    ArrayList<Integer> results=new ArrayList<>();
                    for(int j=0;j<lines.size()&&results.size()<100;j++)if(NoteStore.normalize(lines.get(j)).contains(q))results.add(j);
                    r.runOnUiThread(()->{
                        if(r.isFinishing()||r.isDestroyed()||lines!=n.lines)return;
                        if(results.isEmpty()&&matches.isEmpty()){n.message(Ui.s(R.string.ui_no_matches_found));return;}
                        ArrayList<String> names=new ArrayList<>();
                        for(NoteStore.Entry e:matches){String body=e.text.isEmpty()?e.quote:e.text;names.add(Reader.tr("Note","Nota","Notiță","Note")+" · "+r.notes.title(e)+"\n"+snippet(body,q));}
                        for(int j:results)names.add(Reader.tr("Book","Libro","Carte","Livre")+" · "+(j+1)+"\n"+snippet(lines.get(j),q));
                        new FolioSheet.Builder(r).setTitle(Reader.tr("Notes: ","Notas: ","Notițe: ","Notes : ")+matches.size()+" · "+Reader.tr("Book: ","Libro: ","Carte: ","Livre : ")+results.size())
                            .setItems(names.toArray(new String[0]),(dialog,k)->{
                                if(k<matches.size()){r.notes.open(Notebook.LIST);if(r.notes.isShowing())r.notes.edit(matches.get(k),true);}
                                else r.jump(results.get(k-matches.size()));
                            }).setNegativeButton(Ui.s(R.string.ui_close),null).show();
                    });
                });
            }).show();
    }
    static String snippet(String value,String q){
        int pos=NoteStore.normalize(value).indexOf(q);
        int from=Math.max(0,Math.min(value.length(),pos-35)),to=Math.min(value.length(),from+160);
        return (from>0?"…":"")+value.substring(from,to)+(to<value.length()?"…":"");
    }
}
