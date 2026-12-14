// UC1.6: Find, deactivate and reactivate accounts. Also UC1.1: add an admin. Only for an admin.
import { api, badge, element, onSubmit, openPage, setUpDialog, showMessage, showTable, words } from '/shared/app.js';

const me = await openPage('ADMIN');
const main = document.querySelector('main');
let keyword = '';

const deactivate = setUpDialog(document.querySelector('#deactivate'), async (typed, account) => {
  await api('POST', `/api/users/${account.id}/deactivate`);
  await finish(`The account of ${account.name} is deactivated.`);
});

const addAdmin = setUpDialog(document.querySelector('#new-admin'), async (typed) => {
  const admin = await api('POST', '/api/users/admins', typed);
  await finish(`${admin.name} is an admin now and can sign in.`);
});

async function reactivate(account, button) {
  try {
    await api('POST', `/api/users/${account.id}/reactivate`);
    await finish(`The account of ${account.name} is active again.`);
  } catch (problem) {
    showMessage(main, problem.message, 'error');
    button.disabled = false;
  }
}

/** You cannot deactivate yourself, and only active and deactivated accounts can change here. */
function buttonFor(account) {
  if (account.id === me.id) return 'This is you';
  if (account.status === 'ACTIVE') {
    const button = element('button', { type: 'button', className: 'quiet' }, 'Deactivate');
    button.addEventListener('click', () => {
      document.querySelector('#deactivate-title').textContent = `Deactivate the account of ${account.name}?`;
      deactivate(account);
    });
    return button;
  }
  if (account.status === 'DEACTIVATED') {
    const button = element('button', { type: 'button', className: 'quiet' }, 'Reactivate');
    button.addEventListener('click', () => {
      button.disabled = true;
      reactivate(account, button);
    });
    return button;
  }
  return '';
}

const COLUMNS = [
  { label: 'Name', show: (account) => account.name },
  { label: 'Email', show: (account) => account.email },
  { label: 'Role', show: (account) => words(account.role) },
  { label: 'Status', show: (account) => badge(account.status) },
  { label: 'Action', show: buttonFor },
];

async function load() {
  const accounts = await api('GET', `/api/users?search=${encodeURIComponent(keyword)}`);
  showTable(document.querySelector('#accounts'), accounts, COLUMNS, 'No accounts found.');
}

/** The change is saved by now, so a problem with the list must not look like a problem with the change. */
async function finish(text) {
  try {
    await load();
    showMessage(main, text);
  } catch {
    showMessage(main, `${text} Reload the page to see the new list.`);
  }
}

onSubmit(document.querySelector('#search'), (typed) => {
  keyword = typed.keyword;
  return load();
});
document.querySelector('#add-admin').addEventListener('click', () => addAdmin());
load().catch((problem) => showMessage(main, problem.message, 'error'));
