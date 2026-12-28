package app.folio;
import android.graphics.*;
import android.widget.*;
import android.view.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Provider-supplied thumbnails, bounded disk cache, generated fallback. */
final class CoverArt {
    private static final ThreadPoolExecutor pool=new ThreadPoolExecutor(3,3,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(120),new ThreadPoolExecutor.DiscardPolicy());
    static View view(Reader r,String key,String url){
        FrameLayout frame=new FrameLayout(r);
        for(String id:new String[]{"1661","23","4507"}){
            if(url!=null&&url.endsWith("/pg"+id+".cover.medium.jpg")){
                try(InputStream in=r.getAssets().open("books/"+id+".jpg")){
                    ImageView v=new ImageView(r);v.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    v.setImageBitmap(BitmapFactory.decodeStream(in));frame.addView(v,-1,-1);return frame;
                }catch(IOException ignored){}
            }
        }
        frame.addView(new Artwork(r,key),new FrameLayout.LayoutParams(-1,-1));
        if(url==null||url.isEmpty()||!url.matches("https://(?:www\\.gutenberg\\.org|archive\\.org|covers\\.openlibrary\\.org)/[^\\s]+"))return frame;
        File dir=new File(r.getCacheDir(),"book-covers");File file=new File(dir,UUID.nameUUIDFromBytes(url.getBytes(java.nio.charset.StandardCharsets.UTF_8))+".jpg");
        pool.execute(()->{
            Bitmap image=null;
            try{
                if(file.isFile())image=BitmapFactory.decodeFile(file.getPath());
                if(image==null){
                    HttpURLConnection c=BookSource.open(url,7000);
                    try(InputStream in=c.getInputStream();ByteArrayOutputStream data=new ByteArrayOutputStream()){
                        byte[] buf=new byte[8192];for(int n;(n=in.read(buf))!=-1;){if(data.size()+n>1200000)throw new IOException("Cover too large");data.write(buf,0,n);}
                        byte[] bytes=data.toByteArray();BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);
                        if(opt.outWidth<20||opt.outHeight<20||opt.outWidth>10000||opt.outHeight>10000)throw new IOException("No thumbnail");
                        opt.inSampleSize=Math.max(1,Integer.highestOneBit(Math.max(opt.outWidth,opt.outHeight)/400));opt.inJustDecodeBounds=false;image=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);
                    }finally{c.disconnect();}
                    if(image!=null)save(dir,file,image);
                }
            }catch(Exception ignored){}
            final Bitmap loaded=image;if(loaded!=null)r.runOnUiThread(()->{if(r.isDestroyed())return;ImageView v=new ImageView(r);v.setImageBitmap(loaded);v.setScaleType(ImageView.ScaleType.CENTER_CROP);frame.removeAllViews();frame.addView(v,new FrameLayout.LayoutParams(-1,-1));});
        });
        return frame;
    }
    static synchronized void save(File dir,File file,Bitmap image)throws IOException{
        dir.mkdirs();try(OutputStream out=new FileOutputStream(file)){image.compress(Bitmap.CompressFormat.JPEG,82,out);}
        File[] list=dir.listFiles();if(list!=null&&list.length>180){Arrays.sort(list,Comparator.comparingLong(File::lastModified));for(int i=0;i<list.length-180;i++)list[i].delete();}
    }
    static String author(String id){return Ui.prefs().getString("author."+id,Ui.prefs().getString("author."+Ui.prefs().getString("family."+id,id),""));}
    static View saved(Reader r,String id){
        String root=Ui.prefs().getString("family."+id,id);
        File own=new File(r.getFilesDir(),"cover-"+id+".jpg");
        File local=own.isFile()?own:new File(r.getFilesDir(),"cover-"+root+".jpg");
        if(local.isFile()){
            ImageView v=new ImageView(r);v.setScaleType(ImageView.ScaleType.CENTER_CROP);
            pool.execute(()->{Bitmap b=BitmapFactory.decodeFile(local.getPath());v.post(()->v.setImageBitmap(b));});
            return v;
        }
        return view(r,root,Ui.prefs().getString("cover."+id,Ui.prefs().getString("cover."+root,"")));
    }
}
