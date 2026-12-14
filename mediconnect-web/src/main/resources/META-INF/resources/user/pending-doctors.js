// UC1.5: Approve or reject a doctor. Only for an admin.
import { api, element, openPage, setUpDialog, showMessage, showTable } from '/shared/app.js';

await openPage('ADMIN');
const main = document.querySelector('main');

const approve = setUpDialog(document.querySelector('#approve'), async ({ consultationFee }, doctor) => {
  const fee = consultationFee.trim();
  if (!/^\d+(\.\d+)?$/.test(fee)) {
    throw new Error('Please enter the consultation fee as a number, such as 250 or 250.50.');
  }
  await decide(doctor, 'approve', { consultationFee: fee }, `${doctor.name} is approved and can sign in now.`);
});

const reject = setUpDialog(document.querySelector('#reject'), async (typed, doctor) => {
  await decide(doctor, 'reject', typed, `${doctor.name} is rejected.`);
});

/** When another admin was first, this list is old. So the dialog closes and the list is loaded again. */
async function decide(doctor, decision, details, done) {
  try {
    await api('POST', `/api/users/${doctor.doctorId}/${decision}`, details);
  } catch (problem) {
    if (problem.code !== 'CONFLICT') throw problem;
    await finish(problem.message, 'error');
    return;
  }
  await finish(done);
}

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
async function finish(text, kind) {
  try {
    await load();
    showMessage(main, text, kind);
  } catch {
    showMessage(main, `${text} Reload the page to see the new list.`, kind);
  }
}

load().catch((problem) => showMessage(main, problem.message, 'error'));
