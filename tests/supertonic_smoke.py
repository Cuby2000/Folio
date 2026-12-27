"""Exercise the included EN/ES character model on desktop without Android."""
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZipFile

import numpy as np
import sherpa_onnx as speech

with TemporaryDirectory() as directory:
    with ZipFile("app/src/main/assets/speech/supertonic3.zip") as pack:
        pack.extractall(directory)
    names = ["duration_predictor.int8.onnx", "text_encoder.int8.onnx",
             "vector_estimator.int8.onnx", "vocoder.int8.onnx", "tts.json",
             "unicode_indexer.bin", "voice.bin"]
    model = speech.OfflineTtsSupertonicModelConfig(
        *(str(Path(directory, name)) for name in names))
    tts = speech.OfflineTts(speech.OfflineTtsConfig(
        model=speech.OfflineTtsModelConfig(supertonic=model, num_threads=2)))
    assert tts.num_speakers >= 10
    for lang, text in [("en", "The storm is coming."), ("es", "Se acerca la tormenta.")]:
        for sid in [0, 1, 5]:
            options = speech.GenerationConfig()
            options.sid = sid
            options.num_steps = 12
            options.extra = {"lang": lang}
            audio = tts.generate(text, options)
            samples = np.asarray(audio.samples)
            assert samples.size > audio.sample_rate / 4
            assert np.isfinite(samples).all() and np.max(np.abs(samples)) > .01
            print(lang, sid, audio.sample_rate, samples.size)
