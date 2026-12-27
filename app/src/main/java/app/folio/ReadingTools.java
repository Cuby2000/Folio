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
    void show(){show(false);}
    void voices(){show(true);}
    private void show(boolean voiceOnly){
        LinearLayout panel=r.box(true);r.pad(panel,0,6);
        ScrollView scroll=new ScrollView(r);scroll.addView(panel,-1,-2);
        FolioSheet dialog=new FolioSheet.Builder(r).setTitle(Ui.s(voiceOnly?R.string.voices:R.string.nav_tools)).setView(scroll)
            .setPositiveButton(Ui.s(R.string.ui_done),null).create();
        if(voiceOnly){voiceSection(panel,dialog);dialog.show();return;}
        heading(panel,Ui.s(R.string.ui_reading_tools));
        button(panel,Ui.s(R.string.ui_find_in_this_book),()->{dialog.dismiss();find();});
        if(n.archive==null&&!n.chapters.isEmpty())button(panel,Ui.s(R.string.chapters),()->{dialog.dismiss();r.chapters();});
        button(panel,Ui.s(R.string.ui_bookmarks)+p.getStringSet(marks,Collections.emptySet()).size(),()->{dialog.dismiss();bookmarks();});
        button(panel,Ui.s(R.string.notes),()->{dialog.dismiss();r.notes.open(Notebook.LIST);});
        button(panel,Ui.s(R.string.note_add),()->{dialog.dismiss();r.notes.open(n.pos);});
        if(n.archive==null)button(panel,Ui.s(R.string.ui_translate_listen),()->{dialog.dismiss();r.translate();});
        button(panel,Ui.s(R.string.ui_go_to_sentence)+(n.pos+1)+" / "+n.lines.size(),()->{dialog.dismiss();go();});
        heading(panel,Ui.s(R.string.appearance));
        TextView size=r.label("",16,INK,true);size.setGravity(Gravity.CENTER);
        LinearLayout font=r.box(false);panel.addView(font,-1,-2);
        font.addView(r.chip("A −",()->resize(-2,size)));r.flex(font,size);font.addView(r.chip("A +",()->resize(2,size)));
        font.getChildAt(0).setContentDescription(Ui.s(R.string.small_font));
        font.getChildAt(2).setContentDescription(Ui.s(R.string.large_font));
        size.setText(p.getInt("font",20)+" sp");
        toggle(panel,Ui.s(R.string.ui_serif_text),"serif",true);
        toggle(panel,Ui.s(R.string.ui_extra_line_spacing),"spacing",false);
        toggle(panel,Ui.s(R.string.ui_dark_reading_page),"night",false);
        heading(panel,Ui.s(R.string.ui_playback));
        String timer=n.afterSentence?Ui.s(R.string.ui_after_sentence):n.sleepAt==0?Ui.s(R.string.ui_off):Math.max(1,(n.sleepAt-SystemClock.elapsedRealtime()+59999)/60000)+Ui.s(R.string.ui_min_left);
        button(panel,Ui.s(R.string.ui_sleep_timer)+timer,()->{dialog.dismiss();timer();});
        toggle(panel,Ui.s(R.string.ui_repeat_book),"repeat",false);
        button(panel,Ui.s(R.string.background),this::soundscape);
        toggle(panel,Ui.s(R.string.ui_keep_display_on_while_reading),"awake",true);
        if(n.archive==null){
            heading(panel,Ui.s(R.string.voices));voiceSection(panel,dialog);
        }
        heading(panel,Ui.s(R.string.settings));
        button(panel,Ui.s(R.string.language)+" · "+Ui.locale().getDisplayLanguage(Ui.locale()),()->{dialog.dismiss();Ui.languages(r);});
        toggle(panel,Ui.s(R.string.auto_voice),"autoVoice",true);
        button(panel,Ui.s(R.string.test_cast),()->r.testCast("es".equals(n.bookLang())?"es":"en"));
        button(panel,Ui.s(R.string.credits),this::credits);
        dialog.show();
    }
    void voiceSection(LinearLayout panel,FolioSheet dialog){
        button(panel,Ui.s(R.string.narrator)+" · "+Ui.voice(n.speaker),()->{dialog.dismiss();r.voices();});
        if(p.getBoolean("voice.manual."+n.id,false)){
            button(panel,Ui.s(R.string.automatic),()->{
                dialog.dismiss();boolean resume=n.playing;n.pause();
                p.edit().remove("voice.manual."+n.id).remove("speaker."+n.id).apply();
                n.selectNarration(resume);
            });
        }
        if(n.supportsCast()){
            Switch sw=Controls.toggle(r);sw.setText(Ui.s(R.string.detect));sw.setTextColor(INK);
            sw.setMinHeight(r.dp(52));sw.setChecked(n.detection());panel.addView(sw,-1,-2);
            sw.setEnabled(n.speaker>=0||n.detection());
            TextView help=r.label(Ui.s(n.speaker<0?R.string.phone_cast:R.string.detect_help),14,MUTED,false);
            r.pad(help,12,8);panel.addView(help);
            sw.setOnCheckedChangeListener((v,on)->{dialog.dismiss();n.setCast(on);});
        }
        if(n.variations||n.speaker<0){
            int extra=VoicePolicy.optional(n.bookLang(),n.speaker,n::installed);
            if(extra>=0)button(panel,downloadLabel(extra),()->{
                dialog.dismiss();String book=n.id;
                download(extra,()->{
                    if(book.equals(n.id)&&!n.loading&&!n.making&&!n.choosing&&!n.playing)n.selectNarration(false);
                });
            });
        }
        button(panel,Ui.s(R.string.ui_downloaded),()->{dialog.dismiss();r.voices(true);});
        button(panel,Ui.s(R.string.advanced),this::advanced);
    }
    static String downloadLabel(int id){
        return Ui.s(R.string.ui_download)+" · "+Neural.name(id)+" · "+((VoicePacks.size(id)+999999)/1000000)+" MB";
    }
    void download(int id,Runnable ready){
        n.message(downloadLabel(id));
        new Thread(()->{
            try{
                VoicePacks.download(r.getNoBackupFilesDir(),id,percent->{});
                n.main.post(()->{n.message(Ui.s(R.string.voice_ready));if(!r.isDestroyed())ready.run();});
            }catch(Exception ex){n.main.post(()->n.message(VoicePacks.failure(ex)));}
        },"Folio optional voice").start();
    }
    void advanced(){
        LinearLayout panel=r.box(true);
        adjustment(panel,R.string.smooth,"spanish.smoothing",R.string.smooth_levels);
        adjustment(panel,R.string.expression,"spanish.expression",R.string.expression_levels);
        new FolioSheet.Builder(r).setTitle(Ui.s(R.string.advanced)).setView(panel)
            .setPositiveButton(Ui.s(R.string.ui_done),null).show();
    }
    void adjustment(LinearLayout panel,int label,String key,int levels){
        String[] names=Ui.s(levels).split("/");
        button(panel,Ui.s(label),()->new FolioSheet.Builder(r).setTitle(Ui.s(label))
            .setSingleChoiceItems(names,p.getInt(key,2),(d,i)->{
                p.edit().putInt(key,i).apply();d.dismiss();if(n.playing)n.seek(n.pos);
            }).show());
    }
    void credits(){
        String text=SoundScenes.credits();
        try(java.io.InputStream stream=r.getAssets().open("Voice-Credits.txt")){
            text=Documents.read(stream,100000)+"\n\n"+text;
        }catch(java.io.IOException ignored){}
        TextView body=r.label(text,14,INK,false);body.setTextIsSelectable(true);
        android.text.util.Linkify.addLinks(body,android.text.util.Linkify.WEB_URLS);
        new FolioSheet.Builder(r).setTitle(Ui.s(R.string.credits)).setView(body)
            .setPositiveButton(Ui.s(R.string.ui_done),null).show();
    }
    void soundscape(){
        LinearLayout panel=r.box(true);
        ScrollView scroll=new ScrollView(r);scroll.addView(panel,-1,-2);
        TextView info=r.label(Ui.s(R.string.sound_info),14,MUTED,false);
        r.pad(info,12,10);panel.addView(info,-1,-2);
        soundToggle(panel,Ui.s(R.string.ambience),Soundscape.AMBIENCE);
        soundVolume(panel,Ui.s(R.string.ambience_volume),Soundscape.AMBIENCE_VOLUME);
        soundToggle(panel,Ui.s(R.string.music),Soundscape.MUSIC);
        soundVolume(panel,Ui.s(R.string.music_volume),Soundscape.MUSIC_VOLUME);
        TextView note=r.label(Ui.s(R.string.sound_note),13,MUTED,false);
        r.pad(note,12,8);panel.addView(note,-1,-2);
        new FolioSheet.Builder(r).setTitle(Ui.s(R.string.background)).setView(scroll)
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
        SeekBar slider=new SeekBar(r);slider.setContentDescription(title);slider.setMinimumHeight(r.dp(48));slider.setMax(100);slider.setProgress(p.getInt(key,40));panel.addView(slider,-1,-2);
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
        TextView t=r.label(name,12,MUTED,true);if(Build.VERSION.SDK_INT>=28)t.setAccessibilityHeading(true);t.setLetterSpacing(.09f);r.pad(t,0,12);box.addView(t);
    }
    void button(LinearLayout box,String name,Runnable action){
        TextView t=r.chip(name,action);t.setBackgroundColor(android.graphics.Color.TRANSPARENT);t.setTextSize(15);t.setSingleLine(false);t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);r.pad(t,14,13);
        LinearLayout line=r.box(false);r.flex(line,t);box.addView(line,-1,-2);View rule=new View(r);rule.setBackgroundColor(MINT);box.addView(rule,-1,r.dp(1));
    }
    void resize(int delta,TextView size){
        int value=Math.min(34,Math.max(14,p.getInt("font",20)+delta));
        p.edit().putInt("font",value).apply();size.setText(value+" sp");redraw();
    }
    void toggle(LinearLayout box,String title,String key,boolean initial){
        Switch sw=Controls.toggle(r);sw.setTypeface(r.regular);sw.setText(title);sw.setTextColor(INK);sw.setTextSize(15);sw.setChecked(p.getBoolean(key,initial));
        sw.setMinHeight(r.dp(48));box.addView(sw,-1,-2);
        sw.setOnCheckedChangeListener((v,b)->{p.edit().putBoolean(key,b).apply();if(key.equals("autoVoice")&&n.archive==null&&!n.loading){boolean resume=n.playing;n.pause();n.selectNarration(resume);}redraw();});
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
