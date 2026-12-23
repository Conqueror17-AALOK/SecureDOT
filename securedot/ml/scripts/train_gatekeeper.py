"""Train a weighted gate on frozen multilingual DistilBERT or English MobileBERT.

Python 3.12, install ml/requirements.txt. Run from any directory.
--checkpoint accepts an offline Hugging Face directory. Comparison assets are
kept separate. Deploy the JSON decision policy together with the flatbuffer.
"""
import argparse
import json
import os
import random
import subprocess
import sys
import tempfile
from pathlib import Path
from time import perf_counter_ns

os.environ.setdefault("USE_TF", "0")  # Transformers should load the PyTorch checkpoint.
os.environ.setdefault("TF_CPP_MIN_LOG_LEVEL", "2")
os.environ.setdefault("TOKENIZERS_PARALLELISM", "false")
import numpy as np
import torch
from torch import nn
from tokenizers import Tokenizer, models, normalizers, pre_tokenizers, processors
from transformers import AutoModel, BertTokenizer

from eval_benchmark import DATA, GATES, TAX

ASSETS = DATA.parents[1] / "android-app/app/src/main/assets"
MODELS = {"distilbert": "distilbert-base-multilingual-cased",
          "mobilebert": "google/mobilebert-uncased"}
LENGTH = 64
SEED = 580


def device():
    if torch.backends.mps.is_available():
        return "mps"
    return "cuda" if torch.cuda.is_available() else "cpu"


def load(split, mobile):
    rows = [json.loads(line) for line in (DATA / f"{split}.jsonl").read_text(encoding="utf8").splitlines()]
    if mobile:
        rows = [r for r in rows if r["language"] == "en"]
    for row in rows:
        if row["target"]["scam_type"] not in TAX or row["gatekeeper"] not in GATES:
            raise ValueError("Unexpected taxonomy or gate label")
    return rows


def text(row):
    req = row["request"]
    return req["channel"] + ": " + req["scrubbed_text"]


def vocabulary(checkpoint, train, mobile):
    original = BertTokenizer.from_pretrained(checkpoint, do_lower_case=mobile)
    words = original.get_vocab()
    ordered = sorted(words, key=words.get)
    if mobile:
        keep = ordered
    else:
        # Reserve the full Devanagari inventory, single characters, train
        # pieces and special tokens before filling with common Latin pieces.
        needed = set(original.all_special_tokens)
        for row in train:
            needed.update(original.tokenize(text(row)))
        keep = [w for w in ordered if w in needed or len(w.removeprefix("##")) == 1
                or any("\u0900" <= c <= "\u097f" for c in w)]
        selected = set(keep)
        keep += [w for w in ordered if w.isascii() and w not in selected][:max(0, 27000-len(keep))]
        keep.sort(key=words.get)
    return {w: i for i, w in enumerate(keep)}, [words[w] for w in keep]


def tokenizer(vocab, mobile):
    tok = Tokenizer(models.WordPiece(vocab, unk_token="[UNK]"))
    tok.normalizer = normalizers.BertNormalizer(lowercase=mobile, strip_accents=mobile)
    tok.pre_tokenizer = pre_tokenizers.BertPreTokenizer()
    tok.post_processor = processors.BertProcessing(("[SEP]", vocab["[SEP]"]), ("[CLS]", vocab["[CLS]"]))
    tok.enable_truncation(max_length=LENGTH)
    tok.enable_padding(length=LENGTH, pad_id=vocab["[PAD]"])
    return tok


def encode(tok, row):
    return np.array([tok.encode(text(row)).ids], dtype=np.int32)


def encode_torch(net, ids, dev):
    """Floating point reference for the frozen encoder."""
    net.eval().to(dev)
    pooled = []
    with torch.no_grad():
        for batch in torch.from_numpy(ids).long().split(8):
            batch = batch.to(dev)
            mask = (batch != 0).long()
            states = net(input_ids=batch, attention_mask=mask).last_hidden_state
            pooled.append((states * mask.unsqueeze(-1)).sum(1) / mask.sum(1, keepdim=True))
    features = torch.cat(pooled)
    net.cpu()
    return features.cpu().numpy()


def fit(features, rows, dev):
    features = torch.tensor(features, device=dev)
    center = features.mean(0)
    scale = features.std(0).clamp_min(0.01)
    x = (features - center) / scale
    y = torch.tensor([GATES.index(r["gatekeeper"]) for r in rows], device=dev)
    counts = torch.bincount(y.cpu(), minlength=3).float()
    weights = (torch.tensor([1., 2., 2.]) / counts.clamp_min(1)).to(dev)
    head = nn.Linear(x.shape[1], 3).to(dev)
    opt = torch.optim.AdamW(head.parameters(), lr=0.003, weight_decay=0.05)
    for _ in range(60):
        opt.zero_grad()
        loss = nn.functional.cross_entropy(head(nn.functional.dropout(x, 0.25)), y, weight=weights)
        loss.backward()
        opt.step()
    print("class counts", counts.tolist(), "loss", loss.item())
    with torch.no_grad():
        w = head.weight / scale
        b = head.bias - w @ center
        ref = head(x).cpu().numpy()
    return w.cpu().numpy(), b.cpu().numpy(), ref


def export(net, mobile, head, ids, reference):
    """Mirror the two supported HF encoders with TFLite builtin operations."""
    import tensorflow as tf

    def array(t):
        return t.detach().numpy()

    def dense(x, layer):
        return tf.matmul(x, array(layer.weight), transpose_b=True) + array(layer.bias)

    def norm(x, layer):
        if not mobile:
            mean, var = tf.nn.moments(x, axes=[-1], keepdims=True)
            x = (x - mean) * tf.math.rsqrt(var + layer.eps)
        return x * array(layer.weight) + array(layer.bias)

    def attention(q, k, v, mask, heads):
        dim = q.shape[-1] // heads

        def split(t):
            return tf.transpose(tf.reshape(t, [1, LENGTH, heads, dim]), [0, 2, 1, 3])

        score = tf.matmul(split(q), split(k), transpose_b=True) / (dim ** 0.5)
        probs = tf.nn.softmax(score + (mask[:, None, None, :] - 1.) * 80.)
        out = tf.matmul(probs, split(v))
        return tf.reshape(tf.transpose(out, [0, 2, 1, 3]), [1, LENGTH, heads*dim])

    def distil_block(x, layer, mask):
        a = layer.attention
        h = attention(dense(x, a.q_lin), dense(x, a.k_lin), dense(x, a.v_lin), mask, a.n_heads)
        x = norm(x + dense(h, a.out_lin), layer.sa_layer_norm)
        h = tf.nn.gelu(dense(x, layer.ffn.lin1))
        return norm(x + dense(h, layer.ffn.lin2), layer.output_layer_norm)

    def mobile_block(x, layer, mask):
        def project(t, module, residual=0.):
            return norm(dense(t, module.dense) + residual, module.LayerNorm)

        skip = project(x, layer.bottleneck.input)
        shared = project(x, layer.bottleneck.attention)
        a = layer.attention.self
        h = attention(dense(shared, a.query), dense(shared, a.key), dense(x, a.value),
                      mask, a.num_attention_heads)
        h = project(h, layer.attention.output, skip)
        for ff in [*layer.ffn, layer]:
            h = project(tf.nn.relu(dense(h, ff.intermediate.dense)), ff.output, h)
        return project(h, layer.output.bottleneck, x)

    emb = net.embeddings

    @tf.function(input_signature=[tf.TensorSpec([1, LENGTH], tf.int32, name="input_ids")],
                 autograph=False)
    def graph(tokens):
        mask = tf.cast(tf.not_equal(tokens, 0), tf.float32)
        x = tf.gather(array(emb.word_embeddings.weight), tokens)
        pos = array(emb.position_embeddings.weight)[:LENGTH]
        if mobile:
            zero = tf.zeros_like(x[:, :1])
            tri = tf.concat([tf.concat([x[:, 1:], zero], 1), x,
                             tf.concat([zero, x[:, :-1]], 1)], 2)
            x = dense(tri, emb.embedding_transformation) + array(emb.token_type_embeddings.weight)[0]
        x = norm(x + pos, emb.LayerNorm)
        for layer in (net.encoder.layer if mobile else net.transformer.layer):
            x = (mobile_block if mobile else distil_block)(x, layer, mask)
        # Avoid the integer DIV kernel rounding a short mask denominator to zero.
        count = tf.reduce_sum(tf.cast(tokens != 0, tf.int32), 1, keepdims=True)
        inverse = tf.gather(tf.constant([0.] + [1./n for n in range(1, LENGTH+1)]), count)
        pool = tf.reduce_sum(x * mask[:, :, None], axis=1) * inverse
        if head is None:
            return pool
        return tf.matmul(pool, head[0], transpose_b=True) + head[1]

    if reference is not None:
        for i in range(3):
            np.testing.assert_allclose(graph(ids[i:i+1]).numpy()[0], reference[i], atol=0.02, rtol=0.002)

    converter = tf.lite.TFLiteConverter.from_concrete_functions([graph.get_concrete_function()])
    converter.optimizations = [tf.lite.Optimize.DEFAULT]
    converter.representative_dataset = lambda: ([x[None]] for x in ids[::3])
    converter.target_spec.supported_ops = [tf.lite.OpsSet.TFLITE_BUILTINS_INT8]
    converter.inference_output_type = tf.int8
    return converter.convert()


def interpreter(model, pooled=False):
    import tensorflow as tf

    runner = tf.lite.Interpreter(model_content=model, num_threads=2)
    runner.allocate_tensors()
    inp, = runner.get_input_details()
    out, = runner.get_output_details()
    scale, zero = out["quantization"]
    if inp["dtype"] != np.int32 or out["dtype"] != np.int8 or not scale:
        raise RuntimeError("Unexpected TFLite input or output type")
    constants = [t for t in runner.get_tensor_details() if np.prod(t["shape"]) >= 100000]
    if not constants or any(t["dtype"] != np.int8 for t in constants):
        raise RuntimeError("Found unquantized large weights")

    def run(ids):
        runner.set_tensor(inp["index"], ids)
        start = perf_counter_ns()
        runner.invoke()
        ms = (perf_counter_ns()-start) / 1e6
        logits = (runner.get_tensor(out["index"])[0].astype(np.float64) - zero) * scale
        if pooled:
            return logits.astype(np.float32)
        prob = np.exp(logits-logits.max())
        return prob / prob.sum(), ms

    return run, {"scale": scale, "zero_point": zero}


# Never silently discard links, payment intents, calls, or messages asking
# for sensitive information or promising returns, even at high safe scores.
CAUTION = """kyc केवाईसी केवायसी aadhaar आधार pan पैन पॅन
pin पिन cvv पासवर्ड password share screen स्क्रीन otp बोल ओटीपी सांगा
deposit pay money transfer cash fees fee refund rebate commission profit
guarantee earn trading investment capital wallet crypto tax investor task
withdrawal mission अनामत रीचार्ज वॉलेट loan recharge debit card customer care helpline support arrest police court
customs cbi warrant jail custody digital detention bail parcel courier
paise paisa kamao munafa invest kamai jama rakam advance double
पैस शुल्क नफा कमाई कमव कमाए लाभ जमा निवेश गुंतव मुनाफा दुगना दुप्पट
परतावा देयक भरा भुगतान भेज पाठव अटक गिरफ्तार पोलीस पुलिस गुन्हा
जेल हिरासत जमानत जामीन अधिकारी वॉरंट वारंट खाजगी निजी गुप्त""".split()


def eligible(request):
    message = request["scrubbed_text"].lower()
    return (request["local_risk_score"] == 0 and not request["urls"]
            and not request["upi_payload"] and not request["helpline_flags"]
            and request["channel"] not in ("call", "qr", "url")
            and not any(cue in message for cue in CAUTION))


def route(request, prob, threshold):
    if request["local_risk_score"] >= 80:
        return GATES[2]
    if eligible(request) and prob[0] >= threshold:
        return GATES[0]
    return GATES[2] if prob[2] >= 0.5 else GATES[1]


def tune(rows, run, tok):
    estimates = [(r, run(encode(tok, r))[0]) for r in rows]
    scams = sum(r["target"]["is_scam"] for r in rows)
    # Raise the safe threshold until no validation scam is ignored.
    for cutoff in np.arange(35, 102) / 100:
        dropped = [r for r, p in estimates if route(r["request"], p, cutoff) == GATES[0]]
        if not any(r["target"]["is_scam"] for r in dropped):
            print(f"validation: retained {scams}/{scams} scams, ignored {len(dropped)} legit at {cutoff}")
            return float(cutoff)
    raise RuntimeError("Invalid threshold search")


def benchmark(run, tok, rows):
    chosen = random.Random(SEED).sample(rows, 100)
    for r in chosen[:10]:
        run(encode(tok, r))
    start = perf_counter_ns()
    ms = [run(encode(tok, row))[1] for row in chosen]
    total_ms = (perf_counter_ns() - start) / 1e6
    print(f"100 messages: avg invoke={np.mean(ms):.6f} ms, "
          f"p50={np.median(ms):.6f} ms, p95={np.percentile(ms,95):.6f} ms, "
          f"avg including tokenizer and output={total_ms/100:.6f} ms")


def verify(test, tok, run, threshold):
    with tempfile.TemporaryDirectory() as tmp:
        truth, predictions = Path(tmp)/"test.jsonl", Path(tmp)/"pred.jsonl"
        with truth.open("w", encoding="utf8") as f, predictions.open("w", encoding="utf8") as g:
            for row in test:
                req = row["request"]
                prob, ms = run(encode(tok, row))
                label = route(req, prob, threshold)
                print(json.dumps(row), file=f)
                print(json.dumps(dict(request_id=req["request_id"], prediction=label, latency_ms=ms)), file=g)
        subprocess.run([sys.executable, "-B", str(Path(__file__).with_name("eval_benchmark.py")),
                        "--gatekeeper", str(predictions), "--truth", str(truth)], check=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--arch", choices=MODELS, default="distilbert")
    parser.add_argument("--checkpoint")
    parser.add_argument("--out", type=Path)
    args = parser.parse_args()
    mobile = args.arch == "mobilebert"
    dev = device()
    torch.manual_seed(SEED)
    torch.set_num_threads(4)
    print("device", dev, "encoder", MODELS[args.arch])
    train, val = load("train", mobile), load("val", mobile)
    checkpoint = args.checkpoint or MODELS[args.arch]
    vocab, indices = vocabulary(checkpoint, train, mobile)
    tok = tokenizer(vocab, mobile)
    net = AutoModel.from_pretrained(checkpoint, attn_implementation="eager")
    if not mobile:
        net.transformer.layer = net.transformer.layer[:2]
        net.config.n_layers = 2
        emb = net.embeddings
        emb.word_embeddings = nn.Embedding.from_pretrained(
            emb.word_embeddings.weight.detach()[indices], padding_idx=0)
    assert vocab["[PAD]"] == 0
    ids = np.concatenate([encode(tok, row) for row in train])
    # Quantization-aware feature extraction avoids fitting a decision boundary
    # on floating-point layer norms unavailable on the target device.
    reference = encode_torch(net, ids, dev)
    extract, _ = interpreter(export(net, mobile, None, ids, reference), pooled=True)
    features = np.stack([extract(i[None]) for i in ids])
    del extract
    w, b, ref = fit(features, train, dev)
    model = export(net, mobile, (w, b), ids, None)
    run, output = interpreter(model)
    agreement = np.mean([run(i[None])[0].argmax() == r.argmax() for i, r in zip(ids, ref)])
    print("train TFLite/PyTorch argmax agreement", agreement)
    publish(args, net, mobile, model, output, tok, vocab, val, run, train)


def publish(args, net, mobile, model, output, tok, vocab, val, run, train):
    threshold = tune(val, run, tok)
    meta = dict(architecture=MODELS[args.arch], layers=net.config.num_hidden_layers,
                vocab=vocab, tokenizer="BertWordPiece", lowercase=mobile, strip_accents=mobile,
                input="channel + ': ' + scrubbed_text", input_ids="int32[1,64]", max_length=LENGTH,
                special_tokens=["[CLS]", "[SEP]"], padding="right", truncation="right",
                output="int8 logits; softmax((q - zero_point) * scale)", quantization=output,
                labels=GATES, safe_threshold=threshold,
                caution_substrings=CAUTION,
                eligible="zero local risk, empty urls and helpline_flags, no upi_payload, "
                         "channel outside call/qr/url, no caution substring in lowercase scrubbed_text",
                policy=["local_risk_score >= 80 => obvious_scam",
                        "eligible and p_safe >= safe_threshold => safe_ignore",
                        "p_obvious >= 0.5 => obvious_scam", "otherwise suspicious_escalate"])
    dest = args.out or (DATA.parent / "mobilebert" if mobile else ASSETS)
    dest.mkdir(parents=True, exist_ok=True)
    flat = dest / "gatekeeper_int8.tflite"
    config = dest / "gatekeeper_vocab.json"
    flat.write_bytes(model)
    config.write_text(json.dumps(meta, ensure_ascii=False, separators=(",", ":")), encoding="utf8")
    for file in (flat, config):
        print(file, file.stat().st_size, "bytes", file.stat().st_size / 1e6, "MB")
    print("model <40 MB:", flat.stat().st_size < 40_000_000)
    stored = json.loads(config.read_text(encoding="utf8"))
    tok = tokenizer(stored["vocab"], mobile)
    run, _ = interpreter(flat.read_bytes())
    test = load("test", mobile)
    benchmark(run, tok, val + test if not mobile else (train + val + test)*2)
    verify(test, tok, run, stored["safe_threshold"])


if __name__ == "__main__":
    main()
