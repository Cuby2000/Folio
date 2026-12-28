package app.folio;

import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import static app.folio.Reader.*;

/** Offline extractive study tools. Never invents an answer or sends book content. */
final class StudyScreen extends FolioScreen {
    final Reader r;final String id;final List<String> lines;final int position;
    ExecutorService worker=Executors.newSingleThreadExecutor();
    EditText query;LinearLayout results;TextView status;int revision;
    StudyScreen(Reader r){super(r);this.r=r;id=r.n.id;lines=r.n.lines;position=r.n.pos;}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);LinearLayout root=r.box(true);root.setBackgroundColor(PAPER);r.pad(root,18,12);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(i.left+r.dp(18),i.top+r.dp(12),i.right+r.dp(18),i.bottom+r.dp(12));return in;});
        LinearLayout head=r.box(false);root.addView(head,-1,-2);r.flex(head,r.label("Study this book",24,INK,true));head.addView(r.actionButton("Back",this::dismiss,false));
        root.addView(r.label("Offline study tools · original passages, not AI-generated answers",15,MUTED,false),-1,-2);
        query=Controls.input(r);query.setSingleLine(true);query.setHint("Search a topic or ask a question");root.addView(query,-1,-2);
        root.addView(r.actionButton("Find related passages",()->run(false),true),-1,-2);
        root.addView(r.actionButton("Key sentences from current section",()->run(true),false),-1,-2);
        root.addView(r.actionButton("Practice recall",this::recall,false),-1,-2);
        status=r.label("",15,MUTED,false);r.pad(status,0,8);root.addView(status,-1,-2);
        ScrollView scroll=new ScrollView(r);results=r.box(true);results.setGravity(Gravity.TOP);scroll.addView(results,-1,-2);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
    }
    static Set<String> terms(String input){
        Set<String> stop=new HashSet<>(Arrays.asList("the","and","for","with","what","does","did","was","were","how","why","are","this","that","from","have","has","not","about","into","which","who","can","could","would","should"));
        Set<String> out=new HashSet<>();for(String s:BookSource.norm(input).split("[^\\p{L}\\p{N}]+"))if(s.length()>2&&!stop.contains(s))out.add(s);return out;
    }
    void run(boolean extract){
        String value=query.getText().toString().trim();Set<String> words=terms(value);
        if(!extract&&words.isEmpty()){status.setText("Enter a topic or question.");return;}
        int ticket=++revision;results.removeAllViews();status.setText("Reading passages…");
        worker.execute(()->{
            int start=extract?position/PAGE*PAGE:0,end=extract?Math.min(lines.size(),start+PAGE):lines.size();
            Map<String,Integer> freq=new HashMap<>();
            if(extract)for(int i=start;i<end;i++)for(String s:terms(lines.get(i)))freq.merge(s,1,Integer::sum);
            TreeMap<Double,Integer> top=new TreeMap<>();
            for(int i=start;i<end;i++){
                if(Thread.currentThread().isInterrupted())return;
                Set<String> sentence=terms(lines.get(i));double score=0;
                if(extract){for(String s:sentence)score+=freq.getOrDefault(s,0);score/=Math.sqrt(Math.max(1,sentence.size()));}
                else{for(String s:words)if(sentence.contains(s))score+=1;if(BookSource.norm(lines.get(i)).contains(BookSource.norm(value)))score+=3;}
                if(score<=0)continue;top.put(score+i*1e-10,i);if(top.size()>8)top.pollFirstEntry();
            }
            List<Integer> matches=new ArrayList<>(top.descendingMap().values());if(extract)Collections.sort(matches);
            r.runOnUiThread(()->{if(!isShowing()||ticket!=revision||r.isDestroyed())return;status.setText(matches.isEmpty()?"No matching passages. Try simpler search words.":extract?"Extracted sentences in reading order":"Matching source passages");for(int i:matches)card(i);});
        });
    }
    void card(int i){
        LinearLayout item=r.box(true);r.pad(item,12,12);item.setBackground(r.round(android.graphics.Color.WHITE,12));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=r.dp(8);results.addView(item,lp);
        item.addView(r.label("Sentence "+(i+1),14,MUTED,true));TextView text=r.label(lines.get(i),17,INK,false);text.setTextIsSelectable(true);item.addView(text,-1,-2);
        item.addView(r.actionButton("Go to passage",()->{if(!id.equals(r.n.id)){Ui.notifyUser("Open the original book first");return;}dismiss();r.openReader();r.jump(i);},false),-1,-2);
    }
    void recall(){
        if(lines.isEmpty())return;int first=position/PAGE*PAGE,last=Math.min(lines.size(),first+PAGE);
        List<Integer> candidates=new ArrayList<>();for(int i=first;i<last;i++)if(terms(lines.get(i)).size()>=3)candidates.add(i);
        if(candidates.isEmpty()){status.setText("Not enough text for recall practice.");return;}
        int index=candidates.get(new Random().nextInt(candidates.size()));
        String sentence=lines.get(index);java.util.regex.Matcher m=java.util.regex.Pattern.compile("[\\p{L}\\p{M}]{4,}").matcher(sentence);
        if(!m.find()){status.setText("No suitable word in this passage.");return;}
        String word=m.group(),prompt=sentence.substring(0,m.start())+"_____ "+sentence.substring(m.end());
        EditText answer=Controls.input(r);answer.setHint("Missing word");LinearLayout panel=r.box(true);panel.addView(r.label(prompt,20,INK,false));panel.addView(answer,-1,-2);
        new FolioSheet.Builder(r).setTitle("Recall a word · sentence "+(index+1)).setView(panel).setPositiveButton("Check",(d,i)->{
            boolean correct=BookSource.norm(answer.getText().toString().trim()).equals(BookSource.norm(word));
            new FolioSheet.Builder(r).setTitle(correct?"Correct":"Answer: "+word).setMessage(sentence).setPositiveButton(Ui.s(R.string.ui_done),null).show();
        }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    @Override public void dismiss(){revision++;worker.shutdownNow();super.dismiss();}
}
