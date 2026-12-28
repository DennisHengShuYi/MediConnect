import { api, badge, element, onSubmit, openPage, showMessage, showTable } from '/shared/app.js';

const me = await openPage('PATIENT', 'DOCTOR');
const patient = me.role === 'PATIENT';
const main = document.querySelector('main');
const book = document.querySelector('#book');
const doctor = document.querySelector('#doctor');
const date = document.querySelector('#booking-date');
const slot = document.querySelector('#slot');
const status = document.querySelector('#status');
const historyDate = document.querySelector('#history-date');
const dialog = document.querySelector('#reschedule');
const newDate = document.querySelector('#new-date');
const newTime = document.querySelector('#new-time');
let selected;

const showError = (problem) => showMessage(main, problem.message, 'error');
const localDate = (value) => value.replace('T', ' ').slice(0, 16);
const resetSlots = (select) => select.replaceChildren(element('option', { value: '' }, 'Select a time'));
function today() {
  const now = new Date();
  return new Date(now.getTime() - now.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
}
date.min = newDate.min = today();
async function loadSlots(doctorId, day, select) {
  resetSlots(select);
  if (!doctorId || !day) throw new Error('Please select a doctor and date.');
  const times = await api('GET', '/api/appointments/slots?' + new URLSearchParams({ doctorId, date: day }));
  for (const time of times) select.append(element('option', { value: time }, time.slice(11,16)));
  if (!times.length) throw new Error('No available times for this date.');
}
function button(label, action) {
  const b = element('button', { type: 'button', className: 'quiet' }, label);
  b.addEventListener('click', async () => {
    b.disabled = true;
    try { await action(); } catch (problem) { showError(problem); } finally { b.disabled = false; }
  });
  return b;
}
async function action(a, name) {
  if (!window.confirm('Confirm ' + name.replace('-', ' ') + '?')) return;
  await api('POST', '/api/appointments/' + a.id + '/' + name);
  await load();
  showMessage(main, 'Appointment updated.');
}
function actions(a) {
  const group = element('div');
  if (a.status !== 'BOOKED') return group;
  const future = new Date(a.startTime) > new Date();
  if (!a.needsReschedule && a.consultationLink?.startsWith('/appointment/consultation.html?room=')) {
    group.append(element('a', { href: a.consultationLink }, ' Join consultation '));
  }
  if (patient && (future || a.needsReschedule)) {
    group.append(button('Reschedule', () => {
      selected = a;
      newDate.value = a.startTime.slice(0,10);
      resetSlots(newTime);
      showMessage(document.querySelector('#reschedule-form'), null);
      dialog.showModal();
    }), button('Cancel', () => action(a, 'cancel')));
  }
  if (!patient && !future && !a.needsReschedule) {
    group.append(button('Complete', () => action(a, 'complete')), button('No show', () => action(a, 'no-show')));
  }
  return group;
}
async function load() {
  const params = new URLSearchParams();
  if (status.value) params.set('status', status.value);
  if (!patient && historyDate.value) params.set('date', historyDate.value);
  const rows = await api('GET', '/api/appointments?' + params);
  showTable(document.querySelector('#history'), rows, [
    { label: patient ? 'Doctor' : 'Patient', show: a => patient ? a.doctorName : a.patientName },
    { label: 'Date and time', show: a => localDate(a.startTime) },
    { label: 'Reason', show: a => a.reason },
    { label: 'Status', show: a => a.needsReschedule ? element('div', {}, badge(a.status), ' · Needs reschedule') : badge(a.status) },
    { label: 'Actions', show: actions },
  ], 'No appointments found.');
}
onSubmit(document.querySelector('#filter'), load);
if (patient) {
  document.querySelector('#booking').hidden = false;
  doctor.addEventListener('change', () => resetSlots(slot));
  date.addEventListener('change', () => resetSlots(slot));
  newDate.addEventListener('change', () => resetSlots(newTime));
  document.querySelector('#find-slots').addEventListener('click', () =>
    loadSlots(doctor.value, date.value, slot).catch(problem => showMessage(book, problem.message, 'error')));
  document.querySelector('#new-slots').addEventListener('click', () =>
    loadSlots(selected.doctorId, newDate.value, newTime).catch(problem => showMessage(document.querySelector('#reschedule-form'), problem.message, 'error')));
  document.querySelector('#close-dialog').addEventListener('click', () => dialog.close());
  onSubmit(book, async values => {
    await api('POST', '/api/appointments', { doctorId: Number(values.doctorId), startTime: values.startTime, reason: values.reason });
    book.reset();
    resetSlots(slot);
    await load();
    showMessage(main, 'Appointment booked.');
  });
  onSubmit(document.querySelector('#reschedule-form'), async values => {
    await api('PUT', '/api/appointments/' + selected.id + '/reschedule', { startTime: values.startTime });
    dialog.close();
    await load();
    showMessage(main, 'Appointment rescheduled.');
  });
  api('GET', '/api/doctors').then(doctors => {
    for (const d of doctors.filter(d => d.active)) {
      doctor.append(element('option', { value: d.doctorId }, d.name + ' — ' + d.specialization));
    }
  }).catch(showError);
} else document.querySelector('#doctor-date').hidden = false;
load().catch(showError);
