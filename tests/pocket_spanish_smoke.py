"""Generate the same Pocket Spanish sample used by the Android voice picker."""
from pathlib import Path
import tempfile
import zipfile
import numpy as np
import sherpa_onnx
import soundfile as sf

with tempfile.TemporaryDirectory() as tmp:
    root=Path(tmp)
    with zipfile.ZipFile("app/src/main/assets/speech/pocket-es.zip") as z:
        z.extractall(root)
    def path(name):
        return str(root/name)
    model=sherpa_onnx.OfflineTtsPocketModelConfig(
        lm_flow=path("lm_flow.int8.onnx"),lm_main=path("lm_main.int8.onnx"),
        encoder=path("encoder.onnx"),decoder=path("decoder.onnx"),
        text_conditioner=path("text_conditioner.onnx"),
        vocab_json=path("vocab.json"),token_scores_json=path("token_scores.json"))
    cfg=sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(
        pocket=model,num_threads=4,provider="cpu"))
    assert cfg.validate()
    tts=sherpa_onnx.OfflineTts(cfg)
    ref,sr=sf.read(path("lola.wav"),dtype="float32")
    if ref.ndim>1:ref=ref[:,0]
    assert ref.size>0
    g=sherpa_onnx.GenerationConfig()
    g.reference_audio=ref
    g.reference_sample_rate=sr
    g.num_steps=5
    g.extra={"temperature":"0.7","chunk_size":"15"}
    text="La noche era tranquila. De pronto, oyó un ruido. ¿Estás ahí? ¡Qué alegría volver a verte! Al fin, sonrió y cerró los ojos."
    audio=tts.generate(text,g)
    samples=np.asarray(audio.samples)
    assert samples.size>audio.sample_rate*2 and samples.size<audio.sample_rate*60
    assert np.isfinite(samples).all() and np.max(np.abs(samples))>.01
    sf.write("Lola-Spanish-Sample.wav",samples,audio.sample_rate,subtype="PCM_16")
    print("Generated real Spanish model audio:",len(samples)/audio.sample_rate,"seconds")
