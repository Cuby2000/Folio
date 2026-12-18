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
        if(n.archive==null)button(panel,Ui.locale().getLanguage().equals("es")?"Capítulos":"Chapters",()->{dialog.dismiss();r.chapters();});
        button(panel,Ui.s(R.string.notes),()->{dialog.dismiss();r.notes.open(Notebook.LIST);});
        button(panel,Ui.s(R.string.note_add),()->{dialog.dismiss();r.notes.open(n.pos);});
        if(n.archive==null)button(panel,Ui.s(R.string.ui_translate_listen),()->{dialog.dismiss();r.translate();});
        button(panel,Ui.s(R.string.ui_find_in_this_book),()->{dialog.dismiss();find();});
        button(panel,Ui.s(R.string.ui_bookmarks)+p.getStringSet(marks,Collections.emptySet()).size(),()->{dialog.dismiss();bookmarks();});
        String timer=n.afterSentence?Ui.s(R.string.ui_after_sentence):n.sleepAt==0?Ui.s(R.string.ui_off):Math.max(1,(n.sleepAt-SystemClock.elapsedRealtime()+59999)/60000)+Ui.s(R.string.ui_min_left);
        button(panel,Ui.s(R.string.ui_sleep_timer)+timer,()->{dialog.dismiss();timer();});
        button(panel,Ui.s(R.string.ui_go_to_sentence)+(n.pos+1)+" / "+n.lines.size(),()->{dialog.dismiss();go();});
        heading(panel,Ui.s(R.string.ui_voice));
        toggle(panel,Ui.s(R.string.auto_voice),"autoVoice",true);
        button(panel,Ui.voiceStatus(),()->{
            dialog.dismiss();
            if(Ui.preferredVoice()<0 || VoicePacks.installed(r.getNoBackupFilesDir(),Ui.preferredVoice()))r.voices();
            else if(p.getBoolean("autoVoice",true))Ui.prepare();else r.voices();
        });
        TextView note=r.label(Ui.s(R.string.voice_note),13,MUTED,false);r.pad(note,12,6);panel.addView(note,-1,-2);
        heading(panel,Ui.s(R.string.ui_playback));
        boolean es=Ui.locale().getLanguage().equals("es");
        boolean soundOn=p.getBoolean(Soundscape.AMBIENCE,false)||p.getBoolean(Soundscape.MUSIC,false);
        button(panel,(es?"Ambiente y música":"Background sound & music")+" · "+(soundOn?(es?"Activado":"On"):(es?"Desactivado":"Off")),()->{dialog.dismiss();soundscape();});
        toggle(panel,Ui.s(R.string.ui_repeat_book),"repeat",false);
        toggle(panel,Ui.s(R.string.ui_keep_display_on_while_reading),"awake",true);
        heading(panel,Ui.s(R.string.ui_reading));
        button(panel,es?"Texto y papel":"Text and paper",()->{dialog.dismiss();r.appearance();});
        TextView size=r.label("",16,INK,true);size.setGravity(Gravity.CENTER);
        LinearLayout font=r.box(false);panel.addView(font,-1,-2);
        font.addView(r.chip("A −",()->resize(-2,size)));r.flex(font,size);font.addView(r.chip("A +",()->resize(2,size)));
        size.setText(p.getInt("font",20)+" sp");
        toggle(panel,Ui.s(R.string.ui_serif_text),"serif",true);
        toggle(panel,Ui.s(R.string.ui_extra_line_spacing),"spacing",false);
        toggle(panel,Ui.s(R.string.ui_dark_reading_page),"night",false);
        dialog.show();
    }
    void soundscape(){
        boolean es=Ui.locale().getLanguage().equals("es");
        LinearLayout panel=r.box(true);
        ScrollView scroll=new ScrollView(r);scroll.addView(panel,-1,-2);
        TextView info=r.label(es?"Opcional. Folio elige sonidos según el texto actual y reciente. Los audios se descargan al necesitarlos y luego funcionan sin internet. No se envía el texto del libro.":"Optional. Folio chooses sounds from the current and recent text. Audio downloads when needed and works offline afterward. Book text is never sent.",14,MUTED,false);
        r.pad(info,12,10);panel.addView(info,-1,-2);
        soundToggle(panel,es?"Sonidos del entorno":"Contextual ambience",Soundscape.AMBIENCE);
        soundVolume(panel,es?"Volumen del ambiente":"Ambience volume",Soundscape.AMBIENCE_VOLUME);
        soundToggle(panel,es?"Música clásica":"Contextual classical music",Soundscape.MUSIC);
        soundVolume(panel,es?"Volumen de la música":"Music volume",Soundscape.MUSIC_VOLUME);
        TextView note=r.label(es?"Si no se reconoce el contexto, solo se escucha la voz. Los sonidos no se incluyen en los audiolibros exportados.":"When no matching scene is detected, only the voice plays. Background sounds are not included in exported audiobooks.",13,MUTED,false);
        r.pad(note,12,8);panel.addView(note,-1,-2);
        button(panel,es?"Grabaciones y licencias":"Recording credits & licenses",()->{
            ScrollView credits=new ScrollView(r);
            TextView text=r.label(SoundScenes.credits(),13,INK,false);r.pad(text,14,10);
            text.setAutoLinkMask(android.text.util.Linkify.WEB_URLS);
            android.text.util.Linkify.addLinks(text,android.text.util.Linkify.WEB_URLS);
            text.setTextIsSelectable(true);credits.addView(text,-1,-2);
            new FolioSheet.Builder(r).setTitle(es?"Créditos":"Recording credits").setView(credits)
                .setPositiveButton(Ui.s(R.string.ui_done),null).show();
        });
        new FolioSheet.Builder(r).setTitle(es?"Ambiente y música":"Background sound & music").setView(scroll)
            .setPositiveButton(Ui.s(R.string.ui_done),null).show();
    }
    void soundToggle(LinearLayout panel,String title,String key){
        Switch sw=Controls.toggle(r);sw.setText(title);sw.setTextColor(INK);sw.setTextSize(15);
        sw.setChecked(p.getBoolean(key,false));sw.setMinHeight(r.dp(48));panel.addView(sw,-1,-2);
        sw.setOnCheckedChangeListener((v,on)->{p.edit().putBoolean(key,on).apply();n.updateSoundscape();});
    }
    void soundVolume(LinearLayout panel,String title,String key){
        TextView label=r.label(title+" · "+p.getInt(key,40)+"%",13,MUTED,false);
        r.pad(label,12,4);panel.addView(label,-1,-2);
        SeekBar slider=new SeekBar(r);slider.setMax(100);slider.setProgress(p.getInt(key,40));panel.addView(slider,-1,-2);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int value,boolean user){
                label.setText(title+" · "+value+"%");
                if(user){p.edit().putInt(key,value).apply();n.updateSoundscape();}
            }
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });
    }
    void heading(LinearLayout box,String name){
        TextView t=r.label(name,12,MUTED,true);t.setLetterSpacing(.14f);r.pad(t,0,12);box.addView(t);
    }
    void button(LinearLayout box,String name,Runnable action){
        TextView t=r.chip(name,action);t.setBackgroundColor(android.graphics.Color.TRANSPARENT);t.setTextSize(15);t.setSingleLine(false);t.setMaxLines(2);t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);r.pad(t,14,13);
        LinearLayout line=r.box(false);r.flex(line,t);line.addView(r.label("›",21,MUTED,false));line.setOnClickListener(v->action.run());box.addView(line,-1,-2);View rule=new View(r);rule.setBackgroundColor(MINT);box.addView(rule,-1,r.dp(1));
    }
    void resize(int delta,TextView size){
        int value=Math.min(34,Math.max(14,p.getInt("font",20)+delta));
        p.edit().putInt("font",value).apply();size.setText(value+" sp");redraw();
    }
    void toggle(LinearLayout box,String title,String key,boolean initial){
        Switch sw=Controls.toggle(r);sw.setTypeface(r.regular);sw.setText(title);sw.setTextColor(INK);sw.setTextSize(15);sw.setChecked(p.getBoolean(key,initial));
        sw.setMinHeight(r.dp(48));box.addView(sw,-1,-2);
        sw.setOnCheckedChangeListener((v,b)->{p.edit().putBoolean(key,b).apply();if(b && key.equals("autoVoice"))Ui.prepare();redraw();});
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
        for(String v:saved){int index=Integer.parseInt(v);if(index<n.lines.size())positions.add(index);}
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
        new FolioSheet.Builder(r).setTitle(Ui.s(R.string.ui_find_in_this_book)).setView(input).setNegativeButton(Ui.s(R.string.ui_cancel),null)
            .setPositiveButton(Ui.s(R.string.ui_find),(d,i)->{
                String q=input.getText().toString().trim().toLowerCase(Locale.ROOT);
                if(q.isEmpty())return;
                List<String> lines=n.lines;
                n.worker.execute(()->{
                    List<Integer> results=new ArrayList<>();
                    for(int j=0;j<lines.size() && results.size()<100;j++)
                        if(lines.get(j).toLowerCase(Locale.ROOT).contains(q))results.add(j);
                    r.runOnUiThread(()->{
                        if(r.isFinishing()||r.isDestroyed()||lines!=n.lines)return;
                        if(results.isEmpty()){n.message(Ui.s(R.string.ui_no_matches_found));return;}
                        String[] names=new String[results.size()];
                        for(int j=0;j<names.length;j++)names[j]=excerpt(results.get(j));
                        new FolioSheet.Builder(r).setTitle(names.length==100?Ui.s(R.string.ui_first_100_matches):Ui.s(R.string.ui_matches)+names.length)
                            .setItems(names,(a,k)->r.jump(results.get(k))).show();
                    });
                });
            }).show();
    }
}
