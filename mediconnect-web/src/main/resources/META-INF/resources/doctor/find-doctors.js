// UC2.1 Search by specialization, UC2.2 View doctor profile and UC2.3 List doctors. For a patient.
import { api, element, onSubmit, openPage, showMessage, showTable, words } from '/shared/app.js';
import { money, rowButton, timeRange } from '/doctor/doctors.js';

await openPage('PATIENT');
const main = document.querySelector('main');
const search = document.querySelector('#search');
const profile = document.querySelector('#profile');

const COLUMNS = [
  { label: 'Doctor', show: (doctor) => element('strong', {}, doctor.name) },
  { label: 'Specialization', show: (doctor) => doctor.specialization },
  { label: 'Qualification', show: (doctor) => doctor.qualification },
  { label: 'Consultation fee', show: (doctor) => element('span', { className: 'nowrap' }, money(doctor.consultationFee)) },
  { label: 'Profile', show: (doctor) => rowButton('View profile', () => openProfile(doctor)) },
];

const HOURS = [
  { label: 'Day', show: (hours) => words(hours.day) },
  { label: 'Time', show: timeRange },
];

async function load() {
  const { value } = search.elements.specialization;
  const doctors = await api('GET', `/api/doctors${value ? `?specialization=${encodeURIComponent(value)}` : ''}`);
  showTable(document.querySelector('#doctors'), doctors, COLUMNS, 'No doctors found.');
}

/** When the doctor was removed after the list was loaded, the list is loaded again. */
async function openProfile({ doctorId }) {
  showMessage(main, null);
  try {
    const doctor = await api('GET', `/api/doctors/${doctorId}/profile`);
    document.querySelector('#profile-name').textContent = doctor.name;
    document.querySelector('#profile-facts').replaceChildren(
      fact('Specialization', doctor.specialization),
      fact('Qualification', doctor.qualification),
      fact('Consultation fee', money(doctor.consultationFee)),
    );
    showTable(document.querySelector('#profile-hours'), doctor.workingHours, HOURS, 'No working hours yet.');
    profile.showModal();
  } catch (problem) {
    showMessage(main, problem.message, 'error');
    if (problem.code === 'NOT_FOUND') await load().catch(() => {});
  }
}

const fact = (label, value) => element('div', {}, element('dt', {}, label), element('dd', {}, value));

document.querySelector('#close-profile').addEventListener('click', () => profile.close());
onSubmit(search, load);

try {
  const specializations = await api('GET', '/api/doctors/specializations');
  search.elements.specialization.append(...specializations.map((name) => element('option', { value: name }, name)));
  await load();
} catch (problem) {
  showMessage(main, problem.message, 'error');
}
