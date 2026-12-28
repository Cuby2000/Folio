package app.folio;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static app.folio.NoteStore.*;

public class NotesTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static Entry make(String id,int pos,String text,long time){
        return new Entry(id,"Title "+id,pos,pos<0?"":"Una dimineață ☀️",text,1,time);
    }
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("folio-notes").toFile();
        NoteStore store=new NoteStore(root);
        check(store.load().entries.isEmpty());
        Entry a=make("A",4,"first",1),b=make("B",4,"unrelated",2),general=make("A",BOOK,"whole",3);
        store.save(a);store.save(b);store.save(general);
        try{
            for(int i=0;i<100;i++){
                Entry update=make("A",4,"edit "+i,4+i);
                IO.submit(()->{store.save(update);return null;});
            }
            Result reopened=IO.submit(()->new NoteStore(root).load()).get(15,TimeUnit.SECONDS);
            check(!reopened.damaged && reopened.entries.size()==3);
            Entry last=reopened.entries.get(0);
            check(last.text.equals("edit 99") && last.color==1 && last.key().equals(a.key()));
            check(last.matches("EDIT 99") && last.matches("DIMINEAȚĂ") && last.matches("dimineata") && !last.matches("unrelated"));
            check(last.locate(List.of("a",a.quote,"b"),new int[]{0,4,20})==1);
            check(last.locate(List.of("a",a.quote,"b"),new int[]{0,7,20})==-2);
            check(last.locate(List.of("a","b",a.quote),null)==2);
            check(last.locate(List.of(a.quote,"b",a.quote),null)==-2);
            check(last.locate(List.of("old"),null)==-2);
            Entry large=make("A",4,"🦉À\n".repeat(10000),200);
            store.save(large);
            check(store.load().entries.get(0).text.equals(large.text));
            try{store.save(make("A",4,"x".repeat(200001),201));throw new AssertionError();}
            catch(IOException expected){}
            check(new NoteStore(root).load().entries.get(0).text.equals(large.text));
            File folder=new File(root,"notes");
            Files.writeString(new File(folder,"edit.tmp").toPath(),"interrupted");
            check(!store.load().damaged);
            Files.writeString(new File(folder,"bad.note").toPath(),"bad");
            check(store.load().damaged && store.load().entries.size()==3);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            NoteStore.export(out,List.of(large,general),"Book note","Sentence ");
            String export=out.toString("UTF-8");
            check(export.contains("Sentence 5")&&export.contains(large.text)&&export.contains("Book note")&&!export.contains("unrelated"));
            store.delete(a);
            check(store.load().entries.size()==2);
            check(store.removed().size()==1 && store.removed().get(0).text.equals(large.text));
            store.restore(store.removed().get(0));check(store.load().entries.size()==3&&store.removed().isEmpty());
            store.delete(a);store.delete(b);check(store.load().entries.get(0).text.equals("whole"));
            check(store.removed().size()==2);
            store.save(make("B",4,"newer note",300));
            Entry oldB=store.removed().stream().filter(e->e.book.equals("B")).findFirst().orElseThrow();
            try{store.restore(oldB);throw new AssertionError("Must not overwrite a newer note");}catch(IOException expected){}
            check(store.load().entries.stream().anyMatch(e->e.text.equals("newer note")));
            System.out.println("Notes passed: reopening, ordered saves, failed replacement, Unicode, audio mapping, search, export and deletion.");
        }finally{IO.shutdown();}
    }
}
