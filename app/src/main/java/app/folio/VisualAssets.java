package app.folio;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import java.io.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Curated public-domain/CC0 images packaged in the APK. No runtime network requests. */
final class VisualAssets {
    static final class Item {
        final String id,name,file,credit,license;final boolean paper;
        Item(String id,String name,String file,String credit,String license,boolean paper){this.id=id;this.name=name;this.file=file;this.credit=credit;this.license=license;this.paper=paper;}
        String source(){return "https://commons.wikimedia.org/wiki/File:"+android.net.Uri.encode(file.replace(' ','_'));}
    }
    static final Item[] ITEMS={
        new Item("paper","Paper fibers","Texture paper.jpg","Paolo Neo","Public domain",true),
        new Item("vintage","Vintage paper","Old Paper texture.jpg","leonardoai","CC0",true),
        new Item("linen","Woven fabric","Fabric002 4K Color.jpg","ambientCG","CC0",true),
        new Item("marble","Marble","Marble Texture.png","ORIGAMEDIGITAL","CC0",true),
        new Item("wood","Wood grain","Wood Texture Background.jpg","Bango Textures","CC0",true),
        new Item("friends","Library of friends","L Block Still life with books.jpg","L. Block","Public domain",false),
        new Item("openbook","Still life with an open book","Still Life with an Open Book by Jan Vermeulen.jpg","Jan Vermeulen","Public domain",false),
        new Item("library","Library interior","Jan van der Heyden - Still Life with a Book and Other Objects.jpg","Jan van der Heyden","Public domain",false),
        new Item("notman","Still life with books","Still Life with Books MET DP139567.jpg","Attributed to William Notman / The Met","CC0",false)
    };
    static Item get(String id){for(Item i:ITEMS)if(i.id.equals(id))return i;return null;}
    static File file(Context c,Item i){return new File(c.getFilesDir(),"visual-"+i.id+".jpg");}
    static boolean bundled(Context c,Item i){
        if(i==null)return false;
        try(InputStream in=c.getAssets().open("visual/"+i.id+".jpg")){return in.read()!=-1;}catch(IOException ignored){return false;}
    }
    static boolean installed(Context c,Item i){return i!=null&&(bundled(c,i)||(file(c,i).isFile()&&file(c,i).length()>0));}
    // Retained for older queued Worker records. Never fetch images at runtime.
    static void download(Context c,Item i,BooleanSupplier stopped)throws IOException{
        if(!installed(c,i))throw new IOException("Built-in visual missing; update Folio.");
    }
    static Bitmap bitmap(Context c,Item i){
        if(i==null)return null;
        try(InputStream in=c.getAssets().open("visual/"+i.id+".jpg")){
            Bitmap image=BitmapFactory.decodeStream(in);if(image!=null)return image;
        }catch(IOException ignored){}
        // Preserve files installed by previous app versions if a development build lacks assets.
        if(file(c,i).isFile())return BitmapFactory.decodeFile(file(c,i).getPath());
        if("openbook".equals(i.id))try(InputStream in=c.getAssets().open("visual/default-openbook.jpg")){return BitmapFactory.decodeStream(in);}catch(IOException ignored){}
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
