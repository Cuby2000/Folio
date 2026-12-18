package app.folio;

public final class VoiceSmoothTest {
    static void check(boolean v,String s){if(!v)throw new AssertionError(s);}
    static float[] tone(int rate,double hz){
        float[] a=new float[rate];
        for(int i=0;i<a.length;i++)a[i]=(float)(.2*Math.sin(2*Math.PI*hz*i/rate));
        return a;
    }
    static double rms(float[] a){
        double e=0;int start=a.length/4,end=3*a.length/4;
        for(int i=start;i<end;i++){check(Float.isFinite(a[i]),"finite output");e+=a[i]*a[i];}
        return Math.sqrt(e/(end-start));
    }
    public static void main(String[] args){
        for(int rate:new int[]{16000,24000,44100}){
            float[] low=tone(rate,300),high=tone(rate,6500);
            check(VoiceSmooth.process(low,rate,0)==low,"off is identity");
            double body=rms(VoiceSmooth.process(low,rate,3))/rms(low);
            check(body>.98&&body<1.02,"preserve voice body");
            double a=rms(VoiceSmooth.process(high,rate,1));
            double b=rms(VoiceSmooth.process(high,rate,2));
            double c=rms(VoiceSmooth.process(high,rate,3));
            check(a>b&&b>c&&c>rms(high)*.35&&c<rms(high)*.9,"bounded progressive smoothing");
            float[] silent=VoiceSmooth.process(new float[rate],rate,3);
            check(rms(silent)==0,"silence remains silence");
            check(silent.length==rate,"duration retained");
        }
        check(VoiceSmooth.fromRecording("Narrator"+VoiceSmooth.suffix(1),3)==1,"recorded setting preserved");
        System.out.println("Voice smoothing signal tests passed");
    }
}
