// UC1.4: Update your profile.
import { api, badge, date, element, onSubmit, openPage, showMessage, words } from '/shared/app.js';

const me = await openPage();
const form = document.querySelector('#profile');

function showFacts(account) {
  const facts = [
    ['Role', words(account.role)],
    ['Status', badge(account.status)],
  ];
  if (account.role === 'PATIENT') {
    facts.push(['Date of birth', date(account.dateOfBirth)], ['Gender', words(account.gender)]);
  }
  document
    .querySelector('#facts')
    .replaceChildren(...facts.map(([name, value]) => element('div', {}, element('dt', {}, name), element('dd', {}, value))));
}

function fillIn(account) {
  for (const field of ['name', 'email', 'contactNumber', 'address']) {
    form.elements[field].value = account[field] ?? '';
  }
}

showFacts(me);
fillIn(me);

onSubmit(form, async (typed) => {
  const saved = await api('PUT', '/api/users/me', typed);
  fillIn(saved);
  document.querySelector('#my-name').textContent = saved.name;
  showMessage(form, 'Your profile is saved.');
});
