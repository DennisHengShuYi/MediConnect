// UC1.7: List and search patients. Only for an admin.
import { age, api, badge, onSubmit, openPage, showMessage, showTable, words } from '/shared/app.js';

await openPage('ADMIN');

const COLUMNS = [
  { label: 'Name', show: (patient) => patient.name },
  { label: 'Age', show: (patient) => age(patient.dateOfBirth) },
  { label: 'Gender', show: (patient) => words(patient.gender) },
  { label: 'Contact number', show: (patient) => patient.contactNumber },
  { label: 'Email', show: (patient) => patient.email },
  { label: 'Status', show: (patient) => badge(patient.status) },
];

async function load(keyword) {
  const patients = await api('GET', `/api/users/patients?search=${encodeURIComponent(keyword)}`);
  showTable(document.querySelector('#patients'), patients, COLUMNS, 'No patients found.');
}

onSubmit(document.querySelector('#search'), ({ keyword }) => load(keyword));
load('').catch((problem) => showMessage(document.querySelector('main'), problem.message, 'error'));
