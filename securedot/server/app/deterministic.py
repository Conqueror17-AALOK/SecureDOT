"""Offline SecureDot signals. Analyze original text before scrubbing for export."""
import ipaddress
import json
import re
import unicodedata
from pathlib import Path
from urllib.parse import parse_qsl, urlsplit

_SHARED = Path(__file__).resolve().parents[2] / "shared"
_DOMAINS = json.loads((_SHARED / "allowlist-domains.json").read_text(encoding="utf8"))
_HELP = json.loads((_SHARED / "verified-helplines.json").read_text(encoding="utf8"))
_VERIFIED = {row["shortcode"] for row in _HELP["national"] if row["status"] == "verified"}
for _bank in _HELP["banks"]:
    if _bank["status"] == "verified":
        _VERIFIED.update(_bank["toll_free"] + _bank["shortcodes"])

_BANKS = sorted({b.removeprefix("www.") for b in _DOMAINS["banks"]})
_ALLOWED = set(_BANKS + _DOMAINS["everyday"])
for _hosts in _DOMAINS["institutions"].values():
    _ALLOWED.update(_hosts)
_TLDS = set(_DOMAINS["suspicious_tlds"]) | {"tk"}
_LOOKALIKE = str.maketrans({
    "1": "i", "0": "o", "а": "a", "е": "e", "і": "i", "о": "o", "ѕ": "s",
    "с": "c", "х": "x", "р": "p", "ι": "i", "ο": "o", "ı": "i", "в": "b",
})
_LINK = re.compile(
    r"""(?<![\w@.-])(?:https?://[^\s<>"']+|"""
    r"(?:(?:[\w-]{1,63}[.。．])+(?:[^\W\d_]{2,63}|xn--[\w-]+)|(?:\d{1,3}\.){3}\d{1,3})"
    r"""(?![\w-])(?::\d+)?(?:[/?#][^\s<>"']*)?)""", re.I)
_KYC = re.compile(r"\b(?:e[- ]?)?kyc\b|केवाईसी|केवायसी", re.I)


def _distance(a, b):
    row = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        prev, row = row, [i]
        for j, y in enumerate(b, 1):
            row.append(min(prev[j] + 1, row[-1] + 1, prev[j-1] + (x != y)))
    return row[-1]


def _matches(host, domains):
    return any(host == d or host.endswith("." + d) for d in domains)


def extract_and_check_urls(text):
    """Return one finding per link. Bare links receive an HTTPS scheme."""
    findings = []
    for match in _LINK.finditer(text):
        raw = match[0].rstrip(".,;:!?)}।")
        url = raw if re.match("https?://", raw, re.I) else "https://" + raw
        try:
            parsed = urlsplit(url)
            host = (parsed.hostname or "").encode("idna").decode().rstrip(".").lower()
            if not host or len(host) > 253:
                raise ValueError
            decoded = host.encode().decode("idna")
        except (UnicodeError, ValueError):
            findings.append(dict(url=url, host=None, allowlisted=False,
                                 bank_distance=None, flags=["invalid_host"]))
            continue
        flags = []
        allowed = _matches(host, _ALLOWED)
        if parsed.username is not None:
            flags.append("userinfo")
        try:
            ipaddress.ip_address(host)
        except ValueError:
            pass
        else:
            flags.append("ip_literal")
        if _matches(host, _DOMAINS["url_shorteners"]):
            flags.append("shortener")
        if host.split(".")[-1] in _TLDS:
            flags.append("suspicious_tld")

        # Skeletons are evidence of impersonation only, never proof of trust.
        skeleton = unicodedata.normalize("NFKD", decoded.casefold()).translate(_LOOKALIKE)
        skeleton = "".join(c for c in skeleton if not unicodedata.combining(c))
        candidate = skeleton.removeprefix("www.")
        distance = min(_distance(candidate, bank) for bank in _BANKS)
        if not allowed:
            tokens = re.split("[.-]", candidate)
            for bank in _BANKS:
                brand = bank.split(".")[0]
                if (distance <= 1 or brand in tokens or bank in candidate or
                        any(_distance(t, brand) <= 1 for t in tokens[:-1]
                            if abs(len(t) - len(brand)) <= 1 and
                            (len(brand) >= 4 or candidate.endswith(".bank.in"))) or
                        any(t.startswith(brand + suffix) for t in tokens
                            for suffix in ("kyc", "bank", "login", "verify", "update"))):
                    flags.append("bank_lookalike")
                    break
            if _KYC.search(text):
                flags.append("kyc_link")
        findings.append(dict(url=url, host=host, allowlisted=allowed,
                             bank_distance=distance, flags=flags))
    return findings


_RECEIVE = re.compile(r"\b(?:receive|refund|cash\s*back|claim|collect)\b|"
                      r"पैसे\s*(?:पाने|मिळ|लेने)|रिफंड|कैशबैक|कॅशबॅक|प्राप्त", re.I)
_UPI_FIELDS = ("pa", "pn", "am", "cu", "mc", "tn", "tr")


def parse_upi_qr(raw_payload, surrounding_caption=""):
    """Decode pay fields as strings to preserve precision and leading zeroes.

    VPA checks are syntactic heuristics. No ownership lookup is performed.
    """
    flags = []
    result = dict.fromkeys(_UPI_FIELDS)
    result.update(is_pay=False, flags=flags)
    if not raw_payload:
        return result
    try:
        uri = urlsplit(raw_payload.strip())
    except ValueError:
        flags.append("invalid_upi")
        return result
    if uri.scheme != "upi" or uri.netloc.lower() != "pay" or uri.path not in ("", "/"):
        return result
    result["is_pay"] = True
    if _RECEIVE.search(surrounding_caption):
        flags.append("pay_instead_of_receive")
    # NPCI linking fields, https://www.labnol.org/files/linking.pdf
    try:
        pairs = parse_qsl(uri.query, keep_blank_values=True, errors="strict", max_num_fields=128)
    except ValueError:
        flags.append("invalid_upi")
        return result
    for key, value in pairs:
        key = key.lower()
        if key not in _UPI_FIELDS:
            continue
        if result[key] is not None:
            if "duplicate_field" not in flags:
                flags.append("duplicate_field")
            continue
        result[key] = value
    pa = result["pa"] or ""
    if (not re.fullmatch(r"[\w.-]+@[a-z0-9][a-z0-9.-]*", pa, re.I | re.ASCII)
            or re.match(r"(?:\d{10,}|(?:refund|cashback|kyc|support)[\d._-]*)@", pa, re.I)):
        flags.append("unverified_vpa")
    if result["am"] is not None:
        flags.append("prefilled_amount")
        if not re.fullmatch(r"[0-9]+(?:\.[0-9]{1,2})?", result["am"]):
            flags.append("invalid_amount")
    if result["cu"] not in (None, "INR"):
        flags.append("invalid_currency")
    return result


_MOBILE = re.compile(r"(?<!\d)(?:(?:\+?91|0)[ -]?)?([6-9](?:[ -]?\d){9})(?!\d)")
_SUPPORT = re.compile(r"\b(?:support|customer[ -]*(?:care|service)|help[ -]*line|kyc)\b"
                      r"|कस्टमर केयर|हेल्पलाइन|केवायसी|केवाईसी", re.I)


def check_helplines(text):
    """Return unique unverified mobile numbers near support cues, for local use."""
    found = []
    plain = _LINK.sub(" ", text)
    for match in _MOBILE.finditer(plain):
        number = re.sub(r"\D", "", match[1])
        context = match.string[max(0, match.start()-60):match.end()+60]
        if number not in _VERIFIED and _SUPPORT.search(context) and number not in found:
            found.append(number)
    return found


_OTP = r"(?:OTP|one[- ]time (?:password|passcode)|verification code|ओटीपी)"
_PIN = r"(?:UPI[ -]?PIN|यूपीआई पिन|यूपीआय पिन)"
_ACCOUNT = r"(?:a/?c|acct|account)(?:\s*(?:no\.?|number|#))?"
_BALANCE = r"(?:(?:avl|avail(?:able)?|current|closing|net)\.?\s*)?bal(?:ance)?\.?"
_SEP = r"(?:\s*(?:is|of|equals|है|आहे))?[\s:=#./-]*"
_MONEY = r"(?:(?:INR|Rs\.?|₹)\s*)?\d[\d,]*(?:\.\d{1,2})?"
_NAME = r"[^\W\d_][^\W\d_'.-]*(?:['.-][^\W\d_]+)*"
_STOP = r"(?!(?i:kyc|otp|upi|urgent|immediately|now|please|click|verify|update|your|call|account|bank|support|customer|refund|pay|scan|pan|aadhaar|card|balance|phone|mobile|from|is|has|do|sbi|hdfc)\b)"
_NAMES = re.compile(
    rf"(?P<label>(?i:\b(?:(?:dear|hello|hi|mr\.?|mrs\.?|ms\.?|my name is)\s+|name\s*[:=]|"
    rf"account holder\s*[:=])\s*))(?P<name>{_STOP}{_NAME}(?:[ \t]+{_STOP}[A-Z][a-zA-Z'-]*){{0,2}})")
_PAN = re.compile(r"\b[A-Z]{5}\d{4}[A-Z]\b", re.I)
_DIGITS = re.compile(r"(?<!\d)\d(?:[ -]?\d){8,18}(?!\d)")


def _mask_numbers(match):
    length = sum(c.isdigit() for c in match[0])
    if length == 12:
        return "[AADHAAR]"
    return "[CARD]" if length >= 13 else "[ACCOUNT_NO]"


def _scrub_segment(text):
    for token, cue, count in (("UPI_PIN", _PIN, 6), ("OTP", _OTP, 8)):
        digits = rf"(?<!\d)\d(?:[ -]?\d){{3,{count-1}}}(?!\d)"
        text = re.sub(rf"(\b{cue}\b{_SEP}){digits}", rf"\1[{token}]", text, flags=re.I)
        text = re.sub(rf"{digits}(?=\s+(?:(?:is|as)\s+)?(?:your\s+)?{cue}\b)",
                      f"[{token}]", text, flags=re.I)
        text = re.sub(rf"(\b{cue}\b[^,;.!?\n\d]{{1,48}}?\bis\s+){digits}",
                      rf"\1[{token}]", text, flags=re.I)
    text = re.sub(rf"(\b{_BALANCE}{_SEP}){_MONEY}", r"\1[BALANCE]", text, flags=re.I)
    text = re.sub(rf"(\b{_ACCOUNT}\b{_SEP})(?:[X*]+\s*)?\d(?:[ -]?\d){{3,19}}(?!\d)",
                  r"\1[ACCOUNT_NO]", text, flags=re.I)
    text = re.sub(rf"(\bcard(?:\s*(?:no\.?|number|ending(?: in)?))?{_SEP})"
                  r"(?:[X*]+\s*)?\d(?:[ -]?\d){3,18}(?!\d)", r"\1[CARD]", text, flags=re.I)
    text = re.sub(r"(?<!\d)\d{4}[ -]\d{4}[ -]\d{4}[ -]\d{4}(?!\d)", "[CARD]", text)
    text = re.sub(r"(?<!\d)\d{4}[ -]\d{4}[ -]\d{4}(?!\d)", "[AADHAAR]", text)
    text = re.sub(r"(\baadha+a?r(?:\s*(?:no\.?|number))?[\s:#=-]*)\d{12}\b",
                  r"\1[AADHAAR]", text, flags=re.I)
    text = _MOBILE.sub("[PHONE]", text)
    text = _DIGITS.sub(_mask_numbers, text)
    text = _PAN.sub("[PAN]", text)
    text = re.sub(rf"^{_STOP}[A-Z][a-z]+(?: [A-Z][a-z]+)?(?=,\s+(?i:your|you|please)\b)",
                  "[NAME]", text)
    text = _NAMES.sub(r"\g<label>[NAME]", text)
    return text


def scrub_pii(text):
    """Mask contextual PII while retaining link structure and non-sensitive values."""
    parts = []
    start = 0
    for link in _LINK.finditer(text):
        parts.append(_scrub_segment(text[start:link.start()]))
        # Keep host/port intact, then redact path and parameters independently.
        base = re.match(r"(?:https?://)?[^/?#]+", link[0], re.I)[0]
        parts.append(base)
        tail = link[0][len(base):]
        parts.extend(_scrub_segment(piece) for piece in re.split(r"([?&#])", tail))
        start = link.end()
    return "".join(parts) + _scrub_segment(text[start:])


_FLOORS = {
    "pay_instead_of_receive": 100, "bank_lookalike": 95, "kyc_link": 90,
    "ip_literal": 85, "userinfo": 85, "unverified_helpline": 85,
    "suspicious_tld": 60, "shortener": 35, "invalid_host": 45,
    "unverified_vpa": 25, "invalid_upi": 40, "duplicate_field": 60,
    "invalid_amount": 40, "invalid_currency": 40,
}


def score_local_risk(text="", upi_payload=None, *, later_score=0):
    """Compute a local floor, optionally combining a later integer score by maximum."""
    flags = set(parse_upi_qr(upi_payload, text)["flags"])
    for link in extract_and_check_urls(text):
        flags.update(link["flags"])
    if check_helplines(text):
        flags.add("unverified_helpline")
    floor = max((_FLOORS.get(flag, 0) for flag in flags), default=0)
    return min(100, max(floor, int(later_score)))
