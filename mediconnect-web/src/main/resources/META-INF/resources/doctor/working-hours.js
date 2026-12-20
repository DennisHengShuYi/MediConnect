// UC2.4 Set available days and hours. Only for a doctor.
import { api, element, openPage, setUpDialog, showMessage, showTable, words } from '/shared/app.js';
import { changeList, rowButton, time, timeRange } from '/doctor/doctors.js';

const ADDRESS = '/api/doctors/me/working-hours';

await openPage('DOCTOR');
const main = document.querySelector('main');
const change = changeList(load);

const editDialog = document.querySelector('#edit');
const edit = setUpDialog(editDialog, (typed, hours) =>
  change(
    () => (hours ? api('PUT', `${ADDRESS}/${hours.id}`, typed) : api('POST', ADDRESS, typed)),
    `${words(typed.day)} from ${typed.startTime} to ${typed.endTime} is saved.`,
  ),
);

const remove = setUpDialog(document.querySelector('#remove'), (typed, hours) =>
  change(() => api('DELETE', `${ADDRESS}/${hours.id}`), `${words(hours.day)} from ${timeRange(hours)} is removed.`),
);

function openEdit(hours) {
  document.querySelector('#edit-title').textContent = 'Change working hours';
  edit(hours);
  const { elements } = editDialog.querySelector('form');
  elements.day.value = hours.day;
  elements.startTime.value = time(hours.startTime);
  elements.endTime.value = time(hours.endTime);
}

function openRemove(hours) {
  document.querySelector('#remove-title').textContent = `Remove ${words(hours.day)}, ${timeRange(hours)}?`;
  remove(hours);
}

const COLUMNS = [
  { label: 'Day', show: (hours) => element('strong', {}, words(hours.day)) },
  { label: 'Start time', show: (hours) => time(hours.startTime) },
  { label: 'End time', show: (hours) => time(hours.endTime) },
  {
    label: 'Actions',
    show: (hours) =>
      element(
        'div',
        { className: 'buttons' },
        rowButton('Change', () => openEdit(hours)),
        rowButton('Remove', () => openRemove(hours)),
      ),
  },
];

async function load() {
  showTable(document.querySelector('#hours'), await api('GET', ADDRESS), COLUMNS, 'No working hours yet.');
}

document.querySelector('#open-add').addEventListener('click', () => {
  document.querySelector('#edit-title').textContent = 'Add working hours';
  edit();
});
load().catch((problem) => showMessage(main, problem.message, 'error'));
