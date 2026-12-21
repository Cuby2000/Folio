package app.folio;

import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;

/** The same global sound controls in the library and the model demo. */
final class VoiceSoundControls {
    static void add(Reader r,Narrator n,LinearLayout parent,Runnable stop,Runnable changed){
        LinearLayout row=r.box(false);parent.addView(row,-1,-2);
        TextView smooth=r.chip("",()->{}),expression=r.chip("",()->{});
        Runnable label=()->{
            int style=n.neural.smoothing(null);
            smooth.setText("Voice smoothing\n"+VoiceSmooth.label(VoiceStyle.smooth(style)));
            expression.setText("Voice expression\n"+VoiceExpression.label(VoiceStyle.expression(style)));
        };label.run();
        smooth.setOnClickListener(v->{stop.run();
            new FolioSheet.Builder(r).setTitle("Voice smoothing · all models")
                .setSingleChoiceItems(new String[]{"Off\nOriginal sound","Light\nA little softer","Balanced\nReduce metallic edges","Strong\nWarmer, may sound less crisp"},VoiceStyle.smooth(n.neural.smoothing(null)),(dialog,which)->{
                    n.prefs.edit().putInt(VoiceStyle.SMOOTH,which).apply();label.run();changed.run();
                }).setNegativeButton("Cancel",null).show();
        });
        expression.setOnClickListener(v->{stop.run();
            new FolioSheet.Builder(r).setTitle("Voice expression · all models")
                .setSingleChoiceItems(new String[]{"Off\nOriginal model delivery","Gentle\nSubtle natural contours","Expressive\nMore varied delivery"},VoiceStyle.expression(n.neural.smoothing(null)),(dialog,which)->{
                    n.prefs.edit().putInt(VoiceStyle.EXPRESSION,which).apply();label.run();changed.run();
                }).setNegativeButton("Cancel",null).show();
        });
        for(TextView t:new TextView[]{smooth,expression}){t.setSingleLine(false);t.setMaxLines(2);r.pad(t,5,7);}
        r.flex(row,smooth);row.addView(new Space(r),r.dp(6),1);r.flex(row,expression);
    }
}
