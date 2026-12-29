import { api, element, openPage, showMessage, showTable, words } from '/shared/app.js';
await openPage('PATIENT');
const main = document.querySelector('main');
async function load() {
  const rows = await api('GET', '/api/notifications');
  showTable(document.querySelector('#notifications'), rows, [
    { label: 'Type', show: n => words(n.type) },
    { label: 'Message', show: n => n.message },
    { label: 'Date', show: n => n.createdAt.replace('T', ' ').slice(0,16) },
    { label: 'Status', show: n => {
      if (n.read) return 'Read';
      const b = element('button', { type: 'button', className: 'quiet' }, 'Mark as read');
      b.addEventListener('click', async () => {
        try { await api('POST', '/api/notifications/' + n.id + '/open'); await load(); }
        catch (e) { showMessage(main, e.message, 'error'); }
      });
      return b;
    } },
  ], 'No notifications yet.');
}
load().catch(e => showMessage(main, e.message, 'error'));
