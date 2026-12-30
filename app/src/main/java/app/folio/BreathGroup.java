package app.folio;

import java.util.List;

/** Only join neighboring prose when a pause can safely recover the original indices. */
final class BreathGroup {
    static boolean eligible(String a,String b){
        return a.length()>=22&&b.length()>=22&&a.length()+b.length()<185&&a.endsWith(".")
            &&b.endsWith(".")&&!Chapters.heading(a)&&!Chapters.heading(b)
            &&!(a+b).matches(".*[«»“”\"—?!…:;].*");
    }
    static int boundary(short[] pcm,int rate,String a,String b){
        int frame=rate/100; // 10 ms
        int peak=0;
        for(short v:pcm)peak=Math.max(peak,Math.abs((int)v));
        if(peak<1000||frame<1)return -1;
        double expected=a.length()/(double)(a.length()+b.length());
        int quiet=0,found=-1;
        for(int i=0;i+frame<=pcm.length;i+=frame){
            double energy=0;
            for(int j=i;j<i+frame;j++)energy+=(double)pcm[j]*pcm[j];
            if(energy/frame<peak*(double)peak*.000025){quiet+=frame;continue;}
            if(quiet>=rate/8){
                int mid=i-quiet/2;
                double fraction=mid/(double)pcm.length;
                if(fraction>.16&&fraction<.84&&Math.abs(fraction-expected)<.105){
                    if(found>=0)return -1;
                    found=mid;
                }
            }
            quiet=0;
        }
        return found;
    }
    static Recording.Clip narrate(Neural engine,Recording rec,List<String> lines,int i,int voice,
                                  float speed,int style,long ticket,Runnable warning)throws java.io.IOException{
        String a=lines.get(i),scene=Cast.scene(lines,i,"","Narrator");
        if(rec.bibleAudio())return a.isEmpty()?Recording.bibleSilence():
            Recording.bibleRate(engine.render(a,voice,speed,style,scene));
        if(PremiumVoice.studio(voice)&&i+1<lines.size()&&!rec.hasPart(i+1)){
            String b=lines.get(i+1);
            if(eligible(a,b)&&VoiceExpression.delivery(a,scene)==VoiceExpression.Mood.NARRATIVE
                    &&VoiceExpression.delivery(b,Cast.scene(lines,i+1,"","Narrator"))==VoiceExpression.Mood.NARRATIVE){
                Recording.Clip pair=engine.render(a+" "+b,voice,speed,style,scene);
                int cut=boundary(pair.pcm,pair.rate,a,b);
                if(cut>0){
                    try{
                        rec.saveLive(i+1,new Recording.Clip(java.util.Arrays.copyOfRange(pair.pcm,cut,pair.pcm.length),pair.rate),ticket);
                        return new Recording.Clip(java.util.Arrays.copyOf(pair.pcm,cut),pair.rate);
                    }catch(java.io.IOException e){warning.run();}
                }
            }
        }
        return engine.render(a,voice,speed,style,scene);
    }
}
