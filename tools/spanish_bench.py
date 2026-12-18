"""Run from repo root after tools/voices.py with the smoke test dependencies."""
import json, resource, time, zipfile, sys
from pathlib import Path
import numpy as np
import soundfile as sf
import sherpa_onnx as s

out=Path('build/listening')
out.mkdir(parents=True,exist_ok=True)
texts=['La puerta está abierta.', '¿Quién llamó a Lucía?', 'Dímelo otra vez.', '¡Por fin hemos llegado!', 'Se fue sin despedirse.', 'No sé… quizás mañana.', 'Cierra las ventanas.', 'Oí pasos en el ático.', 'El médico me llamó.', 'Quiero que te quedes.', 'Aún hay tiempo.', '¿Qué acabas de decir?']
for pack in sys.argv[1:] or ['supertonic3','pocket-es']:
    fp=pack=='fp32'
    folder=out/('supertonic3' if fp else pack)
    if not fp:
        with zipfile.ZipFile('app/src/main/assets/speech/'+pack+'.zip') as z:
            z.extractall(folder)
    def path(name):return str(folder/name)
    pocket=pack=='pocket-es'
    if pocket:
        ref,hz=sf.read(path('lola.wav'),dtype='float32')
        config=dict(pocket=s.OfflineTtsPocketModelConfig(lm_flow=path('lm_flow.int8.onnx'),
            lm_main=path('lm_main.int8.onnx'),encoder=path('encoder.onnx'),decoder=path('decoder.onnx'),
            text_conditioner=path('text_conditioner.onnx'),vocab_json=path('vocab.json'),token_scores_json=path('token_scores.json')))
    else:
        config=dict(supertonic=s.OfflineTtsSupertonicModelConfig(
            **{k:(str(out/'fp32'/(k+'.onnx')) if fp else path(k+'.int8.onnx')) for k in ['duration_predictor','text_encoder','vector_estimator','vocoder']},
            tts_json=path('tts.json'),unicode_indexer=path('unicode_indexer.bin'),voice_style=path('voice.bin')))
    tts=s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(num_threads=2,**config)))
    for sid in ([0] if pocket else [0] if fp else [0,1,6,8]):
        for steps in ([5,10] if pocket else [6,12] if fp else [4,6,8,12,16]):
            for i,text in enumerate(texts):
                name=f'{pack}-{sid}-{steps}-{i}'
                g=s.GenerationConfig()
                g.sid=sid
                g.num_steps=steps
                if pocket:
                    g.reference_audio=ref
                    g.reference_sample_rate=hz
                    g.extra={'temperature':'0.7','chunk_size':'15'}
                else:g.extra={'seed':'401','lang':'es','max_len':'360','silence_duration':'0.18'}
                start=time.monotonic()
                audio=tts.generate(text,g)
                elapsed=time.monotonic()-start
                x=np.array(audio.samples,dtype=np.float32)
                assert x.size and np.isfinite(x).all() and abs(x).max()>.005
                sf.write(out/(name+'.wav'),x,audio.sample_rate,subtype='FLOAT')
                row=dict(name=name,text=text,seconds=len(x)/audio.sample_rate,elapsed=elapsed,
                         rss_kib=resource.getrusage(resource.RUSAGE_SELF).ru_maxrss,peak=float(abs(x).max()))
                print(json.dumps(row),flush=True)
