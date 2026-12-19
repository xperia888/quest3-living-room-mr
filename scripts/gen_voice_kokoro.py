#!/usr/bin/env python3
"""
文件位置：scripts/gen_voice_kokoro.py
作用：用开源的 Kokoro-82M 神经网络语音（Apache-2.0 授权，通过 sherpa-onnx 在电脑上离线运行）
     把录音清单 app/src/main/assets/voice/lines.tsv 录成自然的中英文语音，
     存为 app/src/main/assets/voice/<zh|en>/<编号>.ogg（会删掉同编号的旧 .m4a / .wav 录音）。
准备（只需一次）：
  1. pip install sherpa-onnx soundfile numpy
  2. 下载并解压模型（约 300 MB）：
     https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-multi-lang-v1_0.tar.bz2
     解压到 tools/kokoro-multi-lang-v1_0/（tools/ 不提交到 git）
用法（仓库根目录）：
  python scripts/gen_voice_kokoro.py                # 中英文都录（已有 .ogg 的跳过）
  python scripts/gen_voice_kokoro.py --lang zh --force
  可选：--zh-voice 47（zf_xiaoxiao）--en-voice 3（af_heart）--speed 0.95
声音编号：3 af_heart（英文女声，最自然）、2 af_bella、47 zf_xiaoxiao、45 zf_xiaobei、46 zf_xiaoni、50 zm_yunxi（中文男声）。
"""
import argparse
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TSV = os.path.join(ROOT, "app", "src", "main", "assets", "voice", "lines.tsv")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "voice")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model-dir", default=os.path.join(ROOT, "tools", "kokoro-multi-lang-v1_0"))
    ap.add_argument("--lang", default="all", choices=["all", "zh", "en"])
    ap.add_argument("--zh-voice", type=int, default=47)
    ap.add_argument("--en-voice", type=int, default=3)
    ap.add_argument("--speed", type=float, default=0.95, help="语速，1.0 = 正常；给孩子听稍慢一点")
    ap.add_argument("--force", action="store_true", help="已有 .ogg 也重新录")
    ap.add_argument("--threads", type=int, default=max(1, (os.cpu_count() or 4) - 1))
    a = ap.parse_args()

    import numpy as np
    import sherpa_onnx
    import soundfile as sf

    d = a.model_dir
    if not os.path.exists(os.path.join(d, "model.onnx")):
        sys.exit(f"找不到模型：{d}\\model.onnx（请先下载解压 kokoro-multi-lang-v1_0）")
    lex = ",".join(p for p in [os.path.join(d, "lexicon-us-en.txt"), os.path.join(d, "lexicon-zh.txt")] if os.path.exists(p))
    kokoro = dict(
        model=os.path.join(d, "model.onnx"),
        voices=os.path.join(d, "voices.bin"),
        tokens=os.path.join(d, "tokens.txt"),
        data_dir=os.path.join(d, "espeak-ng-data"),
        lexicon=lex,
    )
    if os.path.isdir(os.path.join(d, "dict")):
        kokoro["dict_dir"] = os.path.join(d, "dict")
    try:
        kcfg = sherpa_onnx.OfflineTtsKokoroModelConfig(**kokoro)
    except TypeError:
        kokoro.pop("dict_dir", None)
        kcfg = sherpa_onnx.OfflineTtsKokoroModelConfig(**kokoro)
    fsts = ",".join(
        os.path.join(d, f) for f in ["date-zh.fst", "number-zh.fst", "phone-zh.fst"] if os.path.exists(os.path.join(d, f))
    )
    cfg = sherpa_onnx.OfflineTtsConfig(
        model=sherpa_onnx.OfflineTtsModelConfig(kokoro=kcfg, num_threads=a.threads),
        rule_fsts=fsts,
        max_num_sentences=1,
    )
    if not cfg.validate():
        sys.exit("模型配置无效，请检查模型文件是否完整")
    tts = sherpa_onnx.OfflineTts(cfg)

    rows = []
    with open(TSV, encoding="utf-8") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t", 2)
            if len(parts) == 3 and (a.lang == "all" or parts[0] == a.lang):
                rows.append(parts)
    done = skipped = failed = 0
    for lang, key, text in rows:
        out_dir = os.path.join(OUT, lang)
        os.makedirs(out_dir, exist_ok=True)
        ogg = os.path.join(out_dir, key + ".ogg")
        if os.path.exists(ogg) and not a.force:
            skipped += 1
            continue
        try:
            sid = a.zh_voice if lang == "zh" else a.en_voice
            audio = tts.generate(text, sid=sid, speed=a.speed)
            samples = np.asarray(audio.samples, dtype=np.float32)
            if samples.size == 0:
                raise RuntimeError("没有生成声音")
            # 前后各留一点点静音，句子连读时不会挤在一起
            pad = np.zeros(int(audio.sample_rate * 0.08), dtype=np.float32)
            samples = np.concatenate([pad, samples, pad])
            peak = float(np.max(np.abs(samples)))
            if peak > 0:
                samples = samples * min(1.0, 0.89 / peak)
            try:
                sf.write(ogg, samples, audio.sample_rate, format="OGG", subtype="VORBIS")
            except Exception:
                wav = os.path.join(out_dir, key + ".wav")
                sf.write(wav, samples, audio.sample_rate, subtype="PCM_16")
                ogg = wav
            for ext in (".m4a", ".wav"):
                old = os.path.join(out_dir, key + ext)
                if old != ogg and os.path.exists(old):
                    os.remove(old)
            done += 1
            if done % 20 == 0:
                print(f"已录 {done} 句...", flush=True)
        except Exception as e:
            failed += 1
            print(f"录音失败 [{lang}] {text}：{e}", flush=True)
    print(f"完成：新录 {done} 句，跳过已有 {skipped} 句，失败 {failed} 句。")


if __name__ == "__main__":
    main()
