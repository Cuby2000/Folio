package app.folio;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Private, versioned records. The shared queue orders saves, deletes and reloads across rotations. */
final class NoteStore {
    static final ExecutorService IO=Executors.newSingleThreadExecutor();
    static final int BOOK=-1;
    private static final int MAGIC=0x464e0100;
    private final File root;
    NoteStore(File files){root=new File(files,"notes");}

    static String normalize(String s){return java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT);}
    static final class Entry {
        final String book,title,quote,text;
        final int position,color;
        final long modified;
        Entry(String book,String title,int position,String quote,String text,int color,long modified){
            this.book=book;this.title=title;this.position=position;this.quote=quote;
            this.text=text;this.color=color;this.modified=modified;
        }
        String key(){
            return UUID.nameUUIDFromBytes((book+"\0"+position+"\0"+quote).getBytes(StandardCharsets.UTF_8)).toString();
        }
        boolean matches(String query){
            String q=normalize(query.trim());
            return q.isEmpty()||normalize(text).contains(q)||normalize(quote).contains(q)||normalize(title).contains(q);
        }
        // Partial audio recordings use the original document's sentence numbers.
        int locate(List<String> lines,int[] order){
            if(position==BOOK)return BOOK;
            int i=order==null?position:Arrays.binarySearch(order,position);
            if(i>=0 && i<lines.size() && lines.get(i).equals(quote))return i;
            if(order!=null)return -2;
            int first=lines.indexOf(quote);
            return first>=0 && first==lines.lastIndexOf(quote)?first:-2;
        }
    }
    private File file(Entry e){return new File(root,e.key()+".note");}
    void delete(Entry e)throws IOException{
        File active=file(e);if(!active.isFile())return;
        File trash=new File(root,"trash");if(!trash.isDirectory()&&!trash.mkdirs())throw new IOException("Storage unavailable");
        Files.move(active.toPath(),new File(trash,active.getName()).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
    List<Entry> removed(){List<Entry> entries=new ArrayList<>();File[] files=new File(root,"trash").listFiles((d,n)->n.endsWith(".note"));if(files!=null)for(File f:files)try{entries.add(read(f));}catch(IOException ignored){}return entries;}
    void restore(Entry e)throws IOException{
        File active=file(e),old=new File(new File(root,"trash"),active.getName());
        if(active.exists())throw new IOException("A newer note already exists");
        Files.move(old.toPath(),active.toPath(),StandardCopyOption.ATOMIC_MOVE);
    }
    void save(Entry e)throws IOException{
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Storage unavailable");
        File temp=File.createTempFile("edit",".tmp",root);
        try{
            try(FileOutputStream stream=new FileOutputStream(temp);
                DataOutputStream out=new DataOutputStream(new BufferedOutputStream(stream))){
                out.writeInt(MAGIC);out.writeUTF(e.book);out.writeUTF(e.title);
                out.writeInt(e.position);out.writeUTF(e.quote);out.writeInt(e.color);out.writeLong(e.modified);
                byte[] bytes=e.text.getBytes(StandardCharsets.UTF_8);
                if(bytes.length>200000)throw new IOException("Note too long");
                out.writeInt(bytes.length);out.write(bytes);out.flush();stream.getFD().sync();
            }
            Files.move(temp.toPath(),file(e).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{temp.delete();}
    }
    private Entry read(File f)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(f)))){
            if(in.readInt()!=MAGIC)throw new IOException("Unknown format");
            String book=in.readUTF(),title=in.readUTF();
            int pos=in.readInt();String quote=in.readUTF();int color=in.readInt();
            long time=in.readLong();int length=in.readInt();
            if(length<0||length>200000||color<0||color>2||pos<BOOK)throw new IOException("Invalid note");
            byte[] bytes=new byte[length];in.readFully(bytes);
            Entry e=new Entry(book,title,pos,quote,new String(bytes,StandardCharsets.UTF_8),color,time);
            if(!file(e).getName().equals(f.getName()))throw new IOException("Mismatched note");
            return e;
        }
    }
    static final class Result {
        final List<Entry> entries=new ArrayList<>();
        boolean damaged;
    }
    Result load(){
        Result result=new Result();
        File[] files=root.listFiles((d,name)->name.endsWith(".note"));
        if(files==null){result.damaged=root.exists();return result;}
        for(File file:files){
            try{result.entries.add(read(file));}catch(IOException e){result.damaged=true;}
        }
        result.entries.sort(Comparator.comparingLong((Entry e)->e.modified).reversed());
        return result;
    }
    static void export(OutputStream stream,List<Entry> entries,String bookLabel,String sentenceLabel)throws IOException{
        try(Writer w=new BufferedWriter(new OutputStreamWriter(stream,StandardCharsets.UTF_8))){
            for(Entry e:entries){
                w.write(e.title+" — "+(e.position==BOOK?bookLabel:sentenceLabel+(e.position+1))+"\n");
                if(!e.quote.isEmpty())w.write("“"+e.quote+"”\n\n");
                w.write(e.text+"\n\n————\n\n");
            }
        }
    }
}
