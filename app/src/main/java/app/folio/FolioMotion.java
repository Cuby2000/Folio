package app.folio;
import android.animation.*;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.ProgressBar;

/** Short, interruptible motion; never owns navigation or delays a user's action. */
final class FolioMotion {
    static final PathInterpolator EASE=new PathInterpolator(.2f,.8f,.2f,1f);
    static boolean enabled(){return ValueAnimator.areAnimatorsEnabled()&&!Ui.prefs().getBoolean("reduceMotion",false);}
    static void enter(View v,float x,float y){
        if(v==null)return;
        v.animate().cancel();v.animate().setStartDelay(0);
        if(!enabled()){v.setTranslationX(0);v.setTranslationY(0);v.setAlpha(1);return;}
        v.setAlpha(.72f);v.setTranslationX(x);v.setTranslationY(y);
        v.animate().alpha(1).translationX(0).translationY(0).setDuration(260).setInterpolator(EASE).start();
    }
    static void reveal(ViewGroup group,int first,int limit){
        if(!enabled()||!group.isShown())return;
        float distance=8*group.getResources().getDisplayMetrics().density;
        for(int i=first;i<Math.min(group.getChildCount(),first+limit);i++){
            View v=group.getChildAt(i);v.animate().cancel();v.setAlpha(.65f);v.setTranslationY(distance);
            v.animate().alpha(1).translationY(0).setStartDelay(Math.min(90,(i-first)*22L)).setDuration(220).setInterpolator(EASE).start();
        }
    }
    static void cover(View v){
        if(v==null)return;v.animate().cancel();v.animate().setStartDelay(0);
        if(!enabled()){v.setAlpha(1);v.setScaleX(1);v.setScaleY(1);return;}
        v.setAlpha(.45f);v.setScaleX(.975f);v.setScaleY(.975f);
        v.animate().alpha(1).scaleX(1).scaleY(1).setDuration(280).setInterpolator(EASE).start();
    }
    static void progress(ProgressBar bar,int value){
        int next=Math.max(0,Math.min(bar.getMax(),value));
        if(next==bar.getProgress())return;
        bar.setProgress(next,enabled()&&bar.isShown()&&next>=bar.getProgress());
    }
    static void panel(ViewGroup root){
        if(!enabled()||!root.isLaidOut())return;
        android.transition.TransitionManager.endTransitions(root);
        android.transition.AutoTransition t=new android.transition.AutoTransition();
        t.setOrdering(android.transition.TransitionSet.ORDERING_TOGETHER);
        t.setDuration(220);t.setInterpolator(EASE);
        android.transition.TransitionManager.beginDelayedTransition(root,t);
    }
}
