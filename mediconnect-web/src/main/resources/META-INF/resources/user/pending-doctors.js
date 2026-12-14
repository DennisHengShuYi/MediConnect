// UC1.5: Approve or reject a doctor. Only for an admin.
import { api, element, openPage, setUpDialog, showMessage, showTable } from '/shared/app.js';

await openPage('ADMIN');
const main = document.querySelector('main');

const approve = setUpDialog(document.querySelector('#approve'), async ({ consultationFee }, doctor) => {
  const fee = consultationFee.trim();
  if (!/^\d+(\.\d+)?$/.test(fee)) {
    throw new Error('Please enter the consultation fee as a number, such as 250 or 250.50.');
  }
  await api('POST', `/api/users/${doctor.doctorId}/approve`, { consultationFee: fee });
  await finish(`${doctor.name} is approved and can sign in now.`);
});

const reject = setUpDialog(document.querySelector('#reject'), async (typed, doctor) => {
  await api('POST', `/api/users/${doctor.doctorId}/reject`, typed);
  await finish(`${doctor.name} is rejected.`);
});

function buttonsFor(doctor) {
  const yes = element('button', { type: 'button' }, 'Approve');
  yes.addEventListener('click', () => {
    document.querySelector('#approve-title').textContent = `Approve ${doctor.name}?`;
    approve(doctor);
  });
  const no = element('button', { type: 'button', className: 'quiet' }, 'Reject');
  no.addEventListener('click', () => {
    document.querySelector('#reject-title').textContent = `Reject ${doctor.name}?`;
    reject(doctor);
  });
  return element('div', { className: 'buttons' }, yes, no);
}

function nameAndEmail(doctor) {
  return element(
    'div',
    {},
    element('strong', {}, doctor.name),
    element('div', { className: 'muted' }, doctor.email),
  );
}

const COLUMNS = [
  { label: 'Doctor', show: nameAndEmail },
  { label: 'Specialization', show: (doctor) => doctor.specialization },
  { label: 'Qualification', show: (doctor) => doctor.qualification },
  { label: 'Licence number', show: (doctor) => doctor.licenceNumber },
  { label: 'Decision', show: buttonsFor },
];

async function load() {
  const doctors = await api('GET', '/api/users/pending-doctors');
  showTable(document.querySelector('#doctors'), doctors, COLUMNS, 'No doctors are waiting for approval.');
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

load().catch((problem) => showMessage(main, problem.message, 'error'));
