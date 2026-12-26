"""CI check: does the speech model hear a synthetic 'hey jarvis'? Reports, never fails the build."""
import json, subprocess, wave
from vosk import KaldiRecognizer, Model

model = Model("app/src/main/assets/model-en-us")
for phrase in ["hey jarvis", "what is the weather today"]:
    subprocess.run(["espeak-ng", "-v", "en-gb", "-s", "140", "-w", "/tmp/a.wav", phrase], check=True)
    subprocess.run(["sox", "/tmp/a.wav", "-r", "16000", "-c", "1", "-b", "16", "/tmp/b.wav", "pad", "0.5", "1"], check=True)
    rec = KaldiRecognizer(model, 16000, '["hey jarvis", "[unk]"]')
    with wave.open("/tmp/b.wav") as w:
        rec.AcceptWaveform(w.readframes(w.getnframes()))
    heard = json.loads(rec.FinalResult())["text"]
    print(f"::notice title=Wake test::said '{phrase}', heard '{heard}'")
