package app.folio;
import java.util.*;

/** Presentation groups only. Edition IDs and all per-edition content stay unchanged. */
final class BookEditions {
    static List<String> members(Narrator n,String key){
        String root=n.family(key);
        ArrayList<String> result=new ArrayList<>();
        if(Narrator.SAMPLE.equals(root)||n.books.contains(root))result.add(root);
        for(String id:n.books.getAll().keySet())if(!id.equals(root)&&n.family(id).equals(root))result.add(id);
        result.sort(Comparator.comparingInt((String id)->id.equals(root)?0:1).thenComparing(id->Ui.language(n.language(id)),String.CASE_INSENSITIVE_ORDER).thenComparing(id->id));
        return result;
    }
    static String representative(Narrator n,String key){
        List<String> all=members(n,key);return all.isEmpty()?key:all.get(0);
    }
    static List<String> groups(Narrator n,boolean sample){
        Set<String> ids=new LinkedHashSet<>();
        for(String key:n.books.getAll().keySet())if(!Cast.demo(key))ids.add(representative(n,key));
        if(sample)ids.add(Narrator.SAMPLE);
        return new ArrayList<>(ids);
    }
    static String recent(Narrator n,String key){
        List<String> all=members(n,key);
        return all.stream().max(Comparator.comparingLong(id->n.prefs.getLong("recent."+id,0L))).orElse(key);
    }
    static long recentTime(Narrator n,String key){return n.prefs.getLong("recent."+recent(n,key),0L);}
    static boolean matches(Narrator n,String key,String q){
        for(String id:members(n,key)){
            String text=n.books.getString(id,"")+" "+title(n,id)+" "+CoverArt.author(id)+" "+language(n,id);
            if(text.toLowerCase(Locale.ROOT).contains(q))return true;
        }
        return q.isEmpty();
    }
    static String title(Narrator n,String key){
        String root=n.family(key);
        return n.books.getString(root,n.prefs.getString("base."+key,n.books.getString(key,"The Lighthouse Keeper")));
    }
    static String language(Narrator n,String id){
        String code=n.language(id);
        return code.isEmpty()?"Original language":Ui.language(code);
    }
    static String languages(Narrator n,String key){
        LinkedHashSet<String> labels=new LinkedHashSet<>();
        for(String id:members(n,key))labels.add(language(n,id));
        return String.join(" · ",labels);
    }
    static String label(Narrator n,String id){
        int count=n.prefs.getInt("count."+id,0),pos=n.prefs.getInt(id,0);
        String progress=n.prefs.getBoolean("done."+id,false)?"Finished":count>0?Math.round(100f*pos/Math.max(1,count-1))+"% read":"Not started";
        return language(n,id)+(n.family(id).equals(id)?" · Original":" · Translation")+"\n"+progress;
    }
    static void choose(Reader r,String key,boolean always,java.util.function.Consumer<String> selected){
        Narrator n=r.n;
        if(n==null||n.loading||n.making)return;
        List<String> all=members(n,key);
        if(all.isEmpty()){n.message("This book is not available.");return;}
        if(all.size()==1&&!always){selected.accept(all.get(0));return;}
        String[] choices=new String[all.size()];
        for(int i=0;i<choices.length;i++){String saved=r.recorded.edition(all.get(i));choices[i]=label(n,all.get(i))+(saved.isEmpty()?"":"\n"+saved);}
        new FolioSheet.Builder(r).setTitle("Choose reading language · "+title(n,key))
            .setItems(choices,(d,i)->{String id=all.get(i);if(Narrator.SAMPLE.equals(id)||n.books.contains(id))selected.accept(id);})
            .setNegativeButton("Cancel",null).show();
    }
}
