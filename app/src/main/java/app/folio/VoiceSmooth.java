package app.folio;

/** Offline, bounded split-band smoothing. No pitch or time modification.
 * Forward/backward filter avoids phase shifts. Only attenuates the high
 * residual; the low/mid speech signal is preserved. */
final class VoiceSmooth {
    private VoiceSmooth(){}
    static int clamp(int level){return Math.max(0,Math.min(3,level));}
    static String label(int level){return new String[]{"Off","Light","Balanced","Strong"}[clamp(level)];}
    static String suffix(int level){return " · Smooth v2 "+label(level);}
    static int fromRecording(String name,int fallback){
        for(int i=0;i<4;i++)if(name.contains(suffix(i)))return i;
        return clamp(fallback);
    }
    static float[] process(float[] in,int rate,int level){
        level=clamp(level);
        if(level==0||in.length<8||rate<8000)return in;
        // Estimate the noise floor from quiet 20 ms frames. Limit attenuation
        // to low-energy regions; never hard-gate voiced speech.
        int frame=Math.max(1,rate/50), frames=(in.length+frame-1)/frame;
        double[] rms=new double[frames];
        for(int f=0;f<frames;f++){
            int start=f*frame,end=Math.min(in.length,start+frame);
            double sum=0;for(int i=start;i<end;i++)sum+=(double)in[i]*in[i];
            rms[f]=Math.sqrt(sum/(end-start));
        }
        double[] sorted=rms.clone();java.util.Arrays.sort(sorted);
        double floor=sorted[frames/10], loud=sorted[(frames-1)*9/10];
        boolean reliable=frames>=10&&floor>1e-6&&floor<loud*.12;
        double gate=1;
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
        double reduction=new double[]{0,.35,.55,.72}[level];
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
            double targetGate=1;
            if(reliable){
                double relative=Math.max(0,Math.min(1,(rms[i/frame]-floor*1.15)/(floor*3.5)));
                targetGate=1-reduction*(1-relative);
            }
            gate+=(targetGate>gate?attack:release)*(targetGate-gate);
            out[i]=(float)((body+high*(1-staticCut-atten))*gate);
        }
        return out;
    }
}
