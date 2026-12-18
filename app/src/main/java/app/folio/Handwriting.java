package app.folio;

import android.app.Dialog;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import com.google.mlkit.vision.digitalink.recognition.*;
import com.google.mlkit.common.model.*;
import java.util.*;
import java.util.function.Consumer;
import static app.folio.Reader.*;

final class Handwriting extends FolioScreen {
    final Reader r;
    final Consumer<String> insert;
    Pad pad;
    EditText recognized;
    TextView status,recognize;
    Spinner language;
    List<String> tags;
    boolean working;
    Handwriting(Reader r,Consumer<String> insert){super(r);this.r=r;this.insert=insert;}
    static DigitalInkRecognitionModel model(String tag)throws Exception{
        DigitalInkRecognitionModelIdentifier id=DigitalInkRecognitionModelIdentifier.fromLanguageTag(tag);
        if(id==null)throw new IllegalArgumentException("Language unavailable");
        return DigitalInkRecognitionModel.builder(id).build();
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);setCanceledOnTouchOutside(false);
        LinearLayout root=r.box(true);root.setBackgroundColor(PAPER);r.pad(root,18,12);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left+r.dp(18),i.top+r.dp(12),i.right+r.dp(18),i.bottom+r.dp(12));return in;
        });
        ScrollView scroll=new ScrollView(r);scroll.setFillViewport(true);scroll.addView(root,-1,-2);setContentView(scroll);
        LinearLayout head=r.box(false);root.addView(head,-1,-2);
        r.flex(head,r.label(tr("Handwrite a note","Escribir a mano","Scrie de mână","Écrire à la main"),24,INK,true));
        head.addView(r.actionButton(tr("Back","Volver","Înapoi","Retour"),this::confirmClose,false));
        tags=Languages.handwriting();language=new Spinner(r);language.setAdapter(new ArrayAdapter<>(r,android.R.layout.simple_spinner_dropdown_item,Languages.labels(tags)));
        language.setSelection(0);root.addView(language,-1,r.dp(54));
        root.addView(r.actionButton(tr("Download handwriting model","Descargar modelo de escritura","Descarcă modelul de scriere","Télécharger le modèle manuscrit"),()->{DownloadWork.handwriting(r,tags.get(language.getSelectedItemPosition()));r.downloads();},false),-1,-2);
        TextView tip=r.label(tr("Write a short line with your finger or pen. Convert it, check the text, then add it to your note.","Escribe una línea con el dedo o lápiz. Convierte, revisa y añade el texto.","Scrie un rând, convertește și verifică textul.","Écrivez une ligne, convertissez et vérifiez le texte."),16,MUTED,false);
        r.pad(tip,0,8);root.addView(tip,-1,-2);
        pad=new Pad(r);root.addView(pad,-1,r.dp(180));
        LinearLayout actions=r.box(false);root.addView(actions,-1,-2);
        r.flex(actions,r.actionButton(tr("Undo","Deshacer","Anulează","Annuler"),()->{if(!working)pad.undo();},false));
        r.flex(actions,r.actionButton(tr("Clear ink","Borrar trazos","Șterge","Effacer"),()->{if(!working)pad.clear();},false));
        recognize=r.actionButton(tr("Convert to text","Convertir a texto","Transformă în text","Convertir en texte"),this::convert,true);root.addView(recognize,-1,-2);
        status=r.label("",15,MUTED,false);r.pad(status,0,8);root.addView(status,-1,-2);
        recognized=Controls.input(r);recognized.setSingleLine(false);recognized.setMinLines(3);
        recognized.setHint(tr("Recognized text — correct any mistakes","Texto reconocido — corrige los errores","Text recunoscut — corectează greșelile","Texte reconnu — corrigez les erreurs"));root.addView(recognized,-1,-2);
        root.addView(r.actionButton(tr("Add text to note","Añadir a la nota","Adaugă la notiță","Ajouter à la note"),()->{
            if(working)return;String text=recognized.getText().toString().trim();if(text.isEmpty())return;
            insert.accept(text);super.dismiss();
        },true),-1,-2);
    }
    void confirmClose(){
        if(working||!pad.strokes.isEmpty()||recognized.length()>0){
            new FolioSheet.Builder(r).setMessage(tr("Discard handwriting not added to the note?","¿Descartar la escritura no añadida?","Renunți la textul neadăugat?","Abandonner le texte non ajouté ?"))
                .setPositiveButton(tr("Discard","Descartar","Renunță","Abandonner"),(d,i)->dismiss()).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
        }else dismiss();
    }
    @Override public void onBackPressed(){confirmClose();}
    void convert(){
        if(working||pad.strokes.isEmpty())return;
        working=true;recognize.setEnabled(false);pad.setEnabled(false);
        status.setText(tr("Preparing handwriting model…","Preparando modelo…","Se pregătește modelul…","Préparation du modèle…"));
        final Ink ink=pad.ink();
        try{
            DigitalInkRecognitionModel model=model(tags.get(language.getSelectedItemPosition()));
            RemoteModelManager.getInstance().isModelDownloaded(model).addOnSuccessListener(downloaded->{
                if(!isShowing())return;
                if(!downloaded){finish();status.setText(tr("Download this handwriting language first.","Descarga primero este idioma.","Descarcă mai întâi această limbă.","Téléchargez cette langue d’abord."));return;}
                if(!isShowing())return;
                DigitalInkRecognizer client=DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).build());
                status.setText(tr("Recognizing…","Reconociendo…","Se recunoaște…","Reconnaissance…"));
                client.recognize(ink).addOnCompleteListener(t->{
                    client.close();if(!isShowing())return;
                    finish();
                    if(t.isSuccessful()&&!t.getResult().getCandidates().isEmpty()){
                        recognized.setText(t.getResult().getCandidates().get(0).getText());
                        status.setText(tr("Check the result before saving.","Revisa el resultado antes de guardar.","Verifică rezultatul.","Vérifiez le résultat."));
                    }else error();
                });
            }).addOnFailureListener(e->{if(isShowing()){finish();error();}});
        }catch(Exception e){finish();error();}
    }
    void finish(){working=false;recognize.setEnabled(true);pad.setEnabled(true);}
    void error(){status.setText(tr("Could not recognize. Check the first model download or try a clearer line.","No se pudo reconocer. Comprueba la descarga o escribe más claro.","Nu s-a recunoscut. Verifică descărcarea.","Échec. Vérifiez le téléchargement ou écrivez plus clairement."));}
    static final class Pad extends View{
        final ArrayList<ArrayList<Ink.Point>> strokes=new ArrayList<>();
        final ArrayList<Path> paths=new ArrayList<>();
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        ArrayList<Ink.Point> current;Path path;
        Pad(Reader r){super(r);setBackground(r.round(Color.WHITE,14));paint.setColor(INK);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(r.dp(3));paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);}
        void undo(){if(!strokes.isEmpty()){strokes.remove(strokes.size()-1);paths.remove(paths.size()-1);invalidate();}}
        void clear(){strokes.clear();paths.clear();current=null;path=null;invalidate();}
        Ink ink(){Ink.Builder out=Ink.builder();for(ArrayList<Ink.Point> points:strokes){Ink.Stroke.Builder stroke=Ink.Stroke.builder();for(Ink.Point p:points)stroke.addPoint(p);out.addStroke(stroke.build());}return out.build();}
        @Override protected void onDraw(Canvas c){super.onDraw(c);for(Path p:paths)c.drawPath(p,paint);if(path!=null)c.drawPath(path,paint);}
        @Override public boolean onTouchEvent(android.view.MotionEvent e){
            if(!isEnabled())return false;
            float x=e.getX(),y=e.getY();long time=e.getEventTime();
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:getParent().requestDisallowInterceptTouchEvent(true);current=new ArrayList<>();path=new Path();path.moveTo(x,y);current.add(Ink.Point.create(x,y,time));break;
                case MotionEvent.ACTION_MOVE:if(current!=null){for(int i=0;i<e.getHistorySize();i++){float hx=e.getHistoricalX(i),hy=e.getHistoricalY(i);current.add(Ink.Point.create(hx,hy,e.getHistoricalEventTime(i)));path.lineTo(hx,hy);}current.add(Ink.Point.create(x,y,time));path.lineTo(x,y);}break;
                case MotionEvent.ACTION_UP:if(current!=null){current.add(Ink.Point.create(x,y,time));path.lineTo(x,y);strokes.add(current);paths.add(path);current=null;path=null;}getParent().requestDisallowInterceptTouchEvent(false);performClick();break;
                case MotionEvent.ACTION_CANCEL:current=null;path=null;getParent().requestDisallowInterceptTouchEvent(false);break;
            }
            invalidate();return true;
        }
        @Override public boolean performClick(){super.performClick();return true;}
    }
}
