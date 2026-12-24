# Card audio

`app/src/main/assets/voice/model/<id>.ogg` is the voice model, `voice/people/<id>.ogg` a real person saying the same card.

Run these from an empty work folder. Each one resumes: cards that already have a clip in the app are skipped.

1. Build the voice into `hk/`: download `Qwen/Qwen3-TTS-12Hz-1.7B-Base` and `jmtl/hk-cantonese-cc0-qwen3-tts` from Hugging Face,
   then `python <adapter>/scripts/apply_adapter.py --base <base> --adapter <adapter> --out hk`.
2. `generate.py 1 32 2000` writes `gen/<id>-1.wav` (needs `qwen-tts`, about two seconds a card on four cores).
3. `check.py c-gen1.json gen/*-1.wav` compares what a speech recogniser hears with the card (needs `sherpa-onnx`, `ToJyutping`, and
   `model.int8.onnx` and `tokens.txt` of `csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17` in `asr/`).
4. `pick.py -w` writes the best clips to the app and the poor ones to `redo.txt`.
5. `trim.py` rescues clips that say the card and then babble on, as take 7. Check those too.
6. `generate.py 2 32 2000 redo.txt`, check into `c-gen2.json`, pick again.

`people.py real` finds recordings of real people whose caption is a card's text and names them `yt~<id>~<n>.mp3` or `cv~<id>~<n>.mp3`.
Check them into `c-real.json`, and run
`pitch.py pitch.json real2/*.mp3` so that `pick.py` can leave out sped-up voices. They come from `ming030890/youtube_caption_yue` and `JackyHoCL/common_voice_22_yue`.

`pick.py` ranks takes by what the recogniser heard, which says nothing about tones. For cards reported from the app, listen, then
generate a new take with the next number and pick again, or delete the clip to fall back to the phone's voice.
Check the finished files too: encoding once cut the first consonants off.
