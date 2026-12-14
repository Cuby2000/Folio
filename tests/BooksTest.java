package app.folio;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.file.*;

public class BooksTest {
    public static void main(String[] args)throws Exception{
        File folder=new File("app/src/main/assets/books");
        List<BookSource> all=BookSource.catalog(new FileInputStream(new File(folder,"index.pack")));
        if(all.size()<70000)throw new AssertionError();
        List<BookSource> browse=BookSource.featured(all);
        if(browse.size()!=11 || !browse.get(0).id.equals("2680") || !browse.get(4).id.equals("35"))
            throw new AssertionError("Missing featured titles");
        if(browse.stream().map(b->b.id).distinct().count()!=browse.size())throw new AssertionError();
        for(int i=1;i<=3;i++)if(!browse.get(i).included())throw new AssertionError("Offline shelf");
        System.out.println("Featured, included and downloadable sections passed.");
        for(int i=0;i<BookSource.picks.length;i++){
            List<BookSource> featured=BookSource.find(all,"",i);
            if(featured.size()!=BookSource.picks[i].split(" ").length)throw new AssertionError();
            for(BookSource b:featured)if(b.included()){
                String raw=Documents.read(new GZIPInputStream(new FileInputStream(new File(folder,b.id+".pack"))),1000000);
                if(b.body(raw).length()<30000)throw new AssertionError();
                try{b.body(raw.substring(0,20000));throw new AssertionError();}catch(IOException expected){}
                try{b.body(raw.replace("#"+b.id+"]","#999999]"));throw new AssertionError();}catch(IOException expected){}
            }
        }
        BookSource m=BookSource.find(all,"Meditations",0).get(0);
        if(!m.id.equals("2680") || BookSource.find(all,"James Allen",0).isEmpty() ||
            !BookSource.find(all,"xyzzy987654321",0).isEmpty())throw new AssertionError();
        if(!BookSource.firstValid(Arrays.asList(()->{throw new IOException();},()->"ok")).equals("ok"))throw new AssertionError();
        if(!BookSource.firstValid(Arrays.asList(()->{Thread.sleep(5000);return "slow";},()->"fast")).equals("fast"))throw new AssertionError();
        try{BookSource.firstValid(Arrays.asList(()->{throw new IOException();},()->{throw new IOException();}));throw new AssertionError();}
        catch(java.util.concurrent.ExecutionException expected){}
        System.out.println(all.size()+" books, starter text, catalog lookup, fastest valid source and failure tests passed");
        if(args.length>0 && !args[0].isEmpty()){
            for(boolean wiki:new boolean[]{true,false}){
                String raw=Files.readString(Paths.get(args[0],wiki?"ws3":"gut"));
                if(BookSource.parse(raw,wiki).isEmpty())throw new AssertionError();
            }
            System.out.println("Live Meditations characters "+m.gutenberg().length());
        }
    }
}
