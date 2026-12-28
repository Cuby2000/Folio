package app.folio;
public final class QwenBufferTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        long rate=QwenBuffer.RATE;
        check(!QwenBuffer.start(3*rate,1,false,false));
        check(QwenBuffer.start(8*rate,1,false,false));
        check(QwenBuffer.start(3*rate,3,false,false));
        check(QwenBuffer.start(3*rate,12,false,false));
        check(QwenBuffer.start(rate,1,true,false));
        check(QwenBuffer.start(rate,1,false,true));
        check(QwenBuffer.canProduce(100*rate,20));
        check(!QwenBuffer.canProduce(180*rate,20));
        check(!QwenBuffer.canProduce(rate,48));
        System.out.println("Qwen buffer policy passed");
    }
}
