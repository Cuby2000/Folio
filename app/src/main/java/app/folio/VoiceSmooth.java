package app.folio;

/** Offline, bounded split-band smoothing. No pitch or time modification.
 * Forward/backward filter avoids phase shifts. Only attenuates the high
 * residual; the low/mid speech signal is preserved. */
final class VoiceSmooth {
    private VoiceSmooth(){}
    static int clamp(int level){return Math.max(0,Math.min(3,level));}
    static String label(int level){return new String[]{"Off","Light","Balanced","Strong"}[clamp(level)];}
    static String suffix(int level){return " · Smooth v1 "+label(level);}
    static int fromRecording(String name,int fallback){
        for(int i=0;i<4;i++)if(name.endsWith(suffix(i))||name.contains(suffix(i)+" · Expression v1 "))return i;
        return clamp(fallback);
    }
    static float[] process(float[] in,int rate,int level){
        level=clamp(level);
        if(level==0||in.length<8||rate<8000)return in;
        float[] low=in.clone();
        double cutoff=Math.min(4200.0,rate*.30);
        double alpha=1-Math.exp(-2*Math.PI*cutoff/rate);
        double state=low[0];
        for(int i=0;i<low.length;i++){state+=alpha*(low[i]-state);low[i]=(float)state;}
        state=low[low.length-1];
        for(int i=low.length-1;i>=0;i--){state+=alpha*(low[i]-state);low[i]=(float)state;}
        float[] out=new float[in.length];
        double detector=1-Math.exp(-1.0/(rate*.018));
        double attack=1-Math.exp(-1.0/(rate*.006));
        double release=1-Math.exp(-1.0/(rate*.085));
        double hp=0,lp=0,atten=0;
        double staticCut=new double[]{0,.08,.15,.23}[level];
        double dynamicCut=new double[]{0,.12,.24,.34}[level];
        for(int i=0;i<in.length;i++){
            double body=low[i],high=in[i]-body;
            hp+=detector*(high*high-hp);
            lp+=detector*(body*body-lp);
            // Only strong, high-frequency-dominant energy triggers extra reduction.
            double ratio=hp/(hp+lp+1e-8);
            double excess=Math.max(0,Math.min(1,(ratio-.20)/.55));
            double audible=Math.max(0,Math.min(1,(Math.sqrt(hp)-.003)/.018));
            double target=dynamicCut*excess*audible;
            atten+=(target>atten?attack:release)*(target-atten);
            out[i]=(float)(body+high*(1-staticCut-atten));
        }
        return out;
    }
}
