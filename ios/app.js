const storageKey = 'sms-guard.iphone.messages.v1';
// Set this to the computer/server address running `python -m api.server`.
// Example: http://192.168.1.20:8780/api/v1
const apiBase = localStorage.getItem('sms-guard.api-base') ||
  (location.protocol === 'http:' || location.protocol === 'https:' ? `${location.origin}/api/v1` : '');
const localModel = fetch('sms-weights.json').then(response => {
  if (!response.ok) throw new Error('Model unavailable');
  return response.json();
}).catch(() => null);
const categories = { government: 'Nguồn cơ quan nhà nước', spam: 'Nghi spam', caution: 'Cần thận trọng', other: 'Khác / chưa phân loại' };
const governmentDomains = new Map([
  ['VNEID', ['vneid.gov.vn', 'dancuquocgia.gov.vn']],
  ['BHXHVN', ['baohiemxahoi.gov.vn', 'vss.gov.vn']],
]);
const links = /(?:[a-z][a-z0-9+.-]*:\/\/|\bwww\.)[^\s<>]+/gi;
const fold = text => text.normalize('NFD').replace(/\p{M}+/gu, '').toLowerCase().replaceAll('đ', 'd');

function normalizeLink(raw) {
  const candidate = raw.replace(/[.,;)!?\]]+$/, '');
  const value = candidate.toLowerCase().startsWith('www.') ? `https://${candidate}` : candidate;
  try {
    const url = new URL(value);
    if (!['https:', 'http:'].includes(url.protocol) || url.username || url.password || !url.hostname) return null;
    // Keep only origin: paths, credentials, queries and fragments may contain PII.
    const href = `${url.protocol}//${url.host}/`;
    return { href, protocol: url.protocol, host: url.hostname.toLowerCase() };
  } catch {
    return null;
  }
}

function extractLinks(body) {
  const unique = new Map();
  for (const raw of body.match(links) || []) {
    const link = normalizeLink(raw);
    if (link && !unique.has(link.href)) unique.set(link.href, link);
  }
  return [...unique.values()];
}

function isOfficialLink(sender, link) {
  const domains = governmentDomains.get(sender.trim().toUpperCase());
  return Boolean(domains && link.protocol === 'https:' && domains.some(domain =>
    link.host === domain || link.host.endsWith(`.${domain}`)));
}

function classifyFallback(sender, body) {
  const brand = sender.trim().toUpperCase();
  const domains = governmentDomains.get(brand);
  const urls = body.match(links) || [];
  if (domains) {
    const validLinks = urls.every(raw => {
      try {
        const url = new URL(raw.replace(/[.,;)!?\]]+$/, ''));
        return url.protocol === 'https:' && !url.username && !url.password &&
          domains.some(domain => url.hostname === domain || url.hostname.endsWith(`.${domain}`));
      } catch {
        return false;
      }
    });
    return validLinks ? 'government' : 'spam';
  }
  if (brand === 'QUANGCAO' || /^\[qc\]/i.test(body) ||
      /\b(trung thuong|vay nhanh|hoan tien|sap bi khoa|gui ma otp|chuyen tien ngay|nhan qua)\b/.test(fold(body))) {
    return 'spam';
  }
  return 'other';
}

async function classify(sender, body) {
  try {
    if (!apiBase) throw new Error('offline');
    const response = await fetch(`${apiBase}/analyze`, {
      signal: AbortSignal.timeout(5000),
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ sender, body }),
    });
    if (!response.ok) throw new Error(`API ${response.status}`);
    const payload = await response.json();
    if (!payload.data || typeof payload.data.isSpam !== 'boolean') throw new Error('Invalid API response');
    return {category:categoryFromScore(sender, body, payload.data.riskScore, payload.data.threshold),engine:payload.data.model,check_status:'ran',reason:'Model SMS qua API.'};
  } catch {
    try {
      const model = await localModel;
      const probability = scoreWithLocalModel(body, model);
      return {category:categoryFromScore(sender, body, probability, model.threshold),engine:'group_cv_v1-local',check_status:'ran',reason:'Model SMS offline; API chưa khả dụng.'};
    } catch {
      formStatus.textContent = 'Model SMS lỗi: chỉ chạy quy tắc; chưa kiểm tra đầy đủ.';
      return {category:classifyFallback(sender, body) === 'spam' ? 'spam' : 'caution',engine:'sms-rule-only',check_status:'error',reason:'Model SMS lỗi; chỉ chạy quy tắc, chưa kiểm tra đầy đủ.'};
    }
  }
}

function categoryFromScore(sender, body, score, threshold) {
  if (isOfficialMessage(sender, body) && score < threshold) return 'government';
  if (score >= threshold) return 'spam';
  if (score >= threshold * 0.6) return 'caution';
  return 'other';
}

function isOfficialMessage(sender, body) {
  const domains = governmentDomains.get(sender.trim().toUpperCase());
  if (!domains) return false;
  const urls = extractLinks(body);
  return urls.length > 0 && urls.every(link => isOfficialLink(sender, link));
}

function normalizeModelText(value) {
  return value.normalize('NFC').replace(/\r\n/g, '\n').replace(/\r/g, '\n')
    .split('\n').map(line => line.replace(/[ \t\f\v]+/g, ' ').trim())
    .filter(Boolean).join('\n');
}

function preprocessForModel(value) {
  let text = normalizeModelText(value);
  text = text.replace(/\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}\b/giu, '[EMAIL]');
  text = text.replace(/([?&](?:token|otp|code|auth|authentication|phone|mobile|account|acct|email|password|secret|key|session|sid)[a-z0-9_-]*=)([^&#\s]+)/giu, '$1[URL_PARAM]');
  text = text.replace(/((?:\b(?:số|so)\s*(?:tài khoản|tai khoan|tk)|\bstk)\s*(?:là|la|:|=)?\s*)\d{8,20}\b/giu, '$1[BANK_ACC]');
  text = text.replace(/(\b(?:mã\s+xác\s+nhận|ma\s+xac\s+nhan|verification\s+code|security\s+code|one[- ]time\s+password)\b[^\n.]{0,80}?\s)\d{4,8}\b/giu, '$1[OTP]');
  text = text.replace(/(\b(?:mã|ma)\s*otp\b[^\n.]{0,80}?\s)\d{4,8}\b/giu, '$1[OTP]');
  text = text.replace(/(?<!\d)(?:\+?84[\s.\-]?[35789]\d{2}[\s.\-]?\d{3}[\s.\-]?\d{3,4}|0[35789]\d{2}[\s.\-]?\d{3}[\s.\-]?\d{3,4})(?!\d)/gu, '[PHONE]');
  text = text.replace(/(?<!\w)\d{8,20}(?!\w)/gu, '[NUMBER]');
  text = text.replace(/(\b(?:mã|ma)?\s*otp\s*(?:là|la|:|=)?\s*)\d{4,8}\b/giu, '$1[OTP]');
  return normalizeModelText(text);
}

function scoreWithLocalModel(body, model) {
  const text = preprocessForModel(body).toLocaleLowerCase('en-US').replace(/\s{2,}/gu, ' ');
  const counts = new Map();
  for (let size = model.min_n; size <= model.max_n; size += 1) {
    for (let index = 0; index <= text.length - size; index += 1) {
      const gram = text.slice(index, index + size);
      if (model.features[gram]) counts.set(gram, (counts.get(gram) || 0) + 1);
    }
  }
  let norm = 0;
  let dot = 0;
  for (const [gram, count] of counts) {
    const pair = model.features[gram];
    const value = (1 + Math.log(count)) * pair[0];
    norm += value * value;
    dot += value * pair[1];
  }
  const z = model.intercept + (norm ? dot / Math.sqrt(norm) : 0);
  return 1 / (1 + Math.exp(-z));
}

function mask(text) {
  return text.replace(urlPattern, '[đã ẩn đường dẫn]')
    .replace(/[\w.%+-]+@[\w.-]+\.[a-z]{2,}/gi, '[đã ẩn email]')
    .replace(/\+?\d[\d ().-]{2,}\d/g, number => number.replace(/\D/g, '').length >= 4 ? '[đã ẩn số]' : number);
}

function protectBody(body) {
  return /\b(otp|pin|mat khau|ma xac thuc|passcode|password)\b/.test(fold(body))
    ? 'Nội dung xác thực được ẩn. Mở ứng dụng Tin nhắn để xem tin gốc.'
    : mask(body);
}

const form = document.querySelector('#message-form');
const compose = document.querySelector('#compose');
const details = document.querySelector('#details');
const messages = document.querySelector('#messages');
const status = document.querySelector('#status');
const formStatus = document.querySelector('#form-status');
const empty = document.querySelector('#empty');
const dateFormatter = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium' });
let activeFilter = 'all';
let activeId = null;
let saved;

try {
  const stored = JSON.parse(localStorage.getItem(storageKey) || '[]');
  saved = Array.isArray(stored) ? stored : [];
} catch {
  saved = [];
}

function dateLabel(message) {
  return message.received
    ? `Nhận ${dateFormatter.format(new Date(`${message.received}T00:00:00`))}`
    : `Lưu ${dateFormatter.format(new Date(message.savedAt))}`;
}

function setMessages(items) {
  try {
    localStorage.setItem(storageKey, JSON.stringify(items));
    saved = items;
    return true;
  } catch {
    return false;
  }
}

function renderDetailLinks(message) {
  const container = document.querySelector('#detail-links');
  const note = document.querySelector('#detail-links-note');
  container.replaceChildren();
  const storedLinks = Array.isArray(message.links) ? message.links : [];
  if (!storedLinks.length) {
    note.textContent = 'Không có đường dẫn được lưu trong bản tin này.';
    return;
  }
  note.textContent = 'Chỉ lưu tên miền; đường dẫn, thông tin đăng nhập và tham số đã được ẩn.';
  for (const href of storedLinks) {
    const link = normalizeLink(href);
    if (!link) continue;
    const official = isOfficialLink(message.sender, link);
    const row = document.createElement('li');
    const label = document.createElement('span');
    label.textContent = `${link.host}${new URL(link.href).pathname}`;
    if (link.protocol !== 'https:') {
      label.className = 'link-blocked';
      label.title = 'Chỉ cho mở đường dẫn HTTPS';
      row.append(label, document.createTextNode(' · Chỉ hiển thị, không mở'));
    } else {
      const anchor = document.createElement('a');
      anchor.href = link.href;
      anchor.target = '_blank';
      anchor.rel = 'noopener noreferrer';
      anchor.textContent = label.textContent;
      anchor.addEventListener('click', event => {
        const warning = official
          ? `Mở đường dẫn HTTPS của ${link.host}?`
          : `Miền ${link.host} chưa được xác minh. Bạn vẫn muốn mở?`;
        if (!window.confirm(warning)) event.preventDefault();
      });
      row.append(anchor, document.createTextNode(official ? ' · Đã nhận diện nguồn' : ' · Chưa xác minh'));
    }
    container.append(row);
  }
  if (!container.children.length) note.textContent = 'Đường dẫn trong tin không hợp lệ hoặc không an toàn để mở.';
}

function openMessage(message) {
  activeId = message.id;
  document.querySelector('#detail-sender').textContent = message.sender;
  document.querySelector('#detail-meta').textContent = `${dateLabel(message)} · ${categories[message.category]} · Người gửi chưa xác thực`;
  document.querySelector('#detail-body').textContent = message.body + (message.smsEvidence ? `\n${message.smsEvidence.engine}: ${message.smsEvidence.reason}` : '') + (message.urlEvidence?.length ? '\n'+message.urlEvidence.map(e=>`${e.reason} ${e.engine} ${(e.limitations||[]).join(' ')}`).join('\n') : '');
  renderDetailLinks(message);
  details.showModal();
}

function render() {
  const visible = activeFilter === 'all' ? saved : saved.filter(message => message.category === activeFilter);
  status.textContent = visible.length ? `${visible.length} tin` : '';
  empty.hidden = visible.length > 0;
  empty.querySelector('h2').textContent = activeFilter === 'all' ? 'Chưa có tin nhắn' : 'Chưa có tin trong bộ lọc này';
  empty.querySelector('p').hidden = activeFilter !== 'all';
  messages.replaceChildren(...visible.map(message => {
    const item = document.createElement('li');
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'message';
    for (const [tag, text] of [
      ['strong', message.sender], ['small', `${dateLabel(message)} · ${categories[message.category]}`], ['span', message.body],
    ]) {
      const field = document.createElement(tag);
      if (tag === 'span') field.className = 'preview';
      field.textContent = text;
      button.append(field);
    }
    button.addEventListener('click', () => openMessage(message));
    item.append(button);
    return item;
  }));
}

const filterButtons = [...document.querySelectorAll('[data-filter]')];
function selectFilter(filter) {
  activeFilter = filter;
  filterButtons.forEach(button => button.setAttribute('aria-pressed', String(button.dataset.filter === filter)));
  render();
}

filterButtons.forEach(button => button.addEventListener('click', () => selectFilter(button.dataset.filter)));
document.querySelector('#open-compose').addEventListener('click', () => compose.showModal());
document.querySelector('#open-install').addEventListener('click', () => document.querySelector('#install').showModal());
document.querySelector('#paste-message').addEventListener('click', async () => {
  formStatus.textContent = 'Đang xin quyền đọc bộ nhớ tạm…';
  try {
    const text = await navigator.clipboard.readText();
    if (!text.trim()) throw new Error('empty');
    form.elements.body.value = text.slice(0, 12000);
    formStatus.textContent = 'Đã dán nội dung. Hãy kiểm tra trước khi phân tích.';
  } catch {
    formStatus.textContent = 'Không đọc được bộ nhớ tạm. Hãy cấp quyền hoặc dán thủ công vào ô nội dung.';
  }
});
document.querySelectorAll('[data-close]').forEach(button => button.addEventListener('click', () => button.closest('dialog').close()));
compose.addEventListener('close', () => {
  form.reset();
  formStatus.textContent = '';
});

form.addEventListener('submit', async event => {
  event.preventDefault();
  const fields = new FormData(form);
  const body = String(fields.get('body')).trim();
  if (!body) {
    formStatus.textContent = 'Hãy dán nội dung tin nhắn.';
    return;
  }
  const sender = String(fields.get('sender')).trim();
  formStatus.textContent = 'Đang phân tích…';
  const smsEvidence = await classify(sender, body);
  let category = smsEvidence.category;
  const urlEvidence = analyzeEmbeddedUrls(body);
  if(urlEvidence.some(e=>e.risk==='HIGH')) category='spam';
  else if(urlEvidence.length && category!=='spam') category='caution';
  const message = {
    id: `${Date.now()}-${Math.random().toString(36).slice(2)}`,
    sender: mask(sender) || 'Người gửi không rõ',
    body: protectBody(body),
    // Credentials stay hidden in the body, but a cleaned HTTPS destination can
    // still be shown separately after its query string and fragment are removed.
    links: extractLinks(body).map(link => link.href),
    received: String(fields.get('received')),
    savedAt: Date.now(),
    category,
    smsEvidence,
    urlEvidence,
  };
  if (!setMessages([message, ...saved])) {
    formStatus.textContent = 'Thiết bị không lưu được tin nhắn. Hãy kiểm tra dung lượng hoặc cài đặt Safari.';
    return;
  }
  compose.close();
  selectFilter('all');
});

document.querySelector('#remove-message').addEventListener('click', () => {
  if (!confirm('Xóa bản sao tin nhắn khỏi SMS Guard?')) return;
  if (setMessages(saved.filter(message => message.id !== activeId))) {
    details.close();
    render();
  } else {
    document.querySelector('#detail-meta').textContent = 'Chưa thể xóa tin nhắn trong bộ nhớ của Safari.';
  }
});

if (window.matchMedia('(display-mode: standalone)').matches || navigator.standalone === true) {
  document.querySelector('#open-install').hidden = true;
}
if (isSecureContext && 'serviceWorker' in navigator) {
  navigator.serviceWorker.register('./sw.js').catch(() => {});
}
render();

// Account gate and QR actions used by the native iOS wrapper.
const authGate = document.querySelector('#auth-gate');
const appShell = document.querySelector('#app-shell');
const authForm = document.querySelector('#auth-form');
const authTitle = document.querySelector('#auth-title');
const authSubmit = document.querySelector('#auth-submit');
const authSwitch = document.querySelector('#auth-switch');
const repeatLabel = document.querySelector('#repeat-label');
const authStatus = document.querySelector('#auth-status');
const logout = document.querySelector('#logout');
let registering = false;

function showApp() {
  authGate.hidden = true;
  appShell.hidden = false;
  logout.hidden = false;
}

authSwitch.addEventListener('click', () => {
  registering = !registering;
  authTitle.textContent = registering ? 'Đăng ký' : 'Đăng nhập';
  authSubmit.textContent = registering ? 'Đăng ký' : 'Đăng nhập';
  authSwitch.textContent = registering ? 'Đã có tài khoản? Đăng nhập' : 'Tạo tài khoản';
  repeatLabel.hidden = !registering;
  authStatus.textContent = '';
});

authForm.addEventListener('submit', event => {
  event.preventDefault();
  const email = document.querySelector('#auth-email').value.trim();
  const password = document.querySelector('#auth-password').value;
  const repeat = document.querySelector('#auth-repeat').value;
  if (!email || !password) { authStatus.textContent = 'Hãy nhập email và mật khẩu.'; return; }
  if (registering && password !== repeat) { authStatus.textContent = 'Hai mật khẩu chưa khớp.'; return; }
  if (registering) {
    registering = false;
    authTitle.textContent = 'Đăng nhập';
    authSubmit.textContent = 'Đăng nhập';
    authSwitch.textContent = 'Tạo tài khoản';
    repeatLabel.hidden = true;
    authStatus.textContent = 'Đăng ký mẫu thành công. Hãy đăng nhập lại.';
    document.querySelector('#auth-password').value = '';
    document.querySelector('#auth-repeat').value = '';
    return;
  }
  showApp();
});

logout.addEventListener('click', () => {
  authGate.hidden = false;
  appShell.hidden = true;
  logout.hidden = true;
  authStatus.textContent = 'Bạn đã đăng xuất.';
});

const qrDialog = document.querySelector('#qr-dialog');
const urlPattern = /(?:https?:\/\/|www\.)[^\s<>]+|(?<![\w@])(?:[a-zA-Z0-9-]+\.)+[a-zA-Z]{2,63}(?:\/[^\s<>]*)?/g;
function analyzeEmbeddedUrls(text) {
  const urls = [...new Set(text.match(urlPattern) || [])];
  const results = urls.slice(0,16).map(url => UrlGuard.analyze(url.replace(/[.,;)]*$/, '')));
  if(urls.length>16) results.push({risk:'INSUFFICIENT',engine:'url-limit',check_status:'not_run',reason:'URL sau vị trí 16 chưa được kiểm tra.'});
  return results;
}
window.receiveQrPayload = async function(payload) {
  const target = document.querySelector('#qr-status');
  if(typeof payload!=='string' || !payload.trim() || payload.length>4096) {
    target.textContent='QR không đọc được hoặc vượt giới hạn; chưa kiểm tra.';return;
  }
  let evidence, urlEvidence=[];
  if(payload.startsWith('000201')) evidence=UrlGuard.payment(payload);
  else if(/^(https?:\/\/|www\.|(?:[a-zA-Z0-9-]+\.)+[a-zA-Z]{2,63}(?:[/:?#]|$))/i.test(payload)) evidence=UrlGuard.analyze(payload);
  else if(/^[a-z][a-z0-9+.-]*:/i.test(payload)) evidence={risk:'INSUFFICIENT',engine:'qr-unsupported',reason:'Định dạng QR chưa hỗ trợ.'};
  else {
    try {
      const model=await localModel;
      const score=scoreWithLocalModel(payload,model);
      evidence={risk:score>=model.threshold?'HIGH':'NO_SIGNAL',engine:'group_cv_v1',score,reason:'Đã chạy model SMS cho văn bản QR; chưa phát hiện không đồng nghĩa an toàn.'};
    } catch (_) { evidence={risk:'INSUFFICIENT',engine:'sms-unavailable',reason:'Model SMS chưa khả dụng; chưa kiểm tra văn bản QR.'}; }
    urlEvidence=analyzeEmbeddedUrls(payload);
  }
  const checks=[evidence,...urlEvidence];
  target.textContent=checks.map(e=>`${e.reason} ${e.engine}. ${(e.limitations||[]).join(' ')}`).join('\n');
  const message={id:`qr-${Date.now()}`,sender:'QR',source:'QR',body:target.textContent,
    links:[],received:'',savedAt:Date.now(),category:checks.some(e=>e.risk==='HIGH')?'spam':'caution',urlEvidence:checks};
  if(!setMessages([message,...saved])) target.textContent+=' Không lưu được kết quả.';
  render();
};
document.querySelector('#open-qr').addEventListener('click', () => qrDialog.showModal());
const zaloDashboard = document.querySelector('#open-zalo-bot');
const zaloOrigin = document.querySelector('meta[name="uth-zalo-dashboard-origin"]')?.content;
if (zaloDashboard && /^https:\/\/[A-Za-z0-9.-]+(?::[0-9]{1,5})?$/.test(zaloOrigin || '')) {
  try {
    zaloDashboard.href = new URL('/#/bots', zaloOrigin).href;
    zaloDashboard.hidden = false;
    const nativeZalo = window.webkit?.messageHandlers?.zaloDashboard;
    if (nativeZalo) {
      zaloDashboard.addEventListener('click', event => {
        event.preventDefault();
        nativeZalo.postMessage(zaloOrigin);
      });
    }
  } catch {
    // Keep the entry hidden if the deployment origin cannot be parsed.
  }
}
document.querySelector('#open-camera').addEventListener('click', () => {
  const bridge = window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.camera;
  if (bridge) bridge.postMessage('camera');
  else document.querySelector('#qr-status').textContent = 'Camera chỉ hoạt động trong ứng dụng iOS đã cài.';
});
document.querySelector('#open-photo').addEventListener('click', () => {
  const bridge = window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.photo;
  if (bridge) bridge.postMessage('photo');
  else document.querySelector('#qr-status').textContent = 'Thư viện ảnh chỉ hoạt động trong ứng dụng iOS đã cài.';
});
