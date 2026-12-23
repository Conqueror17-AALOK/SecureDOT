"""Offline regression cases, using synthetic identifiers."""
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from app.deterministic import (
    check_helplines, extract_and_check_urls, parse_upi_qr, score_local_risk, scrub_pii,
)


def test_fake_kyc():
    text = "Urgent! Update SBI KYC now: https://verify-kyc.example/login"
    assert "kyc_link" in extract_and_check_urls(text)[0]["flags"]
    assert score_local_risk(text, later_score=2) >= 90


@pytest.mark.parametrize("host", [
    "sb1-kyc-update.xyz", "ѕbi.bank.in", "xn--bi-doc.bank.in",
    "hdfc.b0ank.in", "sbii.bank.in", "sbi.bank.in.example.org",
])
def test_bank_impersonation(host):
    link, = extract_and_check_urls(host)
    assert not link["allowlisted"]
    assert "bank_lookalike" in link["flags"]
    assert score_local_risk(host, later_score=0) >= 90


def test_distance_and_subdomain_boundaries():
    real, typo, unrelated = extract_and_check_urls(
        "https://Login.SBI.bank.in./otp sbii.bank.in https://notgoogle.com")
    assert real["allowlisted"] and not real["flags"]
    assert typo["bank_distance"] == 1
    assert not unrelated["allowlisted"]


@pytest.mark.parametrize("suffix", ["xyz", "top", "click", "tk"])
def test_tld(suffix):
    assert "suspicious_tld" in extract_and_check_urls("offer." + suffix)[0]["flags"]


def test_extract_links():
    links = extract_and_check_urls(
        "Visit bit.ly/abc, https://tinyurl.com/test and http://192.0.2.1:8080/pay.")
    assert [item["flags"] for item in links] == [["shortener"], ["shortener"], ["ip_literal"]]
    assert links[0]["url"] == "https://bit.ly/abc"
    assert score_local_risk("http://[2001:db8::1]/") >= 85


@pytest.mark.parametrize("caption", ["Scan to receive ₹2,000", "Get a refund", "Claim cashback"])
def test_qr_trap(caption):
    payload = "upi://pay?pa=9876543210%40upi&pn=Someone&am=2000&cu=INR"
    qr = parse_upi_qr(payload, caption)
    assert qr["is_pay"] and qr["pa"] == "9876543210@upi"
    assert {"pay_instead_of_receive", "prefilled_amount", "unverified_vpa"} <= set(qr["flags"])
    assert score_local_risk(caption, payload, later_score=1) == 100


def test_merchant_qr():
    payload = "upi://pay?pa=shop@okaxis&pn=Tea+Shop&am=50.00&cu=INR&mc=0123&tn=Tea%20%26%20Bun&tr=00042"
    assert parse_upi_qr(payload, "Pay for tea") == dict(
        pa="shop@okaxis", pn="Tea Shop", am="50.00", cu="INR", mc="0123",
        tn="Tea & Bun", tr="00042", is_pay=True, flags=["prefilled_amount"])
    assert score_local_risk("Pay for tea", payload) == 0


def test_ambiguous_qr():
    flags = parse_upi_qr("upi://pay?pa=x&pa=y&am=-1&cu=USD")["flags"]
    assert {"unverified_vpa", "duplicate_field", "invalid_amount", "invalid_currency"} <= set(flags)
    assert not parse_upi_qr("https://example.org", "receive")["is_pay"]


def test_customer_care():
    text = "KYC customer-care: +91 98765-43210 or support 8765432109"
    assert check_helplines(text) == ["9876543210", "8765432109"]
    assert score_local_risk(text) >= 85


@pytest.mark.parametrize("message", [
    "National Cybercrime Helpline 1930. SBI customer care 1800 1234.",
    "SBI: 123456 is your OTP for INR 500. Do not share it. https://sbi.bank.in",
    "HDFC Bank: Your OTP is 284619 for card ending 2345. Never share your OTP.",
    "Order #45281 is out for delivery. Call rider 9876543210. Track https://amazon.in/orders/45281",
    "Hi Asha, meet at 6? My new number is 9988776655. See you!",
    "आज संध्याकाळी भेटूया का? https://www.youtube.com/watch?v=abcd",
    "KYC status available at https://netbanking.hdfc.bank.in/",
], ids=["official", "sbi", "hdfc", "delivery", "friend", "marathi", "official-kyc"])
def test_hard_negatives(message):
    assert check_helplines(message) == []
    assert score_local_risk(message) == 0


def test_scrub_combined():
    url = "https://sb1-kyc-update.xyz/pay?ref=abc"
    text = ("Dear Priya Shah, urgent! Update KYC now. 654321 is your OTP. "
            "A/C No. 123456789012, Card 4111 1111 1111 1111, Aadhaar 2345 6789 0123, "
            "PAN ABCDE1234F, UPI PIN: 4321, Avl Bal INR 12,345.67. Call +91 98765 43210. " + url)
    safe = scrub_pii(text)
    for token in ["NAME", "OTP", "ACCOUNT_NO", "CARD", "AADHAAR", "PAN", "UPI_PIN", "BALANCE", "PHONE"]:
        assert f"[{token}]" in safe
    assert not any(c.isdigit() for c in safe.replace(url, ""))
    assert "Priya" not in safe and "Shah" not in safe
    assert url in safe and "urgent! Update KYC now" in safe


@pytest.mark.parametrize("text,secret,token", [
    ("OTP: 567891", "567891", "OTP"),
    ("OTP for netbanking is 812345", "812345", "OTP"),
    ("Account number 9876543210123456", "9876543210123456", "ACCOUNT_NO"),
    ("Aadhaar 812345678901", "812345678901", "AADHAAR"),
    ("4111111111111111", "4111111111111111", "CARD"),
    ("UPI PIN is 732198", "732198", "UPI_PIN"),
    ("https://example.org/?otp=765432", "765432", "OTP"),
], ids=["otp", "login", "account", "aadhaar", "card", "pin", "query"])
def test_no_raw_pii(text, secret, token):
    safe = scrub_pii(text)
    assert secret not in safe and f"[{token}]" in safe


def test_score_bounds():
    assert score_local_risk("hi", later_score=-1) == 0
    assert score_local_risk("hi", later_score=123) == 100
    assert score_local_risk("bit.ly/abc", later_score=75) == 75


def test_sensitive_link_values():
    url = "https://example.org/otp/239001?id=234567&ref=1234&otp=982345"
    assert scrub_pii(url) == "https://example.org/otp/[OTP]?id=234567&ref=1234&otp=[OTP]"


def test_contextual_pii():
    assert scrub_pii("Name:Rohan Patil, UPI PIN for transaction is 4567") == (
        "Name:[NAME], UPI PIN for transaction is [UPI_PIN]")
    assert scrub_pii("Aadhaar: 919876543210") == "Aadhaar: [AADHAAR]"
    assert scrub_pii("Rohan, your OTP is 123 456") == "[NAME], your OTP is [OTP]"
    assert scrub_pii("Hi! Urgent KYC update now") == "Hi! Urgent KYC update now"
