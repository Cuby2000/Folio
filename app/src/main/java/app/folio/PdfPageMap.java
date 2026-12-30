package app.folio;

import android.content.Context;
import java.io.*;
import java.util.Arrays;

/** Maps narration positions to numbered pages in the unmodified PDF. */
final class PdfPageMap {
    static final PdfPageMap EMPTY=new PdfPageMap(0,new int[0]);
    final int total;
    private final int[] starts;

    private PdfPageMap(int total,int[] starts){this.total=total;this.starts=starts;}

    int first(int page){
        if(page<1||page>total||starts[page-1]==Integer.MAX_VALUE)return -1;
        if(page<total&&starts[page-1]==starts[page])return -1;
        return starts[page-1];
    }
    int after(int page,int count){return page>=total?count:Math.min(count,starts[page]);}

    int at(int sentence){
        int low=0,high=starts.length;
        while(low<high){
            int mid=(low+high)>>>1;
            if(starts[mid]>=0&&starts[mid]<=sentence)low=mid+1;
            else high=mid;
        }
        return Math.max(1,low);
    }

    static final class Builder {
        int[] starts;
        int next,processed,readable;
        boolean partial;
        java.util.List<PdfScanIndex.Heading> headings=java.util.Collections.emptyList();
        int reviewPage=-1;
        void reset(int total){
            starts=total>0&&total<=250_000?new int[total]:null;
            if(starts!=null)Arrays.fill(starts,-1);
            next=processed=readable=0;partial=false;
            headings=java.util.Collections.emptyList();reviewPage=-1;
        }
        void add(int page,String text){
            processed=Math.max(processed,page);
            if(starts==null||text==null||text.trim().isEmpty())return;
            starts[page-1]=next;
            readable++;
            next+=Passages.split(Documents.normalizePdf(text)).size();
        }
        void finishPartial(String note){partial=true;next+=Passages.split(note).size();}
        void save(Context c,String id){
            if(starts==null)return;
            c.getSharedPreferences("state",0).edit().putString("pdfCoverage."+id,
                processed+":"+starts.length+":"+readable+":"+partial).apply();
            if(reviewPage>=0)c.getSharedPreferences("state",0).edit().putInt("pdfReview."+id,reviewPage).apply();
            PdfScanIndex.save(c,id,headings);
            if(next==0)return;
            // Empty pages share the next readable page's start. Upper-bound lookup
            // therefore advances past blank pages only when their successor starts.
            int following=-1;
            for(int i=starts.length-1;i>=0;i--){
                if(starts[i]<0)starts[i]=following;
                else following=starts[i];
            }
            try(DataOutputStream out=new DataOutputStream(c.openFileOutput("pdfpages-"+id,0))){
                out.writeInt(next);
                for(int start:starts)out.writeInt(start);
            }catch(IOException ignored){c.deleteFile("pdfpages-"+id);}
        }
    }

    static PdfPageMap load(Context c,String id,int sentences){
        File file=new File(c.getFilesDir(),"pdfpages-"+id);
        long length=file.length();
        if(length<8||length>1_000_004||length%4!=0)return EMPTY;
        int[] starts=new int[(int)(length/4)-1];
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))){
            if(in.readInt()!=sentences)return EMPTY;
            int previous=0;
            for(int i=0;i<starts.length;i++){
                int start=in.readInt();
                if(start==-1)start=Integer.MAX_VALUE;
                if(start<previous)return EMPTY;
                starts[i]=start;
                previous=start;
            }
            return new PdfPageMap(starts.length,starts);
        }catch(IOException e){return EMPTY;}
    }
}
