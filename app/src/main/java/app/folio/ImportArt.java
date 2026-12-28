package app.folio;

import android.content.Context;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.xmlpull.v1.XmlPullParser;

final class ImportArt {
    static void extract(Context c,File file,String id,String ext){
        try{
            Bitmap image;
            if(ext.endsWith(".epub")){
                try(ZipFile z=new ZipFile(file)){image=epub(c,z,id);}
            }else if(ext.endsWith(".pdf")||Documents.hasPdfHeader(file)){
                try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
                    PdfRenderer pdf=new PdfRenderer(fd);PdfRenderer.Page page=pdf.openPage(0)){
                    int h=Math.min(960,Math.max(1,Math.round(600f*page.getHeight()/page.getWidth())));
                    image=Bitmap.createBitmap(600,h,Bitmap.Config.ARGB_8888);image.eraseColor(Color.WHITE);
                    page.render(image,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                }
            }else return;
            if(image!=null)try(OutputStream out=c.openFileOutput("cover-"+id+".jpg",0)){image.compress(Bitmap.CompressFormat.JPEG,90,out);}
        }catch(Exception ignored){ /* Missing optional artwork must never block an import. */ }
    }
    private static Bitmap epub(Context c,ZipFile z,String id)throws Exception{
        XmlPullParser p=Documents.xml(z,"META-INF/container.xml");
        String path=null;
        while(p.next()!=1)if(p.getEventType()==2&&"rootfile".equals(p.getName())){path=p.getAttributeValue(null,"full-path");break;}
        p=Documents.xml(z,path);
        Map<String,String> items=new HashMap<>();
        String cover="cover",title="",author="";
        while(p.next()!=1)if(p.getEventType()==2){
            String tag=p.getName().replaceFirst("^.*:","");
            if(tag.equals("creator")&&author.isEmpty())author=p.nextText().trim();
            if(tag.equals("title")&&title.isEmpty())title=p.nextText().trim();
            if(tag.equals("meta")&&"cover".equals(p.getAttributeValue(null,"name")))cover=p.getAttributeValue(null,"content");
            if(tag.equals("item")){
                String key=p.getAttributeValue(null,"id");items.put(key,p.getAttributeValue(null,"href"));
                if(String.valueOf(p.getAttributeValue(null,"properties")).contains("cover-image"))cover=key;
            }
        }
        if(!title.isEmpty())c.getSharedPreferences("books",0).edit().putString(id,title).apply();
        Ui.prefs().edit().putString("author."+id,author).apply();
        if(items.get(cover)==null)return null;
        String name=new File(new File(path).getParent(),android.net.Uri.decode(items.get(cover))).toPath().normalize().toString();
        ZipEntry entry=z.getEntry(name);if(entry==null||entry.getSize()>16000000)return null;
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
        try(InputStream in=z.getInputStream(entry)){BitmapFactory.decodeStream(in,null,opt);}
        opt.inJustDecodeBounds=false;opt.inSampleSize=Math.max(1,Math.max(opt.outWidth,opt.outHeight)/720);
        try(InputStream in=z.getInputStream(entry)){return BitmapFactory.decodeStream(in,null,opt);}
    }
}
