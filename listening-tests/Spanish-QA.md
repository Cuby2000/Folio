# Folio Spanish narration preview

Tested source revision [145759e](https://github.com/Cuby2000/Folio/commit/145759ebe7a5fc2253b44764e9ac0e75687dc7aa). These are desktop model and signal checks, with no native-listener ratings or Android hardware benchmarks. No human-equivalence claim is supported.

## Listening guide

- Dialogo.wav contains the whole 22-part Spanish lighthouse scene. The default interactive Spanish example uses these PCM samples. Change the text to test live generation. Selecting Lola for Mara, turning on the previous delivery, or choosing different expression or cleanup settings also switches to live synthesis.
- Fecha-anterior.wav and Fecha.wav compare the same Supertonic F1 speaker on “¡QUÉ ALEGRÍA VOLVER A VERTE! La Dra. Muñoz llegó el 12/03/2025.” The earlier sample uses 4a537fb processing and Sherpa 2.0.1. The new sample uses the current Java processors and Sherpa 1.13.8. Both use seed 401 for neural synthesis. The older pitch effect contains random variation. These are model renders, not phone recordings.
- Quijote.wav is a passage from chapter one. Compare with [LibriVox, Don Quijote, chapter one](https://archive.org/download/donquijote_2507_librivox/donquijote_001_cervantes_64kb.mp3#t=85,110), from 1 min 25 s to 1 min 50 s. The spoken passage begins “Frisaba la edad de nuestro hidalgo” and ends “de este caso escriben”. The reference excerpt also includes some quiet time at the edges.

## Measurements

| Sample | Seconds | Peak dBFS | Clipped samples | Whisper small word error rate |
| --- | ---: | ---: | ---: | ---: |
| LibriVox reference | 25.00 | −7.6 | 0 | 0/51 |
| Folio Quijote | 19.29 | −6.5 | 0 | 2/51 (3.9%) |
| Folio dialogue | 44.48 | −3.8 | 0 | 4/106 (3.8%) |
| Earlier date | 5.89 | −3.0 | 0 | — |
| Current date | 6.08 | −8.8 | 0 | — |

Whisper small ran with Spanish forced and beam size 3. The comparison lowercases words, strips punctuation and maps 50 to cincuenta. The passage reference was transcribed from the human clip with the same recognizer. The dialogue reference is the generated script. These scores reflect recognizer behavior as well as speech. The two literary mismatches were recia/resia and Quezada/quesada. The dialogue differences include Ja, ja/Jaja, rio/rió and echo/hecho. Some of these are homophones. Whisper transcribed the old date as 12-03-2025 and the new date as 12 de marzo de 2025. A further exploratory run on the earlier model with a different rate misread the month. These few samples cannot establish general superiority.

Praat pitch tracking at 10 ms intervals (75–430 Hz) gave a voiced 10th-to-90th percentile range of 7.0 semitones for LibriVox and 7.6 for Folio. Folio's longest quiet interval was 440 ms versus 1,870 ms in the reference, using 10 ms windows below the 95th percentile RMS by 30 dB. Folio reads faster and gives less space to pauses. Comparable pitch spans do not imply equivalent acting.

Mara's soft line measured −25.8 dBFS RMS and her excited line −22.8. Esteban's soft line measured −25.0 and ordinary line −23.1. The same voice ID is retained per character. Expression and attribution use local rules. Vocal effects such as whispering and laughing are approximations. Experimental literal laugh and sigh tags added stray syllables and were excluded. Automated tests cannot rule out metallic sounds or buzzing.

## Runtime and limitations

The probe used the bundled Supertonic 3 int8 checkpoint with six steps, four inference threads, 44.1 kHz output and default Java audio processing. The Linux x86-64 host has a two-CPU quota. Peak process RSS reached 341 MiB. Synthesis time divided by raw audio duration was 0.84 and 0.65 for the two long passages and a median 1.64 for the 22 short demo parts. Values above 1 mean generation fell behind real time. Times vary with host load. The embedded scene avoids live generation overhead. The app can queue up to three future clips, but edited passages and books may still stall. Saved audio is available for slower devices.

A separate cold process spent 3.60 seconds initializing Supertonic and 6.46 seconds generating the opening 7.52 seconds of raw audio. This measures time until PCM is available, excluding model unpacking and Android audio output.

The Pocket Spanish comparison process reached about 1.1 GiB peak RSS after testing other voices. Regional Piper tests used es_ES-mls_10246-low and es_MX-ald-medium. On the date sentence the Mexican output was recognized more accurately than the low-quality European voice, with llegó recognized as llevó. These were single probes of individual voices, not a comparison of dialects. Both worked with Sherpa 1.13.8. Version 2.0.1 had returned no speech on the European pack because the phoneme frontend was missing.

Run tests/narration_probe.py after preparing the checked model assets to repeat the main probe. Device battery drain, Android latency, audio routing, complete on-device navigation and human opinions are unmeasured. The preview uses separate storage from original Folio. Do not uninstall a previous version containing important data to force an update.
