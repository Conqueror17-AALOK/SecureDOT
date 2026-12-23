"""Score JSONL against --truth (default ml/data/test.jsonl).

Run with --baseline or a predictions filename. Supply raw API responses in
truth order, or envelopes {request_id, prediction, latency_ms} in any order.
prediction may be a JSON string. External latency_ms overrides response timing.
Invalid/missing outputs count as misses, never silently leave the denominator.
"""
import argparse
import json
import math
import statistics
from pathlib import Path
from time import perf_counter_ns

from build_dataset import DATA, RESPONSE, TAX, response, rules


def baseline(request):
    """Phase 1 only. Map its flags to taxonomy labels and render the API response."""
    start = perf_counter_ns()
    text, upi = request["scrubbed_text"], request["upi_payload"]
    flags = set(rules.parse_upi_qr(upi, text)["flags"])
    for link in rules.extract_and_check_urls(text):
        flags.update(link["flags"])
    # The mobile number was removed at ingestion. Retain the device's flag.
    flags.update(request["helpline_flags"])
    score = max(request["local_risk_score"], rules.score_local_risk(text, upi))
    if "pay_instead_of_receive" in flags:
        label = "qr_pay_trap"
    elif "kyc_link" in flags:
        label = "fake_kyc"
    elif "unverified_helpline" in flags:
        label = "fake_customer_care"
    elif score >= 50 and flags.intersection({"ip_literal", "bank_lookalike", "suspicious_tld", "userinfo"}):
        label = "phishing_url"
    else:
        label = "legitimate"
    pred = response(label, score)
    elapsed = (perf_counter_ns() - start) / 1e6
    pred["latency_ms"] = round(elapsed)
    return {"request_id": request["request_id"], "prediction": pred, "latency_ms": elapsed}


def decode(value):
    if isinstance(value, str):
        try:
            return json.loads(value)
        except (ValueError, RecursionError):
            return None
    return value


def align(rows, outputs, *, gate=False):
    ids = [r["request"]["request_id"] for r in rows]
    if not ids or len(set(ids)) != len(ids):
        raise ValueError("Expected nonempty truth with unique request IDs")
    keyed = [isinstance(x, dict) and "request_id" in x for x in outputs]
    if any(keyed):
        by_id = {}
        known = set(ids)
        for x, has_id in zip(outputs, keyed):
            if not has_id:
                if x is not None:
                    raise ValueError("Do not mix ordered predictions and keyed envelopes")
                continue
            key = x["request_id"]
            if key in by_id or key not in known:
                raise ValueError(f"Unknown or repeated request_id: {key}")
            by_id[key] = x
        outputs = [by_id.get(key) for key in ids]
    for obj in outputs:
        envelope = obj if isinstance(obj, dict) else {}
        pred = envelope.get("prediction", obj)
        if not gate:
            pred = decode(pred)
        latency = envelope.get("latency_ms")
        if latency is None and isinstance(pred, dict):
            latency = pred.get("latency_ms")
        yield pred, latency


def ratio(num, den):
    return round(num / den, 6) if den else 0.0


def evaluate(rows, outputs):
    n = len(rows)
    if len(outputs) > n:
        raise ValueError("More predictions than truth rows")
    pairs, times = [], []
    valid = sms = sms_fp = sms_invalid = 0
    for row, (pred, latency) in zip(rows, align(rows, outputs + [None]*(n-len(outputs))), strict=True):
        gold = row["target"]["scam_type"]
        if gold not in TAX:
            raise ValueError(f"Unknown class: {gold}")
        ok = RESPONSE.is_valid(pred)
        valid += ok
        label = pred["scam_type"] if ok else None
        pairs.append((gold, label))
        if gold == "legitimate" and row["request"]["channel"] == "sms":
            sms += 1
            sms_fp += ok and label != "legitimate"
            sms_invalid += not ok
        if type(latency) in (int, float) and math.isfinite(latency) and latency >= 0:
            times.append(latency)

    f1, precision, recall = {}, [], []
    for label in TAX:
        hits = pairs.count((label, label))
        actual = sum(g == label for g, p in pairs)
        predicted = sum(p == label for g, p in pairs)
        precision.append(ratio(hits, predicted))
        recall.append(ratio(hits, actual))
        f1[label] = ratio(2*hits, actual + predicted)
    detected = sum(g != "legitimate" and p not in (None, "legitimate") for g, p in pairs)
    times.sort()

    def percentile(q):
        if not times:
            return None
        idx = (len(times)-1)*q
        lo = int(idx)
        return round(times[lo] + (idx-lo)*(times[math.ceil(idx)]-times[lo]), 6)

    return dict(rows=n, accuracy=ratio(sum(g == p for g, p in pairs), n),
                precision=ratio(detected, sum(p not in (None, "legitimate") for g, p in pairs)),
                recall=ratio(detected, sum(g != "legitimate" for g, p in pairs)),
                macro_precision=round(statistics.mean(precision), 6),
                macro_recall=round(statistics.mean(recall), 6),
                macro_f1=round(statistics.mean(f1.values()), 6), per_class_f1=f1,
                legitimate_sms_fpr=ratio(sms_fp, sms) if sms else None,
                legitimate_sms_count=sms, legitimate_sms_false_positives=sms_fp,
                legitimate_sms_invalid=sms_invalid, json_validity_rate=ratio(valid, n),
                timed_rows=len(times), p50_ms=percentile(.50), p95_ms=percentile(.95))


GATES = ("safe_ignore", "suspicious_escalate", "obvious_scam")


def evaluate_gate(rows, outputs):
    """Both non-safe labels route onward. Legitimate drop means correctly ignored."""
    if len(outputs) != len(rows):
        raise ValueError("Expected exactly one gate prediction per message")
    pairs, latency = [], []
    for row, (label, ms) in zip(rows, align(rows, outputs, gate=True), strict=True):
        if label not in GATES or row["gatekeeper"] not in GATES:
            raise ValueError("Invalid gatekeeper label")
        if (row["gatekeeper"] != GATES[0]) != row["target"]["is_scam"]:
            raise ValueError("Inconsistent gate and scam labels")
        pairs.append((row["gatekeeper"], label))
        if ms is not None:
            latency.append(ms)
    safe = GATES[0]
    legit = sum(g == safe for g, p in pairs)
    threats = len(rows) - legit
    dropped = pairs.count((safe, safe))
    missed = sum(g != safe and p == safe for g, p in pairs)
    sms = [p for r, (g, p) in zip(rows, pairs)
           if g == safe and r["request"]["channel"] == "sms"]
    return dict(rows=len(rows), scams=threats, missed_scams=missed,
                recall=ratio(threats-missed, threats) if threats else None,
                legitimate=legit, legitimate_dropped=dropped,
                legit_drop_rate=ratio(dropped, legit) if legit else None,
                fpr=ratio(legit-dropped, legit) if legit else None,
                legitimate_sms_fpr=ratio(len(sms)-sms.count(safe), len(sms)) if sms else None,
                gate_accuracy=ratio(sum(g == p for g, p in pairs), len(rows)),
                predicted_counts={k: sum(p == k for g, p in pairs) for k in GATES},
                mean_latency_ms=statistics.mean(latency) if latency else None)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("predictions", type=Path, nargs="?")
    parser.add_argument("--truth", type=Path, default=DATA / "test.jsonl")
    parser.add_argument("--baseline", action="store_true")
    parser.add_argument("--gatekeeper", action="store_true",
                        help="Score {request_id, prediction: gate label, latency_ms} records")
    args = parser.parse_args()
    if args.baseline == bool(args.predictions):
        parser.error("Choose a predictions JSONL file or --baseline")
    rows = [json.loads(line) for line in args.truth.read_text(encoding="utf8").splitlines()]
    if args.baseline:
        outputs = [baseline(row["request"]) for row in rows]
    else:
        outputs = [decode(line) for line in args.predictions.read_text(encoding="utf8").splitlines()]
    scorer = evaluate_gate if args.gatekeeper else evaluate
    print(json.dumps(scorer(rows, outputs), indent=2))


if __name__ == "__main__":
    main()
