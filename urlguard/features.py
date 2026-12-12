"""Versioned lexical extractor; raw URL stays in caller memory only.

PSL algorithm: https://publicsuffix.org/list/ ; includes private suffixes.
Feature definitions adapted from PhishVN's scheme-independent lexical schema.
"""
import ipaddress
import math
import re
import unicodedata
from collections import Counter
from urllib.parse import urlsplit

VERSION = 'url-lexical-v1'
MAX_LENGTH = 4096
NAMES = ['url_len', 'dom_len', 'is_ip', 'tld_len', 'subdom_cnt',
         'letter_cnt', 'digit_cnt', 'special_cnt', 'eq_cnt', 'qm_cnt',
         'amp_cnt', 'dot_cnt', 'dash_cnt', 'under_cnt', 'letter_ratio',
         'digit_ratio', 'spec_ratio', 'slash_cnt', 'entropy', 'path_len', 'query_len']
SHORTENERS = {'bit.ly', 'tinyurl.com', 't.co', 'goo.gl', 'shorturl.at', 'cutt.ly', 'is.gd', 'rebrand.ly', 'zalo.me'}


def psl_rules(text):
    rules = []
    for line in text.splitlines():
        line = line.strip()
        if not line or line.startswith('//'):
            continue
        prefix = '!' if line.startswith('!') else '*.' if line.startswith('*.') else ''
        raw = line[len(prefix):]
        rules.append(prefix + raw.encode('idna').decode('ascii').lower())
    return sorted(set(rules))


def domain_parts(host, rules):
    labels = host.split('.')
    suffix_size = 1
    for i in range(len(labels)):
        tail = '.'.join(labels[i:])
        if '!' + tail in rules:
            suffix_size = len(labels) - i - 1
            break
        if tail in rules or (i + 1 < len(labels) and '*.' + '.'.join(labels[i+1:]) in rules):
            suffix_size = max(suffix_size, len(labels) - i)
    suffix = '.'.join(labels[-suffix_size:])
    domain = '.'.join(labels[-min(len(labels), suffix_size+1):])
    return domain, suffix, max(0, len(labels)-suffix_size-1)


def extract(raw, rules):
    if not isinstance(raw, str) or not raw.strip() or len(raw) > MAX_LENGTH:
        raise ValueError('empty_or_too_long')
    raw = raw.strip()
    if any(c.isspace() or unicodedata.category(c).startswith('C') for c in raw) or '\\' in raw:
        raise ValueError('invalid_or_invisible_character')
    has_scheme = bool(re.match(r'^[a-zA-Z][a-zA-Z0-9+.-]*://', raw))
    parsed = urlsplit(raw if has_scheme else 'https://' + raw.removeprefix('//'))
    if parsed.scheme.lower() not in {'http', 'https'} or not parsed.hostname:
        raise ValueError('unsupported_or_invalid_url')
    _ = parsed.port  # reject malformed or out-of-range port
    host = parsed.hostname.rstrip('.').encode('idna').decode('ascii').lower()
    ip = False
    try:
        address = ipaddress.ip_address(host)
        host = address.compressed
        ip = True
    except ValueError:
        # Reject numeric shorthand/octal/hex hosts rewritten differently by browsers.
        if re.fullmatch(r'(?:0[xX][0-9a-fA-F]+|[0-9]+)(?:\.(?:0[xX][0-9a-fA-F]+|[0-9]+))*', host):
            raise ValueError('ambiguous_ip')
        if len(host) > 253 or '.' not in host or any(not re.fullmatch(r'[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?', p) for p in host.split('.')):
            raise ValueError('invalid_host')
    domain, suffix, subdomains = (host, '', 0) if ip else domain_parts(host, rules)
    # Unicode is encoded consistently before lexical counting on every platform.
    # Scheme presence, https, metadata and label are NOT model inputs.
    core = re.sub(r'^[a-zA-Z][a-zA-Z0-9+.-]*://', '', raw).removeprefix('//')
    core = ''.join(c if ord(c) < 128 else ''.join('%%%02X' % b for b in c.encode('utf8')) for c in core)
    n = len(core)
    letters = sum('a' <= c.lower() <= 'z' for c in core)
    digits = sum('0' <= c <= '9' for c in core)
    special = n-letters-digits
    entropy = -sum((v/n)*math.log2(v/n) for v in Counter(core).values())
    ascii_parsed = urlsplit('https://' + core)
    values = [n, len(domain), int(ip), len(suffix), subdomains, letters, digits, special,
              *[core.count(c) for c in '=?&.-_'], letters/n, digits/n, special/n,
              core.count('/'), entropy, len(ascii_parsed.path.strip('/')), len(ascii_parsed.query)]
    return values, {'host': host, 'domain': domain, 'userinfo': parsed.username is not None,
                    'ip': ip, 'idn': any(p.startswith('xn--') for p in host.split('.')),
                    'shortener': domain in SHORTENERS, 'scheme_inferred': not has_scheme}
