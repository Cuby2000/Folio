package app.folio;
import java.util.*;

public final class LibraryArrangementTest {
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args){
        check(LibraryArrangement.resolve(null,true).equals("shelf"),"Old bookshelf setting not migrated");
        check(LibraryArrangement.resolve(null,false).equals("list"),"Existing list changed unexpectedly");
        for(String layout:LibraryArrangement.VALUES)check(LibraryArrangement.resolve(layout,true).equals(layout),"Stored layout ignored");
        check(LibraryArrangement.resolve("not-a-layout",false).equals("list"),"Unknown layout unsafe");
        for(int widthDp=200;widthDp<=1200;widthDp+=5)for(float scale:new float[]{1f,1.25f,1.5f,2f}){
            for(float density:new float[]{1f,2f,3f,3.5f}){
                int width=Math.round((widthDp-14)*density),gap=Math.round(2*density);
                int cols=LibraryArrangement.shelfColumns(width/density,scale);int[] seeds=new int[cols];for(int i=0;i<cols;i++)seeds[i]=37*i+widthDp;
                int[] sizes=LibraryArrangement.spineWidths(width,gap,cols,seeds);
                check(cols>=1&&cols<=8,"Unexpected shelf columns");
                check(Arrays.stream(sizes).allMatch(v->v>0),"Invalid spine width");
                check(Arrays.stream(sizes).sum()+gap*(cols-1)==width,"Spines overflow or waste row");
                check(Arrays.equals(sizes,LibraryArrangement.spineWidths(width,gap,cols,seeds)),"Spine geometry not stable");
                int grid=LibraryArrangement.gridColumns(width/density,scale),cell=LibraryArrangement.itemWidth(width,gap,grid);
                check(grid>=1&&grid<=6&&grid*cell+(grid-1)*gap<=width,"Grid overflows screen");
            }
        }
        check(LibraryArrangement.shelfColumns(360,1)>LibraryArrangement.shelfColumns(360,2),"Accessibility font scale ignored");
        System.out.println("Library layout migration, three controls, deterministic widths, no spill, accessibility sizing passed");
    }
}
