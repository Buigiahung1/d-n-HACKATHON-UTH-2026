const storageKey = 'sms-guard.iphone.messages.v1';
const categories = { government: 'Khớp nguồn cơ quan nhà nước', spam: 'Nghi spam', other: 'Chưa thấy dấu hiệu rõ' };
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
    // Query strings and fragments can contain OTPs or tracking identifiers. Keep the
    // readable path so the user can recognize the destination without persisting them.
    const href = `${url.protocol}//${url.host}${url.pathname || '/'}`;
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

function classify(sender, body) {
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

function mask(text) {
  return text.replace(links, '[đã ẩn đường dẫn]')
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
  note.textContent = 'Tham số sau dấu ? và # đã được ẩn để không lưu mã theo dõi hoặc mã xác thực.';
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
  document.querySelector('#detail-body').textContent = message.body;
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
document.querySelectorAll('[data-close]').forEach(button => button.addEventListener('click', () => button.closest('dialog').close()));
compose.addEventListener('close', () => {
  form.reset();
  formStatus.textContent = '';
});

form.addEventListener('submit', event => {
  event.preventDefault();
  const fields = new FormData(form);
  const body = String(fields.get('body')).trim();
  if (!body) {
    formStatus.textContent = 'Hãy dán nội dung tin nhắn.';
    return;
  }
  const sender = String(fields.get('sender')).trim();
  const message = {
    id: `${Date.now()}-${Math.random().toString(36).slice(2)}`,
    sender: mask(sender) || 'Người gửi không rõ',
    body: protectBody(body),
    // Credentials stay hidden in the body, but a cleaned HTTPS destination can
    // still be shown separately after its query string and fragment are removed.
    links: extractLinks(body).map(link => link.href),
    received: String(fields.get('received')),
    savedAt: Date.now(),
    category: classify(sender, body),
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
document.querySelector('#open-qr').addEventListener('click', () => qrDialog.showModal());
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
