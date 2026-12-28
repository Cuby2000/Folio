package app.folio;
public final class GenerationCoverageTest {
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    public static void main(String[] args){
        GenerationCoverage c=new GenerationCoverage(new long[]{0,1000,3000,3000,7000,8000},5);
        check(c.readyFrom(0,250)==2750,"continuous audio minus playback offset");
        check(c.readyFrom(2,0)==0,"gap stops playback");
        check(c.readyFrom(3,0)==5000,"saved section after gap");
        check(c.blocks[2]==0&&c.blocks[3]==1,"actual saved positions");
        GenerationCoverage d=new GenerationCoverage(new long[]{0,1000,1000,2000,2000},2);
        check(d.blocks[0]==.5f&&d.blocks[1]==.5f,"partial block coverage");
        System.out.println("Generation coverage tests passed");
    }
}
