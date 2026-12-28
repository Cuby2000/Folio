package app.folio;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import org.json.*;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Optional native-language dictionaries from Wiktextract/Kaikki, indexed locally. */
final class DictionaryPack {
    static boolean available(String code){return DictionarySources.available(code);}
    static boolean bilingual(String code){return DictionarySources.bilingual(code);}
    static File file(Context c,String code){return new File(c.getFilesDir(),"dictionary-pack-"+code+".sqlite");}
    private static volatile Boolean includedSpanish;
    static boolean bundled(Context c,String code){
        if(!"es".equals(code))return false;
        Boolean cached=includedSpanish;if(cached!=null)return cached;
        try(InputStream in=c.getAssets().open("dictionary/es.dictpack")){includedSpanish=true;return true;}
        catch(IOException e){includedSpanish=false;return false;}
    }
    static boolean installed(Context c,String code){return available(code)&&(file(c,code).isFile()||bundled(c,code));}
    static synchronized void prepareBundled(Context c)throws IOException{
        if(!bundled(c,"es"))return;
        File target=file(c,"es");if(target.isFile())return;
        File tmp=File.createTempFile("bundled-es-",".sqlite",c.getFilesDir());
        try{
            try(InputStream in=new GZIPInputStream(c.getAssets().open("dictionary/es.dictpack"),65536);
                FileOutputStream out=new FileOutputStream(tmp)){
                byte[] buffer=new byte[65536];long total=0;
                for(int n;(n=in.read(buffer))!=-1;){
                    total+=n;if(total>700000000L||c.getFilesDir().getUsableSpace()<32000000L)throw new IOException("Not enough storage for included Spanish dictionary");
                    out.write(buffer,0,n);
                }
                out.getFD().sync();
            }
            try(SQLiteDatabase db=SQLiteDatabase.openDatabase(tmp.getPath(),null,SQLiteDatabase.OPEN_READONLY);
                Cursor rows=db.rawQuery("SELECT definition FROM entries WHERE word=? LIMIT 1",new String[]{"casa"})){
                if(!rows.moveToFirst())throw new IOException("Included Spanish dictionary is invalid");
            }
            if(!target.exists())Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE);
        }finally{tmp.delete();}
    }
    static String lookup(Context c,String code,String word){
        if(!installed(c,code))return null;
        if("es".equals(code)&&!file(c,code).isFile())try{prepareBundled(c);}catch(IOException|RuntimeException e){android.util.Log.w("Folio","Included dictionary preparation failed",e);return null;}
        try(SQLiteDatabase db=SQLiteDatabase.openDatabase(file(c,code).getPath(),null,SQLiteDatabase.OPEN_READONLY);
            Cursor rows=db.rawQuery("SELECT definition FROM entries WHERE word=? LIMIT 30",new String[]{normalize(word)})){
            StringBuilder out=new StringBuilder();while(rows.moveToNext()){if(out.length()>0)out.append("\n\n");out.append(rows.getString(0));}
            return out.length()==0?null:out.toString();
        }catch(Exception e){return null;}
    }
    static String normalize(String s){return java.text.Normalizer.normalize(s.trim().toLowerCase(Locale.ROOT),java.text.Normalizer.Form.NFC);}
    static String page(String code){if(bilingual(code))return DictionarySources.subsetPage(code);return "https://kaikki.org/"+("en".equals(code)?"dictionary":code+"wiktionary")+"/rawdata.html";}
    static String archive(String code)throws Exception{
        String page=page(code),html=BookSource.get(page,3000000,15000);
        String suffix=bilingual(code)?"(?:\\.gz)?":"\\.gz";
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("href=[\"']([^\"']+\\.jsonl"+suffix+")[\"']",java.util.regex.Pattern.CASE_INSENSITIVE).matcher(html);
        while(m.find()){
            URL url=new URL(new URL(page),m.group(1));
            if(!"https".equals(url.getProtocol())||!"kaikki.org".equals(url.getHost()))continue;
            if(bilingual(code)&&(!url.getPath().startsWith(new URL(page).getPath().replace("index.html",""))||!url.getPath().contains("kaikki.org-dictionary-")))continue;
            return url.toString();
        }
        throw new IOException("Dictionary archive unavailable");
    }
    static InputStream dictionaryStream(InputStream source)throws IOException{
        PushbackInputStream in=new PushbackInputStream(new BufferedInputStream(source,65536),2);
        int first=in.read(),second=in.read();
        if(second!=-1)in.unread(second);if(first!=-1)in.unread(first);
        return first==0x1f&&second==0x8b?new GZIPInputStream(in,65536):in;
    }
    static void download(Context c,String code,BooleanSupplier stopped,IntConsumer progress)throws Exception{
        if(!available(code))throw new IOException("Offline dictionary not offered for this language");
        if(bundled(c,code)){prepareBundled(c);progress.accept(99);return;}
        File target=file(c,code);if(target.isFile())return;
        // Large source archives are explicitly opt-in. Build a compact index without storing the archive.
        File tmp=File.createTempFile("dictionary-"+code,".sqlite",c.getFilesDir());
        try{
            HttpURLConnection con=BookSource.open(archive(code),60000);
            try{
                long length=con.getContentLengthLong();
                if(length>4000000000L)throw new IOException("Archive exceeds 4 GB");
                if(c.getFilesDir().getUsableSpace()<500000000L)throw new IOException("At least 500 MB free storage required");
                try(SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(tmp,null);
                    InputStream raw=con.getInputStream();
                    InputStream counted=new FilterInputStream(raw){
                        long bytes;int last=-1;
                        @Override public int read(byte[] b,int off,int n)throws IOException{
                            int read=super.read(b,off,n);if(read>0)bytes+=read;
                            if(stopped.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                            if(bytes>4000000000L)throw new IOException("Archive exceeds 4 GB");
                            if(length>0){int p=(int)Math.min(99,bytes*99/length);if(p!=last){last=p;progress.accept(p);}}return read;
                        }
                    };
                    BufferedReader in=new BufferedReader(new InputStreamReader(dictionaryStream(counted),StandardCharsets.UTF_8),65536)){
                    db.execSQL("CREATE TABLE entries(word TEXT NOT NULL, definition TEXT NOT NULL)");
                    db.beginTransaction();int inserted=0;
                    try{
                        for(String line;(line=in.readLine())!=null;){
                            if(stopped.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                            if(line.length()>2000000)continue;
                            JSONObject obj;try{obj=new JSONObject(line);}catch(JSONException malformed){continue;}
                            if(!DictionarySources.matches(code,obj.optString("lang_code")))continue;
                            String word=obj.optString("word");JSONArray senses=obj.optJSONArray("senses");if(word.isEmpty()||senses==null)continue;
                            StringBuilder def=new StringBuilder();String pos=obj.optString("pos");if(!pos.isEmpty())def.append(pos).append("\n");
                            int count=0;for(int i=0;i<senses.length()&&count<12;i++){
                                JSONObject sense=senses.optJSONObject(i);if(sense==null)continue;
                                JSONArray gloss=sense.optJSONArray("glosses");if(gloss==null||gloss.length()==0)continue;
                                String g=gloss.optString(gloss.length()-1).trim();if(g.isEmpty())continue;
                                def.append(++count).append(". ").append(g).append("\n");
                            }
                            if(count==0)continue;
                            db.execSQL("INSERT INTO entries VALUES(?,?)",new Object[]{normalize(word),def.toString()});inserted++;
                            if(inserted%5000==0){
                                db.setTransactionSuccessful();db.endTransaction();db.beginTransaction();
                                if(c.getFilesDir().getUsableSpace()<150000000L)throw new IOException("Not enough free storage");
                            }
                        }
                        if(inserted<10)throw new IOException("No usable dictionary entries");
                        db.setTransactionSuccessful();
                    }finally{if(db.inTransaction())db.endTransaction();}
                    db.execSQL("CREATE INDEX words ON entries(word)");
                }
            }finally{con.disconnect();}
            if(stopped.getAsBoolean())throw new InterruptedIOException();
            Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{tmp.delete();new File(tmp+"-journal").delete();}
    }
}
