// UC2.5 Block leave dates. Only for a doctor.
import { api, date, openPage, setUpDialog, showMessage, showTable, today } from '/shared/app.js';
import { changeList, rowButton } from '/doctor/doctors.js';

const ADDRESS = '/api/doctors/me/leaves';

await openPage('DOCTOR');
const main = document.querySelector('main');
const change = changeList(load);

const datesOf = ({ startDate, endDate }) =>
  startDate === endDate ? date(startDate) : `${date(startDate)} to ${date(endDate)}`;

const block = setUpDialog(document.querySelector('#block'), (typed) =>
  change(() => api('POST', ADDRESS, typed), `${datesOf(typed)} is blocked.`),
);

const cancel = setUpDialog(document.querySelector('#cancel'), (typed, leave) =>
  change(() => api('DELETE', `${ADDRESS}/${leave.id}`), `The leave of ${datesOf(leave)} is cancelled.`),
);

function openCancel(leave) {
  document.querySelector('#cancel-title').textContent = `Cancel the leave of ${datesOf(leave)}?`;
  cancel(leave);
}

const COLUMNS = [
  { label: 'First day', show: (leave) => date(leave.startDate) },
  { label: 'Last day', show: (leave) => date(leave.endDate) },
  { label: 'Reason', show: (leave) => leave.reason },
  { label: 'Action', show: (leave) => rowButton('Cancel leave', () => openCancel(leave)) },
];

async function load() {
  showTable(document.querySelector('#leaves'), await api('GET', ADDRESS), COLUMNS, 'No leave yet.');
}

document.querySelector('#open-block').addEventListener('click', () => {
  document.querySelectorAll('#block input[type="date"]').forEach((field) => (field.min = today()));
  block();
});
load().catch((problem) => showMessage(main, problem.message, 'error'));
