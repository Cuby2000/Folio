package app.folio;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import org.json.*;

/** Curated public-domain/CC0 images included in the APK. Legacy download support is retained for older builds. */
final class VisualAssets {
    static final class Item {
        final String id,name,file,credit,license;final boolean paper;
        Item(String id,String name,String file,String credit,String license,boolean paper){this.id=id;this.name=name;this.file=file;this.credit=credit;this.license=license;this.paper=paper;}
        String source(){return "https://commons.wikimedia.org/wiki/File:"+android.net.Uri.encode(file.replace(' ','_'));}
    }
    static final Item[] ITEMS={
        new Item("paper","Paper fibers","Texture paper.jpg","Paolo Neo","Public domain",true),
        new Item("vintage","Vintage paper","Old Paper texture.jpg","leonardoai","Public domain",true),
        new Item("linen","Woven fabric","Fabric002 4K Color.jpg","ambientCG / Lennart Demes","CC0",true),
        new Item("marble","Marble","Marble Texture.png","ORIGAMEDIGITAL","CC0",true),
        new Item("wood","Wood grain","Wood Texture Background.jpg","Bango Textures","CC0",true),
        new Item("friends","Library of friends","L Block Still life with books.jpg","L. Block","Public domain",false),
        new Item("openbook","Still life with an open book","Still Life with an Open Book by Jan Vermeulen.jpg","Jan Vermeulen","Public domain",false),
        new Item("library","Still life with a book and other objects","Jan van der Heyden - Still Life with a Book and Other Objects.jpg","Jan van der Heyden","Public domain",false),
        new Item("notman","Still life with books","Still Life with Books MET DP139567.jpg","Attributed to William Notman / The Met","CC0",false)
    };
    static Item get(String id){for(Item i:ITEMS)if(i.id.equals(id))return i;return null;}
    static File file(Context c,Item i){return new File(c.getFilesDir(),"visual-"+i.id+".jpg");}
    static String asset(Item i){return "visual/"+i.id+".jpg";}
    static boolean bundled(Context c,Item i){if(i==null)return false;try(InputStream in=c.getAssets().open(asset(i))){return in.read()!=-1;}catch(IOException ignored){return false;}}
    static boolean installed(Context c,Item i){return i!=null&&((file(c,i).isFile()&&file(c,i).length()>0)||bundled(c,i));}
    static void download(Context c,Item i,BooleanSupplier stopped)throws Exception{
        if(installed(c,i))return;
        String api="https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2&prop=imageinfo&iiprop=url&iiurlwidth=640&titles="+BookSource.encode("File:"+i.file);
        JSONObject data=new JSONObject(BookSource.get(api,250000,15000));
        JSONObject info=data.getJSONObject("query").getJSONArray("pages").getJSONObject(0).getJSONArray("imageinfo").getJSONObject(0);
        String url=info.optString("thumburl",info.optString("url",""));
        android.net.Uri u=android.net.Uri.parse(url);
        if(!"https".equals(u.getScheme())||!"upload.wikimedia.org".equals(u.getHost()))throw new IOException("Unexpected image host");
        File raw=File.createTempFile("visual-source-",".tmp",c.getCacheDir()),out=File.createTempFile("visual-ready-",".tmp",c.getFilesDir());
        try{
            HttpURLConnection connection=BookSource.open(url,25000);
            try(InputStream in=connection.getInputStream();OutputStream stream=new FileOutputStream(raw)){
                if(!"upload.wikimedia.org".equals(connection.getURL().getHost()))throw new IOException("Unexpected image redirect");
                byte[] buf=new byte[16384];long bytes=0;
                for(int n;(n=in.read(buf))!=-1;){if(stopped.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedIOException();bytes+=n;if(bytes>6000000)throw new IOException("Image exceeds size limit");stream.write(buf,0,n);}
            }finally{connection.disconnect();}
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeFile(raw.getPath(),bounds);
            if(bounds.outWidth<=0||bounds.outHeight<=0||bounds.outWidth>12000||bounds.outHeight>12000)throw new IOException("Unsupported image");
            BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;while(Math.max(bounds.outWidth,bounds.outHeight)/options.inSampleSize>1024)options.inSampleSize*=2;
            Bitmap bitmap=BitmapFactory.decodeFile(raw.getPath(),options);if(bitmap==null)throw new IOException("Invalid image");
            try(FileOutputStream stream=new FileOutputStream(out)){
                if(!bitmap.compress(Bitmap.CompressFormat.JPEG,85,stream))throw new IOException("Image conversion failed");stream.getFD().sync();
            }finally{bitmap.recycle();}
            if(stopped.getAsBoolean())throw new InterruptedIOException();
            Files.move(out.toPath(),file(c,i).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{raw.delete();out.delete();}
    }
    static Bitmap bitmap(Context c,Item i){
        if(i==null)return null;
        // Included, bounded-size images take priority over outdated downloaded copies.
        try(InputStream in=c.getAssets().open(asset(i))){Bitmap image=BitmapFactory.decodeStream(in);if(image!=null)return image;}catch(IOException ignored){}
        if(file(c,i).isFile())return BitmapFactory.decodeFile(file(c,i).getPath());
        return null;
    }
    static Drawable paper(Reader r,boolean sepia){
        Item item=get(Ui.prefs().getString("visualPaper",""));
        if(item==null||!item.paper)return null;
        Bitmap source=bitmap(r,item);if(source==null)return null;
        Bitmap scaled=Bitmap.createScaledBitmap(source,256,256,true);int[] pixels=new int[256*256];scaled.getPixels(pixels,0,256,0,0,256,256);
        for(int i=0;i<pixels.length;i++){
            int value=(Color.red(pixels[i])*3+Color.green(pixels[i])*6+Color.blue(pixels[i]))/10;
            // Limit photo contrast to a small variation around a readable paper color.
            int grain=(value-128)/15;
            pixels[i]=Color.rgb((sepia?239:249)+grain,(sepia?224:244)+grain,(sepia?195:231)+grain);
        }
        if(scaled!=source)scaled.recycle();source.recycle();
        Bitmap tile=Bitmap.createBitmap(pixels,256,256,Bitmap.Config.ARGB_8888);
        BitmapDrawable drawable=new BitmapDrawable(r.getResources(),tile);drawable.setTileModeXY(Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);return drawable;
    }
}
