// UC2.3 List doctors, UC2.6 Add doctor and UC2.7 Manage doctor records. Only for an admin.
import { api, badge, element, openPage, setUpDialog, showMessage, showTable } from '/shared/app.js';
import { changeList, money, rowButton } from '/doctor/doctors.js';

await openPage('ADMIN');
const main = document.querySelector('main');
const change = changeList(load);

/** Another admin was first, so the list on the screen is old. */
const isOld = (problem) => ['NOT_FOUND', 'CONFLICT'].includes(problem.code);

const withFee = (typed) => ({ ...typed, consultationFee: typed.consultationFee.trim() });

const add = setUpDialog(document.querySelector('#add'), (typed) =>
  change(
    () => api('POST', '/api/doctors', withFee(typed)),
    `${typed.name.trim()} is added. The link to choose a password was sent to ${typed.email.trim()}.`,
  ),
);

const editDialog = document.querySelector('#edit');
const edit = setUpDialog(editDialog, (typed, doctor) =>
  change(() => api('PUT', `/api/doctors/${doctor.doctorId}`, withFee(typed)), `${doctor.name} is saved.`, isOld),
);

const remove = setUpDialog(document.querySelector('#remove'), (typed, doctor) =>
  change(() => api('DELETE', `/api/doctors/${doctor.doctorId}`), `${doctor.name} is removed.`, isOld),
);

function openEdit(doctor) {
  document.querySelector('#edit-title').textContent = `Change ${doctor.name}`;
  edit(doctor);
  const { elements } = editDialog.querySelector('form');
  for (const name of ['specialization', 'qualification', 'licenceNumber', 'consultationFee']) {
    elements[name].value = doctor[name];
  }
}

function openRemove(doctor) {
  document.querySelector('#remove-title').textContent = `Remove ${doctor.name}?`;
  remove(doctor);
}

function buttonsFor(doctor) {
  if (!doctor.active) return '';
  return element(
    'div',
    { className: 'buttons' },
    rowButton('Change', () => openEdit(doctor)),
    rowButton('Remove', () => openRemove(doctor)),
  );
}

const COLUMNS = [
  { label: 'Doctor', show: (doctor) => element('strong', {}, doctor.name) },
  { label: 'Specialization', show: (doctor) => doctor.specialization },
  { label: 'Qualification', show: (doctor) => doctor.qualification },
  { label: 'Licence number', show: (doctor) => doctor.licenceNumber },
  { label: 'Fee', show: (doctor) => element('span', { className: 'nowrap' }, money(doctor.consultationFee)) },
  { label: 'Status', show: (doctor) => badge(doctor.active ? 'ACTIVE' : 'REMOVED') },
  { label: 'Actions', show: buttonsFor },
];

async function load() {
  showTable(document.querySelector('#doctors'), await api('GET', '/api/doctors'), COLUMNS, 'No doctors yet.');
}

document.querySelector('#open-add').addEventListener('click', () => add());
load().catch((problem) => showMessage(main, problem.message, 'error'));
