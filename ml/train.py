"""
GattoDex cat recognizer — trained & exported in GitHub Actions.

1. Load MobileCLIP (a compact image/text model) via open_clip.
2. Build a classifier head for EVERY dex entry from text prompts (zero-shot), plus
   "not a cat" classes (dog / person / other animal / object).
3. Fine-tune that head on real labeled photos (Oxford-IIIT Pets: 12 cat breeds + dogs),
   regularised toward the text weights so the other ~100 entries stay intact.
4. Bake preprocessing + encoder + head into ONE TFLite model:
      input  float32 [1, S, S, 3]  raw RGB 0..255
      output float32 [1, C]        class probabilities (order = labels.txt)
5. Verify the TFLite model matches PyTorch and write an accuracy report.
"""
import argparse
import json
import os
import random
import shutil
import sys
import time

import numpy as np
import torch
import torch.nn as nn
import torch.nn.functional as F

sys.path.insert(0, os.path.dirname(__file__))
from catalog import DOMESTIC, WILD, NEGATIVES  # noqa: E402

torch.manual_seed(0)
random.seed(0)
np.random.seed(0)
torch.set_num_threads(os.cpu_count() or 4)

PETS_TO_ID = {
    "abyssinian": "abyssinian", "bengal": "bengal", "birman": "birman", "bombay": "bombay",
    "british_shorthair": "british_shorthair", "egyptian_mau": "egyptian_mau",
    "maine_coon": "maine_coon", "persian": "persian", "ragdoll": "ragdoll",
    "russian_blue": "russian_blue", "siamese": "siamese", "sphynx": "sphynx",
}


def log(*a):
    print(f"[{time.strftime('%H:%M:%S')}]", *a, flush=True)


# ----------------------------------------------------------------------------- classes
def build_classes():
    classes = []  # (id, [prompts])
    for eid, name, desc, _ in DOMESTIC:
        p = [f"a photo of a {name}.", f"a photo of {desc}.", f"a close-up photo of {desc}.",
             f"a low quality phone photo of {desc}."]
        if not name.lower().endswith("cat"):
            p.append(f"a photo of a {name}, a type of cat.")
        classes.append((eid, p))
    for eid, name, desc, _ in WILD:
        classes.append((eid, [f"a photo of a {name}, a type of wild cat.", f"a wildlife photo of {desc}.",
                              f"a zoo photo of {desc}.", f"a photo of {desc}."]))
    for nid, things in NEGATIVES.items():
        classes.append((nid, [f"a photo of {t}." for t in things]))
    return classes


@torch.no_grad()
def text_weights(model, tokenizer, classes):
    rows = []
    for _, prompts in classes:
        e = model.encode_text(tokenizer(prompts))
        e = F.normalize(e, dim=-1).mean(0)
        rows.append(F.normalize(e, dim=-1))
    return torch.stack(rows)  # [C, D]


# ----------------------------------------------------------------------------- data
def load_pets(limit_dogs):
    """Returns {'train': [(PIL, target_id)], 'test': [...]} or None."""
    try:
        from datasets import load_dataset
        ds = load_dataset("timm/oxford-iiit-pet")
    except Exception as e:  # noqa: BLE001
        log("!! could not load Oxford pets, zero-shot only:", repr(e)[:300])
        return None
    out = {}
    for split in ("train", "test"):
        d = ds[split]
        log(f"pets {split}: {len(d)} rows, features={list(d.features)}")
        names = d.features["label"].names
        items, dogs = [], []
        for row in d:
            breed = names[row["label"]].lower().replace(" ", "_").replace("-", "_")
            if breed in PETS_TO_ID:
                items.append((row["image"], PETS_TO_ID[breed]))
            else:
                dogs.append((row["image"], "_dog"))
        random.shuffle(dogs)
        items += dogs[:limit_dogs]
        random.shuffle(items)
        out[split] = items
        log(f"  -> {sum(1 for _, t in items if t != '_dog')} cats, {min(len(dogs), limit_dogs)} dogs")
    return out


@torch.no_grad()
def embed(model, preprocess, items, bs=48):
    feats = []
    for i in range(0, len(items), bs):
        batch = torch.stack([preprocess(img.convert("RGB")) for img, _ in items[i:i + bs]])
        feats.append(F.normalize(model.encode_image(batch), dim=-1))
        if (i // bs) % 10 == 0:
            log(f"  embedded {i + len(batch)}/{len(items)}")
    return torch.cat(feats)


# ----------------------------------------------------------------------------- head training
def train_head(W0, X, y, lam, scale, steps=300, lr=2e-3):
    D = torch.zeros_like(W0, requires_grad=True)
    b = torch.zeros(W0.shape[0], requires_grad=True)
    opt = torch.optim.Adam([D, b], lr=lr)
    for _ in range(steps):
        logits = scale * (X @ (W0 + D).t()) + b
        loss = F.cross_entropy(logits, y) + lam * (D.pow(2).sum() + 0.01 * b.pow(2).sum())
        opt.zero_grad()
        loss.backward()
        opt.step()
    return (W0 + D).detach(), b.detach()


def evaluate(W, b, scale, X, y, ids, neg_idx):
    probs = torch.softmax(scale * (X @ W.t()) + b, dim=-1)
    top1 = probs.argmax(-1)
    top3 = probs.topk(3, dim=-1).indices
    is_dog = torch.tensor([ids[i] == "_dog" for i in y.tolist()])
    cat = ~is_dog
    res = {}
    if cat.any():
        res["cat_top1"] = (top1[cat] == y[cat]).float().mean().item()
        res["cat_top3"] = (top3[cat] == y[cat, None]).any(-1).float().mean().item()
        res["cat_called_noncat"] = torch.isin(top1[cat], neg_idx).float().mean().item()
    if is_dog.any():
        res["dog_rejected"] = torch.isin(top1[is_dog], neg_idx).float().mean().item()
    return res


# ----------------------------------------------------------------------------- export
class Exported(nn.Module):
    def __init__(self, visual, W, b, scale, mean, std):
        super().__init__()
        self.visual = visual
        self.register_buffer("W", (W * scale).contiguous())
        self.register_buffer("b", b.contiguous())
        self.register_buffer("mean", torch.tensor(mean).view(1, 3, 1, 1) * 255.0)
        self.register_buffer("inv_std", 1.0 / (torch.tensor(std).view(1, 3, 1, 1) * 255.0))

    def forward(self, x):  # [1, S, S, 3] 0..255
        x = x.permute(0, 3, 1, 2)
        x = (x - self.mean) * self.inv_std
        f = self.visual(x)
        f = f / f.norm(dim=-1, keepdim=True)
        return torch.softmax(f @ self.W.t() + self.b, dim=-1)


def convert_tflite(module, size, out_dir):
    """Exports float TFLite, then int8 variants. Returns {variant: path}."""
    try:
        import litert_torch as lt
    except ImportError:
        import ai_edge_torch as lt
    sample = (torch.rand(1, size, size, 3) * 255.0,)
    float_path = os.path.join(out_dir, "model_float.tflite")
    lt.convert(module.eval(), sample).export(float_path)
    paths = {"float": float_path}
    log(f"float model: {os.path.getsize(float_path) / 1e6:.1f} MB")
    try:
        from ai_edge_quantizer import quantizer, recipe
        for name, rec in (("dynamic_int8", recipe.dynamic_wi8_afp32()),
                          ("weight_int8", recipe.weight_only_wi8_afp32())):
            try:
                q = quantizer.Quantizer(float_path)
                q.load_quantization_recipe(rec)
                p = os.path.join(out_dir, f"model_{name}.tflite")
                q.quantize().export_model(p, overwrite=True)
                paths[name] = p
                log(f"{name} model: {os.path.getsize(p) / 1e6:.1f} MB")
            except Exception as e:  # noqa: BLE001
                log(f"!! {name} quantization failed:", repr(e)[:400])
    except ImportError as e:
        log("!! ai_edge_quantizer unavailable:", e)
    return paths


def tflite_interpreter(path):
    try:
        from ai_edge_litert.interpreter import Interpreter
    except ImportError:
        import tensorflow as tf
        Interpreter = tf.lite.Interpreter
    it = Interpreter(model_path=path)
    it.allocate_tensors()
    return it


def app_style_input(img, size):
    """Exactly what the Android app does: center square crop -> bilinear resize -> raw 0..255."""
    from PIL import Image
    img = img.convert("RGB")
    w, h = img.size
    s = min(w, h)
    img = img.crop(((w - s) // 2, (h - s) // 2, (w - s) // 2 + s, (h - s) // 2 + s))
    img = img.resize((size, size), Image.BILINEAR)
    return np.asarray(img, dtype=np.float32)[None]


# ----------------------------------------------------------------------------- main
def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="dist")
    ap.add_argument("--model", default=os.environ.get("CLIP_MODEL", "MobileCLIP-S1"))
    ap.add_argument("--pretrained", default=os.environ.get("CLIP_PRETRAINED", "datacompdr"))
    ap.add_argument("--dogs", type=int, default=700)
    args = ap.parse_args()
    os.makedirs(args.out, exist_ok=True)

    import open_clip
    log("open_clip", open_clip.__version__, "| MobileCLIP options:",
        [p for p in open_clip.list_pretrained() if "mobileclip" in p[0].lower()])
    model, _, preprocess = open_clip.create_model_and_transforms(args.model, pretrained=args.pretrained)
    tokenizer = open_clip.get_tokenizer(args.model)
    model.eval()
    try:
        from timm.utils.model import reparameterize_model
        model = reparameterize_model(model)
        log("reparameterized model for inference")
    except Exception as e:  # noqa: BLE001
        log("reparameterize skipped:", e)

    norm = [t for t in preprocess.transforms if t.__class__.__name__ == "Normalize"]
    mean = list(norm[0].mean) if norm else [0.0, 0.0, 0.0]
    std = list(norm[0].std) if norm else [1.0, 1.0, 1.0]
    size = model.visual.preprocess_cfg["size"] if hasattr(model.visual, "preprocess_cfg") else None
    if isinstance(size, (list, tuple)):
        size = size[0]
    size = int(size or 256)
    log(f"input size {size}, mean {mean}, std {std}")

    classes = build_classes()
    ids = [c[0] for c in classes]
    neg_idx = torch.tensor([i for i, c in enumerate(ids) if c.startswith("_")])
    log(f"{len(ids)} classes ({len(neg_idx)} non-cat)")
    W0 = text_weights(model, tokenizer, classes)
    scale = model.logit_scale.exp().item()
    b0 = torch.zeros(len(ids))
    log(f"logit scale {scale:.1f}")

    report = {"model": f"{args.model}/{args.pretrained}", "classes": len(ids), "input_size": size}
    W, b = W0, b0
    pets = load_pets(args.dogs)
    if pets:
        idx = {c: i for i, c in enumerate(ids)}
        log("embedding pets train…")
        Xtr = embed(model, preprocess, pets["train"])
        ytr = torch.tensor([idx[t] for _, t in pets["train"]])
        log("embedding pets test…")
        Xte = embed(model, preprocess, pets["test"])
        yte = torch.tensor([idx[t] for _, t in pets["test"]])

        # hold out 20% of train for picking the regularisation strength
        n_val = len(ytr) // 5
        Xv, yv, Xt, yt = Xtr[:n_val], ytr[:n_val], Xtr[n_val:], ytr[n_val:]

        def score(r):
            return 0.8 * r.get("cat_top1", 0) + 0.2 * r.get("dog_rejected", 0)

        zs = evaluate(W0, b0, scale, Xv, yv, ids, neg_idx)
        best = (score(zs), None, W0, b0)
        log("val zero-shot", zs)
        for lam in (3.0, 0.3, 0.03):
            Wl, bl = train_head(W0, Xt, yt, lam, scale)
            r = evaluate(Wl, bl, scale, Xv, yv, ids, neg_idx)
            log(f"val lam={lam}", r)
            if score(r) > best[0]:
                best = (score(r), lam, Wl, bl)
        lam = best[1]
        if lam is not None:  # retrain on all train data with chosen lam
            W, b = train_head(W0, Xtr, ytr, lam, scale)
        report["chosen_lambda"] = lam
        report["test_zero_shot"] = evaluate(W0, b0, scale, Xte, yte, ids, neg_idx)
        report["test_finetuned"] = evaluate(W, b, scale, Xte, yte, ids, neg_idx)
        log("TEST zero-shot", report["test_zero_shot"])
        log("TEST fine-tuned", report["test_finetuned"])

    # ---- export
    W = F.normalize(W, dim=-1)
    module = Exported(model.visual, W, b, scale, mean, std).eval()
    work = os.path.join(args.out, "work")
    os.makedirs(work, exist_ok=True)
    variants = convert_tflite(module, size, work)
    with open(os.path.join(args.out, "labels.txt"), "w") as f:
        f.write("\n".join(ids) + "\n")

    # ---- verify each TFLite variant against PyTorch on real photos (app-style preprocessing)
    sample = (pets["test"][:80] if pets else [])
    ref = []
    with torch.no_grad():
        for img, target in sample:
            x = app_style_input(img, size)
            ref.append((x, int(module(torch.from_numpy(x))[0].argmax()), target))
    checks = {}
    for name, path in variants.items():
        it = tflite_interpreter(path)
        inp, out = it.get_input_details()[0], it.get_output_details()[0]
        agree = correct = 0
        t0 = time.time()
        for x, p_ref, target in ref:
            it.set_tensor(inp["index"], x)
            it.invoke()
            p = int(it.get_tensor(out["index"])[0].argmax())
            agree += int(p == p_ref)
            correct += int(ids[p] == target)
        n = max(len(ref), 1)
        checks[name] = {"mb": round(os.path.getsize(path) / 1e6, 1), "agreement": agree / n,
                        "accuracy": correct / n, "ms": round((time.time() - t0) * 1000 / n)}
        log(f"variant {name}: {checks[name]} input={inp['shape']} {inp['dtype']}")
    report["variants"] = checks
    chosen = next((v for v in ("dynamic_int8", "weight_int8", "float")
                   if v in checks and (checks[v]["agreement"] >= 0.95 or not ref)), "float")
    assert chosen in variants and (not ref or checks[chosen]["agreement"] >= 0.9), "TFLite diverges from PyTorch!"
    shutil.copy(variants[chosen], os.path.join(args.out, "gattodex_model.tflite"))
    report["chosen_variant"] = chosen
    report["model_mb"] = checks.get(chosen, {}).get("mb")
    log("chosen", chosen)

    with open(os.path.join(args.out, "report.json"), "w") as f:
        json.dump(report, f, indent=2)
    log("REPORT", json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
