"""Optional in-repo adapter; preserves Zalo LR + CNN and its selected policy."""
from .runtime import URL_PATTERN, analyze_url


def url_evidence(text):
    urls=list(dict.fromkeys(m.group().rstrip('.,;)') for m in URL_PATTERN.finditer(text)))
    checks=[analyze_url(url) for url in urls[:16]]
    return checks
