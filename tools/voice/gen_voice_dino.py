#!/usr/bin/env python3
"""
文件位置：tools/voice/gen_voice_dino.py（由太阳系的 scripts/gen_voice_kokoro.py 改来，给恐龙博物馆用）
作用：用开源的 Kokoro-82M 神经网络语音（Apache-2.0 授权，通过 sherpa-onnx 离线运行）
     把录音清单 dino/src/main/assets/voice/lines.tsv 录成自然的中英文语音，
     存为 dino/src/main/assets/voice/<zh|en>/<编号>.ogg。
准备（只需一次）：
  1. pip install sherpa-onnx soundfile numpy espeakng-loader phonemizer-fork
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

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
TSV = os.path.join(ROOT, "dino", "src", "main", "assets", "voice", "lines.tsv")
OUT = os.path.join(ROOT, "dino", "src", "main", "assets", "voice")


# ---------------------------------------------------------------- 文字整理
# Kokoro 的英文发音靠词典：词典里没有的词（比如 Horizons、数字 2006）会被直接跳过，听起来"不完整"。
# 所以先把数字、符号改写成单词，再用 espeak 给词典里没有的词补上发音。

ONES = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split()
TENS = "_ _ twenty thirty forty fifty sixty seventy eighty ninety".split()


def num_words(n):
    if n < 20:
        return ONES[n]
    if n < 100:
        return TENS[n // 10] + ("-" + ONES[n % 10] if n % 10 else "")
    if n < 1000:
        return ONES[n // 100] + " hundred" + (" " + num_words(n % 100) if n % 100 else "")
    for div, name in ((10**9, "billion"), (10**6, "million"), (1000, "thousand")):
        if n >= div:
            return num_words(n // div) + " " + name + (" " + num_words(n % div) if n % div else "")
    return str(n)


def year_words(n):
    if 2000 <= n < 2010:
        return "two thousand" + (" " + ONES[n % 10] if n % 10 else "")
    return num_words(n // 100) + " " + (num_words(n % 100) if n % 100 >= 10 else ("oh " + ONES[n % 100] if n % 100 else "hundred"))


def normalize_en(t):
    import re
    t = t.replace("−", "minus ").replace("°C", " degrees Celsius").replace("km/h", " kilometers per hour")
    t = re.sub(r"(\d)\s*km\b", r"\1 kilometers", t)
    t = re.sub(r"(\d)\s*cm\b", r"\1 centimeters", t)
    t = re.sub(r"(\d)\s*kg\b", r"\1 kilograms", t)
    t = re.sub(r"\b1\s*m\b", "one meter", t)
    t = re.sub(r"(\d)\s*m\b", r"\1 meters", t)
    t = t.replace("～", " to ").replace("–", ", ")
    t = t.replace("°", " degrees").replace("×", " times").replace("%", " percent").replace("¼", " one quarter")
    t = t.replace("·", ",").replace("=", " equals ").replace("——", ", ").replace("—", ", ")
    t = t.replace("“", "").replace("”", "").replace('"', "").replace("(", ", ").replace(")", ",")
    t = re.sub(r"\bAU\b", "A U", t)
    t = re.sub(r"(\d),(\d{3})", r"\1\2", t)
    t = re.sub(r"(\d)([a-z])\b", r"\1 \2", t)
    t = re.sub(r"\b(1[5-9]\d\d|20\d\d)\b", lambda m: year_words(int(m.group(1))), t)
    t = re.sub(r"(\d+)\.(\d+)", lambda m: num_words(int(m.group(1))) + " point " + " ".join(ONES[int(c)] for c in m.group(2)), t)
    t = re.sub(r"\d+", lambda m: num_words(int(m.group(0))), t)
    t = re.sub(r"(?<=[A-Za-z])-(?=[A-Za-z])", " ", t)
    t = re.sub(r"\s+,", ",", t)
    return re.sub(r"\s+", " ", t).strip(" ,")


def normalize_zh(t):
    t = t.replace("“", "").replace("”", "").replace("「", "").replace("」", "").replace("（", "，").replace("）", "，")
    t = t.replace("−", "零下").replace("°C", "摄氏度").replace("km/h", "千米每小时").replace("km", "千米").replace("×", "乘")
    t = t.replace("～", "到").replace("~", "到")
    t = t.replace("°", "度").replace("%", "").replace("AU", "天文单位").replace("¼", "四分之一")
    t = t.replace("·", "，").replace("=", "等于").replace("——", "，").replace("—", "，")
    import re
    t = re.sub(r"(\d),(\d{3})", r"\1\2", t)
    return t


# espeak 的 IPA → Kokoro（misaki）用的音标
E2M = [("ʔn̩", "ʔn"), ("aɪ", "I"), ("aʊ", "W"), ("eɪ", "A"), ("oʊ", "O"), ("əʊ", "O"), ("ɔɪ", "Y"), ("tʃ", "ʧ"), ("dʒ", "ʤ"),
       ("ɚ", "əɹ"), ("ɝ", "ɜɹ"), ("r", "ɹ"), ("ɐ", "ə"), ("ː", ""), ("ɾ", "T"), ("ʔ", "t"), ("ᵻ", "ɪ"), ("ɬ", "l"), ("x", "k"), ("ç", "k"), ("e", "A")]


def augment_lexicon(base_lexicons, texts, tokens_file, out_path):
    """给英文词典补上缺的词；返回新的词典路径（失败就返回原词典）"""
    import re
    known = set()
    for lp in base_lexicons:
        with open(lp, encoding="utf-8") as f:
            for line in f:
                w = line.split(" ", 1)[0]
                if w:
                    known.add(w.lower())
    valid = set()
    with open(tokens_file, encoding="utf-8") as f:
        for line in f:
            if line.strip():
                valid.add(line.split()[0] if not line.startswith(" ") else " ")
    words = set()
    for t in texts:
        for w in re.findall(r"[A-Za-z']+", t):
            if w.lower() not in known:
                words.add(w.lower())
    if not words:
        return None
    try:
        import espeakng_loader
        from phonemizer.backend.espeak.wrapper import EspeakWrapper
        EspeakWrapper.set_library(espeakng_loader.get_library_path())
        EspeakWrapper.set_data_path(espeakng_loader.get_data_path())
        from phonemizer import phonemize
    except Exception as e:
        print(f"（没有 espeak，{len(words)} 个词典外的英文词可能读不出来：pip install espeakng-loader phonemizer-fork）{e}")
        return None
    ws = sorted(words)
    ipa = phonemize(ws, language="en-us", backend="espeak", with_stress=True, preserve_punctuation=False, strip=True)
    added = 0
    with open(out_path, "w", encoding="utf-8") as f:
        for w, p in zip(ws, ipa):
            for a, b in E2M:
                p = p.replace(a, b)
            toks = [c for c in p.replace(" ", "") if c in valid]
            if toks:
                f.write(w + " " + " ".join(toks) + "\n")
                added += 1
    print(f"英文词典补了 {added} 个词：{', '.join(ws[:30])}{' ...' if len(ws) > 30 else ''}")
    return out_path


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
    rows = []
    with open(TSV, encoding="utf-8") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t", 2)
            if len(parts) == 3 and (a.lang == "all" or parts[0] == a.lang):
                rows.append(parts)
    en_lex = os.path.join(d, "lexicon-us-en.txt")
    zh_lex = os.path.join(d, "lexicon-zh.txt")
    # 中文句子里也会夹英文（TRAPPIST-1 之类），所以中英文的英文词都要补
    os.makedirs(os.path.join(ROOT, "tools"), exist_ok=True)
    extra = augment_lexicon(
        [en_lex], [normalize_en(t) if l == "en" else t for l, _, t in rows], os.path.join(d, "tokens.txt"),
        os.path.join(ROOT, "tools", "lexicon-extra-en.txt"),
    )
    lex = ",".join(p for p in [en_lex, extra, zh_lex] if p and os.path.exists(p))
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
            spoken = normalize_zh(text) if lang == "zh" else normalize_en(text)
            audio = tts.generate(spoken, sid=sid, speed=a.speed)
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
