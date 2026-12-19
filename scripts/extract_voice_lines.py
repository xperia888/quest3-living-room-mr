#!/usr/bin/env python3
"""
文件位置：scripts/extract_voice_lines.py
作用：从太阳系的 Kotlin 源码里找出所有可能被朗读的中英文句子，写成录音清单
     app/src/main/assets/voice/lines.tsv（每行：语言 \t 编号 \t 文字）。
规则：一个含中文的字符串常量 = 中文句子；紧跟在它后面的不含中文的字符串常量 = 对应的英文句子。
     带 $ 变量的字符串（每次内容不同）不录。编号 = SHA-1("语言|文字") 的前 12 位（和 Narrator.key 一样）。
用法：python3 scripts/extract_voice_lines.py
"""
import hashlib, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "app/src/main/java/io/github/xperia888/livingroom")
OUT = os.path.join(ROOT, "app/src/main/assets/voice/lines.tsv")
CJK = re.compile(r"[\u4e00-\u9fff]")
# 只是界面上的字（名牌、按钮、提示框），不会被朗读的文件
SKIP_FILES = {"Textures.kt", "SceneKit.kt"}


def literals(src):
    """返回 [(文字, 是否带变量)]，跳过注释和字符常量"""
    out, i, n = [], 0, len(src)
    while i < n:
        c = src[i]
        if src.startswith("//", i):
            j = src.find("\n", i)
            i = n if j < 0 else j
        elif src.startswith("/*", i):
            j = src.find("*/", i + 2)
            i = n if j < 0 else j + 2
        elif src.startswith('"""', i):
            j = src.find('"""', i + 3)
            out.append((src[i + 3:j], True))
            i = j + 3
        elif c == "'":
            j = i + 1
            while j < n and src[j] != "'":
                j += 2 if src[j] == "\\" else 1
            i = j + 1
        elif c == '"':
            i, text, dyn = read_string(src, i + 1)
            out.append((text, dyn))
        else:
            i += 1
    return out


def read_string(src, i):
    buf, dyn, n = [], False, len(src)
    esc = {"n": "\n", "t": "\t", '"': '"', "\\": "\\", "$": "$", "'": "'"}
    while i < n:
        c = src[i]
        if c == "\\":
            buf.append(esc.get(src[i + 1], src[i + 1]))
            i += 2
        elif c == '"':
            return i + 1, "".join(buf), dyn
        elif c == "$" and i + 1 < n and (src[i + 1] == "{" or src[i + 1].isalpha() or src[i + 1] == "_"):
            dyn = True
            if src[i + 1] == "{":
                depth, i = 1, i + 2
                while i < n and depth:
                    if src[i] == '"':
                        i, _, _ = read_string(src, i + 1)
                        continue
                    depth += {"{": 1, "}": -1}.get(src[i], 0)
                    i += 1
            else:
                i += 1
        else:
            buf.append(c)
            i += 1
    return i, "".join(buf), dyn


def key(lang, text):
    return hashlib.sha1(f"{lang}|{text}".encode("utf-8")).hexdigest()[:12]


def main():
    zh, en = set(), set()
    for name in sorted(os.listdir(SRC)):
        if not name.endswith(".kt") or name in SKIP_FILES:
            continue
        lits = literals(open(os.path.join(SRC, name), encoding="utf-8").read())
        for k, (text, dyn) in enumerate(lits):
            if dyn or not CJK.search(text):
                continue
            zh.add(text.strip() and text)
            if k + 1 < len(lits):
                nxt, ndyn = lits[k + 1]
                if not ndyn and not CJK.search(nxt) and re.search(r"[A-Za-z]{2}", nxt):
                    en.add(nxt)
    rows = sorted([("zh", key("zh", t), t) for t in zh if t.strip()] + [("en", key("en", t), t) for t in en])
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8", newline="\n") as f:
        for lang, k, t in rows:
            f.write(f"{lang}\t{k}\t{t.replace(chr(9), ' ').replace(chr(10), ' ')}\n")
    print(f"zh={len([r for r in rows if r[0]=='zh'])} en={len([r for r in rows if r[0]=='en'])} -> {OUT}")


if __name__ == "__main__":
    main()
