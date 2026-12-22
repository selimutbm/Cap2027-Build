"""Generate reserved DNS names and a short silent audio resource before Gradle."""
from pathlib import Path
import wave, hashlib
assets=Path('protection/src/main/assets')
assets.mkdir(parents=True,exist_ok=True)
lines=['2000-01-01']
for name in 'ads tracking gambling malware phishing porn'.split():
    payload=f'{name}.example\n'.encode()
    (assets/name).write_bytes(payload)
    lines.append(f'{name} 1 {len(payload)} 0 {hashlib.sha256(payload).hexdigest()} https://example.invalid/{name}')
(assets/'feeds.txt').write_text('\n'.join(lines)+'\n')
raw=Path('app/src/main/res/raw')
raw.mkdir(parents=True,exist_ok=True)
with wave.open(str(raw/'rest_bells.wav'),'wb') as sound:
    sound.setparams((1,2,8000,0,'NONE',''))
    sound.writeframes(bytes(800))
