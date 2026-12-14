package app.folio;
import android.content.Context;
import java.util.*;
/** Live provider ranking, cached in the same order; offline featured shelf is not a measured ranking. */
final class PopularBooks {
    static OnlineCatalog.Page load(Context c,String language,String cursor)throws Exception{
        try{
            OnlineCatalog.Page p=OnlineCatalog.load(0,"",language,cursor);
            CatalogCache.write(c,-1,"",language,cursor,p);return p;
        }catch(Exception e){
            OnlineCatalog.Page cached=CatalogCache.read(c,-1,"",language,cursor);
            if(cached!=null)return cached;
            if(!cursor.isEmpty())throw e;
            List<BookSource> out=new ArrayList<>();
            List<BookSource> all=CatalogCache.index(c);
            for(BookSource b:BookSource.featured(all))if(language.isEmpty()||Arrays.asList(b.lang.split(",")).contains(language))out.add(b);
            if(out.isEmpty())throw e;
            return new OnlineCatalog.Page(out,"");
        }
    }
}