package app.folio;

/** Limits PCM ahead of playback without starting on a single slow Qwen clip. */
final class QwenBuffer {
    static final int RATE=24000;
    static boolean start(long frames,int clips,boolean complete,boolean failed){
        return frames>=30L*RATE||clips>=12||complete||failed;
    }
    static boolean canProduce(long frames,int clips){
        return frames<180L*RATE&&clips<48;
    }
}
