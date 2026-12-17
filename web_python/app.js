const alerts = document.querySelector('#alerts');
let cursor = Number(alerts.dataset.last);
const button = document.querySelector('#notify');
button.onclick = async () => {
  if (!('Notification' in window)) {
    button.textContent = 'Trình duyệt chỉ hỗ trợ cảnh báo trong hộp thư';
    return;
  }
  const allowed = await Notification.requestPermission();
  button.textContent = allowed === 'granted' ? 'Đã bật thông báo' : 'Thông báo trình duyệt chưa được cấp quyền';
};
async function poll() {
  try {
    const response = await fetch('/alerts?after=' + cursor);
    if (!response.ok) throw Error();
    const data = await response.json();
    document.querySelector('#status').textContent = data.status;
    if (data.latest > cursor) {
      const link = document.createElement('a');
      link.href = location.href;
      link.textContent = 'Có tin mới · Cập nhật danh sách';
      alerts.replaceChildren(link);
    }
    if (data.ids.length) {
      const id = data.ids.at(-1);
      const link = document.createElement('a');
      link.href = '/case/' + id;
      link.textContent = ' · Xem hồ sơ nghi spam #' + id;
      alerts.append(link);
      if ('Notification' in window && Notification.permission === 'granted') {
        const notification = new Notification('SMS Guard · Phát hiện tin nghi spam', {body: 'Mở hồ sơ #' + id});
        notification.onclick = () => {window.focus(); location.assign(link.href);};
      }
    }
    cursor = data.ids.length === 50 ? data.ids.at(-1) : data.latest;
  } catch {
    document.querySelector('#status').textContent = 'Chưa kết nối được máy chủ Python';
  } finally {
    setTimeout(poll, 5000);
  }
}
poll();
