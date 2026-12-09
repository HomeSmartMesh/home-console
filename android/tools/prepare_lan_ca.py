"""Prepare Android resources scoped to one LAN HTTPS host."""

import argparse
import ipaddress
import ssl
from pathlib import Path


parser = argparse.ArgumentParser()
parser.add_argument("certificate", type=Path)
parser.add_argument("host", type=ipaddress.IPv4Address)
parser.add_argument("destination", type=Path)
parser.add_argument("--debug", action="store_true", help="Also allow the loopback HTTP fixture")
args = parser.parse_args()

pem = args.certificate.read_text(encoding="ascii").strip()
if pem.count("-----BEGIN CERTIFICATE-----") != 1 or "PRIVATE KEY" in pem:
    parser.error("Pass one public CA certificate")
ssl.PEM_cert_to_DER_cert(pem)

raw = args.destination / "raw"
xml = args.destination / "xml"
raw.mkdir(parents=True, exist_ok=True)
xml.mkdir(parents=True, exist_ok=True)
(raw / "silent_lan_ca.pem").write_text(pem + "\n", encoding="ascii")
loopback = """
    <domain-config cleartextTrafficPermitted="true">
        <domain>127.0.0.1</domain>
    </domain-config>""" if args.debug else ""
(xml / "network_security_config.xml").write_text(f"""<?xml version="1.0" encoding="utf-8"?>
<network-security-config>
    <base-config cleartextTrafficPermitted="false"/>
    <domain-config cleartextTrafficPermitted="false">
        <domain>{args.host}</domain>
        <trust-anchors>
            <certificates src="@raw/silent_lan_ca"/>
        </trust-anchors>
    </domain-config>{loopback}
</network-security-config>
""", encoding="utf-8")
