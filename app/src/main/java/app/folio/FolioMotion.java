package app.folio;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.animation.PathInterpolator;
final class FolioMotion {
    static boolean enabled(){return ValueAnimator.areAnimatorsEnabled()&&!Ui.prefs().getBoolean("reduceMotion",false);}
    static void enter(View v,float x,float y){
        if(v==null)return;
        v.animate().cancel();
        if(!enabled()){v.setTranslationX(0);v.setTranslationY(0);v.setAlpha(1);return;}
        v.setAlpha(.88f);v.setTranslationX(x);v.setTranslationY(y);
        v.animate().alpha(1).translationX(0).translationY(0).setDuration(230)
            .setInterpolator(new PathInterpolator(.2f,.75f,.25f,1f)).start();
    }
}