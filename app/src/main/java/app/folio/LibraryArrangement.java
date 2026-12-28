package app.folio;

/** Stable layout preferences and responsive geometry shared by Home and My Library. */
final class LibraryArrangement {
    static final String GRID="grid",SHELF="shelf",LIST="list";
    static final String[] VALUES={GRID,SHELF,LIST};
    static final String[] LABELS={"Grid","Bookshelf","List"};
    static String resolve(String stored,boolean legacyShelf){
        for(String value:VALUES)if(value.equals(stored))return value;
        return legacyShelf?SHELF:LIST;
    }
    static int index(String value){for(int i=0;i<VALUES.length;i++)if(VALUES[i].equals(value))return i;return 2;}
    static int shelfColumns(float widthDp,float fontScale){return columns(widthDp,Math.max(55,58*fontScale),8);}
    static int gridColumns(float widthDp,float fontScale){return columns(widthDp,Math.max(102,105*fontScale),6);}
    private static int columns(float widthDp,float minimum,int maximum){
        return Math.max(1,Math.min(maximum,(int)(Math.max(0,widthDp)/minimum)));
    }
    /** Vary spine widths slightly while fitting a whole row exactly; missing slots stay empty. */
    static int[] spineWidths(int width,int gap,int columns,int[] seeds){
        columns=Math.max(1,columns);int total=Math.max(columns,width-Math.max(0,gap)*(columns-1));int[] weights=new int[columns],out=new int[columns];
        int sum=0,allocated=0;for(int i=0;i<columns;i++){weights[i]=90+Math.floorMod(i<seeds.length?seeds[i]:i*17,21);sum+=weights[i];}
        for(int i=0;i<columns;i++){out[i]=1+(int)((long)(total-columns)*weights[i]/sum);allocated+=out[i];}
        for(int i=0;allocated<total;i=(i+1)%columns){out[i]++;allocated++;}
        return out;
    }
    static int itemWidth(int width,int gap,int columns){
        return Math.max(1,(Math.max(0,width)-Math.max(0,gap)*(Math.max(1,columns)-1))/Math.max(1,columns));
    }
}
