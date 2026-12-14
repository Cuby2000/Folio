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
        LinearLayout panel=r.box(true);r.pad(panel,18,6);
        ScrollView scroll=new ScrollView(r);scroll.addView(panel,-1,-2);
        AlertDialog dialog=new AlertDialog.Builder(r).setTitle("Listening tools").setView(scroll)
            .setPositiveButton("Done",null).create();
        if(n.archive==null)button(panel,"Translate & listen",()->{dialog.dismiss();r.translate();});
        button(panel,"Find in this book",()->{dialog.dismiss();find();});
        button(panel,"Bookmarks  ·  "+p.getStringSet(marks,Collections.emptySet()).size(),()->{dialog.dismiss();bookmarks();});
        String timer=n.afterSentence?"After sentence":n.sleepAt==0?"Off":Math.max(1,(n.sleepAt-SystemClock.elapsedRealtime()+59999)/60000)+" min left";
        button(panel,"Sleep timer  ·  "+timer,()->{dialog.dismiss();timer();});
        button(panel,"Go to sentence  ·  "+(n.pos+1)+" / "+n.lines.size(),()->{dialog.dismiss();go();});
        heading(panel,"PLAYBACK");
        toggle(panel,"Repeat book","repeat",false);
        toggle(panel,"Keep display on while reading","awake",true);
        heading(panel,"READING");
        TextView size=r.label("",16,INK,true);size.setGravity(Gravity.CENTER);
        LinearLayout font=r.box(false);panel.addView(font,-1,-2);
        font.addView(r.chip("A −",()->resize(-2,size)));r.flex(font,size);font.addView(r.chip("A +",()->resize(2,size)));
        size.setText(p.getInt("font",20)+" sp");
        toggle(panel,"Serif text","serif",true);
        toggle(panel,"Extra line spacing","spacing",false);
        toggle(panel,"Dark reading page","night",false);
        dialog.show();
    }
    void heading(LinearLayout box,String name){
        TextView t=r.label(name,12,MUTED,true);t.setLetterSpacing(.14f);r.pad(t,0,12);box.addView(t);
    }
    void button(LinearLayout box,String name,Runnable action){
        TextView t=r.chip(name,action);t.setBackgroundColor(android.graphics.Color.TRANSPARENT);t.setTextSize(15);t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);r.pad(t,14,13);
        box.addView(t,-1,-2);View rule=new View(r);rule.setBackgroundColor(MINT);box.addView(rule,-1,r.dp(1));
    }
    void resize(int delta,TextView size){
        int value=Math.min(34,Math.max(14,p.getInt("font",20)+delta));
        p.edit().putInt("font",value).apply();size.setText(value+" sp");redraw();
    }
    void toggle(LinearLayout box,String title,String key,boolean initial){
        Switch sw=new Switch(r);sw.setTypeface(r.regular);sw.setText(title);sw.setTextColor(INK);sw.setTextSize(15);sw.setChecked(p.getBoolean(key,initial));
        sw.setMinHeight(r.dp(48));box.addView(sw,-1,-2);
        sw.setOnCheckedChangeListener((v,b)->{p.edit().putBoolean(key,b).apply();redraw();});
    }
    void redraw(){r.shown=null;r.show();r.center();}
    void timer(){
        int[] choices={0,-1,5,10,15,20,30,45,60,90};
        String[] labels=new String[choices.length];labels[0]="Off";labels[1]="After this sentence";
        for(int i=2;i<labels.length;i++)labels[i]=choices[i]+" minutes";
        new AlertDialog.Builder(r).setTitle("Stop playback").setItems(labels,(d,i)->{
            n.afterSentence=i==1;n.timer(Math.max(0,choices[i]));
            n.message(i==0?"Sleep timer off":"Stop playback · "+labels[i]);
        }).show();
    }
    void go(){
        EditText input=new EditText(r);input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("1 – "+n.lines.size());
        new AlertDialog.Builder(r).setTitle("Go to sentence").setView(input).setNegativeButton("Cancel",null)
            .setPositiveButton("Go",(d,i)->{
                try{int k=Integer.parseInt(input.getText().toString());
                    if(k>=1 && k<=n.lines.size()){r.jump(k-1);return;}
                }catch(NumberFormatException ignored){}
                n.message("Choose a number between 1 and "+n.lines.size());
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
        choices[0]=(saved.contains(""+here)?"Remove bookmark at ":"Bookmark sentence ")+(here+1);
        for(int i=0;i<positions.size();i++)choices[i+1]=excerpt(positions.get(i));
        new AlertDialog.Builder(r).setTitle("Bookmarks").setItems(choices,(d,i)->{
            if(i>0){r.jump(positions.get(i-1));return;}
            if(!saved.remove(""+here))saved.add(""+here);
            p.edit().putStringSet(marks,saved).apply();r.show();
            n.message(saved.contains(""+here)?"Bookmark saved":"Bookmark removed");
        }).show();
    }
    void find(){
        EditText input=new EditText(r);input.setSingleLine();input.setHint("Word or phrase");
        new AlertDialog.Builder(r).setTitle("Find in this book").setView(input).setNegativeButton("Cancel",null)
            .setPositiveButton("Find",(d,i)->{
                String q=input.getText().toString().trim().toLowerCase(Locale.ROOT);
                if(q.isEmpty())return;
                List<String> lines=n.lines;
                n.worker.execute(()->{
                    List<Integer> results=new ArrayList<>();
                    for(int j=0;j<lines.size() && results.size()<100;j++)
                        if(lines.get(j).toLowerCase(Locale.ROOT).contains(q))results.add(j);
                    r.runOnUiThread(()->{
                        if(r.isFinishing()||r.isDestroyed()||lines!=n.lines)return;
                        if(results.isEmpty()){n.message("No matches found");return;}
                        String[] names=new String[results.size()];
                        for(int j=0;j<names.length;j++)names[j]=excerpt(results.get(j));
                        new AlertDialog.Builder(r).setTitle(names.length==100?"First 100 matches":"Matches · "+names.length)
                            .setItems(names,(a,k)->r.jump(results.get(k))).show();
                    });
                });
            }).show();
    }
}
