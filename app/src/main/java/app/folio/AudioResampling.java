package app.folio;

/** Integer-position, mono PCM interpolation with a duration-preserving frame count. */
final class AudioResampling {
    static int frames(int count,int from,int to){
        if(count<0||from<=0||to<=0)throw new IllegalArgumentException();
        long result=((long)count*to+from-1)/from;
        if(result>Integer.MAX_VALUE)throw new IllegalArgumentException("Audio too long");
        return (int)result;
    }
    static short sample(short[] pcm,int index,int from,int to){
        if(index<0||from<=0||to<=0||pcm.length==0)return 0;
        long numerator=(long)index*from;
        long first=numerator/to;
        if(first>=pcm.length)return 0;
        int a=(int)first,b=Math.min(a+1,pcm.length-1);
        long fraction=numerator%to;
        return (short)(pcm[a]+((long)(pcm[b]-pcm[a])*fraction)/to);
    }
}
