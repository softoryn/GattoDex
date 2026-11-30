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
import re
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
# Every loader returns lists of (image, target_id) where image is a PIL image or a file path.
IMG_EXT = (".jpg", ".jpeg", ".png", ".webp", ".bmp")


def norm(s):
    return re.sub(r"[^a-z]+", "_", str(s).lower()).strip("_")


ALIASES = {}
for _eid, _name, _d, _b in DOMESTIC + WILD:
    ALIASES[norm(_eid)] = _eid
    ALIASES[norm(_name)] = _eid
ALIASES.update({
    "havana": "havana_brown", "oriental_short_hair": "oriental_shorthair", "toyger_tiger_cat": "toyger",
    "norwegian_forest_cat": "norwegian_forest", "african_leopard": "leopard", "lions": "lion",
    "puma": "cougar", "mountain_lion": "cougar", "tigers": "tiger", "cheetahs": "cheetah",
    "sphynx_hairless_cat": "sphynx", "tuxedo": "tuxedo", "calico": "calico", "tortoiseshell": "tortie",
    "tabby": "tabby", "siamese_cat": "siamese", "persian_cat": "persian",
})


def map_label(raw):
    n = norm(raw)
    return ALIASES.get(n) or ALIASES.get(n.rstrip("s")) or ALIASES.get(n.replace("_cat", ""))


def cap_per_class(items, cap):
    random.shuffle(items)
    seen, out = {}, []
    for it in items:
        if seen.get(it[1], 0) < cap:
            seen[it[1]] = seen.get(it[1], 0) + 1
            out.append(it)
    return out


def split_80_20(items):
    by = {}
    for it in items:
        by.setdefault(it[1], []).append(it)
    tr, te = [], []
    for lst in by.values():
        random.shuffle(lst)
        k = max(1, len(lst) // 5)
        te += lst[:k]
        tr += lst[k:]
    return tr, te


def load_pets(limit_dogs):
    from datasets import load_dataset
    ds = load_dataset("timm/oxford-iiit-pet")
    out = {}
    for split in ("train", "test"):
        d = ds[split]
        names = d.features["label"].names
        items, dogs = [], []
        for row in d:
            breed = norm(names[row["label"]])
            if breed in PETS_TO_ID:
                items.append((row["image"], PETS_TO_ID[breed]))
            else:
                dogs.append((row["image"], "_dog"))
        random.shuffle(dogs)
        out[split] = items + dogs[:limit_dogs]
    return out["train"], out["test"]


def load_github_breeds(cap):
    """35-breed cat photo collection on GitHub (train/test folders, possibly zipped)."""
    import subprocess
    import zipfile
    root = "/tmp/gh_cat_breeds"
    if not os.path.isdir(root):
        subprocess.run(["git", "clone", "--depth", "1",
                        "https://github.com/Aml-Hassan-Abd-El-hamid/datasets", root], check=True, timeout=1500)
    for dirpath, _, files in os.walk(root):
        for f in files:
            if f.lower().endswith(".zip"):
                zp = os.path.join(dirpath, f)
                dest = os.path.join(dirpath, f[:-4] + "_unzipped")
                if not os.path.isdir(dest):
                    with zipfile.ZipFile(zp) as z:
                        for m in z.namelist():  # refuse path traversal
                            if m.startswith("/") or ".." in m.split("/"):
                                raise RuntimeError("unsafe zip member " + m)
                        z.extractall(dest)
    train, test, unmapped = [], [], set()
    for dirpath, _, files in os.walk(root):
        if "/.git" in dirpath:
            continue
        imgs = [f for f in files if f.lower().endswith(IMG_EXT)]
        if not imgs:
            continue
        eid = map_label(os.path.basename(dirpath))
        if not eid:
            unmapped.add(os.path.basename(dirpath))
            continue
        parts = [norm(p) for p in dirpath.split(os.sep)]
        bucket = test if any(p in ("test", "testing", "val", "valid", "validation") for p in parts) else train
        bucket += [(os.path.join(dirpath, f), eid) for f in imgs]
    if unmapped:
        log("  github breeds: unmapped folders", sorted(unmapped)[:40])
    if not test:
        train, test = split_80_20(train)
    return cap_per_class(train, cap), cap_per_class(test, max(20, cap // 3))


def load_hf_bigcats(cap):
    """10 big/wild cat species dataset on Hugging Face."""
    from datasets import load_dataset
    try:
        ds = load_dataset("harish03/catbreed", revision="refs/convert/parquet")
    except Exception as e:  # noqa: BLE001
        log("  big cats parquet branch failed:", repr(e)[:200])
        ds = load_dataset("harish03/catbreed")
    items = []
    for split in ds:
        d = ds[split]
        names = d.features["label"].names
        for row in d:
            eid = map_label(names[row["label"]])
            if eid:
                items.append((row["image"], eid))
    tr, te = split_80_20(items)
    return cap_per_class(tr, cap), cap_per_class(te, max(20, cap // 3))


def load_all(args):
    sources = {
        "oxford_pets": lambda: load_pets(args.dogs),
        "github_35_breeds": lambda: load_github_breeds(args.cap),
        "hf_big_cats": lambda: load_hf_bigcats(args.cap),
    }
    data = {}
    for name, fn in sources.items():
        try:
            tr, te = fn()
            data[name] = (tr, te)
            classes = sorted({t for _, t in tr})
            log(f"source {name}: {len(tr)} train / {len(te)} test, {len(classes)} classes: {classes}")
        except Exception as e:  # noqa: BLE001
            log(f"!! source {name} unavailable, skipping:", repr(e)[:300])
    return data


def open_img(x):
    from PIL import Image
    if isinstance(x, str):
        with Image.open(x) as im:
            return im.convert("RGB")
    return x.convert("RGB")


@torch.no_grad()
def embed(model, preprocess, items, bs=48):
    feats, keep = [], []
    for i in range(0, len(items), bs):
        batch, ok = [], []
        for j, (img, _) in enumerate(items[i:i + bs]):
            try:
                batch.append(preprocess(open_img(img)))
                ok.append(i + j)
            except Exception:  # noqa: BLE001  (corrupt image)
                pass
        if batch:
            feats.append(F.normalize(model.encode_image(torch.stack(batch)), dim=-1))
            keep += ok
        if (i // bs) % 20 == 0:
            log(f"  embedded {i + len(batch)}/{len(items)}")
    return torch.cat(feats), keep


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
        # fp16 weights: half the size, practically lossless
        try:
            from ai_edge_quantizer import qtyping
            q = quantizer.Quantizer(float_path)
            cfg = qtyping.OpQuantizationConfig(
                weight_tensor_config=qtyping.TensorQuantizationConfig(num_bits=16, dtype=qtyping.TensorDataType.FLOAT),
                compute_precision=qtyping.ComputePrecision.FLOAT,
                explicit_dequantize=True,
            )
            ops = [qtyping.TFLOperationName.ALL_SUPPORTED]
            try:
                q.update_quantization_recipe(regex=".*", operation_name=ops[0],
                                             algorithm_key=quantizer.AlgorithmName.FLOAT_CASTING, op_config=cfg)
            except Exception as e:  # noqa: BLE001
                log("fp16 ALL_SUPPORTED rejected, using per-op:", repr(e)[:200])
                q = quantizer.Quantizer(float_path)
                for op in ("FULLY_CONNECTED", "CONV_2D", "DEPTHWISE_CONV_2D", "BATCH_MATMUL", "CONV_2D_TRANSPOSE"):
                    if hasattr(qtyping.TFLOperationName, op):
                        try:
                            q.update_quantization_recipe(regex=".*", operation_name=getattr(qtyping.TFLOperationName, op),
                                                         algorithm_key=quantizer.AlgorithmName.FLOAT_CASTING, op_config=cfg)
                        except Exception as e2:  # noqa: BLE001
                            log(f"  fp16 {op} skipped:", repr(e2)[:120])
            p = os.path.join(out_dir, "model_fp16.tflite")
            q.quantize().export_model(p, overwrite=True)
            paths["fp16"] = p
            log(f"fp16 model: {os.path.getsize(p) / 1e6:.1f} MB")
        except Exception as e:  # noqa: BLE001
            log("!! fp16 quantization failed:", repr(e)[:400])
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
    img = open_img(img)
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
    ap.add_argument("--cap", type=int, default=130, help="max training photos per class per source")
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
    data = load_all(args)
    test_sets = {}
    if data:
        idx = {c: i for i, c in enumerate(ids)}
        train_items = [it for tr, _ in data.values() for it in tr]
        log(f"embedding {len(train_items)} training photos…")
        Xtr, keep = embed(model, preprocess, train_items)
        ytr = torch.tensor([idx[train_items[k][1]] for k in keep])
        for name, (_, te) in data.items():
            log(f"embedding {name} test ({len(te)})…")
            Xte, keep_te = embed(model, preprocess, te)
            test_sets[name] = (Xte, torch.tensor([idx[te[k][1]] for k in keep_te]), [te[k] for k in keep_te])
        report["trained_classes"] = sorted({ids[i] for i in ytr.tolist() if not ids[i].startswith("_")})
        report["train_photos"] = len(ytr)
        log(f"{len(report['trained_classes'])} dex entries have real training photos")

        perm = torch.randperm(len(ytr))
        Xtr, ytr = Xtr[perm], ytr[perm]
        n_val = len(ytr) // 5
        Xv, yv, Xt, yt = Xtr[:n_val], ytr[:n_val], Xtr[n_val:], ytr[n_val:]

        def score(r):
            return 0.8 * r.get("cat_top1", 0) + 0.2 * r.get("dog_rejected", 0)

        zs = evaluate(W0, b0, scale, Xv, yv, ids, neg_idx)
        best = (score(zs), None)
        log("val zero-shot", zs)
        for lam in (3.0, 0.3, 0.1, 0.03):
            Wl, bl = train_head(W0, Xt, yt, lam, scale)
            r = evaluate(Wl, bl, scale, Xv, yv, ids, neg_idx)
            log(f"val lam={lam}", r)
            if score(r) > best[0]:
                best = (score(r), lam)
        lam = best[1]
        if lam is not None:
            W, b = train_head(W0, Xtr, ytr, lam, scale)
        report["chosen_lambda"] = lam
        report["test"] = {}
        for name, (Xte, yte, _) in test_sets.items():
            zs_r = evaluate(W0, b0, scale, Xte, yte, ids, neg_idx)
            ft_r = evaluate(W, b, scale, Xte, yte, ids, neg_idx)
            report["test"][name] = {"zero_shot": zs_r, "fine_tuned": ft_r}
            log(f"TEST {name}: zero-shot {zs_r} | fine-tuned {ft_r}")

    # ---- export
    W = F.normalize(W, dim=-1)
    module = Exported(model.visual, W, b, scale, mean, std).eval()
    work = os.path.join(args.out, "work")
    os.makedirs(work, exist_ok=True)
    variants = convert_tflite(module, size, work)
    with open(os.path.join(args.out, "labels.txt"), "w") as f:
        f.write("\n".join(ids) + "\n")

    # ---- verify each TFLite variant against PyTorch on real photos (app-style preprocessing)
    sample = [it for _, _, items in test_sets.values() for it in items[:30]]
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
    chosen = next((v for v in ("dynamic_int8", "weight_int8", "fp16", "float")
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
