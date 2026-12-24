set -e
R=https://github.com/k2-fsa/sherpa-onnx/releases/download
mkdir -p app/libs app/src/main/assets
curl -fL -o app/libs/sherpa.aar $R/v2.0.4/sherpa-onnx-2.0.4.aar
curl -fL -o app/src/main/assets/speaker.onnx $R/speaker-recongition-models/3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx
curl -fL $R/asr-models/sherpa-onnx-whisper-tiny.en.tar.bz2 | tar xj
for f in encoder decoder; do cp sherpa-onnx-whisper-tiny.en/tiny.en-$f.int8.onnx app/src/main/assets/$f.onnx; done
cp sherpa-onnx-whisper-tiny.en/tiny.en-tokens.txt app/src/main/assets/tokens.txt
rm -rf sherpa-onnx-whisper-tiny.en
